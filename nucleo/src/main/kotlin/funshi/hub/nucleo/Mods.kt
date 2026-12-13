package funshi.hub.nucleo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.zip.ZipException
import java.util.zip.ZipFile
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/** Version X.Y.Z de un mod o del motor, con las reglas de `ModVersion` del motor. */
data class VersionMod(val mayor: Int, val menor: Int, val parche: Int) : Comparable<VersionMod> {
    override fun compareTo(other: VersionMod): Int =
        compareValuesBy(this, other, { it.mayor }, { it.menor }, { it.parche })

    override fun toString(): String = "$mayor.$menor.$parche"

    companion object {
        fun leer(texto: String): VersionMod? {
            val partes = texto.split('.')
            if (partes.size != 3) return null
            val n = partes.map { p ->
                if (p.isEmpty() || !p.all { it in '0'..'9' }) return null
                p.toIntOrNull() ?: return null
            }
            return VersionMod(n[0], n[1], n[2])
        }
    }
}

/** `versionMotor` de un manifiesto: `>=X.Y.Z` o `>=X.Y.Z <X.Y.Z`. */
data class RangoMotor(val minimo: VersionMod, val maximo: VersionMod?) {
    fun contiene(v: VersionMod): Boolean = v >= minimo && (maximo == null || v < maximo)

    override fun toString(): String = ">=$minimo" + (maximo?.let { " <$it" } ?: "")

    /** "desde 0.5.0" o "desde 0.5.0 hasta antes de 0.6.0". */
    fun legible(): String = "desde $minimo" + (maximo?.let { " hasta antes de $it" } ?: "")

    companion object {
        fun leer(texto: String): RangoMotor? {
            val tokens = texto.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (tokens.isEmpty() || tokens.size > 2) return null
            val min = tokens[0].takeIf { it.startsWith(">=") && it.length > 2 }
                ?.let { VersionMod.leer(it.substring(2)) } ?: return null
            val max = if (tokens.size == 2) {
                tokens[1].takeIf { it.startsWith("<") && it.length > 1 }
                    ?.let { VersionMod.leer(it.substring(1)) } ?: return null
            } else {
                null
            }
            return RangoMotor(min, max)
        }
    }
}

data class DependenciaMod(val id: String, val versionMin: String = "", val requerida: Boolean = true)

