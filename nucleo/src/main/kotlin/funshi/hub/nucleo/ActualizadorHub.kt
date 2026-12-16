package funshi.hub.nucleo

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** Resultado de intentar actualizar Funshi Hub en el lugar. */
sealed interface ResultadoActualizacionHub {
    /** La instalacion termino (Linux) o quedo lanzada en segundo plano (Windows): hay que cerrar esta instancia. */
    data object Reiniciar : ResultadoActualizacionHub

    /** El usuario cancelo el pedido de permisos del sistema. */
    data object Cancelado : ResultadoActualizacionHub

    /** El instalador ya se bajo y verifico, pero no habia gestor grafico/elevacion disponible. */
    data class Manual(val archivo: Path, val motivo: String) : ResultadoActualizacionHub
}

/**
 * Descarga verificada (SHA-256) e instalacion en el lugar de una nueva version
 * de Funshi Hub:
 * - Linux (.deb): usa `pkexec apt-get install -y` (o `dpkg -i`) para actualizar
 *   el paquete `funshihub` sin desinstalar antes ni tocar `<HUB>`, y relanza el Hub.
 * - Windows (.msi): genera un `.cmd` que espera a que se cierre la ventana actual,
 *   corre `msiexec /i <msi> /passive` (MajorUpgrade por `upgradeUuid`) y vuelve a
 *   abrir `FunshiHub.exe`.
 */
