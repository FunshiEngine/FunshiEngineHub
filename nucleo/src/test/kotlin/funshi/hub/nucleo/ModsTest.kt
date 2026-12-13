package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class ModsTest {
    @TempDir
    lateinit var tmp: Path

    private fun manifiesto(
        id: String = "Ana.Particulas",
        version: String = "1.0.0",
        extra: String = "",
        entrada: String = "particulas.so",
    ) = """{"esquemaVersion":1,"id":"$id","nombre":"Partículas","version":"$version","tipo":"nativo","puntoEntrada":"$entrada"$extra}"""

    private fun fmod(
        nombre: String,
        manifiesto: String? = manifiesto(),
        binarios: List<String> = listOf("particulas.so"),
        carpeta: Path = tmp.resolve("descargas"),
    ): Path {
        Files.createDirectories(carpeta)
        val p = carpeta.resolve(nombre)
        ZipOutputStream(Files.newOutputStream(p)).use { z ->
            if (manifiesto != null) {
                z.putNextEntry(ZipEntry(ManifiestoMod.ARCHIVO)); z.write(manifiesto.toByteArray()); z.closeEntry()
            }
            for (b in binarios) {
                z.putNextEntry(ZipEntry(b)); z.write(byteArrayOf(1, 2, 3)); z.closeEntry()
            }
        }
        return p
    }

    @Test
    fun validaComoElMotor() {
        assertEquals("Ana.Particulas", ManifiestoMod.leer(manifiesto()).id)
        val malos = listOf(
            manifiesto(id = "SinPunto"),
            manifiesto(id = "Dos.Pun.tos"),
            manifiesto(version = "1.0"),
            manifiesto(version = "1.0.0-beta"),
            manifiesto().replace("\"nativo\"", "\"script\""),
            manifiesto().replace("\"esquemaVersion\":1", "\"esquemaVersion\":2"),
            manifiesto().replace("\"esquemaVersion\":1", "\"esquemaVersion\":\"1\""),
            manifiesto(extra = ""","versionMotor":"0.6.0""""),
            manifiesto(extra = ""","dependencias":[{"id":"Otro.Mod","orden":"luego"}]"""),
            "[1]",
        )
        for (m in malos) {
            val e = runCatching { ManifiestoMod.leer(m) }.exceptionOrNull()
            assertIs<IllegalArgumentException>(e, m)
        }
    }

    @Test
    fun rangoDelMotor() {
        val r = assertNotNull(RangoMotor.leer(">=0.6.0 <0.7.0"))
        assertTrue(r.contiene(VersionMod(0, 6, 4)))
        assertFalse(r.contiene(VersionMod(0, 7, 0)))
        assertNull(RangoMotor.leer("0.6.0"))
        assertNull(RangoMotor.leer(">=0.6.0 >0.7.0"))
    }

    @Test
    fun listaConLosAvisosDelMotor() {
        val mods = tmp.resolve("Mods")
        Files.createDirectories(mods)
        fmod("a.fmod", carpeta = mods)
        fmod("b.FMOD", manifiesto(id = "Ana.Copia"), carpeta = mods)
        fmod("c.fmod", manifiesto(id = "Ana.Copia"), carpeta = mods)
        fmod("d.fmod", manifiesto(id = "Bo.Viejo", extra = ""","versionMotor":">=0.7.0""""), carpeta = mods)
        fmod("e.fmod", manifiesto(id = "Bo.Win", entrada = "win"), binarios = listOf("win.dll"), carpeta = mods)
        fmod("f.fmod", manifiesto = null, carpeta = mods)
        fmod("g.fmod", manifiesto(id = "Bo.Usa", extra = ""","dependencias":[{"id":"Ana.Falta"}]"""), carpeta = mods)
        Files.writeString(mods.resolve("notas.txt"), "no es un mod")
        Files.createDirectories(mods.resolve("sub"))
        fmod("h.fmod", manifiesto(id = "Bo.Sub"), carpeta = mods.resolve("sub"))

        val lista = Mods.listar(mods, "0.6.4", Plataforma.LINUX_X64).associateBy { it.paquete.archivo.name }
        assertEquals(setOf("a.fmod", "b.FMOD", "c.fmod", "d.fmod", "e.fmod", "f.fmod", "g.fmod"), lista.keys)
        assertTrue(lista.getValue("a.fmod").seCarga)
        assertFalse(lista.getValue("b.FMOD").seCarga)
        assertFalse(lista.getValue("c.fmod").seCarga)
        assertFalse(lista.getValue("d.fmod").seCarga)
        assertEquals("Es para Windows y esta computadora usa Linux", lista.getValue("e.fmod").avisos.single().texto)
        assertNull(lista.getValue("f.fmod").manifiesto)
        val g = lista.getValue("g.fmod")
        assertTrue(g.seCarga)
        assertEquals(GravedadAviso.AVISO, g.avisos.single().gravedad)

        assertTrue(Mods.listar(mods, "0.6.4", Plataforma.WINDOWS_X64).first { it.paquete.archivo.name == "e.fmod" }.seCarga)
    }

    @Test
    fun agregarReemplazaElMismoId() {
        val mods = tmp.resolve("v/0.6.4/home/FunshiEngine-DATA/Mods")
        Files.createDirectories(mods)
        fmod("viejo-nombre.fmod", manifiesto(version = "1.0.0"), carpeta = mods)

        val r = Mods.agregar(mods, fmod("bajado.fmod", manifiesto(version = "1.1.0")))
        val ok = assertIs<Mods.ResultadoAgregar.Agregado>(r)
        assertEquals("Ana.Particulas.fmod", ok.destino.name)
        assertEquals("viejo-nombre.fmod", ok.reemplazo?.name)
        val quedan = Mods.paquetes(mods)
        assertEquals(listOf("Ana.Particulas.fmod"), quedan.map { it.name })
        assertEquals("1.1.0", Mods.leerPaquete(quedan.single()).manifiesto?.version)
        assertTrue(Files.list(mods).use { s -> s.noneMatch { it.name.endsWith(".tmp") } })
    }

    @Test
    fun agregarRechazaLoQueElMotorNoCarga() {
        val mods = tmp.resolve("Mods")
        assertIs<Mods.ResultadoAgregar.Rechazado>(Mods.agregar(mods, Files.writeString(tmp.resolve("x.zip"), "x")))
        assertIs<Mods.ResultadoAgregar.Rechazado>(Mods.agregar(mods, fmod("sin.fmod", manifiesto = null)))
        val roto = tmp.resolve("roto.fmod").also { Files.writeString(it, "no es zip") }
        val r = assertIs<Mods.ResultadoAgregar.Rechazado>(Mods.agregar(mods, roto))
        assertEquals("no es un paquete .fmod válido", r.motivo)
        assertTrue(Mods.paquetes(mods).isEmpty())
    }

    @Test
    fun quitarSoloDentroDeLaCarpeta() {
        val mods = tmp.resolve("Mods")
        val a = fmod("a.fmod", carpeta = mods)
        val afuera = fmod("afuera.fmod")
        assertTrue(runCatching { Mods.quitar(mods, afuera) }.isFailure)
        assertTrue(runCatching { Mods.quitar(mods, mods.resolve("../descargas/afuera.fmod")) }.isFailure)
        Mods.quitar(mods, a)
        assertFalse(Files.exists(a))
        assertTrue(Files.exists(afuera))
    }

    @Test
    fun proyectoSeRevisaJuntoConLaVersion() {
        val version = tmp.resolve("Mods")
        val proyecto = Mods.carpetaProyecto(tmp.resolve("Proyects/Juego"))
        fmod("a.fmod", manifiesto(id = "Ana.Ruido"), carpeta = version)
        fmod("b.fmod", manifiesto(id = "Ana.Copia"), carpeta = version)
        fmod("c.fmod", manifiesto(id = "Bo.Usa", extra = ""","dependencias":[{"id":"Ana.Ruido"}]"""), carpeta = proyecto)
        fmod("d.fmod", manifiesto(id = "Ana.Copia"), carpeta = proyecto)
        fmod("e.fmod", manifiesto(id = "Bo.Falta", extra = ""","dependencias":[{"id":"Ana.Nada"}]"""), carpeta = proyecto)
        fmod("f.fmod", manifiesto(id = "Bo.Cadena", extra = ""","dependencias":[{"id":"Bo.Falta"}]"""), carpeta = proyecto)

        val todos = Mods.listar(
            listOf(version to AmbitoMod.VERSION, proyecto to AmbitoMod.PROYECTO), "0.6.4", Plataforma.LINUX_X64,
        ).associateBy { it.manifiesto!!.id + "@" + it.ambito }
        assertTrue(todos.getValue("Bo.Usa@PROYECTO").seCarga)
        assertTrue("La versión y el proyecto" in todos.getValue("Ana.Copia@PROYECTO").avisos.single().texto)
        assertFalse(todos.getValue("Ana.Copia@VERSION").seCarga)
        assertFalse(todos.getValue("Bo.Falta@PROYECTO").seCarga)
        assertEquals("Necesita Bo.Falta, que no se carga", todos.getValue("Bo.Cadena@PROYECTO").avisos.last().texto)

        // Sin el proyecto, la versión sola no ve el choque.
        assertTrue(Mods.listar(version, "0.6.4", Plataforma.LINUX_X64).all { it.seCarga })
    }

    @Test
    fun desactivarYActivar() {
        val mods = tmp.resolve("Mods")
        val a = fmod("Ana.Particulas.fmod", manifiesto(version = "1.0.0"), carpeta = mods)
        fmod("Bo.Usa.fmod", manifiesto(id = "Bo.Usa", extra = ""","dependencias":[{"id":"Ana.Particulas"}]"""), carpeta = mods)

        val apagado = Mods.desactivar(mods, a)
        assertEquals(mods.resolve("Desactivados/Ana.Particulas.fmod"), apagado)
        val lista = Mods.listar(mods, "0.6.4", Plataforma.LINUX_X64).associateBy { it.manifiesto!!.id }
        assertFalse(lista.getValue("Ana.Particulas").activo)
        assertFalse(lista.getValue("Ana.Particulas").seCarga)
        // El motor ya no la ve: el que depende de ella lo avisa.
        assertEquals("Necesita Ana.Particulas, que no está en esta versión", lista.getValue("Bo.Usa").avisos.single().texto)
        assertEquals(listOf("Bo.Usa.fmod"), Mods.paquetes(mods).map { it.name })

        // Activar con otra copia del mismo id activa: se intercambian.
        val nueva = fmod("nueva.fmod", manifiesto(version = "2.0.0"), carpeta = mods)
        assertEquals(nueva.name, Mods.activar(mods, apagado)?.name)
        assertEquals(setOf("Ana.Particulas.fmod", "Bo.Usa.fmod"), Mods.paquetes(mods).map { it.name }.toSet())
        assertEquals("1.0.0", Mods.leerPaquete(mods.resolve("Ana.Particulas.fmod")).manifiesto?.version)
        assertEquals(listOf("nueva.fmod"), Mods.paquetes(Mods.carpetaDesactivados(mods)).map { it.name })
        assertTrue(Files.list(mods).use { s -> s.noneMatch { it.name.endsWith(".tmp") } })

        // Quitar también borra desactivados; activar no toma archivos de afuera.
        Mods.quitar(mods, mods.resolve("Desactivados/nueva.fmod"))
        assertTrue(Mods.paquetes(Mods.carpetaDesactivados(mods)).isEmpty())
        assertTrue(runCatching { Mods.activar(mods, mods.resolve("Bo.Usa.fmod")) }.isFailure)
    }
}
