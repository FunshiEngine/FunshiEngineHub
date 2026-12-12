package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries

enum class EstadoDependencia { BIEN, FALTA, DESACTUALIZADA, OPCIONAL }

data class Dependencia(
    val nombre: String,
    val estado: EstadoDependencia,
    val detalle: String,
    /** App del ecosistema a la que se refiere, o null (JDK). */
    val herramienta: Herramienta? = null,
    val instalada: String = "",
    val recomendada: String = "",
)

/**
 * Lo que necesita una version para andar: el JDK (el motor compila los .java
 * con javac y los carga en la JVM) y las apps con la version que fija el motor.
 */
object Dependencias {
    fun revisar(
        v: VersionInstalada,
        carpeta: CarpetaVersion,
        catalogo: Catalogo?,
        plataforma: Plataforma = Plataforma.actual(),
        jdk: Path? = Jdk.buscar(plataforma),
    ): List<Dependencia> {
        val r = mutableListOf<Dependencia>()
        r += if (jdk != null) Dependencia("JDK", EstadoDependencia.BIEN, jdk.toString())
        else Dependencia("JDK", EstadoDependencia.FALTA, "No se encontro un JDK con javac. Los scripts Java no van a compilar.")

        val motorCat = catalogo?.motor(v.motor.version)
        for (h in Herramienta.apps) {
            val instalada = v.apps[h.clave]?.version.orEmpty()
            val recomendada = motorCat?.let { m -> catalogo?.appPara(m, h, plataforma)?.version }.orEmpty()
            val presente = instalada.isNotEmpty() && Files.isRegularFile(h.ejecutableEn(carpeta, plataforma))
            r += when {
                !presente && instalada.isNotEmpty() ->
                    Dependencia(h.nombre, EstadoDependencia.FALTA, "Falta el ejecutable; hay que reinstalarla", h, instalada, recomendada)
                !presente -> Dependencia(h.nombre, EstadoDependencia.OPCIONAL, "No instalada", h, "", recomendada)
                recomendada.isNotEmpty() && Versiones.comparar(instalada, recomendada) < 0 ->
                    Dependencia(h.nombre, EstadoDependencia.DESACTUALIZADA, "Hay $recomendada para este motor", h, instalada, recomendada)
                else -> Dependencia(h.nombre, EstadoDependencia.BIEN, instalada, h, instalada, recomendada)
            }
        }
        return r
    }
}

/** Busca un JDK con el mismo criterio que el motor: la biblioteca de la JVM y javac. */
object Jdk {
    fun completoEn(raiz: Path, plataforma: Plataforma): Boolean =
        if (plataforma.esWindows)
            Files.isRegularFile(raiz.resolve("bin/server/jvm.dll")) && Files.isRegularFile(raiz.resolve("bin/javac.exe"))
        else
            Files.isRegularFile(raiz.resolve("lib/server/libjvm.so")) && Files.isRegularFile(raiz.resolve("bin/javac"))

    fun candidatos(env: (String) -> String?, plataforma: Plataforma): List<Path> {
        val r = mutableListOf<Path>()
        env("JAVA_HOME")?.takeIf { it.isNotBlank() }?.let { r.add(Path.of(it)) }
        val bases = if (plataforma.esWindows) {
            val pf = listOfNotNull(env("ProgramFiles"), env("ProgramFiles(x86)"))
            val lista: List<Path> = pf.flatMap { b -> listOf("Java", "Eclipse Adoptium", "Microsoft", "Amazon Corretto", "Zulu").map { Path.of(b, it) } }
            lista + listOfNotNull(env("LOCALAPPDATA")?.let { Path.of(it, "Programs", "Eclipse Adoptium") })
        } else {
            listOfNotNull(Path.of("/usr/lib/jvm"), Path.of("/usr/java"), env("HOME")?.let { Path.of(it, ".jdks") })
        }
        for (b in bases) {
            if (!b.isDirectory()) continue
            runCatching { b.listDirectoryEntries().filter { it.isDirectory() }.sorted().reversed() }
                .getOrDefault(emptyList()).forEach { r.add(it) }
        }
        return r
    }

    fun buscar(plataforma: Plataforma, env: (String) -> String? = System::getenv): Path? =
        candidatos(env, plataforma).firstOrNull { completoEn(it, plataforma) }
}
