package funshi.hub.nucleo

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** Un Workshop falso con el contrato de `/api/v1` que acordamos con la web. */
class WorkshopFalso {
    val servidor: HttpServer = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    val base get() = "http://127.0.0.1:${servidor.address.port}"
    val archivos = mutableMapOf<String, ByteArray>()
    var accesoValido = "acceso-1"
    var renovarValido = "renovar-1"
    var codigoValido = "codigo-1"
    var desafioRecibido: String? = null
    val pedidos = mutableListOf<String>()
    var mandarOtroArchivo: ByteArray? = null

    init {
        servidor.createContext("/") { ex -> runCatching { atender(ex) }.onFailure { responder(ex, 500, """{"error":"interno"}""") } }
        servidor.start()
    }

    fun parar() = servidor.stop(0)

    private fun atender(ex: HttpExchange) {
        val ruta = ex.requestURI.path
        pedidos += "${ex.requestMethod} $ruta"
        val cuerpo = ex.requestBody.readAllBytes().toString(Charsets.UTF_8)
        val token = ex.requestHeaders.getFirst("Authorization")?.removePrefix("Bearer ")
        when {
            ruta == "/api/v1/catalogo" -> responder(ex, 200, """{"items":[$ITEM],"pagina":1,"total":1}""")
            ruta == "/api/v1/publicaciones/particulas" -> responder(ex, 200, FICHA)
            ruta.startsWith("/api/v1/publicaciones/") -> responder(ex, 404, """{"error":"no","mensaje":"No está"}""")
            ruta == "/api/v1/hub/token" -> {
                val ok = (cuerpo.contains("\"codigo\":\"$codigoValido\"") && cuerpo.contains("\"verificador\"")) ||
                    cuerpo.contains("\"renovar\":\"$renovarValido\"")
                if (!ok) return responder(ex, 400, """{"error":"invalido","mensaje":"Código vencido"}""")
                accesoValido = "acceso-" + (accesoValido.removePrefix("acceso-").toInt() + 1)
                renovarValido = "renovar-" + (renovarValido.removePrefix("renovar-").toInt() + 1)
                responder(ex, 200, """{"acceso":"$accesoValido","renovar":"$renovarValido","expira_en":900,"usuario":{"id":"u1","nombre":"Ivan"}}""")
            }
            ruta == "/api/v1/hub/salir" -> responder(ex, 204, "")
            token != accesoValido -> responder(ex, 401, """{"error":"token","mensaje":"Token vencido"}""")
            ruta == "/api/v1/yo" -> responder(ex, 200, """{"id":"u1","nombre":"Ivan","url_perfil":"$base/u/ivan"}""")
            ruta == "/api/v1/descargas" -> {
                val b = archivos.getValue("Ana.Particulas.fmod")
                responder(ex, 200, """{"url":"$base/r2/Ana.Particulas.fmod","sha256":"${sha(b)}","tamano":${b.size},"nombre":"Ana.Particulas.fmod"}""")
            }
            else -> responder(ex, 404, """{"error":"no","mensaje":"No está"}""")
        }
    }

    fun r2() = servidor.createContext("/r2/") { ex ->
        val b = mandarOtroArchivo ?: archivos.getValue(ex.requestURI.path.substringAfterLast('/'))
        ex.sendResponseHeaders(200, b.size.toLong()); ex.responseBody.use { it.write(b) }
    }

    private fun responder(ex: HttpExchange, codigo: Int, cuerpo: String) {
        val b = cuerpo.toByteArray()
        ex.responseHeaders.add("Content-Type", "application/json")
        ex.sendResponseHeaders(codigo, if (b.isEmpty()) -1 else b.size.toLong())
        ex.responseBody.use { it.write(b) }
    }

    companion object {
        const val VERSION = """{"id":"9d2f","version":"1.2.0","rango_motor":">=0.6.0","plataformas":["linux","windows"],"codigo_nativo":true,"mod_id":"Ana.Particulas"}"""
        const val ITEM = """{"slug":"particulas","tipo":"mod","titulo":"Partículas","resumen":"Humo y chispas","creador":{"nombre":"Ana"},"precio_centavos":0,"moneda":"ARS","descargas":1520,"ultima":$VERSION,"campo_nuevo":true}"""
        const val FICHA = """{"slug":"particulas","tipo":"mod","titulo":"Partículas","creador":{"nombre":"Ana"},"descripcion":"Texto","etiquetas":["efectos"],"capturas":[{"url":"https://x/1.png","ancho":1280,"alto":720}],"ultima":$VERSION,"versiones":[$VERSION]}"""
    }
}

