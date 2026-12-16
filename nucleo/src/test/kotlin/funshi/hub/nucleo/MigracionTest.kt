package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class MigracionTest {
    @TempDir lateinit var tmp: Path

    private fun proyecto(home: Path, nombre: String, motor: String, extra: String = "") {
        val dir = home.resolve("FunshiEngine-DATA/Proyects/$nombre")
        Files.createDirectories(dir)
        Files.writeString(dir.resolve("$nombre.fnep"), """{"formato":"fnep","version":1,"nombre":"$nombre","motor":"$motor"}""")
        if (extra.isNotEmpty()) Files.writeString(dir.resolve("escena.json"), extra)
    }

    @Test
    fun copiaSinTocarElOrigenYReescribeRutas() {
        val vieja = tmp.resolve("v/0.6.4/home")
        val nueva = tmp.resolve("v/0.6.31/home")
        proyecto(vieja, "Plataformas", "0.6.4", """{"textura":"$vieja/FunshiEngine-DATA/Proyects/Plataformas/a.png"}""")
        proyecto(vieja, "Comun", "0.6.4")
        proyecto(nueva, "Comun", "0.6.31")
        Files.createDirectories(vieja.resolve("FunshiEngine-DATA/Toolchains/mingw"))
        Files.writeString(vieja.resolve("FunshiEngine-DATA/Toolchains/mingw/gcc"), "x")
        Files.createDirectories(vieja.resolve("config"))
        Files.writeString(vieja.resolve("config/ai.json"), "{}")

        val previa = Migracion.previa(vieja, nueva)
        assertEquals(listOf("Comun", "Plataformas"), previa.proyectos)
        assertEquals(listOf("Comun"), previa.conflictos)

        val r = Migracion.migrar(vieja, nueva) { ResolucionConflicto.RENOMBRAR }
        assertTrue("FunshiEngine-DATA/Proyects/Comun-2" in r.copiados)
        assertTrue("FunshiEngine-DATA/Proyects/Plataformas" in r.copiados)
        assertTrue("config/ai.json" in r.copiados)
        assertFalse(Files.exists(nueva.resolve("FunshiEngine-DATA/Toolchains")))

        val escena = nueva.resolve("FunshiEngine-DATA/Proyects/Plataformas/escena.json").readText()
        assertTrue(nueva.toString() in escena)
        assertFalse(vieja.toString() in escena)
        val renombrado = Proyectos.leer(nueva.resolve("FunshiEngine-DATA/Proyects/Comun-2"))!!
        assertEquals("Comun-2", renombrado.nombre)
        assertEquals("0.6.31", Proyectos.leer(nueva.resolve("FunshiEngine-DATA/Proyects/Comun"))!!.motor)

        // El origen sigue igual.
        assertTrue(vieja.toString() in vieja.resolve("FunshiEngine-DATA/Proyects/Plataformas/escena.json").readText())
        assertEquals(listOf("Comun", "Plataformas"), Proyectos.listar(vieja.resolve("FunshiEngine-DATA/Proyects")).map { it.nombre }.sorted())
        assertEquals(emptyList(), Files.list(nueva).use { s -> s.filter { it.fileName.toString().startsWith(".migrar") }.toList() })
    }

    @Test
    fun salteaPorDefectoYAnotaEnLaVersion() {
        val rutas = RutasHub(tmp.resolve("hub"))
        val vs = Versiones(rutas)
        vs.guardar(VersionInstalada(id = "a", motor = PiezaInstalada("0.6.4")))
        vs.guardar(VersionInstalada(id = "b", motor = PiezaInstalada("0.6.31")))
        proyecto(rutas.version("a").home, "Uno", "0.6.4")
        proyecto(rutas.version("b").home, "Uno", "0.6.31")
        val r = Migracion.migrarVersiones(vs, "a", "b")
        assertEquals(listOf("FunshiEngine-DATA/Proyects/Uno"), r.salteados)
        assertEquals("0.6.31", Proyectos.leer(rutas.version("b").proyectos.resolve("Uno"))!!.motor)
        assertEquals("a", vs.leer("b")!!.migraciones.single().desde)
    }

    @Test
    fun listaYFusionaProyectosExternosDesdeProyectosJson() {
        val vieja = tmp.resolve("reg/v1/home")
        val nueva = tmp.resolve("reg/v2/home")
        val externo = tmp.resolve("reg/Externos/Aventura")
        Files.createDirectories(externo)
        Files.writeString(
            externo.resolve("Aventura.fnep"),
            """{"formato":"fnep","version":1,"nombre":"Aventura","motor":"0.6.31"}""",
        )

        proyecto(vieja, "Local", "0.6.4")
        val proyectsVieja = vieja.resolve("FunshiEngine-DATA/Proyects")
        Proyectos.escribirRegistro(
            proyectsVieja,
            listOf(
                EntradaRegistroProyecto("Local", proyectsVieja.resolve("Local").toString()),
                EntradaRegistroProyecto("Aventura", externo.toString()),
            ),
        )

        // listar() descubre tanto proyectos locales como externos registrados en proyectos.json.
        val listados = Proyectos.listar(proyectsVieja).map { it.nombre }.sorted()
        assertEquals(listOf("Aventura", "Local"), listados)

        // Destino ya tenia su propio proyecto y su propio proyectos.json: la migracion fusiona ambos.
        proyecto(nueva, "Destino", "0.6.31")
        val proyectsNueva = nueva.resolve("FunshiEngine-DATA/Proyects")
        Proyectos.escribirRegistro(
            proyectsNueva,
            listOf(EntradaRegistroProyecto("Destino", proyectsNueva.resolve("Destino").toString())),
        )

        Migracion.migrar(vieja, nueva)
        val finales = Proyectos.listar(proyectsNueva)
        assertEquals(listOf("Aventura", "Destino", "Local"), finales.map { it.nombre }.sorted())
        val aventuraFinal = finales.first { it.nombre == "Aventura" }
        assertEquals(externo.toAbsolutePath().normalize(), aventuraFinal.carpeta.toAbsolutePath().normalize())
    }
}
