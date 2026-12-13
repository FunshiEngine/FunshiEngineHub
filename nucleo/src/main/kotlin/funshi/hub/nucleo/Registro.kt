package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText

/**
 * Archivos `registry/<tool>.json` de una version. Son los que el motor, la CLI
 * y las apps leen para encontrarse entre si; el Hub los escribe apuntando a los
 * binarios de la propia version para que cada version quede completa.
 */
object Registro {
    private val capacidadesAi = listOf("pixel.agent", "pixel.diffusion", "pixel.hybrid")
    private val capacidadesAssets =
        listOf("pixel", "image", "texture", "material", "skybox", "mesh", "sound", "music", "terrain")

    fun para(h: Herramienta, version: String, carpeta: CarpetaVersion, plataforma: Plataforma): RegistroHerramienta {
        val exe = h.ejecutableEn(carpeta, plataforma).toString()
        val datos = carpeta.datos.toString()
        return when (h) {
            Herramienta.MOTOR -> RegistroHerramienta(tool = h.clave, version = version, executable = exe, dataDir = datos)
            Herramienta.CLI -> RegistroHerramienta(tool = h.clave, version = version, executable = exe, dataDir = datos)
            Herramienta.AI -> RegistroHerramienta(
                tool = h.clave, version = version, command = exe, args = listOf("--asset-worker"),
                transport = "jsonl-stdio", capabilities = capacidadesAi,
            )
            Herramienta.MCP -> RegistroHerramienta(
                tool = h.clave, version = version, command = exe, transport = "stdio", dataDir = datos,
            )
            Herramienta.ASSETS -> RegistroHerramienta(
                tool = h.clave, version = version, command = exe, args = listOf("--serve-jsonl"),
                transport = "jsonl-stdio", dataDir = datos, capabilities = capacidadesAssets,
            )
        }
    }

    fun archivo(carpeta: CarpetaVersion, h: Herramienta): Path = carpeta.registro.resolve("${h.clave}.json")

    fun escribir(carpeta: CarpetaVersion, r: RegistroHerramienta, h: Herramienta) =
        Archivos.escribirAtomico(archivo(carpeta, h), HubJson.encodeToString(RegistroHerramienta.serializer(), r))

    fun leer(carpeta: CarpetaVersion, h: Herramienta): RegistroHerramienta? {
        val a = archivo(carpeta, h)
        if (!Files.isRegularFile(a)) return null
        return runCatching { HubJson.decodeFromString(RegistroHerramienta.serializer(), a.readText()) }.getOrNull()
    }

    fun quitar(carpeta: CarpetaVersion, h: Herramienta) {
        Files.deleteIfExists(archivo(carpeta, h))
    }
}
