package funshi.hub.nucleo

import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Duration

/** De donde salen los bytes de una URL. En las pruebas se reemplaza por archivos locales. */
fun interface Fuente {
    /** Abre la URL. Devuelve el flujo y el largo si se conoce (-1 si no). */
    fun abrir(url: String): Pair<InputStream, Long>
}

/** Fuente HTTPS real. Sigue redirecciones (las descargas de GitHub pasan por una). */
class FuenteHttp(
    private val cliente: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(20))
        .build(),
) : Fuente {
    override fun abrir(url: String): Pair<InputStream, Long> {
        require(url.startsWith("https://")) { "Solo se descarga por https: $url" }
        val pedido = HttpRequest.newBuilder(URI.create(url))
            .header("User-Agent", "FunshiHub")
            .GET().build()
        val respuesta = cliente.send(pedido, HttpResponse.BodyHandlers.ofInputStream())
        if (respuesta.statusCode() !in 200..299) {
            respuesta.body().close()
            throw IOException("La descarga respondio ${respuesta.statusCode()}: $url")
        }
        val largo = respuesta.headers().firstValueAsLong("Content-Length").orElse(-1)
        return respuesta.body() to largo
    }
}

class ErrorDeVerificacion(mensaje: String) : IOException(mensaje)

/** Progreso de una descarga: bytes recibidos y total (-1 si no se sabe). */
fun interface Progreso {
    fun avanzo(recibidos: Long, total: Long)
}

object Descargas {
    fun sha256(archivo: Path): String {
        val md = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(archivo).use { entrada ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val n = entrada.read(buffer)
                if (n < 0) break
                md.update(buffer, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Baja `url` a `destino` pasando por `destino.part` y comprueba el sha256
     * antes de dejar el archivo en su lugar. Si `destino` ya existe con el
     * hash correcto no se baja de nuevo.
     */
    fun bajar(
        fuente: Fuente,
        url: String,
        sha256Esperado: String,
        destino: Path,
        progreso: Progreso = Progreso { _, _ -> },
        cancelado: () -> Boolean = { false },
    ): Path {
        val esperado = sha256Esperado.lowercase()
        if (Files.isRegularFile(destino) && sha256(destino) == esperado) return destino
        Files.createDirectories(destino.toAbsolutePath().parent)
        val parcial = destino.resolveSibling(destino.fileName.toString() + ".part")
        val md = MessageDigest.getInstance("SHA-256")
        try {
            val (entrada, total) = fuente.abrir(url)
            entrada.use { e ->
                Files.newOutputStream(parcial).use { s ->
                    val buffer = ByteArray(1 shl 16)
                    var recibidos = 0L
                    while (true) {
                        if (cancelado()) throw InterruptedException("Descarga cancelada")
                        val n = e.read(buffer)
                        if (n < 0) break
                        s.write(buffer, 0, n)
                        md.update(buffer, 0, n)
                        recibidos += n
                        progreso.avanzo(recibidos, total)
                    }
                }
            }
            val obtenido = md.digest().joinToString("") { "%02x".format(it) }
            if (obtenido != esperado) {
                throw ErrorDeVerificacion("El archivo bajado no coincide con el catalogo (sha256 $obtenido, se esperaba $esperado)")
            }
            Archivos.moverReemplazando(parcial, destino)
            return destino
        } catch (e: Throwable) {
            Files.deleteIfExists(parcial)
            throw e
        }
    }

    /** Nombre local para el paquete de una URL: el ultimo tramo, sin consulta. */
    fun nombreDeArchivo(url: String): String =
        url.substringBefore('?').substringBefore('#').substringAfterLast('/')
            .replace(Regex("[^0-9A-Za-z._-]"), "_").ifEmpty { "paquete" }
}
