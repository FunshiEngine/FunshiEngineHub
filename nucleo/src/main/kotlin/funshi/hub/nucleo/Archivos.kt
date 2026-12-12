package funshi.hub.nucleo

import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes

val HubJson = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** Escritura de archivos y carpetas sin estados a medias. */
object Archivos {
    /** Escribe en un temporal al lado y lo renombra encima del destino. */
    fun escribirAtomico(destino: Path, contenido: String) {
        Files.createDirectories(destino.toAbsolutePath().parent)
        val temporal = destino.resolveSibling(destino.fileName.toString() + ".tmp")
        Files.writeString(temporal, contenido)
        moverReemplazando(temporal, destino)
    }

    fun moverReemplazando(origen: Path, destino: Path) {
        try {
            Files.move(origen, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(origen, destino, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** Borra un arbol. No sigue enlaces: un enlace a la carpeta de modelos se borra, su destino no. */
    fun borrarArbol(raiz: Path) {
        if (!Files.exists(raiz, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return
        if (Files.isSymbolicLink(raiz) || esJunction(raiz)) {
            Files.delete(raiz)
            return
        }
        Files.walkFileTree(raiz, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (dir != raiz && (attrs.isSymbolicLink || attrs.isOther || esJunction(dir))) {
                    Files.delete(dir)
                    return FileVisitResult.SKIP_SUBTREE
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                Files.delete(file)
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                if (exc != null) throw exc
                Files.delete(dir)
                return FileVisitResult.CONTINUE
            }
        })
    }

    /** Copia un arbol dentro de `destino` (que puede existir). Devuelve los bytes copiados. */
    fun copiarArbol(origen: Path, destino: Path): Long {
        var bytes = 0L
        Files.walkFileTree(origen, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (dir != origen && (attrs.isSymbolicLink || esJunction(dir))) return FileVisitResult.SKIP_SUBTREE
                Files.createDirectories(destino.resolve(origen.relativize(dir).toString()))
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (attrs.isSymbolicLink) return FileVisitResult.CONTINUE
                val objetivo = destino.resolve(origen.relativize(file).toString())
                Files.copy(file, objetivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
                bytes += attrs.size()
                return FileVisitResult.CONTINUE
            }
        })
        return bytes
    }

    fun tamanoArbol(raiz: Path): Long {
        if (!Files.exists(raiz)) return 0
        var total = 0L
        Files.walkFileTree(raiz, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult =
                if (dir != raiz && (attrs.isSymbolicLink || esJunction(dir))) FileVisitResult.SKIP_SUBTREE
                else FileVisitResult.CONTINUE

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                total += attrs.size()
                return FileVisitResult.CONTINUE
            }
        })
        return total
    }

    /**
     * Junction de Windows: Java la ve como "other" o como carpeta que no es la real.
     * Se detecta comparando la ruta real con la propia.
     */
    fun esJunction(p: Path): Boolean {
        if (!Plataforma.actual().esWindows) return false
        return try {
            Files.isDirectory(p) && p.toRealPath() != p.toAbsolutePath().normalize() &&
                p.parent?.toRealPath()?.resolve(p.fileName) != p.toRealPath()
        } catch (_: IOException) {
            false
        }
    }
}
