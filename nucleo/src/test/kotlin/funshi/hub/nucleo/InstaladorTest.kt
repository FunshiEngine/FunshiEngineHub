package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class InstaladorTest {
    @TempDir lateinit var tmp: Path

    private fun armar(): Triple<RutasHub, Catalogo, FuenteMemoria> {
        val motor = tarGz(tmp, mapOf("FunshiEngineGL/FunshiEngineGL" to "motor", "FunshiEngineGL/lib/libx.so" to "so"),
            setOf("FunshiEngineGL/FunshiEngineGL"))
        val ai = tarGz(tmp, mapOf("FunshiEngineAI/bin/FunshiEngineAI" to "ai"), setOf("FunshiEngineAI/bin/FunshiEngineAI"))
        val mcp = tarGz(tmp, mapOf("FunshiEngineMCP/FunshiMCP" to "mcp"), setOf("FunshiEngineMCP/FunshiMCP"))
        val f = FuenteMemoria(mutableMapOf(
            "https://x/FunshiEngineGL-0.6.31-linux-x64.tar.gz" to motor,
            "https://x/FunshiEngineAI-1.1.2-linux-x64.tar.gz" to ai,
            "https://x/FunshiEngineMCP-0.1.1-linux-x64.tar.gz" to mcp,
        ))
        fun p(url: String) = mapOf("linux-x64" to Paquete(url, sha(f.archivos[url]!!)))
        val catalogo = Catalogo(
            motores = listOf(MotorCatalogo(version = "0.6.31", paquetes = p("https://x/FunshiEngineGL-0.6.31-linux-x64.tar.gz"),
                apps = mapOf("ai" to AppFijada("1.1.2")))),
            apps = mapOf(
                "ai" to listOf(AppCatalogo("1.1.2", paquetes = p("https://x/FunshiEngineAI-1.1.2-linux-x64.tar.gz"))),
                "mcp" to listOf(AppCatalogo("0.1.1", paquetes = p("https://x/FunshiEngineMCP-0.1.1-linux-x64.tar.gz"))),
            ),
        )
        return Triple(RutasHub(tmp.resolve("hub")), catalogo, f)
    }

    @Test
    fun instalaUnaVersionCompleta() {
        val (rutas, catalogo, fuente) = armar()
        val inst = Instalador(rutas, fuente, Plataforma.LINUX_X64)
        val eventos = mutableListOf<EventoInstalacion>()
        val plan = inst.planPara(catalogo, catalogo.motores[0], setOf(Herramienta.AI))
        val v = inst.instalar(plan, { eventos += it })

        val c = rutas.version(v.id)
        assertEquals("0.6.31", v.id)
        assertEquals("motor", c.motor.resolve("FunshiEngineGL").readText())
        assertTrue(Files.isExecutable(c.motor.resolve("FunshiEngineGL")))
        assertEquals("ai", c.apps.resolve("FunshiEngineAI/bin/FunshiEngineAI").readText())
        for (sub in Instalador.CARPETAS_DATOS) assertTrue(Files.isDirectory(c.datos.resolve(sub)))
        assertTrue(Files.isSymbolicLink(c.modelos))

        val motorReg = Registro.leer(c, Herramienta.MOTOR)!!
        assertEquals(c.motor.resolve("FunshiEngineGL").toString(), motorReg.executable)
        assertEquals(c.datos.toString(), motorReg.dataDir)
        val aiReg = Registro.leer(c, Herramienta.AI)!!
        assertEquals(listOf("--asset-worker"), aiReg.args)
        assertEquals("jsonl-stdio", aiReg.transport)

        assertEquals("0.6.31", Versiones(rutas).config().versionActiva)
        assertTrue(eventos.last() is EventoInstalacion.Lista)
        assertFalse(Files.exists(rutas.versiones.resolve(".tmp-0.6.31")))

        // Installs > Apps: agregar MCP y despues quitar AI.
        val conMcp = inst.ponerApp(v.id, Herramienta.MCP, catalogo.app(Herramienta.MCP, "0.1.1")!!)
        assertEquals(setOf("ai", "mcp"), conMcp.apps.keys)
        assertEquals("stdio", Registro.leer(c, Herramienta.MCP)!!.transport)
        val sinAi = inst.quitarApp(v.id, Herramienta.AI)
        assertEquals(setOf("mcp"), sinAi.apps.keys)
        assertFalse(Files.exists(c.apps.resolve("FunshiEngineAI")))
        assertEquals(null, Registro.leer(c, Herramienta.AI))

        // La misma version otra vez queda al lado, con otro id.
        val segunda = inst.instalar(plan)
        assertEquals("0.6.31-2", segunda.id)
        assertEquals("0.6.31", Versiones(rutas).config().versionActiva)
    }

    @Test
    fun unPaqueteRotoNoDejaNada() {
        val (rutas, catalogo, fuente) = armar()
        fuente.archivos["https://x/FunshiEngineAI-1.1.2-linux-x64.tar.gz"] = "roto".toByteArray()
        val inst = Instalador(rutas, fuente, Plataforma.LINUX_X64)
        assertFailsWith<ErrorDeVerificacion> {
            inst.instalar(inst.planPara(catalogo, catalogo.motores[0], setOf(Herramienta.AI)))
        }
        assertEquals(emptyList(), Versiones(rutas).instaladas())
        assertFalse(Files.exists(rutas.versiones.resolve(".tmp-0.6.31")))
    }

    @Test
    fun importaUnaCarpetaSinTocarla() {
        val (rutas, _, _) = armar()
        val propia = tmp.resolve("FunshiEngineGL")
        Files.createDirectories(propia)
        Files.writeString(propia.resolve("FunshiEngineGL"), "build")
        val v = Instalador(rutas, FuenteMemoria(), Plataforma.LINUX_X64).importarMotor(propia, "0.6.30", "Mi build")
        assertEquals("local", v.origen)
        assertEquals("build", rutas.version(v.id).motor.resolve("FunshiEngineGL").readText())
        assertTrue(Files.exists(propia.resolve("FunshiEngineGL")))
    }

    @Test
    fun entornoDeLanzamiento() {
        val c = RutasHub(tmp).version("0.6.31")
        val env = Lanzamiento.entorno(mapOf("PATH" to "/bin", "FUNSHI_DATA_DIR" to "/otra", "FUNSHI_HOME" to "/vieja"), c)
        assertEquals(c.home.toString(), env["FUNSHI_HOME"])
        assertFalse("FUNSHI_DATA_DIR" in env)
        assertEquals("/bin", env["PATH"])
        assertEquals(
            listOf(c.motor.resolve("FunshiEngineGL").toString(), "--abrir", Path.of("/p/a.fnep").toString()),
            Lanzamiento.comando(c, Herramienta.MOTOR, Plataforma.LINUX_X64, Lanzamiento.argsAbrir(Path.of("/p/a.fnep"))),
        )
    }

    @Test
    fun actualizarRespetaLasAppsElegidasPorElUsuario() {
        val (rutas, catalogo, fuente) = armar()
        val motorNuevo = MotorCatalogo(
            version = "0.6.32",
            paquetes = catalogo.motores[0].paquetes,
            apps = catalogo.motores[0].apps,
        )
        val catalogoExt = catalogo.copy(motores = listOf(motorNuevo) + catalogo.motores)
        val inst = Instalador(rutas, fuente, Plataforma.LINUX_X64)
        val v1 = inst.instalar(inst.planPara(catalogoExt, catalogo.motores[0], setOf(Herramienta.AI, Herramienta.MCP)))
        assertEquals(setOf("ai", "mcp"), v1.apps.keys)

        // Actualizar eligiendo solo el motor (sin dependencias opcionales).
        val v2 = inst.actualizar(catalogoExt, v1.id, motorNuevo, appsElegidas = emptySet())
        assertEquals("0.6.32", v2.id)
        assertTrue(v2.apps.isEmpty())
    }
}
