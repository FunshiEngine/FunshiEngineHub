package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText

/** Que hacer con un proyecto que ya existe en la version de destino. */
enum class ResolucionConflicto { SALTEAR, REEMPLAZAR, RENOMBRAR }

/** Una parte de los datos que se puede llevar de una version a otra. */
data class ParteDatos(
    /** Ruta relativa a FUNSHI_HOME, por ejemplo "FunshiEngine-DATA/Proyects". */
    val ruta: String,
    val titulo: String,
    val porDefecto: Boolean,
)

data class PreviaMigracion(
    val partes: List<Pair<ParteDatos, Long>>,
    val proyectos: List<String>,
    /** Proyectos que ya estan en el destino. */
    val conflictos: List<String>,
)

data class ResultadoMigracion(
    val copiados: List<String>,
    val salteados: List<String>,
    val bytes: Long,
)

/**
 * Copia datos de un FUNSHI_HOME a otro (de una version vieja a una nueva, o
 * desde la instalacion de siempre). El origen nunca se modifica.
 *
 * Por defecto van los proyectos, las configuraciones, los mods y `config/`.
 * Toolchains y exportaciones son opcionales (se regeneran y pesan), y el
 * registro y los modelos nunca se copian: el registro es propio de cada
 * version y los modelos son compartidos.
 */
object Migracion {
    val PARTES = listOf(
        ParteDatos("FunshiEngine-DATA/Proyects", "Proyectos", true),
        ParteDatos("FunshiEngine-DATA/Configuraciones", "Configuraciones del motor", true),
        ParteDatos("FunshiEngine-DATA/Mods", "Mods", true),
        ParteDatos("config", "Configuración de las apps", true),
        ParteDatos("FunshiEngine-DATA/Toolchains", "Toolchains", false),
        ParteDatos("FunshiEngine-DATA/Exportaciones", "Exportaciones", false),
    )
    private const val PROYECTOS = "FunshiEngine-DATA/Proyects"

    fun previa(origen: Path, destino: Path): PreviaMigracion {
        val partes = PARTES.map { it to Archivos.tamanoArbol(origen.resolve(it.ruta)) }
        val proyectos = subcarpetas(origen.resolve(PROYECTOS))
        val existentes = subcarpetas(destino.resolve(PROYECTOS)).toSet()
        return PreviaMigracion(partes, proyectos, proyectos.filter { it in existentes })
    }

    fun migrar(
        origen: Path,
        destino: Path,
        partes: Collection<ParteDatos> = PARTES.filter { it.porDefecto },
        resolver: (String) -> ResolucionConflicto = { ResolucionConflicto.SALTEAR },
    ): ResultadoMigracion {
        require(origen.toAbsolutePath().normalize() != destino.toAbsolutePath().normalize()) {
            "El origen y el destino son la misma carpeta"
        }
        val copiados = mutableListOf<String>()
        val salteados = mutableListOf<String>()
        var bytes = 0L
        val temporal = Files.createTempDirectory(destino.also { Files.createDirectories(it) }, ".migrar-")
        try {
            for (parte in partes) {
                val desde = origen.resolve(parte.ruta)
                if (!desde.isDirectory()) continue
                val hacia = destino.resolve(parte.ruta)
                Files.createDirectories(hacia)
                val renombrados = mutableMapOf<String, String>()
                var habiaRegistroOrigen = false
                for (item in desde.listDirectoryEntries().sortedBy { it.name }) {
                    if (Files.isSymbolicLink(item) || Archivos.esJunction(item)) continue
                    if (parte.ruta == PROYECTOS && item.name == Proyectos.ARCHIVO_REGISTRO && !Files.isDirectory(item)) {
                        habiaRegistroOrigen = true
                        continue
                    }
                    var nombre = item.name
                    val etiqueta = "${parte.ruta}/${item.name}"
                    if (Files.exists(hacia.resolve(nombre))) {
                        val resolucion = if (parte.ruta == PROYECTOS) resolver(item.name) else ResolucionConflicto.SALTEAR
                        when (resolucion) {
                            ResolucionConflicto.SALTEAR -> { salteados += etiqueta; continue }
                            ResolucionConflicto.REEMPLAZAR -> Unit
                            ResolucionConflicto.RENOMBRAR -> nombre = nombreLibre(hacia, item.name)
                        }
                    }
                    // Primero a la carpeta temporal (mismo disco que el destino) y despues se mueve.
                    val intermedio = temporal.resolve(nombre)
                    if (Files.isDirectory(item)) bytes += Archivos.copiarArbol(item, intermedio)
                    else {
                        Files.copy(item, intermedio)
                        bytes += Files.size(item)
                    }
                    if (nombre != item.name && parte.ruta == PROYECTOS) {
                        renombrarProyecto(intermedio, item.name, nombre)
                        renombrados[item.name] = nombre
                    }
                    reescribirRutas(intermedio, origen, destino)
                    Archivos.borrarArbol(hacia.resolve(nombre))
                    Files.move(intermedio, hacia.resolve(nombre))
                    copiados += "${parte.ruta}/$nombre"
                }
                if (parte.ruta == PROYECTOS && (habiaRegistroOrigen || Files.isRegularFile(hacia.resolve(Proyectos.ARCHIVO_REGISTRO)))) {
                    fusionarRegistroProyectos(desde, hacia, origen, destino, renombrados)
                }
            }
        } finally {
            Archivos.borrarArbol(temporal)
        }
        return ResultadoMigracion(copiados, salteados, bytes)
    }

