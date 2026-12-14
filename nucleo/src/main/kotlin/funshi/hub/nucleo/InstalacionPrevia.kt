package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText

/**
 * Una instalacion del motor hecha con el instalador de FunshiEngineOpenGL
 * (Inno Setup en Windows, Qt IFW en Linux). El Hub la ofrece importar como una
 * version mas y traer sus datos de la raiz compartida.
 */
data class InstalacionPrevia(
    val carpeta: Path,
    /** Version que dice su registro, o vacio si no se sabe. */
    val version: String,
    /** `FUNSHI_HOME` compartido donde el instalador dejo los datos. */
    val datos: Path?,
) {
    companion object {
        /** Las que todavia no se importaron a ninguna de las versiones. */
        fun sinImportar(previas: List<InstalacionPrevia>, versiones: List<VersionInstalada>): List<InstalacionPrevia> {
            val importadas = versiones.map { it.importadaDe }.filter { it.isNotEmpty() }.toSet()
            return previas.filterNot { it.carpeta.toAbsolutePath().normalize().toString() in importadas }
        }

        /**
         * Busca las carpetas donde instalan Inno e IFW y se queda con las que
         * tienen el ejecutable del motor. La version sale del
         * `registry/engine.json` compartido si apunta a esa carpeta.
         */
        fun buscar(
            plataforma: Plataforma = Plataforma.actual(),
            env: (String) -> String? = System::getenv,
            userHome: String = System.getProperty("user.home").orEmpty(),
        ): List<InstalacionPrevia> {
            val home = homeCompartido(plataforma, env, userHome)
            val registro = home?.resolve("registry")?.resolve("engine.json")
                ?.takeIf { Files.isRegularFile(it) }
                ?.let { runCatching { HubJson.decodeFromString(RegistroHerramienta.serializer(), it.readText()) }.getOrNull() }
            val exeRegistro = registro?.executable?.takeIf { it.isNotBlank() }?.let { runCatching { Path.of(it) }.getOrNull() }
            val datos = home?.takeIf { Files.isDirectory(it.resolve("FunshiEngine-DATA")) }
            return candidatas(plataforma, env, userHome).distinct().mapNotNull { carpeta ->
                val exe = carpeta.resolve(Herramienta.MOTOR.rutaEjecutable(plataforma))
                if (!Files.isRegularFile(exe)) return@mapNotNull null
                val version = if (exeRegistro != null && mismoArchivo(exeRegistro, exe))
                    registro.version.removePrefix("v").takeIf { Versiones.esValida(it) }.orEmpty()
                else ""
                InstalacionPrevia(carpeta, version, datos)
            }
        }

        fun candidatas(plataforma: Plataforma, env: (String) -> String?, userHome: String): List<Path> {
            val nombre = Herramienta.MOTOR.carpeta
            fun de(variable: String, vararg resto: String): Path? =
                env(variable)?.trim()?.takeIf { it.isNotEmpty() }?.let { Path.of(it, *resto, nombre) }
            return if (plataforma.esWindows) listOfNotNull(
                de("LOCALAPPDATA", "Programs"),
                de("ProgramFiles"),
                de("ProgramFiles(x86)"),
            ) else listOfNotNull(
                Path.of(userHome, "Desktop", nombre),
                Path.of(userHome, "Escritorio", nombre),
                Path.of(userHome, nombre),
                Path.of(userHome, ".local", "share", nombre),
            )
        }

        /** El `FUNSHI_HOME` compartido, con la misma regla que el motor y las apps. */
        fun homeCompartido(plataforma: Plataforma, env: (String) -> String?, userHome: String): Path? {
            env("FUNSHI_HOME")?.trim()?.takeIf { it.isNotEmpty() }?.let { return Path.of(it) }
            val base = if (plataforma.esWindows) {
                env("LOCALAPPDATA")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: env("APPDATA")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return null
            } else {
                env("XDG_DATA_HOME")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: Path.of(userHome, ".local", "share").toString()
            }
            return Path.of(base, "FunshiEngine")
        }

        private fun mismoArchivo(a: Path, b: Path): Boolean =
            runCatching { Files.isSameFile(a, b) }.getOrElse { a.toAbsolutePath().normalize() == b.toAbsolutePath().normalize() }
    }
}
