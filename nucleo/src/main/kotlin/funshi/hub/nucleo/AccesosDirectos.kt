package funshi.hub.nucleo

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import javax.imageio.ImageIO
import kotlin.io.path.readText

/**
 * Genera y mantiene actualizados los accesos directos / ejecutables de escritorio
 * de las apps principales instaladas en la version activa del Hub:
 * FunshiEngineOpenGL (FunshiEngineGL) y FunshiEngineAI.
 *
 * Cada acceso directo lanza la pieza de la version activa con su `FUNSHI_HOME`
 * aislado (quitando `FUNSHI_DATA_DIR` y `FUNSHI_PROJECTS_DATA_DIR`), igual que
 * al abrirla desde el Hub.
 */
class AccesosDirectos(
    private val rutas: RutasHub,
    private val plataforma: Plataforma = Plataforma.actual(),
    private val escritorio: Path?,
    private val aplicaciones: Path? = null,
    private val env: (String) -> String? = System::getenv,
    private val recursosApp: Path? = resolverRecursosApp(),
    private val ejecutar: (List<String>) -> Boolean = Companion::correrSilencioso,
) {
    private val ultimoExeWindows = mutableMapOf<Herramienta, Path>()

    /**
     * Sincroniza los accesos directos con la version activa actual.
     * Si no hay version activa, quita los accesos gestionados por el Hub.
     */
    fun sincronizar(versiones: Versiones = Versiones(rutas)) {
        if (escritorio == null && aplicaciones == null) return
        val activa = versiones.activa()
        val carpeta = activa?.let { rutas.version(it.id) }
        for (app in APPS_PRINCIPALES) {
            val exe = carpeta?.let { app.herramienta.ejecutableEn(it, plataforma) }
                ?.takeIf { Files.isRegularFile(it) }
            if (carpeta != null && exe != null) {
                crearOActualizar(app, carpeta, exe)
            } else {
                quitarSiEsDelHub(app)
            }
        }
    }

    private fun crearOActualizar(app: AppEscritorio, carpeta: CarpetaVersion, exe: Path) {
        if (plataforma.esWindows) {
            crearWindows(app, carpeta, exe)
        } else {
            crearLinux(app, carpeta, exe)
        }
    }

    private fun crearLinux(app: AppEscritorio, carpeta: CarpetaVersion, exe: Path) {
        val lanzador = prepararLanzadorLinux(app, carpeta, exe)
        val icono = iconoDe(app, carpeta)
        val contenido = desktopEntryLinux(app, lanzador, exe.parent, icono)

        val destinos = listOfNotNull(
            escritorio?.resolve(app.archivoDesktop),
            aplicaciones?.resolve(app.archivoDesktop),
        )
        var cambioAplicaciones = false
        for (destino in destinos) {
            val esEscritorio = escritorio != null && destino.parent == escritorio
            val igual = Files.isRegularFile(destino) &&
                runCatching { destino.readText() == contenido && Files.isExecutable(destino) }.getOrDefault(false)
            if (igual) continue
            try {
                Files.createDirectories(destino.parent)
                Archivos.escribirAtomico(destino, contenido)
                darPermisoEjecucion(destino)
                if (esEscritorio) {
                    ejecutar(listOf("gio", "set", destino.toAbsolutePath().toString(), "metadata::trusted", "true"))
                } else {
                    cambioAplicaciones = true
                }
            } catch (_: Throwable) {
            }
        }
        if (cambioAplicaciones) {
            aplicaciones?.let { dir ->
                try {
                    ejecutar(listOf("update-desktop-database", dir.toAbsolutePath().toString()))
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun desplegarLanzadorNativoSiExiste(nombreBinario: String): Boolean {
        val dirRecursos = recursosApp ?: return false
        val origen = dirRecursos.resolve("lanzador").resolve(nombreBinario)
        if (!Files.isRegularFile(origen)) return false
        val destino = rutas.bin.resolve(nombreBinario)
        return try {
            val mismoTamano = Files.isRegularFile(destino) && Files.size(destino) == Files.size(origen)
            if (!mismoTamano) {
                Files.createDirectories(destino.parent)
                Files.copy(origen, destino, StandardCopyOption.REPLACE_EXISTING)
                if (!plataforma.esWindows) darPermisoEjecucion(destino)
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun prepararLanzadorLinux(app: AppEscritorio, carpeta: CarpetaVersion, exe: Path): Path {
        desplegarLanzadorNativoSiExiste(app.binarioNativoLinux)
        val nativo = rutas.bin.resolve(app.binarioNativoLinux)
        if (Files.isRegularFile(nativo) && !esScriptDelHub(nativo)) {
            return nativo.toAbsolutePath().normalize()
        }
        val script = rutas.bin.resolve(app.scriptLinux)
        val contenido = scriptShellLinux(carpeta, exe)
        val igual = Files.isRegularFile(script) &&
            runCatching { script.readText() == contenido && Files.isExecutable(script) }.getOrDefault(false)
        if (!igual) {
            Files.createDirectories(script.parent)
            Archivos.escribirAtomico(script, contenido)
            darPermisoEjecucion(script)
        }
        return script.toAbsolutePath().normalize()
    }

    private fun crearWindows(app: AppEscritorio, carpeta: CarpetaVersion, exe: Path) {
        val dirEscritorio = escritorio ?: return
        val nativoActualizado = desplegarLanzadorNativoSiExiste(app.binarioNativoWindows)
        val nativo = rutas.bin.resolve(app.binarioNativoWindows)
        val usarNativo = Files.isRegularFile(nativo)
        val objetivo: String
        val argumentos: String
        var cambio = nativoActualizado
        if (usarNativo) {
            objetivo = nativo.toAbsolutePath().normalize().toString()
            argumentos = ""
        } else {
            val vbs = rutas.bin.resolve(app.scriptWindows)
            val contenidoVbs = scriptVbsWindows(carpeta, exe)
            val igual = Files.isRegularFile(vbs) && runCatching { vbs.readText() == contenidoVbs }.getOrDefault(false)
            if (!igual) {
                Files.createDirectories(vbs.parent)
                Archivos.escribirAtomico(vbs, contenidoVbs)
                cambio = true
            }
            objetivo = resolverWscriptWindows(env)
            argumentos = "//Nologo \"${vbs.toAbsolutePath().normalize()}\""
        }
        Files.createDirectories(dirEscritorio)
        val acceso = dirEscritorio.resolve(app.archivoLnk).toAbsolutePath().normalize()
        val exeNorm = exe.toAbsolutePath().normalize()
        if (!cambio && Files.isRegularFile(acceso) && ultimoExeWindows[app.herramienta] == exeNorm) return
        val icono = "$exeNorm,0"
        val trabajo = exe.parent.toAbsolutePath().normalize().toString()
        val ps = comandoCrearLnk(
            acceso = acceso.toString(),
            objetivo = objetivo,
            argumentos = argumentos,
            trabajo = trabajo,
            icono = icono,
            descripcion = app.comentario,
        )
        val powershell = resolverPowershellWindows(env)
        try {
            if (ejecutar(listOf(powershell, "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", ps))) {
                ultimoExeWindows[app.herramienta] = exeNorm
            }
        } catch (_: Throwable) {
        }
    }

    private fun quitarSiEsDelHub(app: AppEscritorio) {
        ultimoExeWindows.remove(app.herramienta)
        if (plataforma.esWindows) {
            val vbs = rutas.bin.resolve(app.scriptWindows)
            val eraNuestro = esScriptDelHub(vbs)
            if (eraNuestro) borrarSilencioso(vbs)
            if (eraNuestro || Files.isRegularFile(rutas.bin.resolve(app.binarioNativoWindows))) {
                escritorio?.resolve(app.archivoLnk)?.let(::borrarSilencioso)
            }
            return
        }
        val script = rutas.bin.resolve(app.scriptLinux)
        if (esScriptDelHub(script)) borrarSilencioso(script)
        for (dir in listOfNotNull(escritorio, aplicaciones)) {
            val archivo = dir.resolve(app.archivoDesktop)
            if (esArchivoDelHub(archivo)) borrarSilencioso(archivo)
        }
    }

    private fun iconoDe(app: AppEscritorio, carpeta: CarpetaVersion): Path? {
        val base = app.herramienta.carpetaEn(carpeta)
        return app.iconosRelativos.map { base.resolve(it) }
            .firstOrNull { Files.isRegularFile(it) && esIconoValido(it) }
            ?.toAbsolutePath()?.normalize()
    }

    data class AppEscritorio(
        val herramienta: Herramienta,
        val nombreVisible: String,
        val comentario: String,
        val archivoDesktop: String,
        val archivoLnk: String,
        val binarioNativoLinux: String,
        val binarioNativoWindows: String,
        val scriptLinux: String,
        val scriptWindows: String,
        val wmClass: String,
        val categorias: String,
        val mimeType: String?,
        val argDesktop: String,
        val iconosRelativos: List<String>,
    )

    companion object {
        const val MARCA_LINUX = "# Generado por Funshi Hub"
        const val MARCA_VBS = "' Generado por Funshi Hub"

        val APPS_PRINCIPALES: List<AppEscritorio> = listOf(
            AppEscritorio(
                herramienta = Herramienta.MOTOR,
                nombreVisible = "FunshiEngineGL",
                comentario = "Motor gráfico y editor de escenas 2D/3D",
                archivoDesktop = "FunshiEngineGL.desktop",
                archivoLnk = "FunshiEngineGL.lnk",
                binarioNativoLinux = "FunshiEngine",
                binarioNativoWindows = "FunshiEngine.exe",
                scriptLinux = "FunshiEngineGL",
                scriptWindows = "FunshiEngineGL.vbs",
                wmClass = "FunshiEngineGL",
                categorias = "Development;Graphics;",
                mimeType = "application/x-funshi-proyecto;",
                argDesktop = "%f",
                iconosRelativos = listOf(
                    "Imagenes/logo_256.png",
                    "Imagenes/Logo/FunshiEngineGL_Isotipo_Blanco.png",
                    "Imagenes/FunshiEngineGL_Isotipo_Blanco.png",
                ),
            ),
            AppEscritorio(
                herramienta = Herramienta.AI,
                nombreVisible = "FunshiEngineAI",
                comentario = "Asistente de escritorio de FunshiEngine",
                archivoDesktop = "FunshiEngineAI.desktop",
                archivoLnk = "FunshiEngineAI.lnk",
                binarioNativoLinux = "FunshiEngineAI",
                binarioNativoWindows = "FunshiEngineAI.exe",
                scriptLinux = "FunshiEngineAI",
                scriptWindows = "FunshiEngineAI.vbs",
                wmClass = "app-MainKt",
                categorias = "Development;",
                mimeType = null,
                argDesktop = "%U",
                iconosRelativos = listOf("lib/FunshiEngineAI.png"),
            ),
        )

        /** Instancia que no escribe nada (para pruebas aisladas). */
        fun desactivado(rutas: RutasHub = RutasHub(Path.of("."))): AccesosDirectos =
            AccesosDirectos(rutas, Plataforma.actual(), escritorio = null, aplicaciones = null)

        fun delSistema(
            rutas: RutasHub,
            plataforma: Plataforma = Plataforma.actual(),
            env: (String) -> String? = System::getenv,
            userHome: String = System.getProperty("user.home").orEmpty(),
        ): AccesosDirectos = AccesosDirectos(
            rutas = rutas,
            plataforma = plataforma,
            escritorio = resolverEscritorio(plataforma, env, userHome),
            aplicaciones = resolverAplicaciones(plataforma, env, userHome),
            env = env,
        )

        fun resolverRecursosApp(): Path? =
            System.getProperty("compose.application.resources.dir")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { Path.of(it) }

        fun resolverWscriptWindows(env: (String) -> String? = System::getenv): String {
            val sysRoot = env("SystemRoot")?.trim()?.takeIf { it.isNotEmpty() }
                ?: env("WINDIR")?.trim()?.takeIf { it.isNotEmpty() }
                ?: "C:\\Windows"
            return "${sysRoot.trimEnd('\\', '/')}\\System32\\wscript.exe"
        }

        fun resolverPowershellWindows(env: (String) -> String? = System::getenv): String {
            val sysRoot = env("SystemRoot")?.trim()?.takeIf { it.isNotEmpty() }
                ?: env("WINDIR")?.trim()?.takeIf { it.isNotEmpty() }
            if (sysRoot != null) {
                val candidato = Path.of(sysRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe")
                if (Files.isRegularFile(candidato)) return candidato.toString()
            }
            return "powershell.exe"
        }

        fun resolverEscritorio(
            plataforma: Plataforma = Plataforma.actual(),
            env: (String) -> String? = System::getenv,
            userHome: String = System.getProperty("user.home").orEmpty(),
            consultarXdg: () -> String? = Companion::xdgDesktopDir,
        ): Path? {
            if (plataforma.esWindows) {
                val base = env("USERPROFILE")?.trim()?.takeIf { it.isNotEmpty() } ?: userHome
                val candidatos = buildList {
                    for (clave in listOf("OneDrive", "OneDriveConsumer", "OneDriveCommercial")) {
                        val od = env(clave)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                        add(Path.of(od, "Desktop"))
                        add(Path.of(od, "Escritorio"))
                    }
                    if (base.isNotEmpty()) {
                        add(Path.of(base, "Desktop"))
                        add(Path.of(base, "Escritorio"))
                    }
                }
                candidatos.firstOrNull { Files.isDirectory(it) }?.let { return it }
                return base.takeIf { it.isNotEmpty() }?.let { Path.of(it, "Desktop") }
            }
            consultarXdg()?.trim()?.takeIf { it.isNotEmpty() }?.let { candidato ->
                val p = Path.of(candidato)
                if (p.isAbsolute && p != Path.of(userHome)) return p
            }
            if (userHome.isBlank()) return null
            val desktop = Path.of(userHome, "Desktop")
            if (Files.isDirectory(desktop)) return desktop
            val escritorioEs = Path.of(userHome, "Escritorio")
            if (Files.isDirectory(escritorioEs)) return escritorioEs
            return desktop
        }

        fun resolverAplicaciones(
            plataforma: Plataforma = Plataforma.actual(),
            env: (String) -> String? = System::getenv,
            userHome: String = System.getProperty("user.home").orEmpty(),
        ): Path? {
            if (plataforma.esWindows) return null
            val base = env("XDG_DATA_HOME")?.trim()?.takeIf { it.isNotEmpty() }
                ?: userHome.takeIf { it.isNotEmpty() }?.let { Path.of(it, ".local", "share").toString() }
                ?: return null
            return Path.of(base, "applications")
        }

        fun scriptShellLinux(carpeta: CarpetaVersion, exe: Path): String {
            val home = citarSh(carpeta.home.toAbsolutePath().normalize().toString())
            val dir = citarSh(exe.parent.toAbsolutePath().normalize().toString())
            val bin = citarSh(exe.toAbsolutePath().normalize().toString())
            val quitar = Lanzamiento.VARIABLES_QUE_PISAN.joinToString(" ")
            return buildString {
                appendLine("#!/usr/bin/env sh")
                appendLine(MARCA_LINUX)
                appendLine("unset $quitar")
                appendLine("export ${Lanzamiento.VARIABLE_HOME}=$home")
                appendLine("cd $dir || exit 1")
                appendLine("exec $bin \"\$@\"")
            }
        }

        fun desktopEntryLinux(app: AppEscritorio, ejecutable: Path, directorioTrabajo: Path, icono: Path?): String {
            val execEscapado = escaparExecDesktop(ejecutable.toAbsolutePath().normalize().toString())
            val exec = if (app.argDesktop.isNotEmpty()) "\"$execEscapado\" ${app.argDesktop}" else "\"$execEscapado\""
            return buildString {
                appendLine("[Desktop Entry]")
                appendLine(MARCA_LINUX)
                appendLine("Type=Application")
                appendLine("Name=${app.nombreVisible}")
                appendLine("Comment=${app.comentario}")
                appendLine("Exec=$exec")
                appendLine("Path=${directorioTrabajo.toAbsolutePath().normalize()}")
                if (icono != null) appendLine("Icon=${icono.toAbsolutePath().normalize()}")
                appendLine("StartupWMClass=${app.wmClass}")
                appendLine("Terminal=false")
                appendLine("Categories=${app.categorias}")
                if (!app.mimeType.isNullOrEmpty()) appendLine("MimeType=${app.mimeType}")
            }
        }

        fun scriptVbsWindows(carpeta: CarpetaVersion, exe: Path): String {
            val home = escaparVbs(carpeta.home.toAbsolutePath().normalize().toString())
            val dir = escaparVbs(exe.parent.toAbsolutePath().normalize().toString())
            val bin = escaparVbs(exe.toAbsolutePath().normalize().toString())
            return buildString {
                appendLine(MARCA_VBS)
                appendLine("Set sh = CreateObject(\"WScript.Shell\")")
                appendLine("Set env = sh.Environment(\"PROCESS\")")
                for (v in Lanzamiento.VARIABLES_QUE_PISAN) {
                    appendLine("On Error Resume Next")
                    appendLine("env.Remove(\"$v\")")
                    appendLine("On Error GoTo 0")
                }
                appendLine("env(\"${Lanzamiento.VARIABLE_HOME}\") = \"$home\"")
                appendLine("sh.CurrentDirectory = \"$dir\"")
                appendLine("cmd = \"\"\"$bin\"\"\"")
                appendLine("For Each a In WScript.Arguments")
                appendLine("    cmd = cmd & \" \"\"\" & Replace(a, \"\"\"\", \"\"\"\"\"\") & \"\"\"\"")
                appendLine("Next")
                appendLine("sh.Run cmd, 1, False")
            }
        }

        fun comandoCrearLnk(
            acceso: String,
            objetivo: String,
            argumentos: String,
            trabajo: String,
            icono: String,
            descripcion: String,
        ): String {
            fun ps(s: String) = "'" + s.replace("'", "''") + "'"
            return buildString {
                append("\$w = New-Object -ComObject WScript.Shell; ")
                append("\$s = \$w.CreateShortcut(${ps(acceso)}); ")
                append("\$s.TargetPath = ${ps(objetivo)}; ")
                if (argumentos.isNotEmpty()) append("\$s.Arguments = ${ps(argumentos)}; ")
                append("\$s.WorkingDirectory = ${ps(trabajo)}; ")
                append("\$s.IconLocation = ${ps(icono)}; ")
                append("\$s.Description = ${ps(descripcion)}; ")
                append("\$s.Save()")
            }
        }

        internal fun citarSh(valor: String): String = "'" + valor.replace("'", "'\\''") + "'"

        internal fun escaparExecDesktop(valor: String): String = buildString(valor.length) {
            for (c in valor) {
                when (c) {
                    '\\', '"', '`', '$' -> append('\\').append(c)
                    '%' -> append("%%")
                    else -> append(c)
                }
            }
        }

        private fun escaparVbs(valor: String): String = valor.replace("\"", "\"\"")

        private fun esArchivoDelHub(archivo: Path): Boolean {
            if (!Files.isRegularFile(archivo)) return false
            return runCatching { archivo.readText().contains(MARCA_LINUX) }.getOrDefault(false)
        }

        private fun esScriptDelHub(archivo: Path): Boolean {
            if (!Files.isRegularFile(archivo)) return false
            return runCatching {
                val texto = archivo.readText()
                texto.contains(MARCA_LINUX) || texto.contains(MARCA_VBS)
            }.getOrDefault(false)
        }

        /**
         * Descarta imagenes completamente lisas (por ejemplo un PNG todo blanco
         * como el logo_256.png roto que salio en FunshiEngineOpenGL 0.6.33) para
         * poder caer al isotipo de respaldo.
         */
        internal fun esIconoValido(archivo: Path): Boolean {
            val img = try {
                ImageIO.read(archivo.toFile())
            } catch (_: Throwable) {
                return true
            } ?: return true
            if (img.width <= 0 || img.height <= 0) return false
            val pasoX = maxOf(1, img.width / 32)
            val pasoY = maxOf(1, img.height / 32)
            val primero = img.getRGB(0, 0)
            var y = 0
            while (y < img.height) {
                var x = 0
                while (x < img.width) {
                    if (img.getRGB(x, y) != primero) return true
                    x += pasoX
                }
                y += pasoY
            }
            return false
        }

        private fun borrarSilencioso(archivo: Path) {
            try {
                Files.deleteIfExists(archivo)
            } catch (_: Throwable) {
            }
        }

        private fun darPermisoEjecucion(archivo: Path) {
            try {
                Files.setPosixFilePermissions(
                    archivo,
                    setOf(
                        PosixFilePermission.OWNER_READ,
                        PosixFilePermission.OWNER_WRITE,
                        PosixFilePermission.OWNER_EXECUTE,
                        PosixFilePermission.GROUP_READ,
                        PosixFilePermission.GROUP_EXECUTE,
                        PosixFilePermission.OTHERS_READ,
                        PosixFilePermission.OTHERS_EXECUTE,
                    ),
                )
            } catch (_: Throwable) {
            }
        }

        private fun xdgDesktopDir(): String? = runCatching {
            val p = ProcessBuilder("xdg-user-dir", "DESKTOP").redirectErrorStream(false).start()
            val salida = p.inputStream.bufferedReader().readText().trim()
            if (p.waitFor() == 0 && salida.isNotEmpty()) salida else null
        }.getOrNull()

        private fun correrSilencioso(cmd: List<String>): Boolean = runCatching {
            val p = ProcessBuilder(cmd)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            p.waitFor() == 0
        }.getOrDefault(false)
    }
}
