package funshi.hub.nucleo

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SitioTest {
    /** Canal real generado por la web (Astro + @astrojs/rss). */
    private val rss = javaClass.getResource("/sitio-rss.xml")!!.readText()

    @Test
    fun separaGuiasYProyectos() {
        val sitio = SitioCargado(Rss.leer(rss), OrigenCatalogo.RED)
        val guias = sitio.guiasPorSeccion()
        assertEquals(listOf("Arquitectura", "Guía", "Organización", "Proyectos"), guias.keys.toList())
        assertEquals("Primeros pasos", guias.getValue("Guía")[1].titulo)
        assertTrue(guias.values.flatten().all { "/docs/" in it.enlace })
        val proyectos = sitio.proyectos()
        assertTrue(proyectos.isNotEmpty())
        assertTrue(proyectos.all { it.enlace.contains("/proyectos/") && !it.enlace.contains("/docs/") })
        assertEquals(sitio.entradas.size, guias.values.sumOf { it.size } + proyectos.size)
    }

    @Test
    fun descartaEnlacesQueNoSonHttps() {
        val texto = """
            <rss version="2.0"><channel>
              <item><title>Bien</title><link>https://x/docs/a/</link><category>Guía</category></item>
              <item><title>Mal</title><link>file:///etc/passwd</link></item>
              <item><title>Mal</title><link>javascript:alert(1)</link></item>
            </channel></rss>
        """.trimIndent()
        assertEquals(listOf("Bien"), Rss.leer(texto).map { it.titulo })
    }

    @Test
    fun rechazaDtd() {
        val texto = """<?xml version="1.0"?><!DOCTYPE r [<!ENTITY x SYSTEM "file:///etc/hostname">]><rss><channel><item><title>&x;</title><link>https://x/</link></item></channel></rss>"""
        assertFailsWith<Exception> { Rss.leer(texto) }
    }

    @Test
    fun sinRedUsaLaUltimaCopia() {
        val rutas = RutasHub(Files.createTempDirectory("hub-sitio"))
        val url = "https://x/rss.xml"
        val red = FuenteMemoria(mutableMapOf(url to rss.toByteArray()))
        val primera = SitioRemoto(rutas, red).cargar(url)
        assertEquals(OrigenCatalogo.RED, primera.origen)

        val sinRed = SitioRemoto(rutas, FuenteMemoria()).cargar(url)
        assertEquals(OrigenCatalogo.CACHE, sinRed.origen)
        assertEquals(primera.entradas, sinRed.entradas)

        val nada = SitioRemoto(RutasHub(Files.createTempDirectory("hub-sitio-vacio")), FuenteMemoria()).cargar(url)
        assertEquals(OrigenCatalogo.NINGUNO, nada.origen)
        assertTrue(nada.error.isNotEmpty())
    }
}