class ActualizadorHub(
    private val rutas: RutasHub,
    private val fuente: Fuente = FuenteHttp(),
    private val plataforma: Plataforma = Plataforma.actual(),
    private val buscarBinario: (String) -> Path? = Companion::buscarEnPath,
    private val ejecutarEsperando: (List<String>) -> Pair<Int, String> = Companion::correrEsperando,
    private val lanzarDesacoplado: (List<String>) -> Unit = Companion::correrDesacoplado,
    private val ejecutableActual: () -> Path? = { ejecutableHubPorDefecto(plataforma) },
) {
    /** Baja y verifica con SHA-256 el instalador de `nuevo` dentro de `<HUB>/descargas/`. */
    fun descargar(
        nuevo: HubNuevo,
        progreso: Progreso = Progreso { _, _ -> },
        cancelado: () -> Boolean = { false },
    ): Path {
        val paquete = nuevo.paquete
            ?: throw IOException("La versión ${nuevo.version} de Funshi Hub no trae suma SHA-256 para ${plataforma.clave}")
        val destino = rutas.descargas.resolve(Descargas.nombreDeArchivo(paquete.url))
        return Descargas.bajar(fuente, paquete.url, paquete.sha256, destino, progreso, cancelado)
    }

    /** Ejecuta el instalador ya descargado para actualizar Funshi Hub en el lugar. */
    fun instalar(archivo: Path): ResultadoActualizacionHub {
        val abs = archivo.toAbsolutePath().normalize()
        if (!Files.isRegularFile(abs)) throw IOException("No se encontró el instalador: $abs")
        return if (plataforma.esWindows) instalarWindows(abs) else instalarLinux(abs)
    }

    private fun instalarLinux(deb: Path): ResultadoActualizacionHub {
        val pkexec = buscarBinario("pkexec")
            ?: return ResultadoActualizacionHub.Manual(deb, "No se encontró pkexec para pedir permisos de administrador")
        val comando = comandoLinux(pkexec, deb, buscarBinario("apt-get"), buscarBinario("dpkg"))
            ?: return ResultadoActualizacionHub.Manual(deb, "No se encontró apt-get ni dpkg para instalar el paquete .deb")
        val (codigo, salida) = ejecutarEsperando(comando)
        if (codigo == 126 || codigo == 127) return ResultadoActualizacionHub.Cancelado
        if (codigo != 0) {
            val detalle = salida.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.lastOrNull().orEmpty()
            throw IOException(
                if (detalle.isNotEmpty()) "No se pudo actualizar Funshi Hub ($detalle)"
                else "El instalador terminó con código $codigo",
            )
        }
        val bin = ejecutableActual()?.takeIf { Files.isExecutable(it) }
            ?: Path.of(BINARIO_LINUX).takeIf { Files.isExecutable(it) }
        if (bin != null) {
            try {
                lanzarDesacoplado(listOf(bin.toString()))
            } catch (_: Throwable) {
            }
        }
        return ResultadoActualizacionHub.Reiniciar
    }

    private fun instalarWindows(msi: Path): ResultadoActualizacionHub {
        val exe = ejecutableActual()
        val script = rutas.descargas.resolve("actualizar-funshihub.cmd").toAbsolutePath().normalize()
        Archivos.escribirAtomico(script, scriptWindows(msi, exe))
        lanzarDesacoplado(listOf("cmd.exe", "/c", script.toString()))
        return ResultadoActualizacionHub.Reiniciar
    }

    companion object {
        const val BINARIO_LINUX = "/opt/funshihub/bin/FunshiHub"

        internal fun comandoLinux(pkexec: Path, deb: Path, aptGet: Path?, dpkg: Path?): List<String>? {
            val rutaDeb = deb.toAbsolutePath().normalize().toString()
            return when {
                aptGet != null -> listOf(pkexec.toString(), aptGet.toString(), "install", "-y", rutaDeb)
                dpkg != null -> listOf(pkexec.toString(), dpkg.toString(), "-i", rutaDeb)
                else -> null
            }
        }

        internal fun scriptWindows(msi: Path, ejecutable: Path?): String {
            val rutaMsi = msi.toAbsolutePath().normalize().toString()
            val rutaExe = ejecutable?.toAbsolutePath()?.normalize()?.toString()
            return buildString {
                appendLine("@echo off")
                appendLine("timeout /t 2 /nobreak >nul")
                appendLine("msiexec /i \"$rutaMsi\" /passive")
                appendLine("if errorlevel 1 exit /b %errorlevel%")
                if (!rutaExe.isNullOrBlank()) {
                    appendLine("if exist \"$rutaExe\" start \"\" \"$rutaExe\"")
                }
            }
        }

        internal fun ejecutableHubPorDefecto(
            plataforma: Plataforma,
            env: (String) -> String? = System::getenv,
        ): Path? {
            if (!plataforma.esWindows) {
                val p = Path.of(BINARIO_LINUX)
                return if (Files.isExecutable(p)) p else null
            }
            val cmd = runCatching { ProcessHandle.current().info().command().orElse(null) }.getOrNull()
            if (!cmd.isNullOrBlank() && cmd.endsWith("FunshiHub.exe", ignoreCase = true)) {
                return Path.of(cmd)
            }
            val local = env("LOCALAPPDATA")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return Path.of(local, "FunshiHub", "FunshiHub.exe")
        }

        private fun buscarEnPath(nombre: String): Path? {
            val path = System.getenv("PATH").orEmpty()
            val sep = java.io.File.pathSeparatorChar
            for (dir in path.split(sep)) {
                if (dir.isBlank()) continue
                val candidato = Path.of(dir, nombre)
                if (Files.isRegularFile(candidato) && Files.isExecutable(candidato)) return candidato
            }
            val usrBin = Path.of("/usr/bin", nombre)
            return if (Files.isRegularFile(usrBin) && Files.isExecutable(usrBin)) usrBin else null
        }

        private fun correrEsperando(comando: List<String>): Pair<Int, String> {
            val p = ProcessBuilder(comando).redirectErrorStream(true).start()
            val salida = p.inputStream.bufferedReader().readText()
            return p.waitFor() to salida
        }

        private fun correrDesacoplado(comando: List<String>) {
            ProcessBuilder(comando)
                .redirectInput(ProcessBuilder.Redirect.from(java.io.File(if (Plataforma.actual().esWindows) "NUL" else "/dev/null")))
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }
    }
}
