package funshi.hub.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.estado.Seccion
import funshi.hub.app.tema.TemaHub
import funshi.hub.app.ui.DialogoInstalls
import funshi.hub.nucleo.AppCatalogo
import funshi.hub.nucleo.AppFijada
import funshi.hub.nucleo.Catalogo
import funshi.hub.nucleo.CatalogoCargado
import funshi.hub.nucleo.Fuente
import funshi.hub.nucleo.Instalador
import funshi.hub.nucleo.MigracionHecha
import funshi.hub.nucleo.MotorCatalogo
import funshi.hub.nucleo.OrigenCatalogo
import funshi.hub.nucleo.Paquete
import funshi.hub.nucleo.PiezaInstalada
import funshi.hub.nucleo.Plataforma
import funshi.hub.nucleo.Rss
import funshi.hub.nucleo.RutasHub
import funshi.hub.nucleo.SitioCargado
import funshi.hub.nucleo.VersionInstalada
import funshi.hub.nucleo.Versiones
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Dibuja las pantallas con datos de ejemplo y las guarda como PNG en
 * app/build/capturas. Sirve para revisar la interfaz sin abrir la app.
 */
class CapturasTest {
    private val salida: Path = Path.of(System.getProperty("funshi.capturas") ?: "build/capturas")

    private fun hubDeEjemplo(): EstadoHub {
        val raiz = Files.createTempDirectory("hub-capturas")
        val rutas = RutasHub(raiz)
        val vs = Versiones(rutas)
        val sha = "0".repeat(64)
        fun pieza(v: String) = PiezaInstalada(v, sha)
        val nueva = VersionInstalada(
            id = "0.6.31", nombre = "0.6.31", motor = pieza("0.6.31"),
            apps = mapOf("ai" to pieza("1.1.1"), "mcp" to pieza("0.1.1")),
            instalada = "2026-12-10T15:20:00Z",
            migraciones = listOf(MigracionHecha("0.6.4", "2026-12-10T15:22:00Z")),
        )
        val vieja = VersionInstalada(
            id = "0.6.4", nombre = "Estable del curso", motor = pieza("0.6.4"),
            apps = mapOf("ai" to pieza("1.0.0")), instalada = "2026-09-02T11:00:00Z",
        )
        val propia = VersionInstalada(id = "local", nombre = "Mi build", motor = PiezaInstalada("0.6.32"), origen = "local", instalada = "2026-12-11T20:05:00Z")
        val inst = Instalador(rutas, Fuente { error("sin red") }, Plataforma.LINUX_X64)
        for (v in listOf(nueva, vieja, propia)) {
            vs.guardar(v)
            inst.prepararHome(rutas.version(v.id), v)
            // Ejecutables de mentira para que las apps figuren como instaladas.
            val c = rutas.version(v.id)
            for ((clave, _) in v.apps) {
                val h = funshi.hub.nucleo.Herramienta.desdeClave(clave)!!
                val exe = h.ejecutableEn(c, Plataforma.LINUX_X64)
                Files.createDirectories(exe.parent)
                Files.writeString(exe, "")
            }
        }
        vs.activar("0.6.31")
        // Datos en la version vieja, para que el dialogo de traer datos tenga algo que mostrar.
        val viejaDir = rutas.version("0.6.4")
        Files.createDirectories(viejaDir.proyectos.resolve("Juego del curso"))
        Files.writeString(viejaDir.proyectos.resolve("Juego del curso/Juego del curso.fnep"), "x".repeat(180_000))
        Files.createDirectories(viejaDir.mods)
        Files.writeString(viejaDir.mods.resolve("particulas.json"), "x".repeat(12_000))
        val proyectos = rutas.version("0.6.31").proyectos
        listOf("Plataformas 2D" to ("0.6.31" to "2026-12-11T18:40:00Z"), "Demo de luces" to ("0.6.4" to "2026-12-09T10:15:00Z"), "Prueba fisica" to ("0.6.31" to "2026-12-01T21:00:00Z"))
            .forEach { (nombre, datos) ->
                val dir = proyectos.resolve(nombre)
                Files.createDirectories(dir)
                val fnep = dir.resolve("$nombre.fnep")
                Files.writeString(fnep, """{"formato":"fnep","version":1,"nombre":"$nombre","motor":"${datos.first}"}""")
                Files.setLastModifiedTime(fnep, FileTime.from(Instant.parse(datos.second)))
            }

        fun p(n: String) = mapOf("linux-x64" to Paquete("https://example.invalid/$n.tar.gz", sha), "windows-x64" to Paquete("https://example.invalid/$n.zip", sha))
        val catalogo = Catalogo(
            motores = listOf(
                MotorCatalogo(version = "0.6.32", fecha = "2026-12-12", notas = "Resaltado de seleccion y canvas por componente.", paquetes = p("m0632"), apps = mapOf("ai" to AppFijada("1.1.2"))),
                MotorCatalogo(version = "0.6.31", paquetes = p("m0631"), apps = mapOf("ai" to AppFijada("1.1.2"))),
                MotorCatalogo(version = "0.6.4", paquetes = p("m064"), apps = mapOf("ai" to AppFijada("1.0.0"))),
            ),
            apps = mapOf(
                "ai" to listOf(AppCatalogo("1.0.0", paquetes = p("ai100")), AppCatalogo("1.1.2", paquetes = p("ai112"))),
                "mcp" to listOf(AppCatalogo("0.1.1", paquetes = p("mcp011"))),
                "cli" to listOf(AppCatalogo("0.6.2", paquetes = p("cli062"))),
                "assets" to listOf(AppCatalogo("0.2.0", paquetes = p("assets020"))),
            ),
        )
        val estado = EstadoHub(
            rutas, CoroutineScope(Dispatchers.Unconfined), Plataforma.LINUX_X64,
            Fuente { error("sin red") }, buscarJdk = { Path.of("/usr/lib/jvm/temurin-17-jdk") }, io = Dispatchers.Unconfined,
        )
        estado.ponerCatalogo(CatalogoCargado(catalogo, OrigenCatalogo.RED))
        val rss = javaClass.getResource("/sitio-rss.xml")!!.readText()
        estado.ponerSitio(SitioCargado(Rss.leer(rss), OrigenCatalogo.RED))
        return estado
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun capturar(nombre: String, ancho: Int = 1240, alto: Int = 800, contenido: @Composable () -> Unit) {
        val escena = ImageComposeScene(ancho, alto, Density(1f)) { TemaHub { contenido() } }
        try {
            escena.render(0)
            val imagen = escena.render(500_000_000)
            val png = imagen.encodeToData(EncodedImageFormat.PNG)!!.bytes
            Files.createDirectories(salida)
            Files.write(salida.resolve("$nombre.png"), png)
            assertTrue(png.size > 1000)
        } finally {
            escena.close()
        }
    }

    @Test
    fun pantallas() {
        val estado = hubDeEjemplo()
        capturar("01-main") { HubApp(estado) }
        estado.seccion = Seccion.INSTALLS
        capturar("02-installs") { HubApp(estado) }
        capturar("03-agregar-version") { HubApp(estado, DialogoInstalls.Agregar) }
        capturar("04-apps-de-una-version") { HubApp(estado, DialogoInstalls.Apps("0.6.31")) }
        capturar("05-traer-datos") { HubApp(estado, DialogoInstalls.Migrar("0.6.31")) }
        estado.seccion = Seccion.LEARN
        capturar("06-learn") { HubApp(estado) }
        estado.seccion = Seccion.WEB
        capturar("07-web") { HubApp(estado) }
        estado.seccion = Seccion.WORKSHOP
        capturar("08-workshop") { HubApp(estado) }
    }

    @Test
    fun sinVersiones() {
        val estado = EstadoHub(
            RutasHub(Files.createTempDirectory("hub-vacio")), CoroutineScope(Dispatchers.Unconfined), Plataforma.LINUX_X64,
            Fuente { error("sin red") }, buscarJdk = { null }, io = Dispatchers.Unconfined,
        )
        estado.ponerCatalogo(CatalogoCargado(null, OrigenCatalogo.NINGUNO, "sin red"))
        capturar("00-sin-versiones") { HubApp(estado) }
        estado.seccion = Seccion.INSTALLS
        capturar("00-installs-sin-catalogo") { HubApp(estado) }
        estado.ponerSitio(SitioCargado(emptyList(), OrigenCatalogo.NINGUNO, "sin red"))
        estado.seccion = Seccion.LEARN
        capturar("00-learn-sin-red") { HubApp(estado) }
    }
}