    /** Migra entre dos versiones instaladas y lo deja anotado en el version.json del destino. */
    fun migrarVersiones(
        versiones: Versiones,
        desdeId: String,
        haciaId: String,
        partes: Collection<ParteDatos> = PARTES.filter { it.porDefecto },
        resolver: (String) -> ResolucionConflicto = { ResolucionConflicto.SALTEAR },
    ): ResultadoMigracion {
        val hacia = versiones.leer(haciaId) ?: error("La versión $haciaId no está instalada")
        requireNotNull(versiones.leer(desdeId)) { "La versión $desdeId no está instalada" }
        val r = migrar(versiones.rutas.version(desdeId).home, versiones.rutas.version(haciaId).home, partes, resolver)
        versiones.guardar(hacia.copy(migraciones = hacia.migraciones + MigracionHecha(desdeId, Versiones.ahora(), r.copiados)))
        return r
    }

    private fun subcarpetas(p: Path): List<String> =
        if (p.isDirectory()) p.listDirectoryEntries().filter { it.isDirectory() }.map { it.name }.sorted() else emptyList()

    private fun nombreLibre(carpeta: Path, base: String): String {
        var n = 2
        while (Files.exists(carpeta.resolve("$base-$n"))) n++
        return "$base-$n"
    }

    /** Fusiona `proyectos.json` del origen con el del destino preservando rutas externas y renombrados. */
    private fun fusionarRegistroProyectos(
        desdeProyects: Path,
        haciaProyects: Path,
        origenHome: Path,
        destinoHome: Path,
        renombrados: Map<String, String>,
    ) {
        val origenNorm = origenHome.toAbsolutePath().normalize().toString()
        val destinoNorm = destinoHome.toAbsolutePath().normalize().toString()
        val fusion = linkedMapOf<String, EntradaRegistroProyecto>()
        // Destino primero: no se pisan entradas que ya existian en la version nueva.
        for (e in Proyectos.leerRegistro(haciaProyects)) {
            fusion[e.nombre] = e
        }
        // Entradas del origen (reescribiendo rutas internas de origenHome -> destinoHome
        // y respetando renombrados de carpetas en conflicto).
        for (e in Proyectos.leerRegistro(desdeProyects)) {
            val nombreFinal = renombrados[e.nombre] ?: e.nombre
            val rutaReescrita = if (nombreFinal != e.nombre) {
                haciaProyects.resolve(nombreFinal).toAbsolutePath().normalize().toString()
            } else {
                e.ruta.replace(origenNorm, destinoNorm)
            }
            if (nombreFinal !in fusion) {
                fusion[nombreFinal] = EntradaRegistroProyecto(nombreFinal, rutaReescrita)
            }
        }
        // Asegurar cualquier proyecto renombrado aunque no estuviera en el registro previo.
        for ((_, nuevoNombre) in renombrados) {
            if (nuevoNombre !in fusion) {
                fusion[nuevoNombre] = EntradaRegistroProyecto(
                    nuevoNombre,
                    haciaProyects.resolve(nuevoNombre).toAbsolutePath().normalize().toString(),
                )
            }
        }
        Proyectos.escribirRegistro(haciaProyects, fusion.values.toList())
    }

    /** Un proyecto copiado con otro nombre: su .fnep pasa a llamarse como la carpeta. */
    private fun renombrarProyecto(carpeta: Path, viejo: String, nuevo: String) {
        val fnep = carpeta.resolve("$viejo.fnep")
        if (!Files.isRegularFile(fnep)) return
        val texto = fnep.readText()
        val datos = Proyectos.leerFnep(fnep)
        val actualizado = if (datos != null)
            HubJson.encodeToString(ArchivoFnep.serializer(), datos.copy(nombre = nuevo))
        else texto
        Files.writeString(carpeta.resolve("$nuevo.fnep"), actualizado)
        Files.delete(fnep)
    }

    /**
     * Los JSON copiados pueden guardar rutas absolutas del origen; se cambian
     * por las del destino. Se cubren las dos formas en que aparecen en JSON en
     * Windows (barra invertida escapada y barra normal).
     */
    internal fun reescribirRutas(raiz: Path, origen: Path, destino: Path) {
        val o = origen.toAbsolutePath().normalize().toString()
        val d = destino.toAbsolutePath().normalize().toString()
        val reemplazos = linkedSetOf(
            o.replace("\\", "\\\\") to d.replace("\\", "\\\\"),
            o.replace('\\', '/') to d.replace('\\', '/'),
            o to d,
        ).filter { it.first.isNotEmpty() }
        val archivos = if (Files.isDirectory(raiz)) Files.walk(raiz).use { s -> s.filter { Files.isRegularFile(it) }.toList() }
        else listOf(raiz)
        for (a in archivos) {
            if (a.extension.lowercase() !in EXTENSIONES_TEXTO) continue
            if (Files.size(a) > 8L * 1024 * 1024) continue
            val texto = runCatching { a.readText() }.getOrNull() ?: continue
            var nuevo = texto
            for ((viejo, reemplazo) in reemplazos) nuevo = nuevo.replace(viejo, reemplazo)
            if (nuevo != texto) Files.writeString(a, nuevo)
        }
    }

    private val EXTENSIONES_TEXTO = setOf("json", "fnep", "fnscene", "cfg", "ini", "txt")
}
