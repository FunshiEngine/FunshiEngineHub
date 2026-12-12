package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText

data class Proyecto(
    val nombre: String,
    val carpeta: Path,
    val fnep: Path,
    /** Version del motor que lo guardo por ultima vez ("" si no se sabe). */
    val motor: String,
    val modificado: Instant,
)

/** Proyectos de una carpeta `Proyects/`: cada uno es `<nombre>/<nombre>.fnep`. */
object Proyectos {
    fun listar(proyects: Path): List<Proyecto> {
        if (!proyects.isDirectory()) return emptyList()
        return proyects.listDirectoryEntries()
            .filter { it.isDirectory() }
            .mapNotNull { leer(it) }
            .sortedByDescending { it.modificado }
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
