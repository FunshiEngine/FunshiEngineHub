package funshi.hub.nucleo

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccesosDirectosTest {
    @TempDir lateinit var tmp: Path

    private fun armarVersion(
        rutas: RutasHub,
        id: String,
        plataforma: Plataforma,
        conAi: Boolean,
        conIconos: Boolean = true,
    ) {
        val c = rutas.version(id)
        val motorExe = Herramienta.MOTOR.ejecutableEn(c, plataforma)
        Files.createDirectories(motorExe.parent)
        Files.writeString(motorExe, "motor-$id")
        if (conIconos) {
            val iconoMotor = c.motor.resolve("Imagenes/logo_256.png")
            Files.createDirectories(iconoMotor.parent)
            Files.writeString(iconoMotor, "png")
        }
        val apps = mutableMapOf<String, PiezaInstalada>()
        if (conAi) {
            val aiExe = Herramienta.AI.ejecutableEn(c, plataforma)
            Files.createDirectories(aiExe.parent)
            Files.writeString(aiExe, "ai-$id")
            if (conIconos) {
                val iconoAi = c.apps.resolve("FunshiEngineAI/lib/FunshiEngineAI.png")
                Files.createDirectories(iconoAi.parent)
                Files.writeString(iconoAi, "png")
            }
            apps["ai"] = PiezaInstalada("1.1.2")
        }
        val vs = Versiones(rutas)
        vs.guardar(VersionInstalada(id = id, motor = PiezaInstalada(id), apps = apps))
    }

    @Test
    fun linuxGeneraActualizaYQuitaAccesosDeEscritorio() {
        val rutas = RutasHub(tmp.resolve("hub con espacios"))
        val escritorio = tmp.resolve("Desktop")
        val aplicaciones = tmp.resolve("applications")
        val comandos = mutableListOf<List<String>>()
        val accesos = AccesosDirectos(rutas, Plataforma.LINUX_X64, escritorio, aplicaciones) {
            comandos += it
            true
        }

        armarVersion(rutas, "0.6.33", Plataforma.LINUX_X64, conAi = true)
        armarVersion(rutas, "0.6.32", Plataforma.LINUX_X64, conAi = false)
        val vs = Versiones(rutas)
        vs.activar("0.6.33")

        accesos.sincronizar(vs)

        val glDesktop = escritorio.resolve("FunshiEngineGL.desktop")
        val aiDesktop = escritorio.resolve("FunshiEngineAI.desktop")
        val glApp = aplicaciones.resolve("FunshiEngineGL.desktop")
        val aiApp = aplicaciones.resolve("FunshiEngineAI.desktop")
        val glBin = rutas.bin.resolve("FunshiEngineGL")
        val aiBin = rutas.bin.resolve("FunshiEngineAI")

        assertTrue(Files.isRegularFile(glDesktop))
        assertTrue(Files.isRegularFile(aiDesktop))
        assertTrue(Files.isRegularFile(glApp))
        assertTrue(Files.isRegularFile(aiApp))
        assertTrue(Files.isExecutable(glDesktop))
        assertTrue(Files.isExecutable(aiDesktop))
        assertTrue(Files.isExecutable(glBin))
        assertTrue(Files.isExecutable(aiBin))

        val textoGl = glDesktop.readText()
        assertTrue(textoGl.contains(AccesosDirectos.MARCA_LINUX))
        assertTrue(textoGl.contains("Name=FunshiEngineGL"))
        assertTrue(textoGl.contains("Exec=\"${AccesosDirectos.escaparExecDesktop(glBin.toAbsolutePath().normalize().toString())}\" %f"))
        assertTrue(textoGl.contains("Icon=${rutas.version("0.6.33").motor.resolve("Imagenes/logo_256.png").toAbsolutePath().normalize()}"))
        assertTrue(textoGl.contains("StartupWMClass=FunshiEngineGL"))

        val scriptGl = glBin.readText()
        assertTrue(scriptGl.contains("unset FUNSHI_DATA_DIR FUNSHI_PROJECTS_DATA_DIR"))
        assertTrue(scriptGl.contains("export FUNSHI_HOME='${rutas.version("0.6.33").home.toAbsolutePath().normalize()}'"))
        assertTrue(scriptGl.contains("exec '${rutas.version("0.6.33").motor.resolve("FunshiEngineGL").toAbsolutePath().normalize()}' \"\$@\""))

        val textoAi = aiDesktop.readText()
        assertTrue(textoAi.contains("Name=FunshiEngineAI"))
        assertTrue(textoAi.contains("Exec=\"${AccesosDirectos.escaparExecDesktop(aiBin.toAbsolutePath().normalize().toString())}\" %U"))
        assertTrue(textoAi.contains("Icon=${rutas.version("0.6.33").apps.resolve("FunshiEngineAI/lib/FunshiEngineAI.png").toAbsolutePath().normalize()}"))
        assertTrue(textoAi.contains("StartupWMClass=app-MainKt"))

        assertTrue(comandos.any { it.take(2) == listOf("gio", "set") && it[2] == glDesktop.toAbsolutePath().toString() })
        assertTrue(comandos.any { it.take(2) == listOf("gio", "set") && it[2] == aiDesktop.toAbsolutePath().toString() })
        assertTrue(comandos.any { it.first() == "update-desktop-database" })

        // Segunda sincronizacion sin cambios: no vuelve a correr comandos externos.
        val antes = comandos.size
        accesos.sincronizar(vs)
        assertEquals(antes, comandos.size)

        // Al activar 0.6.32 (que no tiene AI), actualiza GL y quita el acceso de AI.
        vs.activar("0.6.32")
        accesos.sincronizar(vs)

        assertTrue(Files.isRegularFile(glDesktop))
        assertTrue(glBin.readText().contains("0.6.32"))
        assertFalse(Files.exists(aiDesktop))
        assertFalse(Files.exists(aiApp))
        assertFalse(Files.exists(aiBin))

        // Si se borran todas las versiones, quita los accesos gestionados por el Hub.
        vs.eliminar("0.6.32")
        vs.eliminar("0.6.33")
        accesos.sincronizar(vs)

        assertFalse(Files.exists(glDesktop))
        assertFalse(Files.exists(glApp))
        assertFalse(Files.exists(glBin))
    }

    @Test
    fun linuxNoBorraAccesoManualDelUsuario() {
        val rutas = RutasHub(tmp.resolve("hub"))
        val escritorio = tmp.resolve("Desktop")
        Files.createDirectories(escritorio)
        val propio = escritorio.resolve("FunshiEngineAI.desktop")
        Files.writeString(propio, "[Desktop Entry]\nName=Custom AI\n")

        val accesos = AccesosDirectos(rutas, Plataforma.LINUX_X64, escritorio, null) { true }
        accesos.sincronizar(Versiones(rutas))

        assertTrue(Files.exists(propio))
    }

    @Test
    fun linuxPrefiereLanzadorNativoSiEstaInstalado() {
        val rutas = RutasHub(tmp.resolve("hub"))
        val escritorio = tmp.resolve("Desktop")
        val nativo = rutas.bin.resolve("FunshiEngine")
        Files.createDirectories(nativo.parent)
        Files.write(nativo, byteArrayOf(0x7f, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte()))

        armarVersion(rutas, "0.6.33", Plataforma.LINUX_X64, conAi = false)
        val vs = Versiones(rutas).apply { activar("0.6.33") }

        AccesosDirectos(rutas, Plataforma.LINUX_X64, escritorio, null) { true }.sincronizar(vs)

        val texto = escritorio.resolve("FunshiEngineGL.desktop").readText()
        assertTrue(texto.contains("Exec=\"${AccesosDirectos.escaparExecDesktop(nativo.toAbsolutePath().normalize().toString())}\" %f"))
        assertFalse(Files.exists(rutas.bin.resolve("FunshiEngineGL")))
    }

    @Test
    fun windowsGeneraScriptVbsYLlamaAPowerShell() {
        val rutas = RutasHub(tmp.resolve("hub"))
        val escritorio = tmp.resolve("Desktop")
        val comandos = mutableListOf<List<String>>()
        val accesos = AccesosDirectos(rutas, Plataforma.WINDOWS_X64, escritorio, null) { cmd ->
            comandos += cmd
            // Simula que PowerShell creo los .lnk.
            if (cmd.last().contains("FunshiEngineGL.lnk")) Files.writeString(escritorio.resolve("FunshiEngineGL.lnk"), "lnk")
            if (cmd.last().contains("FunshiEngineAI.lnk")) Files.writeString(escritorio.resolve("FunshiEngineAI.lnk"), "lnk")
            true
        }

        armarVersion(rutas, "0.6.33", Plataforma.WINDOWS_X64, conAi = true, conIconos = false)
        val vs = Versiones(rutas).apply { activar("0.6.33") }

        accesos.sincronizar(vs)

        val glVbs = rutas.bin.resolve("FunshiEngineGL.vbs")
        val aiVbs = rutas.bin.resolve("FunshiEngineAI.vbs")
        assertTrue(Files.isRegularFile(glVbs))
        assertTrue(Files.isRegularFile(aiVbs))
        assertTrue(glVbs.readText().contains("FUNSHI_HOME"))
        assertTrue(glVbs.readText().contains("FunshiEngineGL.exe"))
        assertTrue(aiVbs.readText().contains("FunshiEngineAI.exe"))
        assertEquals(2, comandos.size)
        // En Windows se usa la ruta completa de System32 si existe; si no, el
        // nombre suelto. Los dos terminan en powershell.exe.
        assertTrue(comandos[0].first().endsWith("powershell.exe", ignoreCase = true))
        assertTrue(comandos[0].last().contains("FunshiEngineGL.lnk"))
        assertTrue(comandos[1].last().contains("FunshiEngineAI.lnk"))

        // Sin cambios: no relanza PowerShell.
        accesos.sincronizar(vs)
        assertEquals(2, comandos.size)

        // Al quitar la version, borra los .vbs y .lnk.
        vs.eliminar("0.6.33")
        accesos.sincronizar(vs)
        assertFalse(Files.exists(glVbs))
        assertFalse(Files.exists(aiVbs))
        assertFalse(Files.exists(escritorio.resolve("FunshiEngineGL.lnk")))
        assertFalse(Files.exists(escritorio.resolve("FunshiEngineAI.lnk")))
    }

    @Test
    fun instaladorSincronizaAccesosAlInstalarYQuitarAi() {
        val motor = tarGz(
            tmp,
            mapOf("FunshiEngineGL/FunshiEngineGL" to "motor", "FunshiEngineGL/Imagenes/logo_256.png" to "png"),
            setOf("FunshiEngineGL/FunshiEngineGL"),
        )
        val ai = tarGz(
            tmp,
            mapOf("FunshiEngineAI/bin/FunshiEngineAI" to "ai", "FunshiEngineAI/lib/FunshiEngineAI.png" to "png"),
            setOf("FunshiEngineAI/bin/FunshiEngineAI"),
        )
        val f = FuenteMemoria(
            mutableMapOf(
                "https://x/FunshiEngineGL-0.6.33-linux-x64.tar.gz" to motor,
                "https://x/FunshiEngineAI-1.1.2-linux-x64.tar.gz" to ai,
            ),
        )
        fun p(url: String) = mapOf("linux-x64" to Paquete(url, sha(f.archivos[url]!!)))
        val catalogo = Catalogo(
            motores = listOf(MotorCatalogo(version = "0.6.33", paquetes = p("https://x/FunshiEngineGL-0.6.33-linux-x64.tar.gz"))),
            apps = mapOf("ai" to listOf(AppCatalogo("1.1.2", paquetes = p("https://x/FunshiEngineAI-1.1.2-linux-x64.tar.gz")))),
        )

        val rutas = RutasHub(tmp.resolve("hub-inst"))
        val escritorio = tmp.resolve("Desktop-inst")
        val accesos = AccesosDirectos(rutas, Plataforma.LINUX_X64, escritorio, null) { true }
        val inst = Instalador(rutas, f, Plataforma.LINUX_X64, accesos = accesos)

        val v = inst.instalar(inst.planPara(catalogo, catalogo.motores[0], setOf(Herramienta.AI)))
        assertTrue(Files.isRegularFile(escritorio.resolve("FunshiEngineGL.desktop")))
        assertTrue(Files.isRegularFile(escritorio.resolve("FunshiEngineAI.desktop")))

        inst.quitarApp(v.id, Herramienta.AI)
        assertTrue(Files.isRegularFile(escritorio.resolve("FunshiEngineGL.desktop")))
        assertFalse(Files.exists(escritorio.resolve("FunshiEngineAI.desktop")))

        inst.ponerApp(v.id, Herramienta.AI, catalogo.app(Herramienta.AI, "1.1.2")!!)
        assertTrue(Files.isRegularFile(escritorio.resolve("FunshiEngineAI.desktop")))
    }

    @Test
    fun descartaLogoEnBlancoYUsaIsotipoDeRespaldo() {
        val rutas = RutasHub(tmp.resolve("hub-icono"))
        val escritorio = tmp.resolve("Desktop-icono")
        val c = rutas.version("0.6.33")
        val motorExe = Herramienta.MOTOR.ejecutableEn(c, Plataforma.LINUX_X64)
        Files.createDirectories(motorExe.parent)
        Files.writeString(motorExe, "motor")
        val imgDir = c.motor.resolve("Imagenes")
        Files.createDirectories(imgDir)

        // Simula el logo_256.png completamente blanco de FunshiEngineOpenGL 0.6.33.
        val blanco = java.awt.image.BufferedImage(32, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB).apply {
            for (y in 0 until height) for (x in 0 until width) setRGB(x, y, 0xFFFFFFFF.toInt())
        }
        javax.imageio.ImageIO.write(blanco, "png", imgDir.resolve("logo_256.png").toFile())

        // Isotipo real con contraste.
        val isotipo = java.awt.image.BufferedImage(32, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB).apply {
            setRGB(16, 16, 0xFFFFFFFF.toInt())
        }
        javax.imageio.ImageIO.write(isotipo, "png", imgDir.resolve("FunshiEngineGL_Isotipo_Blanco.png").toFile())

        val vs = Versiones(rutas)
        vs.guardar(VersionInstalada(id = "0.6.33", motor = PiezaInstalada("0.6.33")))
        vs.activar("0.6.33")

        AccesosDirectos(rutas, Plataforma.LINUX_X64, escritorio, null) { true }.sincronizar(vs)

        val texto = escritorio.resolve("FunshiEngineGL.desktop").readText()
        assertTrue(texto.contains("Icon=${imgDir.resolve("FunshiEngineGL_Isotipo_Blanco.png").toAbsolutePath().normalize()}"))
    }

    @Test
    fun windowsUsaRutaAbsolutaDeWscriptYDespliegaLanzadorNativoEmpaquetado() {
        val rutas = RutasHub(tmp.resolve("hub-win-abs"))
        val escritorio = tmp.resolve("Desktop-win")
        val comandos = mutableListOf<List<String>>()
        val envFalso: (String) -> String? = { k -> if (k == "SystemRoot") "C:\\Windows" else null }
        val accesosSinNativo = AccesosDirectos(
            rutas = rutas,
            plataforma = Plataforma.WINDOWS_X64,
            escritorio = escritorio,
            aplicaciones = null,
            env = envFalso,
            recursosApp = null,
        ) { cmd ->
            comandos += cmd
            true
        }
        armarVersion(rutas, "0.6.33", Plataforma.WINDOWS_X64, conAi = false, conIconos = false)
        val vs = Versiones(rutas).apply { activar("0.6.33") }
        accesosSinNativo.sincronizar(vs)

        assertEquals(1, comandos.size)
        assertTrue(comandos[0].last().contains("C:\\Windows\\System32\\wscript.exe"))

        // Ahora con lanzador nativo empaquetado en recursosApp: se copia a <HUB>/bin y el .lnk apunta directo a el.
        val recursos = tmp.resolve("recursos-hub")
        val lanzadorOrigen = recursos.resolve("lanzador/FunshiEngine.exe")
        Files.createDirectories(lanzadorOrigen.parent)
        Files.writeString(lanzadorOrigen, "MZ-stub")
        val comandosNativo = mutableListOf<List<String>>()
        val accesosConNativo = AccesosDirectos(
            rutas = rutas,
            plataforma = Plataforma.WINDOWS_X64,
            escritorio = escritorio,
            aplicaciones = null,
            env = envFalso,
            recursosApp = recursos,
        ) { cmd ->
            comandosNativo += cmd
            true
        }
        accesosConNativo.sincronizar(vs)

        val desplegado = rutas.bin.resolve("FunshiEngine.exe").toAbsolutePath().normalize()
        assertTrue(Files.isRegularFile(desplegado))
        assertEquals(1, comandosNativo.size)
        assertTrue(comandosNativo[0].last().contains(desplegado.toString()))
    }

    @Test
    fun windowsResuelveEscritorioEnOneDriveSiExiste() {
        val perfil = tmp.resolve("usuario")
        val onedriveDesktop = tmp.resolve("OneDrive/Desktop")
        Files.createDirectories(perfil)
        Files.createDirectories(onedriveDesktop)
        val env: (String) -> String? = { k ->
            when (k) {
                "USERPROFILE" -> perfil.toString()
                "OneDrive" -> onedriveDesktop.parent.toString()
                else -> null
            }
        }
        assertEquals(onedriveDesktop, AccesosDirectos.resolverEscritorio(Plataforma.WINDOWS_X64, env, perfil.toString()))
    }
}