class WorkshopTest {
    @TempDir
    lateinit var tmp: Path
    private val falso = WorkshopFalso().also { it.r2() }

    @AfterTest
    fun cerrar() = falso.parar()

    private fun fmod(id: String = "Ana.Particulas", version: String = "1.2.0"): ByteArray = zip(
        mapOf(
            ManifiestoMod.ARCHIVO to """{"esquemaVersion":1,"id":"$id","nombre":"Partículas","version":"$version","tipo":"nativo","puntoEntrada":"particulas.so"}""",
            "particulas.so" to "binario",
            "particulas.dll" to "binario",
        ),
    )

    @Test
    fun direccionSoloHttpsOLocal() {
        assertEquals("https://workshop.funshi.dev", DireccionWorkshop.normalizar("https://workshop.funshi.dev/"))
        assertEquals("http://localhost:4321", DireccionWorkshop.normalizar("http://localhost:4321"))
        assertFailsWith<IllegalArgumentException> { DireccionWorkshop.normalizar("http://workshop.funshi.dev") }
        assertFailsWith<IllegalArgumentException> { DireccionWorkshop.normalizar("workshop.funshi.dev") }
        assertFailsWith<IllegalArgumentException> { DireccionWorkshop.normalizar("https://w.dev/?x=1") }
    }

    @Test
    fun pkceComoElEstandar() {
        // Calculado aparte con hashlib + base64 url sin relleno.
        assertEquals("sr3sVDx4bZb0WRQ6awzbv-Fq7-2Ip0Hqr28pOnzKjWY", ConexionNavegador.pkce("dBjftJeZ4CVP-mJ92K9rLJXVc8OtTJDmMnN9lQnlnWzA").desafio)
        val v = ConexionNavegador.aleatorio(32)
        assertEquals(43, v.length)
        assertTrue(Regex("^[A-Za-z0-9_-]+$").matches(v))
    }

    @Test
    fun catalogoYFicha() {
        val api = ApiWorkshop(falso.base)
        val p = api.catalogo(busqueda = "humo", motor = "0.6.31")
        assertEquals(1, p.total)
        val i = p.items.single()
        assertTrue(i.esMod && i.esGratis)
        assertEquals("Ana.Particulas", i.ultima?.modId)
        val f = api.ficha("particulas")
        assertEquals(1, f.capturas.size)
        assertEquals("1.2.0", f.versiones.single().version)
        val e = assertFailsWith<ErrorWorkshop> { api.ficha("otra") }
        assertEquals(404, e.codigo)
        assertEquals("No está", e.message)
    }

    @Test
    fun conectarPorNavegadorYRenovar() {
        val api = ApiWorkshop(falso.base)
        val abierta = AtomicReference<String>()
        // El "navegador": lee la pagina de conectar y vuelve al callback con el codigo.
        val t = ConexionNavegador.conectar(api, "Mi PC", abrir = { url ->
            abierta.set(url)
            val q = URI(url).rawQuery.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
            falso.desafioRecibido = q["desafio"]
            thread {
                val c = URI("http://127.0.0.1:${q["puerto"]}/callback?codigo=${falso.codigoValido}&estado=${q["estado"]}")
                    .toURL().openConnection() as HttpURLConnection
                c.inputStream.use { it.readAllBytes() }
            }
        }, espera = Duration.ofSeconds(10))
        assertTrue(abierta.get().startsWith("${falso.base}/hub/conectar?puerto="))
        assertTrue(abierta.get().contains("metodo=S256"))
        assertEquals("Ivan", t.usuario.nombre)

        var ahora = Instant.parse("2026-12-13T12:00:00Z")
        val cuenta = CuentaWorkshop(tmp.resolve("cuenta-workshop.json")) { ahora }
        cuenta.guardar(api.base, t)
        assertEquals("Ivan", cuenta.conToken(api) { api.yo(it) }.nombre)
        assertFalse(Files.readString(tmp.resolve("cuenta-workshop.json")).contains(t.acceso), "el acceso no se guarda en disco")

        // Vencido: renueva solo, y el renovar viejo deja de servir (rota).
        ahora = ahora.plusSeconds(1000)
        assertEquals("Ivan", cuenta.conToken(api) { api.yo(it) }.nombre)
        assertTrue(falso.pedidos.count { it == "POST /api/v1/hub/token" } >= 2)

        // Otra apertura del Hub lee la cuenta del archivo.
        val otra = CuentaWorkshop(tmp.resolve("cuenta-workshop.json")) { ahora }
        assertEquals("Ivan", otra.usuario?.nombre)
        assertEquals("Ivan", otra.conToken(api) { api.yo(it) }.nombre)

        // Si la web revoca la conexion, se borra la cuenta y se pide conectar de nuevo.
        falso.renovarValido = "renovar-99"
        val vieja = CuentaWorkshop(tmp.resolve("cuenta-workshop.json")) { ahora }
        assertFailsWith<SesionVencida> { vieja.conToken(api) { api.yo(it) } }
        assertNull(vieja.usuario)
        assertFalse(Files.exists(tmp.resolve("cuenta-workshop.json")))
    }