/** `ManifiestoMod.json` (esquema 1) de un paquete `.fmod`. */
data class ManifiestoMod(
    val id: String,
    val nombre: String,
    val version: String,
    val puntoEntrada: String,
    val descripcion: String = "",
    val autor: String = "",
    val licencia: String = "",
    val versionMotor: String = "",
    val dependencias: List<DependenciaMod> = emptyList(),
    val conflictos: List<String> = emptyList(),
) {
    companion object {
        const val ARCHIVO = "ManifiestoMod.json"
        const val ESQUEMA = 1

        private val json = Json { isLenient = false }

        fun esIdValido(id: String): Boolean {
            val punto = id.indexOf('.')
            return punto > 0 && punto < id.length - 1 && id.indexOf('.', punto + 1) < 0
        }

        /** Lee y valida el manifiesto. Lanza [IllegalArgumentException] con el motivo. */
        fun leer(texto: String): ManifiestoMod {
            val raiz = try {
                json.parseToJsonElement(texto)
            } catch (e: Exception) {
                throw IllegalArgumentException("el manifiesto no es JSON válido")
            }
            val doc = raiz as? JsonObject ?: throw IllegalArgumentException("el manifiesto no es un objeto JSON")

            val esquema = doc["esquemaVersion"] ?: throw IllegalArgumentException("falta 'esquemaVersion'")
            val n = (esquema as? JsonPrimitive)?.takeIf { !it.isString && "." !in it.content }?.intOrNull
                ?: throw IllegalArgumentException("'esquemaVersion' debe ser un entero")
            require(n == ESQUEMA) { "esquemaVersion $n no es el que entiende el motor ($ESQUEMA)" }

            val id = obligatoria(doc, "id")
            require(esIdValido(id)) { "el id '$id' no tiene el formato Autor.Nombre" }
            val nombre = obligatoria(doc, "nombre")
            val version = obligatoria(doc, "version")
            require(VersionMod.leer(version) != null) { "la versión '$version' no es X.Y.Z" }
            val tipo = obligatoria(doc, "tipo")
            require(tipo == "nativo") { "el tipo '$tipo' no existe (solo \"nativo\")" }
            val entrada = obligatoria(doc, "puntoEntrada")

            opcional(doc, "icono")
            val versionMotor = opcional(doc, "versionMotor")
            require(versionMotor.isEmpty() || RangoMotor.leer(versionMotor) != null) {
                "'versionMotor' debe ser \">=X.Y.Z\" o \">=X.Y.Z <X.Y.Z\""
            }

            val deps = (doc["dependencias"])?.let { el ->
                val arr = el as? JsonArray ?: throw IllegalArgumentException("'dependencias' debe ser una lista")
                arr.mapIndexed { i, d -> dependencia(d, i) }
            } ?: emptyList()

            val conflictos = (doc["conflictos"])?.let { el ->
                val arr = el as? JsonArray ?: throw IllegalArgumentException("'conflictos' debe ser una lista")
                arr.map { c ->
                    (c as? JsonPrimitive)?.takeIf { it.isString }?.content
                        ?: throw IllegalArgumentException("cada conflicto debe ser un id")
                }
            } ?: emptyList()

            return ManifiestoMod(
                id = id, nombre = nombre, version = version, puntoEntrada = entrada,
                descripcion = opcional(doc, "descripcion"), autor = opcional(doc, "autor"),
                licencia = opcional(doc, "licencia"),
                versionMotor = versionMotor, dependencias = deps, conflictos = conflictos,
            )
        }

        private fun obligatoria(doc: JsonObject, clave: String): String {
            val v = doc[clave] ?: throw IllegalArgumentException("falta '$clave'")
            val s = (v as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?: throw IllegalArgumentException("'$clave' debe ser texto")
            require(s.isNotEmpty()) { "'$clave' está vacío" }
            return s
        }

        private fun opcional(doc: JsonObject, clave: String): String {
            val v = doc[clave] ?: return ""
            return (v as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?: throw IllegalArgumentException("'$clave' debe ser texto")
        }

        private fun dependencia(el: JsonElement, i: Int): DependenciaMod {
            val o = el as? JsonObject ?: throw IllegalArgumentException("la dependencia $i no es un objeto")
            val id = obligatoria(o, "id")
            require(esIdValido(id)) { "la dependencia '$id' no tiene el formato Autor.Nombre" }
            val min = opcional(o, "versionMin")
            require(min.isEmpty() || VersionMod.leer(min) != null) { "versionMin de '$id' no es X.Y.Z" }
            val req = o["requerida"]?.let {
                (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.booleanOrNull
                    ?: throw IllegalArgumentException("'requerida' de '$id' debe ser true o false")
            } ?: true
            o["orden"]?.let {
                val orden = (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content
                require(orden in setOf("antes", "despues", "ninguno")) {
                    "'orden' de '$id' solo puede ser antes, despues o ninguno"
                }
            }
            return DependenciaMod(id, min, req)
        }
    }
}

/** Un `.fmod` leído: su manifiesto, o el motivo por el que el motor no lo cargaría. */
data class PaqueteMod(
    val archivo: Path,
    val bytes: Long,
    val manifiesto: ManifiestoMod?,
    val error: String?,
    /** Nombre del binario que el motor usaría, o null si no hay ninguno. */
    val binario: String?,
)

enum class GravedadAviso { ERROR, AVISO }

data class AvisoMod(val gravedad: GravedadAviso, val texto: String)

/** Un mod de una versión, con lo que el motor haría con él al arrancar. */
/** Dónde está un mod: la carpeta Mods de la versión o la de un proyecto. */
enum class AmbitoMod { VERSION, PROYECTO }

data class ModInstalado(
    val paquete: PaqueteMod,
    val avisos: List<AvisoMod>,
    val ambito: AmbitoMod = AmbitoMod.VERSION,
    /** false si está en `Mods/Desactivados`, que el motor no lee. */
    val activo: Boolean = true,
) {
    val manifiesto: ManifiestoMod? get() = paquete.manifiesto
    val seCarga: Boolean get() = activo && avisos.none { it.gravedad == GravedadAviso.ERROR }
}

/**
 * Mods de una versión: los `.fmod` de `<FUNSHI_HOME>/FunshiEngine-DATA/Mods`, y
 * los de cada proyecto en `<proyecto>/Mods`. El motor recorre la de la versión
 * y la del proyecto abierto (sin subcarpetas) al abrir el editor; como cada
 * versión tiene su propio `FUNSHI_HOME`, cada versión tiene sus mods.
 */
object Mods {
    const val EXTENSION = "fmod"
    const val DESACTIVADOS = "Desactivados"
    private const val MAX_MANIFIESTO = 1L shl 20
    private val BINARIOS = listOf("dll", "so", "dylib")

    fun esPaquete(p: Path): Boolean = p.extension.equals(EXTENSION, ignoreCase = true)

    fun extensionBinario(plataforma: Plataforma): String = if (plataforma.esWindows) "dll" else "so"

    /** Abre un `.fmod` y lee su manifiesto sin extraer nada. */
    fun leerPaquete(archivo: Path): PaqueteMod {
        val bytes = runCatching { Files.size(archivo) }.getOrDefault(0L)
        return try {
            ZipFile(archivo.toFile()).use { zip ->
                val entrada = zip.getEntry(ManifiestoMod.ARCHIVO)
                    ?: return PaqueteMod(archivo, bytes, null, "no tiene ${ManifiestoMod.ARCHIVO} en la raíz", null)
                if (entrada.size > MAX_MANIFIESTO) {
                    return PaqueteMod(archivo, bytes, null, "el manifiesto es demasiado grande", null)
                }
                val texto = zip.getInputStream(entrada).use {
                    String(it.readNBytes(MAX_MANIFIESTO.toInt() + 1), Charsets.UTF_8)
                }
                val m = try {
                    ManifiestoMod.leer(texto)
                } catch (e: IllegalArgumentException) {
                    return PaqueteMod(archivo, bytes, null, e.message, null)
                }
                val nombres = zip.entries().asSequence().filter { !it.isDirectory }.map { it.name }.toSet()
                PaqueteMod(archivo, bytes, m, null, binario(m.puntoEntrada, nombres))
            }
        } catch (e: ZipException) {
            PaqueteMod(archivo, bytes, null, "no es un paquete .fmod válido", null)
        } catch (e: IOException) {
            PaqueteMod(archivo, bytes, null, "no se pudo leer: ${e.message}", null)
        }
    }

    /** Igual que `localizarBinario` del motor: el declarado y, si no está, el mismo nombre con otra extensión. */
    private fun binario(puntoEntrada: String, nombres: Set<String>): String? {
        val declarado = puntoEntrada.replace('\\', '/').removePrefix("./")
        if (declarado.split('/').any { it == ".." }) return null
        if (declarado in nombres) return declarado
        val archivo = declarado.substringAfterLast('/')
        val punto = archivo.lastIndexOf('.')
        val sinExt = if (punto > 0) declarado.dropLast(archivo.length - punto) else declarado
        return BINARIOS.map { "$sinExt.$it" }.firstOrNull { it in nombres }
    }

    /** Los `.fmod` de la carpeta, ordenados por nombre de archivo. */
    fun paquetes(carpeta: Path): List<Path> {
        if (!Files.isDirectory(carpeta)) return emptyList()
        return carpeta.listDirectoryEntries().filter { it.isRegularFile() && esPaquete(it) }.sortedBy { it.name.lowercase() }
    }

    /**
     * Lista los mods de la versión y repite las comprobaciones del motor:
     * manifiesto, binario para el sistema, id repetido, versión del motor,
     * conflictos y dependencias. Sin un proyecto, una dependencia que falta es
     * un aviso: puede venir de los mods del proyecto que se abra.
     */
    fun listar(carpeta: Path, versionMotor: String, plataforma: Plataforma): List<ModInstalado> =
        listar(listOf(carpeta to AmbitoMod.VERSION), versionMotor, plataforma)

    /**
     * Lista los mods de varias carpetas como las ve el motor al abrir un
     * proyecto: la de la versión y la del proyecto se revisan juntas.
     */
    fun listar(carpetas: List<Pair<Path, AmbitoMod>>, versionMotor: String, plataforma: Plataforma): List<ModInstalado> {
        val leidos = carpetas.flatMap { (c, ambito) -> paquetes(c).map { leerPaquete(it) to ambito } }
        val conProyecto = carpetas.any { it.second == AmbitoMod.PROYECTO }
        val motor = VersionMod.leer(versionMotor)
        val porId = leidos.mapNotNull { (p, a) -> p.manifiesto?.let { it.id to a } }.groupBy({ it.first }, { it.second })
        val presentes = leidos.mapNotNull { it.first.manifiesto }.associateBy { it.id }
        val extension = extensionBinario(plataforma)

        val primera = leidos.map { (p, ambito) ->
            val m = p.manifiesto
                ?: return@map ModInstalado(p, listOf(AvisoMod(GravedadAviso.ERROR, "Manifiesto inválido: " + (p.error ?: "no se pudo leer"))), ambito)
            val avisos = mutableListOf<AvisoMod>()
            val mismos = porId[m.id].orEmpty()
            if (mismos.size > 1) {
                avisos += AvisoMod(
                    GravedadAviso.ERROR,
                    if (mismos.distinct().size > 1) "La versión y el proyecto tienen un mod con el id ${m.id}; el motor no carga ninguno"
                    else "Hay otro archivo con el id ${m.id}; el motor no carga ninguno de los dos",
                )
            }
            when {
                p.binario == null -> avisos += AvisoMod(GravedadAviso.ERROR, "No trae el binario '${m.puntoEntrada}'")
                !p.binario.endsWith(".$extension", ignoreCase = true) -> {
                    val sistema = when (p.binario.substringAfterLast('.').lowercase()) {
                        "dll" -> "Windows"
                        "so" -> "Linux"
                        "dylib" -> "macOS"
                        else -> "otro sistema"
                    }
                    val este = if (plataforma.esWindows) "Windows" else "Linux"
                    avisos += AvisoMod(GravedadAviso.ERROR, "Es para $sistema y esta computadora usa $este")
                }
            }
            if (m.versionMotor.isNotEmpty()) {
                val rango = RangoMotor.leer(m.versionMotor)
                if (rango != null && (motor == null || !rango.contiene(motor))) {
                    avisos += AvisoMod(GravedadAviso.ERROR, "Es para el motor ${rango.legible()} y esta versión tiene $versionMotor")
                }
            }
            m.conflictos.firstOrNull { it != m.id && it in presentes }?.let {
                avisos += AvisoMod(GravedadAviso.ERROR, "Choca con $it, que también está instalado")
            }
            for (d in m.dependencias) {
                val otro = presentes[d.id]
                if (otro == null) {
                    if (!d.requerida) continue
                    avisos += if (conProyecto) {
                        AvisoMod(GravedadAviso.ERROR, "Necesita ${d.id}, que no está ni en la versión ni en el proyecto")
                    } else {
                        AvisoMod(GravedadAviso.AVISO, "Necesita ${d.id}, que no está en esta versión")
                    }
                    continue
                }
                val min = VersionMod.leer(d.versionMin)
                val tiene = VersionMod.leer(otro.version)
                if (d.requerida && min != null && tiene != null && tiene < min) {
                    avisos += AvisoMod(GravedadAviso.ERROR, "Necesita ${d.id} ${d.versionMin} o más nueva y hay ${otro.version}")
                }
            }
            ModInstalado(p, avisos, ambito)
        }

        // Como el motor: si una dependencia requerida no se carga, el que la pide tampoco.
        var lista = primera
        while (true) {
            val noCargan = lista.filter { !it.seCarga }.mapNotNull { it.manifiesto?.id }.toSet()
            var cambio = false
            lista = lista.map { mod ->
                val m = mod.manifiesto
                if (m == null || !mod.seCarga) return@map mod
                val caida = m.dependencias.firstOrNull { it.requerida && it.id in noCargan } ?: return@map mod
                cambio = true
                mod.copy(avisos = mod.avisos + AvisoMod(GravedadAviso.ERROR, "Necesita ${caida.id}, que no se carga"))
            }
            if (!cambio) return lista + desactivados(carpetas)
        }
    }

    sealed interface ResultadoAgregar {
        data class Agregado(val manifiesto: ManifiestoMod, val destino: Path, val reemplazo: Path?) : ResultadoAgregar
        data class Rechazado(val archivo: Path, val motivo: String) : ResultadoAgregar
    }

    /**
     * Copia un `.fmod` a la carpeta de mods. Si ya hay uno con el mismo id lo
     * reemplaza, porque el motor no carga dos copias del mismo id.
     */
    fun agregar(carpeta: Path, archivo: Path): ResultadoAgregar {
        if (!esPaquete(archivo)) return ResultadoAgregar.Rechazado(archivo, "no es un archivo .fmod")
        if (!Files.isRegularFile(archivo)) return ResultadoAgregar.Rechazado(archivo, "no existe")
        val p = leerPaquete(archivo)
        val m = p.manifiesto ?: return ResultadoAgregar.Rechazado(archivo, p.error ?: "manifiesto inválido")

        Files.createDirectories(carpeta)
        val origen = archivo.toAbsolutePath().normalize()
        val anterior = paquetes(carpeta).firstOrNull {
            it.toAbsolutePath().normalize() != origen && leerPaquete(it).manifiesto?.id == m.id
        }
        val destino = carpeta.resolve(nombreArchivo(m))
        if (origen == destino.toAbsolutePath().normalize()) return ResultadoAgregar.Agregado(m, destino, null)

        val temporal = Files.createTempFile(carpeta, ".agregando-", ".tmp")
        try {
            Files.copy(archivo, temporal, StandardCopyOption.REPLACE_EXISTING)
            Archivos.moverReemplazando(temporal, destino)
        } finally {
            Files.deleteIfExists(temporal)
        }
        if (anterior != null && anterior.toAbsolutePath().normalize() != destino.toAbsolutePath().normalize()) {
            Files.deleteIfExists(anterior)
        }
        return ResultadoAgregar.Agregado(m, destino, anterior)
    }

    /** `Autor.Nombre.fmod`, con los caracteres que el motor usa para la caché. */
    fun nombreArchivo(m: ManifiestoMod): String =
        m.id.replace(Regex("[^0-9A-Za-z._-]"), "_") + "." + EXTENSION

    /** Mods apagados por el Hub: no cuentan para las reglas del motor porque no los lee. */
    private fun desactivados(carpetas: List<Pair<Path, AmbitoMod>>): List<ModInstalado> =
        carpetas.flatMap { (c, ambito) ->
            paquetes(carpetaDesactivados(c)).map { f ->
                val p = leerPaquete(f)
                val avisos = if (p.manifiesto == null) listOf(AvisoMod(GravedadAviso.ERROR, "Manifiesto inválido: " + (p.error ?: "no se pudo leer"))) else emptyList()
                ModInstalado(p, avisos, ambito, activo = false)
            }
        }

    /**
     * `Mods/Desactivados`: el motor solo lee los `.fmod` de primer nivel, así
     * que lo que está acá queda guardado sin cargarse.
     */
    fun carpetaDesactivados(carpeta: Path): Path = carpeta.resolve(DESACTIVADOS)

    /** Mueve un mod activo a `Desactivados`. Si ahí había otra copia del mismo id, la reemplaza. */
    fun desactivar(carpeta: Path, archivo: Path): Path {
        val origen = dentroDe(carpeta, archivo)
        val destinoDir = carpetaDesactivados(carpeta)
        Files.createDirectories(destinoDir)
        val id = leerPaquete(origen).manifiesto?.id
        if (id != null) {
            paquetes(destinoDir).filter { leerPaquete(it).manifiesto?.id == id && it.name != origen.name }.forEach { Files.deleteIfExists(it) }
        }
        val destino = destinoDir.resolve(origen.name)
        Archivos.moverReemplazando(origen, destino)
        return destino
    }

    /**
     * Vuelve a activar un mod. Si ya hay uno activo con el mismo id, ese pasa a
     * `Desactivados`, porque el motor no carga dos copias del mismo id.
     * Devuelve el mod que se apagó para hacerle lugar, si hubo uno.
     */
    fun activar(carpeta: Path, archivo: Path): Path? {
        val origen = dentroDe(carpetaDesactivados(carpeta), archivo)
        val id = leerPaquete(origen).manifiesto?.id
        val choca = if (id == null) null else paquetes(carpeta).firstOrNull { leerPaquete(it).manifiesto?.id == id }
        var apagado: Path? = null
        if (choca != null) {
            apagado = choca
            val temporal = Files.createTempFile(carpeta, ".activando-", ".tmp")
            Archivos.moverReemplazando(choca, temporal)
            Archivos.moverReemplazando(origen, carpeta.resolve(origen.name))
            Archivos.moverReemplazando(temporal, carpetaDesactivados(carpeta).resolve(choca.name))
        } else {
            val destino = carpeta.resolve(origen.name)
            require(!Files.exists(destino)) { "ya hay otro archivo ${origen.name} activo" }
            Archivos.moverReemplazando(origen, destino)
        }
        return apagado
    }

    private fun dentroDe(carpeta: Path, archivo: Path): Path {
        val ruta = archivo.toAbsolutePath().normalize()
        require(ruta.parent == carpeta.toAbsolutePath().normalize() && esPaquete(ruta) && Files.isRegularFile(ruta)) {
            "ese archivo no es un mod de esta carpeta"
        }
        return ruta
    }

    /** `<proyecto>/Mods`, la carpeta que el motor lee con el proyecto abierto. */
    fun carpetaProyecto(proyecto: Path): Path = proyecto.resolve("Mods")

    /** Borra un mod, activo o desactivado. */
    fun quitar(carpeta: Path, archivo: Path) {
        val dentro = archivo.toAbsolutePath().normalize()
        val base = carpeta.toAbsolutePath().normalize()
        require((dentro.parent == base || dentro.parent == carpetaDesactivados(base)) && esPaquete(dentro)) {
            "solo se quitan .fmod de la carpeta de mods"
        }
        Files.deleteIfExists(dentro)
    }
}
