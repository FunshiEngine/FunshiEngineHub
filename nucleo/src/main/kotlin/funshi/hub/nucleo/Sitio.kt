package funshi.hub.nucleo

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.nio.file.Files
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.io.path.readText

/** Una pagina de la web de FunshiEngine, tal como la lista su canal RSS. */
data class EntradaSitio(
    val titulo: String,
    val enlace: String,
    val descripcion: String,
    val categoria: String,
) {
    /** Pagina de documentacion (`/docs/...`). */
    val esGuia: Boolean get() = "/docs/" in enlace

    /** Ficha de un proyecto de la organizacion (`/proyectos/<clave>/`). */
    val esProyecto: Boolean get() = !esGuia && "/proyectos/" in enlace
}

data class SitioCargado(
    val entradas: List<EntradaSitio>,
    val origen: OrigenCatalogo,
    val error: String = "",
) {
    /** Guias agrupadas por seccion, en el orden en que las publica la web. */
    fun guiasPorSeccion(): Map<String, List<EntradaSitio>> =
        entradas.filter { it.esGuia }.groupBy { it.categoria.ifBlank { "Otras" } }

    fun proyectos(): List<EntradaSitio> = entradas.filter { it.esProyecto }
}

/** Lector minimo de RSS 2.0: solo los campos que muestra el Hub. */
object Rss {
    fun leer(texto: String): List<EntradaSitio> {
        val fabrica = DocumentBuilderFactory.newInstance().apply {
            // El canal llega de la red: sin DTD ni entidades externas.
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            isExpandEntityReferences = false
            isNamespaceAware = false
        }
        val doc = fabrica.newDocumentBuilder().parse(ByteArrayInputStream(texto.toByteArray(Charsets.UTF_8)))
        val items = doc.getElementsByTagName("item")
        return (0 until items.length).mapNotNull { i ->
            val item = items.item(i) as Element
            fun campo(nombre: String) = item.getElementsByTagName(nombre).item(0)?.textContent?.trim().orEmpty()
            val enlace = campo("link")
            // Solo se abren paginas https; cualquier otra cosa se descarta.
            if (!enlace.startsWith("https://")) return@mapNotNull null
            EntradaSitio(campo("title"), enlace, campo("description"), campo("category"))
        }
    }
}

/**
 * Baja el canal RSS de la web y lo guarda en `<HUB>/sitio.xml`. Sin red se
 * usa la ultima copia, igual que con el catalogo.
 */
class SitioRemoto(
    private val rutas: RutasHub,
    private val fuente: Fuente = FuenteHttp(),
) {
    fun cargar(url: String = URL_POR_DEFECTO): SitioCargado {
        val enRed = runCatching {
            val (entrada, _) = fuente.abrir(url)
            val texto = entrada.use { String(it.readNBytes(MAXIMO), Charsets.UTF_8) }
            val entradas = Rss.leer(texto)
            Archivos.escribirAtomico(rutas.sitioCache, texto)
            entradas
        }
        enRed.getOrNull()?.let { return SitioCargado(it, OrigenCatalogo.RED) }
        val error = enRed.exceptionOrNull()?.message.orEmpty()
        val guardado = if (Files.isRegularFile(rutas.sitioCache))
            runCatching { Rss.leer(rutas.sitioCache.readText()) }.getOrNull()
        else null
        return if (guardado != null) SitioCargado(guardado, OrigenCatalogo.CACHE, error)
        else SitioCargado(emptyList(), OrigenCatalogo.NINGUNO, error)
    }

    companion object {
        const val URL_POR_DEFECTO = "https://funshiengine.github.io/WebSite/rss.xml"
        private const val MAXIMO = 2 * 1024 * 1024
    }
}
