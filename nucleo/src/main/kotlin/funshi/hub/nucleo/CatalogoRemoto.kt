package funshi.hub.nucleo

import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import kotlin.io.path.readText

/** De donde salio el catalogo que se esta mostrando. */
enum class OrigenCatalogo { RED, CACHE, NINGUNO }

data class CatalogoCargado(
    val catalogo: Catalogo?,
    val origen: OrigenCatalogo,
    val error: String = "",
)

/**
 * Consigue el catalogo de versiones y lo guarda en `<HUB>/catalogo.json`.
 *
 * - Sin URL propia, lo arma con las releases de GitHub de cada repo
 *   ([CatalogoGitHub]). La copia guardada vale [VIGENCIA], para no gastar el
 *   limite de la API cada vez que se abre el Hub.
 * - Con URL propia (configuracion del Hub), baja ese `catalogo.json`.
 * - Sin red se usa la ultima copia guardada, asi se puede seguir abriendo lo
 *   instalado.
 */
class CatalogoRemoto(
    private val rutas: RutasHub,
    private val fuente: Fuente = FuenteHttp(),
    private val reloj: () -> Instant = Instant::now,
) {
    fun cargar(url: String = "", forzar: Boolean = false): CatalogoCargado {
        val propio = url.isNotBlank()
        if (!propio && !forzar) guardadoVigente()?.let { return CatalogoCargado(it, OrigenCatalogo.RED) }
        val enRed = runCatching {
            val c = if (propio) bajar(url) else CatalogoGitHub(fuente).cargar()
            val problemas = c.validar()
            require(problemas.isEmpty()) { "Catálogo con problemas: ${problemas.first()}" }
            Archivos.escribirAtomico(rutas.catalogoCache, HubJson.encodeToString(Catalogo.serializer(), c))
            c
        }
        enRed.getOrNull()?.let { return CatalogoCargado(it, OrigenCatalogo.RED) }
        val error = enRed.exceptionOrNull()?.message.orEmpty()
        val guardado = leerGuardado()
        return if (guardado != null) CatalogoCargado(guardado, OrigenCatalogo.CACHE, error)
        else CatalogoCargado(null, OrigenCatalogo.NINGUNO, error)
    }

    private fun bajar(url: String): Catalogo {
        val (entrada, _) = fuente.abrir(url)
        val texto = entrada.use { String(it.readNBytes(MAXIMO), Charsets.UTF_8) }
        return HubJson.decodeFromString(Catalogo.serializer(), texto)
    }

    private fun leerGuardado(): Catalogo? =
        if (Files.isRegularFile(rutas.catalogoCache))
            runCatching { HubJson.decodeFromString(Catalogo.serializer(), rutas.catalogoCache.readText()) }.getOrNull()
        else null

    private fun guardadoVigente(): Catalogo? {
        if (!Files.isRegularFile(rutas.catalogoCache)) return null
        val edad = Duration.between(Files.getLastModifiedTime(rutas.catalogoCache).toInstant(), reloj())
        if (edad.isNegative || edad > VIGENCIA) return null
        return leerGuardado()?.takeIf { it.motores.isNotEmpty() }
    }

    companion object {
        /** Cuanto vale la copia del catalogo armado con GitHub. */
        val VIGENCIA: Duration = Duration.ofMinutes(30)
        private const val MAXIMO = 4 * 1024 * 1024
    }
}
