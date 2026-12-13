package funshi.hub.nucleo

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * Arranca el motor o una app de una version. La version se aisla con
 * `FUNSHI_HOME`, que todas las piezas del ecosistema respetan; las variables
 * que fuerzan otra carpeta de datos se quitan para que no la pisen.
 */
object Lanzamiento {
    const val VARIABLE_HOME = "FUNSHI_HOME"
    val VARIABLES_QUE_PISAN = listOf("FUNSHI_DATA_DIR", "FUNSHI_PROJECTS_DATA_DIR")

    fun entorno(base: Map<String, String>, carpeta: CarpetaVersion): Map<String, String> {
        val r = base.toMutableMap()
        VARIABLES_QUE_PISAN.forEach { r.remove(it) }
        r[VARIABLE_HOME] = carpeta.home.toString()
        return r
    }

    fun comando(carpeta: CarpetaVersion, h: Herramienta, plataforma: Plataforma, args: List<String>): List<String> =
        listOf(h.ejecutableEn(carpeta, plataforma).toString()) + args

    /** Argumentos del motor para abrir un proyecto por su .fnep. */
    fun argsAbrir(fnep: Path): List<String> = listOf("--abrir", fnep.toString())

    fun abrir(
        carpeta: CarpetaVersion,
        h: Herramienta = Herramienta.MOTOR,
        args: List<String> = emptyList(),
        plataforma: Plataforma = Plataforma.actual(),
        log: Path? = null,
    ): Process {
        val exe = h.ejecutableEn(carpeta, plataforma)
        if (!Files.isRegularFile(exe)) throw IOException("${h.nombre} no está instalado en la versión ${carpeta.id}")
        val pb = ProcessBuilder(comando(carpeta, h, plataforma, args)).directory(exe.parent.toFile())
        val env = pb.environment()
        val nuevo = entorno(env, carpeta)
        env.clear()
        env.putAll(nuevo)
        if (log != null) {
            Files.createDirectories(log.parent)
            pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()))
        } else {
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD)
        }
        return pb.start()
    }
}
