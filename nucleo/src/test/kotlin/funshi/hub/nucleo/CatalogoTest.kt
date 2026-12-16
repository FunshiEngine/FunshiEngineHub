package funshi.hub.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatalogoTest {
    private val h = "a".repeat(64)
    private val json = """
    {
      "esquema": 1,
      "motores": [
        {"version": "0.6.4", "paquetes": {"linux-x64": {"url": "https://x/m4.tar.gz", "sha256": "$h"}}},
        {"version": "0.6.31", "paquetes": {
            "linux-x64": {"url": "https://x/m31.tar.gz", "sha256": "$h"},
            "windows-x64": {"url": "https://x/m31.zip", "sha256": "$h"}},
         "apps": {"ai": {"version": "1.1.1"}}, "campoNuevo": true}
      ],
      "apps": {
        "ai": [
          {"version": "1.1.1", "paquetes": {"linux-x64": {"url": "https://x/ai111.tar.gz", "sha256": "$h"}}},
          {"version": "1.1.2", "paquetes": {"linux-x64": {"url": "https://x/ai112.tar.gz", "sha256": "$h"}}}
        ],
        "mcp": [{"version": "0.1.1", "paquetes": {"linux-x64": {"url": "https://x/mcp.tar.gz", "sha256": "$h"}}}]
      }
    }
    """.trimIndent()

    private val catalogo = HubJson.decodeFromString(Catalogo.serializer(), json)

    @Test
    fun leeYValida() {
        assertEquals(emptyList(), catalogo.validar())
        assertEquals(listOf("0.6.31", "0.6.4"), catalogo.motoresPara(Plataforma.LINUX_X64).map { it.version })
        assertEquals(listOf("0.6.31"), catalogo.motoresPara(Plataforma.WINDOWS_X64).map { it.version })
    }

    @Test
    fun appsQueVanConElMotor() {
        val m = catalogo.motor("0.6.31")!!
        assertEquals("1.1.1", catalogo.appPara(m, Herramienta.AI, Plataforma.LINUX_X64)?.version)
        assertEquals("1.1.2", catalogo.appMasNueva(m, Herramienta.AI, Plataforma.LINUX_X64)?.version)
        assertEquals(listOf("1.1.2", "1.1.1"), catalogo.appsPara(Herramienta.AI, Plataforma.LINUX_X64).map { it.version })
        assertEquals("0.1.1", catalogo.appPara(m, Herramienta.MCP, Plataforma.LINUX_X64)?.version)
        val viejo = catalogo.motor("0.6.4")!!
        assertEquals("1.1.2", catalogo.appPara(viejo, Herramienta.AI, Plataforma.LINUX_X64)?.version)
    }

    @Test
    fun detectaProblemas() {
        val malo = catalogo.copy(
            motores = catalogo.motores + MotorCatalogo(
                version = "nueva",
                paquetes = mapOf("mac" to Paquete("http://x", "zz")),
                apps = mapOf("ai" to AppFijada("9.9.9")),
            ),
        )
        val p = malo.validar()
        assertTrue(p.any { "versión inválida" in it })
        assertTrue(p.any { "plataforma desconocida" in it })
        assertTrue(p.any { "https" in it })
        assertTrue(p.any { "sha256" in it })
        assertTrue(p.any { "9.9.9" in it })
    }
}

class CatalogoRemotoTest {
    @org.junit.jupiter.api.io.TempDir lateinit var tmp: java.nio.file.Path

    @Test
    fun usaLaCopiaGuardadaSinRed() {
        val rutas = RutasHub(tmp)
        val url = "https://x/catalogo.json"
        val bueno = """{"esquema":1,"motores":[{"version":"0.6.31"}]}"""
        val f = FuenteMemoria(mutableMapOf(url to bueno.toByteArray()))
        val primero = CatalogoRemoto(rutas, f).cargar(url)
        assertEquals(OrigenCatalogo.RED, primero.origen)
        f.archivos.clear()
        val segundo = CatalogoRemoto(rutas, f).cargar(url)
        assertEquals(OrigenCatalogo.CACHE, segundo.origen)
        assertEquals("0.6.31", segundo.catalogo!!.motores.single().version)
        assertTrue(segundo.error.isNotEmpty())
    }

    @Test
    fun sinRedNiCopia() {
        val r = CatalogoRemoto(RutasHub(tmp), FuenteMemoria()).cargar("https://x/c.json")
        assertEquals(OrigenCatalogo.NINGUNO, r.origen)
        assertEquals(null, r.catalogo)
    }
}
