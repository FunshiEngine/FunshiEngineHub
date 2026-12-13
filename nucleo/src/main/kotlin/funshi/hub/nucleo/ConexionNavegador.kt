package funshi.hub.nucleo

import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Conecta la cuenta del Workshop como lo hace una app de escritorio
 * (RFC 8252 con PKCE S256): el Hub escucha en 127.0.0.1 en un puerto libre,
 * abre el navegador en la pagina de conectar, la persona inicia sesion y
 * confirma, y la web vuelve a `http://127.0.0.1:<puerto>/callback` con un
 * codigo de un solo uso que solo sirve junto con el verificador.
 */
object ConexionNavegador {
    data class Pkce(val verificador: String, val desafio: String)

    private val azar = SecureRandom()

    fun aleatorio(bytes: Int): String {
        val b = ByteArray(bytes).also { azar.nextBytes(it) }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    }

    fun pkce(verificador: String = aleatorio(32)): Pkce {
        val h = MessageDigest.getInstance("SHA-256").digest(verificador.toByteArray(Charsets.US_ASCII))
        return Pkce(verificador, Base64.getUrlEncoder().withoutPadding().encodeToString(h))
    }

    /**
     * Abre el navegador con [abrir], espera la vuelta y canjea el codigo.
     * Corta si pasa [espera] o si [cancelado] da true.
     */
    fun conectar(
        api: ApiWorkshop,
        equipo: String,
        abrir: (String) -> Unit,
        espera: Duration = Duration.ofMinutes(5),
        cancelado: () -> Boolean = { false },
    ): TokensWorkshop {
        val p = pkce()
        val estado = aleatorio(16)
        val vuelta = CompletableFuture<Map<String, String>>()
        val servidor = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        servidor.createContext("/callback") { ex ->
            val q = consulta(ex.requestURI.rawQuery)
            val propio = ex.requestMethod == "GET" && q["estado"] == estado
            val (codigo, html) = when {
                !propio -> 400 to pagina("Este enlace no es de este Funshi Hub", "Volvé al Hub y tocá Conectar cuenta de nuevo.")
                q.containsKey("error") -> 200 to pagina("No se conectó la cuenta", "Podés cerrar esta pestaña y volver al Funshi Hub.")
                else -> 200 to pagina("Listo, tu cuenta quedó conectada", "Podés cerrar esta pestaña y volver al Funshi Hub.")
            }
            val bytes = html.toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            ex.responseHeaders.add("Cache-Control", "no-store")
            ex.responseHeaders.add("Referrer-Policy", "no-referrer")
            ex.sendResponseHeaders(codigo, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
            if (propio) vuelta.complete(q)
        }
        servidor.start()
        try {
            abrir(api.urlConectar(servidor.address.port, estado, p.desafio, equipo))
            val limite = System.nanoTime() + espera.toNanos()
            var q: Map<String, String>? = null
            while (q == null) {
                if (cancelado()) throw InterruptedException("Se canceló la conexión")
                if (System.nanoTime() > limite) throw TimeoutException("No llegó la confirmación del navegador")
                q = try { vuelta.get(250, TimeUnit.MILLISECONDS) } catch (_: TimeoutException) { null }
            }
            q["error"]?.let { throw IOException(if (it == "cancelado") "Cancelaste la conexión en el navegador" else "La web no conectó la cuenta ($it)") }
            val codigo = q["codigo"]?.takeIf { it.isNotBlank() } ?: throw IOException("La web no mandó el código")
            return api.canjear(codigo, p.verificador)
        } finally {
            servidor.stop(0)
        }
    }

    private fun consulta(raw: String?): Map<String, String> =
        raw.orEmpty().split('&').filter { it.isNotEmpty() }.associate {
            val k = it.substringBefore('=')
            val v = it.substringAfter('=', "")
            URLDecoder.decode(k, Charsets.UTF_8) to URLDecoder.decode(v, Charsets.UTF_8)
        }

    private fun pagina(titulo: String, texto: String) = """
        <!doctype html><html lang="es"><head><meta charset="utf-8"><title>Funshi Hub</title>
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <style>body{font-family:system-ui,sans-serif;background:#111318;color:#e6e8ef;display:grid;place-items:center;min-height:100vh;margin:0}
        main{max-width:28rem;padding:2rem}h1{font-size:1.4rem}p{color:#a9adbb}</style></head>
        <body><main><h1>$titulo</h1><p>$texto</p></main></body></html>
    """.trimIndent()
}
