package funshi.hub.nucleo

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class PaquetesTest {
    @TempDir lateinit var tmp: Path

    @Test
    fun bajaYVerifica() {
        val datos = "hola".toByteArray()
        val f = FuenteMemoria(mutableMapOf("https://x/a.zip" to datos))
        val destino = tmp.resolve("d/a.zip")
        var ultimo = 0L
        Descargas.bajar(f, "https://x/a.zip", sha(datos), destino, { r, _ -> ultimo = r })
        assertEquals("hola", destino.readText())
        assertEquals(4, ultimo)
        // Ya esta y coincide: no se vuelve a pedir.
        Descargas.bajar(f, "https://x/a.zip", sha(datos), destino)
        assertEquals(1, f.pedidos.size)
    }

    @Test
    fun rechazaHashDistinto() {
        val f = FuenteMemoria(mutableMapOf("https://x/a.zip" to "otro".toByteArray()))
        val destino = tmp.resolve("a.zip")
        assertFailsWith<ErrorDeVerificacion> { Descargas.bajar(f, "https://x/a.zip", "0".repeat(64), destino) }
        assertFalse(Files.exists(destino))
        assertFalse(Files.exists(tmp.resolve("a.zip.part")))
    }

    @Test
    fun extraeZipQuitandoLaRaiz() {
        val paquete = tmp.resolve("p.zip")
        Files.write(paquete, zip(mapOf("FunshiEngineMCP/FunshiMCP.exe" to "exe", "FunshiEngineMCP/lib/a.dll" to "dll")))
        val destino = tmp.resolve("apps/FunshiEngineMCP")
        Extraccion.extraer(paquete, destino)
        assertEquals("exe", destino.resolve("FunshiMCP.exe").readText())
        assertEquals("dll", destino.resolve("lib/a.dll").readText())
    }

    @Test
    fun extraeTarGzConPermisos() {
        val paquete = tmp.resolve("p.tar.gz")
        Files.write(paquete, tarGz(tmp, mapOf(
            "FunshiEngineAI/bin/FunshiEngineAI" to "#!/bin/sh",
            "FunshiEngineAI/lib/app.jar" to "jar",
            "FunshiEngineAI/" + "x".repeat(120) + "/largo.txt" to "nombre largo",
        ), ejecutables = setOf("FunshiEngineAI/bin/FunshiEngineAI")))
        val destino = tmp.resolve("apps/FunshiEngineAI")
        Extraccion.extraer(paquete, destino)
        assertTrue(Files.isExecutable(destino.resolve("bin/FunshiEngineAI")))
        assertEquals("jar", destino.resolve("lib/app.jar").readText())
        assertEquals("nombre largo", destino.resolve("x".repeat(120) + "/largo.txt").readText())
    }

    @Test
    fun rechazaEntradasQueSalen() {
        val paquete = tmp.resolve("malo.zip")
        Files.write(paquete, zip(mapOf("../fuera.txt" to "x")))
        assertFailsWith<IOException> { Extraccion.extraer(paquete, tmp.resolve("dest")) }
        assertFalse(Files.exists(tmp.resolve("fuera.txt")))
        assertFalse(Files.exists(tmp.resolve("dest")))
    }
}
