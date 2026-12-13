package funshi.hub.nucleo

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/**
 * Descomprime los paquetes de release (.zip en Windows, .tar.gz en Linux).
 * Rechaza entradas que salgan de la carpeta destino, y si todo viene dentro
 * de una unica carpeta de primer nivel la quita.
 */
object Extraccion {
    internal data class Entrada(val ruta: String, val tipo: Tipo, val modo: Int, val enlace: String = "")
    internal enum class Tipo { ARCHIVO, CARPETA, ENLACE }

    fun extraer(paquete: Path, destino: Path, quitarRaiz: Boolean = true) {
        val nombre = paquete.fileName.toString().lowercase()
        when {
            nombre.endsWith(".zip") -> extraerCon(destino, quitarRaiz) { visitar -> leerZip(paquete, visitar) }
            nombre.endsWith(".tar.gz") || nombre.endsWith(".tgz") ->
                extraerCon(destino, quitarRaiz) { visitar -> leerTarGz(paquete, visitar) }
            else -> throw IOException("Formato de paquete no soportado: ${paquete.fileName}")
        }
    }

    /**
     * Primero se descomprime en una carpeta temporal al lado del destino y al
     * final se mueve, asi un paquete roto no deja medio motor instalado.
     */
    private fun extraerCon(
        destino: Path,
        quitarRaiz: Boolean,
        leer: ((Entrada, InputStream) -> Unit) -> Unit,
    ) {
        val padre = destino.toAbsolutePath().normalize().parent
        Files.createDirectories(padre)
        val temporal = Files.createTempDirectory(padre, ".extraer-")
        try {
            leer { entrada, datos -> escribir(temporal, entrada, datos) }
            var origen = temporal
            if (quitarRaiz) {
                val hijos = Files.list(temporal).use { it.toList() }
                if (hijos.size == 1 && Files.isDirectory(hijos[0]) && !Files.isSymbolicLink(hijos[0])) origen = hijos[0]
            }
            Archivos.borrarArbol(destino)
            Files.move(origen, destino, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            Archivos.borrarArbol(temporal)
        }
    }

    /** Ruta segura dentro de `raiz`, o error si la entrada intenta salir. */
    internal fun dentro(raiz: Path, ruta: String): Path {
        val limpia = ruta.replace('\\', '/').trimStart('/')
        if (limpia.isEmpty() || limpia.split('/').any { it == ".." } || Regex("^[A-Za-z]:").containsMatchIn(limpia)) {
            throw IOException("Entrada de paquete fuera de la carpeta: $ruta")
        }
        val r = raiz.resolve(limpia).normalize()
        if (!r.startsWith(raiz.normalize())) throw IOException("Entrada de paquete fuera de la carpeta: $ruta")
        return r
    }

    private fun escribir(raiz: Path, e: Entrada, datos: InputStream) {
        if (e.ruta.trim('/', '.').isEmpty()) return
        val objetivo = dentro(raiz, e.ruta)
        when (e.tipo) {
            Tipo.CARPETA -> Files.createDirectories(objetivo)
            Tipo.ARCHIVO -> {
                Files.createDirectories(objetivo.parent)
                Files.copy(datos, objetivo, StandardCopyOption.REPLACE_EXISTING)
                aplicarModo(objetivo, e.modo)
            }
            Tipo.ENLACE -> {
                // Solo enlaces relativos que queden dentro del paquete (las .so versionadas de lib/).
                val destinoEnlace = objetivo.parent.resolve(e.enlace).normalize()
                if (e.enlace.startsWith("/") || !destinoEnlace.startsWith(raiz.normalize())) {
                    throw IOException("Enlace fuera de la carpeta: ${e.ruta} -> ${e.enlace}")
                }
                Files.createDirectories(objetivo.parent)
                Files.deleteIfExists(objetivo)
                Files.createSymbolicLink(objetivo, Path.of(e.enlace))
            }
        }
    }

    private fun aplicarModo(archivo: Path, modo: Int) {
        if (modo == 0 || Plataforma.actual().esWindows) return
        val permisos = mutableSetOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
        if (modo and 0b001_000_000 != 0) permisos += PosixFilePermission.OWNER_EXECUTE
        if (modo and 0b000_100_000 != 0) permisos += PosixFilePermission.GROUP_READ
        if (modo and 0b000_001_000 != 0) permisos += PosixFilePermission.GROUP_EXECUTE
        if (modo and 0b000_000_100 != 0) permisos += PosixFilePermission.OTHERS_READ
        if (modo and 0b000_000_001 != 0) permisos += PosixFilePermission.OTHERS_EXECUTE
        runCatching { Files.setPosixFilePermissions(archivo, permisos) }
    }

    private fun leerZip(paquete: Path, visitar: (Entrada, InputStream) -> Unit) {
        ZipInputStream(Files.newInputStream(paquete).buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val tipo = if (e.isDirectory) Tipo.CARPETA else Tipo.ARCHIVO
                visitar(Entrada(e.name, tipo, 0), zip)
            }
        }
    }

    // ---- tar (ustar, nombres largos GNU y cabeceras pax) ----

    private fun leerTarGz(paquete: Path, visitar: (Entrada, InputStream) -> Unit) {
        GZIPInputStream(Files.newInputStream(paquete).buffered(), 1 shl 16).use { leerTar(it, visitar) }
    }

