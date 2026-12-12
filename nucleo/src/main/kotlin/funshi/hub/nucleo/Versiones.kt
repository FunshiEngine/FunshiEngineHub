package funshi.hub.nucleo

import java.nio.file.Files
import java.time.Instant
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText

/** Versiones instaladas y la version activa (`hub.json`). */
class Versiones(val rutas: RutasHub) {

    fun config(): ConfigHub =
        if (Files.isRegularFile(rutas.hubJson))
            runCatching { HubJson.decodeFromString(ConfigHub.serializer(), rutas.hubJson.readText()) }
                .getOrDefault(ConfigHub())
        else ConfigHub()

    fun guardarConfig(c: ConfigHub) =
        Archivos.escribirAtomico(rutas.hubJson, HubJson.encodeToString(ConfigHub.serializer(), c))

    /** Versiones instaladas, de la mas nueva a la mas vieja. Ignora carpetas temporales o rotas. */
    fun instaladas(): List<VersionInstalada> {
        if (!rutas.versiones.isDirectory()) return emptyList()
        return rutas.versiones.listDirectoryEntries()
            .filter { it.isDirectory() && !it.name.startsWith(".") }
            .mapNotNull { leer(it.name) }
            .sortedWith { a, b -> comparar(b.motor.version, a.motor.version) }
    }

    fun leer(id: String): VersionInstalada? {
        val archivo = rutas.version(id).versionJson
        if (!Files.isRegularFile(archivo)) return null
        return runCatching { HubJson.decodeFromString(VersionInstalada.serializer(), archivo.readText()) }
            .getOrNull()?.takeIf { it.id == id }
    }

    fun guardar(v: VersionInstalada) =
        Archivos.escribirAtomico(
            rutas.version(v.id).versionJson,
            HubJson.encodeToString(VersionInstalada.serializer(), v),
        )

    fun activa(): VersionInstalada? = config().versionActiva.takeIf { it.isNotEmpty() }?.let { leer(it) }

    fun activar(id: String) {
        require(leer(id) != null) { "La versión $id no está instalada" }
        guardarConfig(config().copy(versionActiva = id))
    }

    /** Desinstala una version: borra su carpeta entera, datos incluidos. */
    fun eliminar(id: String) {
        require(esIdValido(id)) { "Id inválido: $id" }
        Archivos.borrarArbol(rutas.version(id).raiz)
        val c = config()
        if (c.versionActiva == id) guardarConfig(c.copy(versionActiva = instaladas().firstOrNull()?.id.orEmpty()))
    }

    /** Id libre para una version nueva: "0.6.31", y si existe "0.6.31-2", "0.6.31-3"... */
    fun idLibre(base: String): String {
        val limpio = base.replace(Regex("[^0-9A-Za-z._-]"), "-").ifEmpty { "version" }
        if (!Files.exists(rutas.version(limpio).raiz)) return limpio
        var n = 2
        while (Files.exists(rutas.version("$limpio-$n").raiz)) n++
        return "$limpio-$n"
    }

    companion object {
        private val SEMVER = Regex("^(\\d+)\\.(\\d+)\\.(\\d+)(?:-([0-9A-Za-z.]+))?$")

        fun ahora(): String = Instant.now().toString()

        fun esIdValido(id: String): Boolean =
            id.isNotEmpty() && id.length <= 40 && Regex("^[0-9A-Za-z][0-9A-Za-z._-]*$").matches(id) && ".." !in id

        fun esValida(v: String): Boolean = SEMVER.matches(v)

        /**
         * Compara versiones X.Y.Z[-sufijo]. Una version con sufijo va antes que
         * la misma sin sufijo (0.7.0-beta < 0.7.0). Lo que no es semver se
         * compara como texto, despues de todas las validas.
         */
        fun comparar(a: String, b: String): Int {
            val ma = SEMVER.matchEntire(a)
            val mb = SEMVER.matchEntire(b)
            if (ma == null || mb == null) {
                return when {
                    ma == null && mb == null -> a.compareTo(b)
                    ma == null -> -1
                    else -> 1
                }
            }
            for (i in 1..3) {
                val c = ma.groupValues[i].toLong().compareTo(mb.groupValues[i].toLong())
                if (c != 0) return c
            }
            val sa = ma.groupValues[4]
            val sb = mb.groupValues[4]
            return when {
                sa == sb -> 0
                sa.isEmpty() -> 1
                sb.isEmpty() -> -1
                else -> sa.compareTo(sb)
            }
        }
    }
}
