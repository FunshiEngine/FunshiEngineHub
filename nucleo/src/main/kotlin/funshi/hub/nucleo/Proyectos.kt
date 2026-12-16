package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Instant
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText

data class Proyecto(
    val nombre: String,
    val carpeta: Path,
    val fnep: Path,
    /** Version del motor que lo guardo por ultima vez ("" si no se sabe). */
    val motor: String,
    val modificado: Instant,
)

/**
 * Proyectos de una instalacion: combina las rutas registradas en
 * `<Proyects>/proyectos.json` (proyectos en cualquier ubicacion del disco) con
 * las subcarpetas directas de `Proyects/` (retrocompatibilidad).
 */
object Proyectos {
    const val ARCHIVO_REGISTRO = "proyectos.json"
    private const val FORMATO_REGISTRO = "funshi-proyectos"

    fun listar(proyects: Path): List<Proyecto> {
        val porNombre = linkedMapOf<String, Proyecto>()
        val rutasVistas = mutableSetOf<Path>()

        fun agregar(p: Proyecto) {
            val norm = p.carpeta.toAbsolutePath().normalize()
            if (p.nombre in porNombre || norm in rutasVistas) return
            porNombre[p.nombre] = p
            rutasVistas.add(norm)
        }

        // 1) Proyectos registrados en <Proyects>/proyectos.json (incluye ubicaciones externas).
        for (entrada in leerRegistro(proyects)) {
            val dir = runCatching { Path.of(entrada.ruta) }.getOrNull() ?: continue
            if (!dir.isDirectory()) continue
            val leido = leer(dir) ?: continue
            val nombre = entrada.nombre.ifBlank { leido.nombre }
            agregar(leido.copy(nombre = nombre))
        }

        // 2) Subcarpetas directas en Proyects/ (proyectos locales aun no registrados).
        if (proyects.isDirectory()) {
            for (dir in proyects.listDirectoryEntries()) {
                if (!dir.isDirectory() || dir.name.startsWith(".")) continue
                val leido = leer(dir) ?: continue
                agregar(leido)
            }
        }

        return porNombre.values.sortedByDescending { it.modificado }
    }

    fun leerRegistro(proyects: Path): List<EntradaRegistroProyecto> {
        val archivo = proyects.resolve(ARCHIVO_REGISTRO)
        if (!archivo.isRegularFile()) return emptyList()
        val reg = runCatching {
            HubJson.decodeFromString(RegistroProyectosArchivo.serializer(), archivo.readText())
        }.getOrNull() ?: return emptyList()
        if (reg.formato.isNotEmpty() && reg.formato != FORMATO_REGISTRO) return emptyList()
        if (reg.version < 1 || reg.version > 1) return emptyList()
        return reg.proyectos.filter { it.nombre.isNotBlank() && it.ruta.isNotBlank() }
    }

    fun escribirRegistro(proyects: Path, entradas: List<EntradaRegistroProyecto>) {
        Files.createDirectories(proyects)
        val limpias = linkedMapOf<String, EntradaRegistroProyecto>()
        for (e in entradas) {
            if (e.nombre.isBlank() || e.ruta.isBlank()) continue
            val norm = runCatching { Path.of(e.ruta).toAbsolutePath().normalize().toString() }
                .getOrDefault(e.ruta)
            limpias[e.nombre] = EntradaRegistroProyecto(e.nombre, norm)
        }
        val doc = RegistroProyectosArchivo(
            formato = FORMATO_REGISTRO,
            version = 1,
            proyectos = limpias.values.sortedBy { it.nombre },
        )
        val destino = proyects.resolve(ARCHIVO_REGISTRO)
        val temporal = proyects.resolve("$ARCHIVO_REGISTRO.tmp")
        temporal.writeText(HubJson.encodeToString(RegistroProyectosArchivo.serializer(), doc) + "\n")
        Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING)
    }

    fun leer(carpeta: Path): Proyecto? {
        val fnep = carpeta.resolve("${carpeta.name}.fnep").takeIf { Files.isRegularFile(it) }
            ?: carpeta.listDirectoryEntries("*.fnep").firstOrNull()
            ?: return null
        val datos = leerFnep(fnep)
        return Proyecto(
            nombre = datos?.nombre?.ifBlank { null } ?: carpeta.name,
            carpeta = carpeta,
            fnep = fnep,
            motor = datos?.motor.orEmpty(),
            modificado = Files.getLastModifiedTime(fnep).toInstant(),
        )
    }

    fun leerFnep(fnep: Path): ArchivoFnep? =
        runCatching { HubJson.decodeFromString(ArchivoFnep.serializer(), fnep.readText()) }
            .getOrNull()?.takeIf { it.formato == "fnep" }
}
