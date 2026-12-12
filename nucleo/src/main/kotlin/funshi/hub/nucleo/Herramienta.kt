package funshi.hub.nucleo

import java.nio.file.Path

/**
 * Cada pieza que el Hub instala en una version: el motor y las apps.
 *
 * `carpeta` es la carpeta de primer nivel que traen sus zip/tar.gz de release,
 * y `rutaEjecutable` la ruta del binario dentro de esa carpeta.
 */
enum class Herramienta(
    val clave: String,
    val nombre: String,
    val repo: String,
    val carpeta: String,
    private val windows: String,
    private val linux: String,
) {
    MOTOR("engine", "FunshiEngine", "FunshiEngineOpenGL", "FunshiEngineGL", "FunshiEngineGL.exe", "FunshiEngineGL"),
    AI("ai", "FunshiEngineAI", "FunshiEngineAI", "FunshiEngineAI", "FunshiEngineAI.exe", "bin/FunshiEngineAI"),
    MCP("mcp", "FunshiEngineMCP", "FunshiEngineMCP", "FunshiEngineMCP", "FunshiMCP.exe", "FunshiMCP"),
    CLI("cli", "FunshiEngineCLI", "FunshiEngineCLI", "FunshiEngineCLI", "FunshiCLI.exe", "FunshiCLI"),
    ASSETS("assets", "FunshiEngineAssets", "FunshiEngineAssets", "FunshiEngineAssets", "FunshiAssets.exe", "FunshiAssets");

    val esApp: Boolean get() = this != MOTOR

    fun rutaEjecutable(plataforma: Plataforma): String = if (plataforma.esWindows) windows else linux

    /** Carpeta donde queda instalada dentro de una version. */
    fun carpetaEn(version: CarpetaVersion): Path =
        if (this == MOTOR) version.motor else version.apps.resolve(carpeta)

    fun ejecutableEn(version: CarpetaVersion, plataforma: Plataforma): Path =
        carpetaEn(version).resolve(rutaEjecutable(plataforma))

    companion object {
        val apps: List<Herramienta> = entries.filter { it.esApp }
        fun desdeClave(clave: String): Herramienta? = entries.firstOrNull { it.clave == clave }
    }
}