    internal fun leerTar(entrada: InputStream, visitar: (Entrada, InputStream) -> Unit) {
        val cabecera = ByteArray(512)
        var nombreLargo: String? = null
        var enlaceLargo: String? = null
        var pax: Map<String, String> = emptyMap()
        while (true) {
            if (!leerCompleto(entrada, cabecera)) return
            if (cabecera.all { it.toInt() == 0 }) return
            val tamano = octal(cabecera, 124, 12)
            val tipo = cabecera[156].toInt().toChar()
            val cuerpo = LimitadoInputStream(entrada, tamano)
            when (tipo) {
                'L' -> nombreLargo = String(cuerpo.readAllBytes(), StandardCharsets.UTF_8).trimEnd('\u0000')
                'K' -> enlaceLargo = String(cuerpo.readAllBytes(), StandardCharsets.UTF_8).trimEnd('\u0000')
                'x' -> pax = leerPax(cuerpo.readAllBytes())
                'g' -> cuerpo.readAllBytes()
                else -> {
                    val nombre = pax["path"] ?: nombreLargo ?: nombreUstar(cabecera)
                    val enlace = pax["linkpath"] ?: enlaceLargo ?: texto(cabecera, 157, 100)
                    val modo = octal(cabecera, 100, 8).toInt()
                    when (tipo) {
                        '0', '\u0000', '7' -> visitar(Entrada(nombre, Tipo.ARCHIVO, modo), cuerpo)
                        '5' -> visitar(Entrada(nombre, Tipo.CARPETA, modo), cuerpo)
                        '2' -> visitar(Entrada(nombre, Tipo.ENLACE, modo, enlace), cuerpo)
                        else -> Unit // enlaces duros, dispositivos: no vienen en los paquetes
                    }
                    nombreLargo = null
                    enlaceLargo = null
                    pax = emptyMap()
                }
            }
            cuerpo.saltarResto()
            val relleno = (512 - (tamano % 512)) % 512
            saltar(entrada, relleno)
        }
    }

    private fun nombreUstar(c: ByteArray): String {
        val nombre = texto(c, 0, 100)
        val magia = texto(c, 257, 6)
        val prefijo = if (magia.startsWith("ustar")) texto(c, 345, 155) else ""
        return if (prefijo.isEmpty()) nombre else "$prefijo/$nombre"
    }

    private fun leerPax(datos: ByteArray): Map<String, String> {
        val r = mutableMapOf<String, String>()
        var i = 0
        while (i < datos.size) {
            val espacio = datos.indexOfFrom(' '.code.toByte(), i)
            if (espacio < 0) break
            val largo = String(datos, i, espacio - i, StandardCharsets.UTF_8).toIntOrNull() ?: break
            if (largo <= 0 || i + largo > datos.size) break
            val registro = String(datos, espacio + 1, i + largo - espacio - 2, StandardCharsets.UTF_8)
            val igual = registro.indexOf('=')
            if (igual > 0) r[registro.substring(0, igual)] = registro.substring(igual + 1)
            i += largo
        }
        return r
    }

    private fun ByteArray.indexOfFrom(b: Byte, desde: Int): Int {
        for (k in desde until size) if (this[k] == b) return k
        return -1
    }

    private fun texto(c: ByteArray, desde: Int, largo: Int): String {
        var fin = desde
        while (fin < desde + largo && c[fin].toInt() != 0) fin++
        return String(c, desde, fin - desde, StandardCharsets.UTF_8)
    }

    private fun octal(c: ByteArray, desde: Int, largo: Int): Long {
        if (c[desde].toInt() and 0x80 != 0) {
            // Codificacion binaria (tamanos de mas de 8 GB)
            var v = 0L
            for (k in desde + 1 until desde + largo) v = (v shl 8) or (c[k].toLong() and 0xff)
            return v
        }
        val s = texto(c, desde, largo).trim()
        return if (s.isEmpty()) 0 else s.toLong(8)
    }

    private fun leerCompleto(e: InputStream, b: ByteArray): Boolean {
        var leidos = 0
        while (leidos < b.size) {
            val n = e.read(b, leidos, b.size - leidos)
            if (n < 0) {
                if (leidos == 0) return false
                throw EOFException("Paquete tar cortado")
            }
            leidos += n
        }
        return true
    }

    private fun saltar(e: InputStream, n: Long) {
        var resta = n
        val b = ByteArray(512)
        while (resta > 0) {
            val r = e.read(b, 0, minOf(resta, b.size.toLong()).toInt())
            if (r < 0) throw EOFException("Paquete tar cortado")
            resta -= r
        }
    }

    /** Lee como mucho `limite` bytes del flujo de abajo, sin cerrarlo. */
    private class LimitadoInputStream(private val base: InputStream, private var resta: Long) : InputStream() {
        override fun read(): Int {
            if (resta <= 0) return -1
            val b = base.read()
            if (b < 0) throw EOFException("Paquete tar cortado")
            resta--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (resta <= 0) return -1
            val n = base.read(b, off, minOf(len.toLong(), resta).toInt())
            if (n < 0) throw EOFException("Paquete tar cortado")
            resta -= n
            return n
        }

        override fun close() {}

        fun saltarResto() = saltar(base, resta).also { resta = 0 }
    }
}
