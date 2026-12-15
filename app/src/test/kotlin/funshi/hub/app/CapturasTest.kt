package funshi.hub.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.toComposeImageBitmap
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.estado.Seccion
import funshi.hub.app.tema.TemaHub
import funshi.hub.app.ui.DialogoInstalls
import funshi.hub.app.ui.InicioWorkshop
import funshi.hub.nucleo.AccesosDirectos
import funshi.hub.nucleo.AppCatalogo
import funshi.hub.nucleo.AppFijada
import funshi.hub.nucleo.Catalogo
import funshi.hub.nucleo.CatalogoCargado
import funshi.hub.nucleo.Fuente
import funshi.hub.nucleo.HubCatalogo
import funshi.hub.nucleo.InstalacionPrevia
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
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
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
        listOf("Plataformas 2D" to ("0.6.31" to "2026-12-11T18:40:00Z"), "Demo de luces" to ("0.6.4" to "2026-12-09T10:15:00Z"), "Prueba física" to ("0.6.31" to "2026-12-01T21:00:00Z"))
            .forEach { (nombre, datos) ->
                val dir = proyectos.resolve(nombre)
                Files.createDirectories(dir)
                val fnep = dir.resolve("$nombre.fnep")
                Files.writeString(fnep, """{"formato":"fnep","version":1,"nombre":"$nombre","motor":"${datos.first}"}""")
                Files.setLastModifiedTime(fnep, FileTime.from(Instant.parse(datos.second)))
            }

        // Mods de ejemplo: cada version tiene los suyos.
        val mods = rutas.version("0.6.31").mods
        fmod(mods, "Ana.Particulas", "Partículas avanzadas", "1.2.0", "particulas.so", 380_000,
            ""","autor":"Ana Ruiz","descripcion":"Emisores con colisiones, texturas animadas y presets listos para usar.","versionMotor":">=0.6.0"""")
        fmod(mods, "Funshi.Terreno", "Terreno procedural", "0.3.1", "terreno.so", 1_400_000,
            ""","autor":"FunshiEngine","descripcion":"Genera terrenos con ruido y pinta capas por altura.","dependencias":[{"id":"Ana.Ruido","versionMin":"1.0.0"}]""")
        fmod(mods, "Leo.Exportador", "Exportador glTF", "2.0.0", "exportador.dll", 640_000,
            ""","autor":"Leo","descripcion":"Exporta escenas a glTF 2.0 con materiales PBR."""")
        fmod(mods, "Leo.Sombras", "Sombras suaves", "1.0.0", "sombras.so", 210_000,
            ""","autor":"Leo","versionMotor":">=0.5.0 <0.6.0"""")
        val plataformas = rutas.version("0.6.31").proyectos.resolve("Plataformas 2D/Mods")
        fmod(plataformas, "Mara.Plataformas", "Plataformas móviles", "1.4.0", "plataformas.so", 260_000,
            ""","autor":"Mara","descripcion":"Plataformas con recorridos, esperas y pasajeros.","dependencias":[{"id":"Ana.Particulas","versionMin":"1.0.0"}]""")
        fmod(plataformas, "Leo.Exportador", "Exportador glTF", "2.1.0", "exportador.so", 650_000,
            ""","autor":"Leo","descripcion":"Exporta escenas a glTF 2.0 con materiales PBR."""")
        fmod(mods.resolve("Desactivados"), "Ana.Niebla", "Niebla volumétrica", "0.5.0", "niebla.so", 290_000,
            ""","autor":"Ana Ruiz","descripcion":"Niebla por capas con luz que la atraviesa."""")
        fmod(viejaDir.mods, "Mara.Camara", "Cámara cinemática", "0.9.0", "camara.so", 150_000,
            ""","autor":"Mara","descripcion":"Rieles y cortes de cámara para escenas."""")

        fun p(n: String) = mapOf("linux-x64" to Paquete("https://example.invalid/$n.tar.gz", sha), "windows-x64" to Paquete("https://example.invalid/$n.zip", sha))
        val catalogo = Catalogo(
            motores = listOf(
                MotorCatalogo(version = "0.6.32", fecha = "2026-12-12", notas = "Resaltado de selección y canvas por componente.", paquetes = p("m0632"), apps = mapOf("ai" to AppFijada("1.1.2"))),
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
            variableWorkshop = null, versionHub = "0.1.0", buscarPrevias = { emptyList() },
            accesos = AccesosDirectos.desactivado(rutas),
        )
        estado.ponerCatalogo(CatalogoCargado(catalogo, OrigenCatalogo.RED))
        val rss = javaClass.getResource("/sitio-rss.xml")!!.readText()
        estado.ponerSitio(SitioCargado(Rss.leer(rss), OrigenCatalogo.RED))
        return estado
    }

    private fun fmod(carpeta: Path, id: String, nombre: String, version: String, binario: String, bytes: Int, extra: String) {
        Files.createDirectories(carpeta)
        val manifiesto = """{"esquemaVersion":1,"id":"$id","nombre":"$nombre","version":"$version","tipo":"nativo","puntoEntrada":"$binario"$extra}"""
        val datos = ByteArray(bytes)
        ZipOutputStream(Files.newOutputStream(carpeta.resolve("$id.fmod"))).use { z ->
            z.putNextEntry(ZipEntry("ManifiestoMod.json"))
            z.write(manifiesto.toByteArray())
            z.closeEntry()
            // Guardado sin comprimir para que el tamaño del archivo sea creíble.
            z.putNextEntry(
                ZipEntry(binario).apply {
                    method = ZipEntry.STORED
                    size = bytes.toLong()
                    compressedSize = bytes.toLong()
                    crc = CRC32().apply { update(datos) }.value
                },
            )
            z.write(datos)
            z.closeEntry()
        }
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
        capturar("08-workshop", alto = 1180) { HubApp(estado) }
        capturar("09-workshop-soltando", alto = 980) { HubApp(estado, inicioWorkshop = InicioWorkshop(arrastrando = true)) }
        capturar("10-workshop-quitar") { HubApp(estado, inicioWorkshop = InicioWorkshop(quitar = estado.mods.first { it.manifiesto?.id == "Leo.Sombras" })) }
        estado.seccion = Seccion.COMMUNITY
        capturar("16-community") { HubApp(estado) }
        estado.seccion = Seccion.WORKSHOP
        estado.elegirMods(estado.proyectos.first { it.nombre == "Plataformas 2D" })
        capturar("13-workshop-proyecto") { HubApp(estado) }
        estado.elegirMods(estado.proyectos.first { it.nombre == "Demo de luces" })
        capturar("14-workshop-proyecto-sin-mods") { HubApp(estado) }
        estado.elegirMods(null)
        estado.alternarMod(estado.mods.first { it.manifiesto?.id == "Ana.Particulas" })
        capturar("15-workshop-desactivado", alto = 1180) { HubApp(estado) }
        estado.alternarMod(estado.mods.first { it.manifiesto?.id == "Ana.Particulas" })
        estado.activar("0.6.4")
        capturar("11-workshop-otra-version") { HubApp(estado) }
        estado.activar("local")
        capturar("12-workshop-sin-mods") { HubApp(estado) }
    }

    @Test
    fun sinVersiones() {
        val rutas = RutasHub(Files.createTempDirectory("hub-vacio"))
        val estado = EstadoHub(
            rutas, CoroutineScope(Dispatchers.Unconfined), Plataforma.LINUX_X64,
            Fuente { error("sin red") }, buscarJdk = { null }, io = Dispatchers.Unconfined,
            variableWorkshop = null, versionHub = "0.1.0", buscarPrevias = { emptyList() },
            accesos = AccesosDirectos.desactivado(rutas),
        )
        estado.ponerCatalogo(CatalogoCargado(null, OrigenCatalogo.NINGUNO, "sin red"))
        capturar("00-sin-versiones") { HubApp(estado) }
        estado.seccion = Seccion.INSTALLS
        capturar("00-installs-sin-catalogo") { HubApp(estado) }
        estado.ponerSitio(SitioCargado(emptyList(), OrigenCatalogo.NINGUNO, "sin red"))
        estado.seccion = Seccion.LEARN
        capturar("00-learn-sin-red") { HubApp(estado) }
    }

    /** Main como instalador: instalar con un boton, importar lo del instalador viejo y actualizar. */
    @Test
    fun ecosistema() {
        val sha = "0".repeat(64)
        fun p(n: String) = mapOf("linux-x64" to Paquete("https://example.invalid/$n.tar.gz", sha))
        val catalogo = Catalogo(
            motores = listOf(
                MotorCatalogo(version = "0.7.0-beta", canal = "beta", paquetes = p("m070")),
                MotorCatalogo(version = "0.6.32", paquetes = p("m0632"), apps = mapOf("ai" to AppFijada("1.2.0"), "mcp" to AppFijada("0.1.1"), "cli" to AppFijada("0.6.2"))),
            ),
            apps = mapOf(
                "ai" to listOf(AppCatalogo("1.2.0", paquetes = p("ai120"))),
                "mcp" to listOf(AppCatalogo("0.1.1", paquetes = p("mcp011"))),
                "cli" to listOf(AppCatalogo("0.6.2", paquetes = p("cli062"))),
            ),
            hub = HubCatalogo("0.2.0", "https://example.invalid/hub", mapOf("linux-x64" to "https://example.invalid/FunshiHub-0.2.0-linux-x64.deb")),
        )
        val casa = Files.createTempDirectory("casa")
        val previa = InstalacionPrevia(casa.resolve("Desktop/FunshiEngineGL"), "0.6.31", casa.resolve(".local/share/FunshiEngine"))

        fun estado(raiz: Path, previas: List<InstalacionPrevia>): EstadoHub {
            val rutas = RutasHub(raiz)
            return EstadoHub(
                rutas, CoroutineScope(Dispatchers.Unconfined), Plataforma.LINUX_X64,
                Fuente { error("sin red") }, buscarJdk = { Path.of("/usr/lib/jvm/temurin-17-jdk") }, io = Dispatchers.Unconfined,
                variableWorkshop = null, versionHub = "0.1.0", buscarPrevias = { previas },
                accesos = AccesosDirectos.desactivado(rutas),
            ).also { it.ponerCatalogo(CatalogoCargado(catalogo, OrigenCatalogo.RED)) }
        }

        val vacio = estado(Files.createTempDirectory("hub-nuevo"), emptyList())
        assertEquals("0.6.32", vacio.motorRecomendado?.version)
        capturar("17-main-instalar") { HubApp(vacio) }
        capturar("18-main-importar") { HubApp(estado(Files.createTempDirectory("hub-previa"), listOf(previa))) }

        val raiz = Files.createTempDirectory("hub-viejo")
        val rutas = RutasHub(raiz)
        val v = VersionInstalada(id = "0.6.31", motor = PiezaInstalada("0.6.31", sha), apps = mapOf("ai" to PiezaInstalada("1.2.0", sha)))
        Versiones(rutas).guardar(v)
        Instalador(rutas, Fuente { error("sin red") }, Plataforma.LINUX_X64).prepararHome(rutas.version(v.id), v)
        Versiones(rutas).activar(v.id)
        val conVersion = estado(raiz, emptyList())
        assertEquals("0.6.32", conVersion.motorNuevo?.motor?.version)
        assertEquals("0.2.0", conVersion.hubNuevo?.version)
        capturar("19-main-actualizar") { HubApp(conVersion) }
    }

    /** Imagen de ejemplo para miniaturas y capturas: un degradado con formas. */
    private fun imagen(a: Int, b: Int, semilla: Int): androidx.compose.ui.graphics.ImageBitmap {
        val sup = org.jetbrains.skia.Surface.makeRasterN32Premul(640, 360)
        val c = sup.canvas
        val banda = org.jetbrains.skia.Paint()
        for (i in 0 until 64) {
            val t = i / 63f
            fun mezcla(desp: Int) = (((a shr desp) and 0xFF) * (1 - t) + ((b shr desp) and 0xFF) * t).toInt()
            banda.color = org.jetbrains.skia.Color.makeRGB(mezcla(16), mezcla(8), mezcla(0))
            c.drawRect(org.jetbrains.skia.Rect.makeXYWH(i * 10f, 0f, 11f, 360f), banda)
        }
        val r = java.util.Random(semilla.toLong())
        val p = org.jetbrains.skia.Paint().apply { isAntiAlias = true }
        repeat(14) {
            p.color = org.jetbrains.skia.Color.makeARGB(40 + r.nextInt(90), 255, 255, 255)
            c.drawCircle(r.nextFloat() * 640f, r.nextFloat() * 360f, 8f + r.nextFloat() * 60f, p)
        }
        p.color = org.jetbrains.skia.Color.makeARGB(110, 0, 0, 0)
        c.drawRect(org.jetbrains.skia.Rect.makeXYWH(0f, 280f, 640f, 80f), p)
        return sup.makeImageSnapshot().toComposeImageBitmap()
    }

    @Test
    fun explorar() {
        val estado = hubDeEjemplo()
        val web = estado.web
        web.base = "https://workshop.funshiengine.example"
        web.usuario = funshi.hub.nucleo.UsuarioWorkshop("u1", "Ivan", urlPerfil = "https://workshop.funshiengine.example/u/ivan")
        val creador = { n: String -> funshi.hub.nucleo.CreadorWorkshop(n) }
        fun ver(id: String, v: String, rango: String = ">=0.6.0", plataformas: List<String> = listOf("linux", "windows")) =
            funshi.hub.nucleo.VersionWorkshop("v-$id-$v", v, rango, plataformas, codigoNativo = true, modId = id, licencia = "MIT", tamano = 420_000, creada = "2026-12-11T10:00:00Z")
        val url = { n: String -> "https://workshop.funshiengine.example/capturas/$n.png" }
        val items = listOf(
            funshi.hub.nucleo.ItemWorkshop("agua-estilizada", "mod", "Agua estilizada", "Superficies de agua con espuma en los bordes, reflejos y olas por viento.",
                creador("Mara"), descargas = 2310, miniaturaUrl = url("agua"), ultima = ver("Mara.Agua", "1.0.2")),
            funshi.hub.nucleo.ItemWorkshop("particulas-avanzadas", "mod", "Partículas avanzadas", "Emisores con colisiones, texturas animadas y presets listos para usar.",
                creador("Ana Ruiz"), descargas = 4812, miniaturaUrl = url("particulas"), ultima = ver("Ana.Particulas", "1.3.0")),
            funshi.hub.nucleo.ItemWorkshop("exportador-gltf", "mod", "Exportador glTF", "Exporta escenas a glTF 2.0 con materiales PBR.",
                creador("Leo"), descargas = 1975, miniaturaUrl = url("exportador"), ultima = ver("Leo.Exportador", "2.0.0")),
            funshi.hub.nucleo.ItemWorkshop("niebla-volumetrica", "mod", "Niebla volumétrica", "Niebla por capas con luz que la atraviesa.",
                creador("Ana Ruiz"), descargas = 1204, miniaturaUrl = url("niebla"), ultima = ver("Ana.Niebla", "0.5.0")),
            funshi.hub.nucleo.ItemWorkshop("linterna-rtx", "mod", "Linterna con trazado de rayos", "Linterna con sombras por trazado de rayos en placas compatibles.",
                creador("Tomás"), descargas = 388, miniaturaUrl = url("linterna"), ultima = ver("Tomas.Linterna", "0.2.0", plataformas = listOf("windows"))),
            funshi.hub.nucleo.ItemWorkshop("rocas-del-desierto", "assets", "Rocas del desierto", "32 rocas con texturas 2K y colisiones simples.",
                creador("Estudio Duna"), descargas = 3120, miniaturaUrl = url("rocas")),
        )
        val colores = mapOf(
            "agua" to (0xFF3A1452.toInt() to 0xFFE58BD6.toInt()),
            "particulas" to (0xFF5B1A6E.toInt() to 0xFFF08A3C.toInt()),
            "exportador" to (0xFF2A2133.toInt() to 0xFF8C7A9C.toInt()),
            "niebla" to (0xFF3B3047.toInt() to 0xFFE6D6EF.toInt()),
            "linterna" to (0xFF1E1424.toInt() to 0xFFEAB308.toInt()),
            "rocas" to (0xFF7C4A1E.toInt() to 0xFFE7B871.toInt()),
            "agua-2" to (0xFF4A1238.toInt() to 0xFFFF9EC7.toInt()),
            "agua-3" to (0xFF2E1A5E.toInt() to 0xFFB79CF5.toInt()),
        )
        colores.entries.forEachIndexed { i, (n, c) -> web.imagenes[url(n)] = imagen(c.first, c.second, i) }
        web.pagina = funshi.hub.nucleo.PaginaWorkshop(items, 1, 38)
        // Ana.Niebla esta desactivado en la version de ejemplo: lo marca asi.
        estado.seccion = Seccion.WORKSHOP
        web.pestana = funshi.hub.app.estado.PestanaWorkshop.EXPLORAR
        web.tipo = funshi.hub.app.estado.TipoWorkshop.TODOS

        capturar("17-explorar", alto = 1340) { HubApp(estado) }
        capturar("18-cuenta-menu") { HubApp(estado, inicioWorkshop = InicioWorkshop(menuCuenta = true)) }
        capturar("19-explorar-instalar") { HubApp(estado, inicioWorkshop = InicioWorkshop(instalar = items[0] to items[0].ultima!!)) }
        web.instalando = "agua-estilizada" to 0.45f
        capturar("20-explorar-instalando") { HubApp(estado) }
        web.instalando = null

        web.ficha = funshi.hub.nucleo.FichaWorkshop(
            "agua-estilizada", "mod", "Agua estilizada", items[0].resumen, creador("Mara"), descargas = 2310, miniaturaUrl = url("agua"),
            ultima = items[0].ultima,
            descripcion = "Superficies de agua con espuma en los bordes, reflejos de la escena y olas que siguen al viento. Trae tres materiales listos (lago, río y mar) y un componente para ajustar la altura de las olas desde el inspector.",
            etiquetas = listOf("agua", "materiales", "efectos"),
            capturas = listOf("agua", "agua-2", "agua-3").map { funshi.hub.nucleo.CapturaWorkshop(url(it), 1280, 720) },
            versiones = listOf(
                items[0].ultima!!.copy(notas = "Corrige la espuma en orillas con pendiente."),
                ver("Mara.Agua", "1.0.0").copy(creada = "2026-11-20T10:00:00Z", notas = "Primera versión."),
            ),
        )
        capturar("21-explorar-ficha", alto = 1380) { HubApp(estado) }
        web.ficha = null

        web.usuario = null
        capturar("22-explorar-sin-cuenta", alto = 1240) { HubApp(estado) }
        web.conectando = true
        capturar("23-conectando") { HubApp(estado) }
        web.conectando = false
        web.base = null
        capturar("24-explorar-sin-direccion") { HubApp(estado) }
    }

    @Test
    fun responsiva() {
        val estado = hubDeEjemplo()
        estado.seccion = Seccion.MAIN
        capturar("25-main-1920", ancho = 1920, alto = 1040) { HubApp(estado) }
        capturar("26-main-720", ancho = 720, alto = 760) { HubApp(estado) }
        estado.seccion = Seccion.WEB
        capturar("27-web-1920", ancho = 1920, alto = 1040) { HubApp(estado) }
        capturar("28-web-720", ancho = 720, alto = 900) { HubApp(estado) }
        estado.seccion = Seccion.LEARN
        capturar("29-learn-1920", ancho = 1920, alto = 1040) { HubApp(estado) }
        estado.seccion = Seccion.INSTALLS
        capturar("30-installs-1920", ancho = 1920, alto = 1040) { HubApp(estado) }
        capturar("31-installs-720", ancho = 720, alto = 820) { HubApp(estado) }
    }
}
