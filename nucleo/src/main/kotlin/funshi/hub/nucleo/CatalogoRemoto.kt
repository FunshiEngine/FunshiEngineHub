package funshi.hub.nucleo

import java.nio.file.Files
import kotlin.io.path.readText

/** De donde salio el catalogo que se esta mostrando. */
enum class OrigenCatalogo { RED, CACHE, NINGUNO }

data class CatalogoCargado(
    val catalogo: Catalogo?,
    val origen: OrigenCatalogo,
    val error: String = "",
)

/**
 * Baja el catalogo de versiones y lo guarda en `<HUB>/catalogo.json`. Sin red
 * se usa la ultima copia guardada, asi se puede seguir abriendo lo instalado.
 */
class CatalogoRemoto(
    private val rutas: RutasHub,
    private val fuente: Fuente = FuenteHttp(),
) {
    fun cargar(url: String = URL_POR_DEFECTO): CatalogoCargado {
        val enRed = runCatching {
            val (entrada, _) = fuente.abrir(url)
            val texto = entrada.use { String(it.readNBytes(MAXIMO), Charsets.UTF_8) }
            val c = HubJson.decodeFromString(Catalogo.serializer(), texto)
            val problemas = c.validar()
            require(problemas.isEmpty()) { "Catálogo con problemas: ${problemas.first()}" }
            Archivos.escribirAtomico(rutas.catalogoCache, texto)
            c
        }
        enRed.getOrNull()?.let { return CatalogoCargado(it, OrigenCatalogo.RED) }
        val error = enRed.exceptionOrNull()?.message.orEmpty()
        val guardado = if (Files.isRegularFile(rutas.catalogoCache))
            runCatching { HubJson.decodeFromString(Catalogo.serializer(), rutas.catalogoCache.readText()) }.getOrNull()
        else null
        return if (guardado != null) CatalogoCargado(guardado, OrigenCatalogo.CACHE, error)
        else CatalogoCargado(null, OrigenCatalogo.NINGUNO, error)
    }

    companion object {
        /** Se publica junto con la web de FunshiEngine. */
        const val URL_POR_DEFECTO = "https://funshiengine.github.io/WebSite/hub/catalogo.json"
        private const val MAXIMO = 4 * 1024 * 1024
    }
}
