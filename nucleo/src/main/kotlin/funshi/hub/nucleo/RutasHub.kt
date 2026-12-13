package funshi.hub.nucleo

import java.nio.file.Path

/**
 * Carpetas del Hub. La raiz se elige asi:
 *   1. variable de entorno `FUNSHI_HUB_HOME`
 *   2. Windows: `%LOCALAPPDATA%\FunshiHub` (respaldo `%APPDATA%`)
 *   3. Linux: `$XDG_DATA_HOME/FunshiHub` (respaldo `~/.local/share/FunshiHub`)
 *
 * El lanzador en C++ resuelve la misma raiz con la misma regla.
 */
class RutasHub(val raiz: Path) {
    val hubJson: Path get() = raiz.resolve("hub.json")
    val bin: Path get() = raiz.resolve("bin")
    val versiones: Path get() = raiz.resolve("v")
    val modelosCompartidos: Path get() = raiz.resolve("compartido").resolve("models")
    val descargas: Path get() = raiz.resolve("descargas")
    val logs: Path get() = raiz.resolve("logs")
    val catalogoCache: Path get() = raiz.resolve("catalogo.json")
    val sitioCache: Path get() = raiz.resolve("sitio.xml")

    fun version(id: String): CarpetaVersion = CarpetaVersion(versiones.resolve(id))

    companion object {
        const val VARIABLE = "FUNSHI_HUB_HOME"

        fun resolver(
            env: (String) -> String? = System::getenv,
            plataforma: Plataforma = Plataforma.actual(),
            userHome: String = System.getProperty("user.home").orEmpty(),
        ): RutasHub {
            env(VARIABLE)?.trim()?.takeIf { it.isNotEmpty() }?.let {
                return RutasHub(Path.of(it).toAbsolutePath().normalize())
            }
            val base = if (plataforma.esWindows) {
                env("LOCALAPPDATA")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: env("APPDATA")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: userHome
            } else {
                env("XDG_DATA_HOME")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: Path.of(userHome, ".local", "share").toString()
            }
            return RutasHub(Path.of(base, "FunshiHub").toAbsolutePath().normalize())
        }
    }
}

/** Una version instalada: `<HUB>/v/<id>/`. */
class CarpetaVersion(val raiz: Path) {
    val id: String get() = raiz.fileName.toString()
    val versionJson: Path get() = raiz.resolve("version.json")
    val motor: Path get() = raiz.resolve("motor")
    val apps: Path get() = raiz.resolve("apps")

    /** `FUNSHI_HOME` de esta version. */
    val home: Path get() = raiz.resolve("home")
    val datos: Path get() = home.resolve("FunshiEngine-DATA")
    val registro: Path get() = home.resolve("registry")
    val proyectos: Path get() = datos.resolve("Proyects")
    val mods: Path get() = datos.resolve("Mods")
    val modelos: Path get() = home.resolve("models")
}
