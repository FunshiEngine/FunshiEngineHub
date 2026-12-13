package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class VersionesTest {
    @TempDir lateinit var tmp: Path

    @Test
    fun comparaSemver() {
        assertTrue(Versiones.comparar("0.6.31", "0.6.4") > 0)
        assertTrue(Versiones.comparar("0.7.0-beta", "0.7.0") < 0)
        assertEquals(0, Versiones.comparar("1.2.0", "1.2.0"))
        assertTrue(Versiones.comparar("1.0.0", "local") > 0)
        val orden = listOf("0.6.4", "0.6.31", "0.5.10", "0.7.0-rc.1").sortedWith(Versiones::comparar)
        assertEquals(listOf("0.5.10", "0.6.4", "0.6.31", "0.7.0-rc.1"), orden)
    }

    @Test
    fun idsSeguros() {
        assertTrue(Versiones.esIdValido("0.6.31-2"))
        assertFalse(Versiones.esIdValido("../x"))
        assertFalse(Versiones.esIdValido(".tmp-1"))
        assertFalse(Versiones.esIdValido("a/b"))
    }

    @Test
    fun rutasDelHub() {
        val env = mapOf("LOCALAPPDATA" to "C:\\Users\\i\\AppData\\Local")
        assertTrue(RutasHub.resolver(env::get, Plataforma.WINDOWS_X64, "/x").raiz.toString().endsWith("FunshiHub"))
        val linux = RutasHub.resolver(mapOf<String, String>()::get, Plataforma.LINUX_X64, "/home/i")
        assertEquals(Path.of("/home/i/.local/share/FunshiHub").toAbsolutePath().normalize(), linux.raiz)
        val xdg = RutasHub.resolver(mapOf("XDG_DATA_HOME" to "/datos")::get, Plataforma.LINUX_X64, "/home/i")
        assertEquals(Path.of("/datos/FunshiHub").toAbsolutePath().normalize(), xdg.raiz)
        val forzado = RutasHub.resolver(mapOf("FUNSHI_HUB_HOME" to "/otro", "XDG_DATA_HOME" to "/datos")::get, Plataforma.LINUX_X64, "/h")
        assertEquals(Path.of("/otro").toAbsolutePath().normalize(), forzado.raiz)
    }

    @Test
    fun guardaLeeYActiva() {
        val v = Versiones(RutasHub(tmp))
        assertNull(v.activa())
        v.guardar(VersionInstalada(id = "0.6.31", motor = PiezaInstalada("0.6.31")))
        v.guardar(VersionInstalada(id = "0.6.4", motor = PiezaInstalada("0.6.4")))
        tmp.resolve("v/.tmp-x").createDirectories()
        Files.createDirectories(tmp.resolve("v/rota"))
        assertEquals(listOf("0.6.31", "0.6.4"), v.instaladas().map { it.id })
        v.activar("0.6.4")
        assertEquals("0.6.4", v.activa()?.id)
        assertEquals("0.6.31-2", v.idLibre("0.6.31"))
        v.eliminar("0.6.4")
        assertEquals("0.6.31", v.config().versionActiva)
        assertFalse(Files.exists(tmp.resolve("v/0.6.4")))
    }
}