    @Test
    fun callbackAjenoNoCuenta() {
        val api = ApiWorkshop(falso.base)
        assertFailsWith<java.util.concurrent.TimeoutException> {
            ConexionNavegador.conectar(api, "Mi PC", abrir = { url ->
                val puerto = Regex("puerto=(\\d+)").find(url)!!.groupValues[1]
                thread {
                    val c = URI("http://127.0.0.1:$puerto/callback?codigo=robado&estado=otro").toURL().openConnection() as HttpURLConnection
                    assertEquals(400, c.responseCode)
                }
            }, espera = Duration.ofMillis(1500))
        }
    }

    private fun cuentaConectada(api: ApiWorkshop): CuentaWorkshop {
        val c = CuentaWorkshop(tmp.resolve("cuenta.json"))
        c.guardar(api.base, api.canjear(falso.codigoValido, "v"))
        return c
    }

    @Test
    fun instalarDesdeElWorkshop() {
        val api = ApiWorkshop(falso.base)
        val cuenta = cuentaConectada(api)
        falso.archivos["Ana.Particulas.fmod"] = fmod()
        val v = api.ficha("particulas").versiones.single()
        val mods = tmp.resolve("Mods")
        val r = InstalarWorkshop.instalar(api, cuenta, v, mods, tmp.resolve("temporal"))
        assertEquals("Ana.Particulas", r.manifiesto.id)
        assertTrue(Files.isRegularFile(mods.resolve("Ana.Particulas.fmod")))
        assertEquals(0, Files.list(tmp.resolve("temporal")).use { it.count() }, "no quedan temporales")

        val instalados = Mods.listar(mods, "0.6.31", Plataforma.LINUX_X64)
        assertEquals(EstadoEnCarpeta.INSTALADO, CompatibilidadWorkshop.estado("Ana.Particulas", "1.2.0", instalados))
        assertEquals(EstadoEnCarpeta.ACTUALIZABLE, CompatibilidadWorkshop.estado("Ana.Particulas", "1.3.0", instalados))
        assertEquals(EstadoEnCarpeta.NO_ESTA, CompatibilidadWorkshop.estado("Leo.Otro", "1.0.0", instalados))
    }

    @Test
    fun instalarRechazaLoQueNoCoincide() {
        val api = ApiWorkshop(falso.base)
        val cuenta = cuentaConectada(api)
        val v = api.ficha("particulas").versiones.single()
        val mods = tmp.resolve("Mods")

        // El archivo trae otro mod que la publicacion.
        falso.archivos["Ana.Particulas.fmod"] = fmod(id = "Leo.Intruso")
        assertFailsWith<ErrorDeVerificacion> { InstalarWorkshop.instalar(api, cuenta, v.copy(sha256 = null), mods, tmp.resolve("t")) }

        // El servidor de archivos entrega otra cosa que la que firmo la API.
        falso.archivos["Ana.Particulas.fmod"] = fmod()
        falso.mandarOtroArchivo = fmod(version = "9.9.9")
        assertFailsWith<ErrorDeVerificacion> { InstalarWorkshop.instalar(api, cuenta, v, mods, tmp.resolve("t")) }
        assertFalse(Files.exists(mods.resolve("Ana.Particulas.fmod")))
    }

    @Test
    fun compatibilidad() {
        val v = VersionWorkshop("1", "1.0.0", rangoMotor = ">=0.5.0 <0.6.0", plataformas = listOf("windows"), codigoNativo = true)
        assertEquals("Es para el motor desde 0.5.0 hasta antes de 0.6.0", CompatibilidadWorkshop.motivo(v, "0.6.31", Plataforma.LINUX_X64))
        assertEquals("No está para Linux", CompatibilidadWorkshop.motivo(v, "0.5.2", Plataforma.LINUX_X64))
        assertNull(CompatibilidadWorkshop.motivo(v, "0.5.2", Plataforma.WINDOWS_X64))
    }
}
