package funshi.hub.nucleo

import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Fuente que sirve bytes en memoria por URL. */
class FuenteMemoria(val archivos: MutableMap<String, ByteArray> = mutableMapOf()) : Fuente {
    val pedidos = mutableListOf<String>()
    override fun abrir(url: String): Pair<java.io.InputStream, Long> {
        pedidos += url
        val b = archivos[url] ?: throw java.io.IOException("404 $url")
        return ByteArrayInputStream(b) to b.size.toLong()
    }
}

fun sha(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

/** Zip con las entradas dadas (ruta -> contenido). */
fun zip(entradas: Map<String, String>): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    ZipOutputStream(out).use { z ->
        for ((ruta, contenido) in entradas) {
            z.putNextEntry(ZipEntry(ruta))
            z.write(contenido.toByteArray())
            z.closeEntry()
        }
    }
    return out.toByteArray()
}

/** tar.gz armado con el tar del sistema, para probar contra el formato real. */
fun tarGz(dir: Path, entradas: Map<String, String>, ejecutables: Set<String> = emptySet()): ByteArray {
    val fuente = Files.createTempDirectory(dir, "tar-src")
    for ((ruta, contenido) in entradas) {
        val f = fuente.resolve(ruta)
        Files.createDirectories(f.parent)
        Files.writeString(f, contenido)
        if (ruta in ejecutables) f.toFile().setExecutable(true)
    }
    val salida = dir.resolve("paquete-${System.nanoTime()}.tar.gz")
    val raices = entradas.keys.map { it.substringBefore('/') }.distinct()
    val p = ProcessBuilder(listOf("tar", "-czf", salida.toString(), "-C", fuente.toString()) + raices)
        .redirectErrorStream(true).start()
    check(p.waitFor() == 0) { String(p.inputStream.readAllBytes()) }
    return Files.readAllBytes(salida)
}
