package funshi.hub.app.estado

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import funshi.hub.nucleo.ApiWorkshop
import funshi.hub.nucleo.ConexionNavegador
import funshi.hub.nucleo.CuentaWorkshop
import funshi.hub.nucleo.DireccionWorkshop
import funshi.hub.nucleo.FichaWorkshop
import funshi.hub.nucleo.FuenteWorkshop
import funshi.hub.nucleo.InstalarWorkshop
import funshi.hub.nucleo.ItemWorkshop
import funshi.hub.nucleo.OrdenWorkshop
import funshi.hub.nucleo.PaginaWorkshop
import funshi.hub.nucleo.SesionVencida
import funshi.hub.nucleo.UsuarioWorkshop
import funshi.hub.nucleo.VersionWorkshop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress

/** Pestañas del Workshop: lo que hay en la computadora y lo que hay en la web. */
enum class PestanaWorkshop { INSTALADOS, EXPLORAR }

/** Tipos de publicacion del Workshop de la web, con su clave en la API. */
enum class TipoWorkshop(val clave: String?, val nombre: String) {
    TODOS(null, "Todo"),
    MODS("mod", "Mods"),
    ASSETS("assets", "Assets"),
    PLANTILLAS("plantilla", "Plantillas"),
}

/**
 * La parte del Workshop que habla con la web: catalogo, ficha, cuenta
 * conectada e instalacion en la carpeta Mods que tenga elegida el Hub.
 */
class EstadoWorkshopWeb(
    private val hub: EstadoHub,
    private val alcance: CoroutineScope,
    private val io: kotlin.coroutines.CoroutineContext,
    direccionGuardada: () -> String,
    private val guardarDireccion: (String) -> Unit,
    variable: String? = System.getenv(DireccionWorkshop.VARIABLE),
) {
    private val cuenta = CuentaWorkshop(hub.rutas.raiz.resolve("cuenta-workshop.json"))
    private val fuente = FuenteWorkshop()

    var pestana by mutableStateOf(PestanaWorkshop.INSTALADOS)

    /** Direccion del Workshop, o null si todavia no tiene. */
    var base by mutableStateOf(
        (variable?.takeIf { it.isNotBlank() } ?: direccionGuardada().ifBlank { POR_DEFECTO })
            .takeIf { it.isNotBlank() }
            ?.let { runCatching { DireccionWorkshop.normalizar(it) }.getOrNull() },
    )
        internal set
    var usuario by mutableStateOf<UsuarioWorkshop?>(cuenta.usuario?.takeIf { base != null && cuenta.conectadaA(base!!) })
        internal set
    var conectando by mutableStateOf(false)
        internal set

    var tipo by mutableStateOf(TipoWorkshop.MODS)
        internal set
    var orden by mutableStateOf(OrdenWorkshop.DESCARGAS)
        private set
    var busqueda by mutableStateOf("")
    var soloCompatibles by mutableStateOf(true)
        private set

    var pagina by mutableStateOf<PaginaWorkshop?>(null)
        internal set
    var cargando by mutableStateOf(false)
        internal set
    var error by mutableStateOf<String?>(null)
        internal set
    var ficha by mutableStateOf<FichaWorkshop?>(null)
        internal set
    /** Slug de lo que se esta instalando y cuanto falta (0..1, o null). */
    var instalando by mutableStateOf<Pair<String, Float?>?>(null)
        internal set

    /** Miniaturas y capturas ya bajadas, por URL. */
    val imagenes = mutableStateMapOf<String, ImageBitmap>()
    private val pedidas = mutableSetOf<String>()

    @Volatile private var cancelarConexion = false
    private var busquedaEnCurso: Job? = null

    private fun api(): ApiWorkshop? = base?.let { ApiWorkshop(it) }

    fun abrirExplorar() {
        pestana = PestanaWorkshop.EXPLORAR
        if (pagina == null && !cargando) buscar()
    }

    fun elegirTipo(t: TipoWorkshop) { tipo = t; buscar() }
    fun elegirOrden(o: OrdenWorkshop) { orden = o; buscar() }
    fun alternarCompatibles() { soloCompatibles = !soloCompatibles; buscar() }

    fun buscar() {
        val a = api() ?: return
        val motor = hub.versionActiva?.motor?.version?.takeIf { soloCompatibles }
        busquedaEnCurso?.cancel()
        cargando = true
        error = null
        busquedaEnCurso = alcance.launch {
            val r = runCatching { withContext(io) { a.catalogo(tipo.clave, busqueda, motor, orden) } }
            cargando = false
            r.onSuccess { pagina = it }.onFailure { error = it.message ?: "No se pudo leer el Workshop" }
        }
    }

    fun abrirFicha(item: ItemWorkshop) {
        val a = api() ?: return
        ficha = FichaWorkshop(item.slug, item.tipo, item.titulo, item.resumen, item.creador, item.precioCentavos, item.moneda,
            item.descargas, item.miniaturaUrl, item.actualizada, item.ultima)
        alcance.launch {
            runCatching { withContext(io) { a.ficha(item.slug) } }
                .onSuccess { f -> if (ficha?.slug == f.slug) ficha = f }
                .onFailure { hub.mensaje = it.message }
        }
    }

    fun cerrarFicha() { ficha = null }

    fun imagen(url: String?): ImageBitmap? {
        if (url == null) return null
        imagenes[url]?.let { return it }
        if (pedidas.add(url)) {
            alcance.launch {
                runCatching {
                    withContext(io) {
                        val (entrada, _) = fuente.abrir(url)
                        val bytes = entrada.use { it.readNBytes(8 * 1024 * 1024) }
                        org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
                    }
                }.onSuccess { imagenes[url] = it }
            }
        }
        return null
    }

    fun conectar() {
        val a = api() ?: return
        if (conectando) return
        conectando = true
        cancelarConexion = false
        alcance.launch {
            val r = runCatching {
                withContext(io) {
                    val t = ConexionNavegador.conectar(a, nombreEquipo(), abrir = { hub.abrirWeb(it) }, cancelado = { cancelarConexion })
                    cuenta.guardar(a.base, t)
                    t.usuario
                }
            }
            conectando = false
            r.onSuccess {
                usuario = it
                hub.mensaje = "Tu cuenta del Workshop quedó conectada como ${it.nombre}"
            }.onFailure {
                if (!cancelarConexion) hub.mensaje = when (it) {
                    is java.util.concurrent.TimeoutException -> "No llegó la confirmación del navegador. Probá conectar de nuevo."
                    else -> it.message ?: "No se pudo conectar la cuenta"
                }
            }
        }
    }

    fun cancelarConectar() { cancelarConexion = true; conectando = false }

    fun desconectar() {
        val a = api()
        alcance.launch {
            withContext(io) { cuenta.salir(a) }
            usuario = null
            hub.mensaje = "Se desconectó la cuenta del Workshop de este Hub"
        }
    }

    fun cambiarDireccion(texto: String): String? {
        val d = runCatching { DireccionWorkshop.normalizar(texto) }.getOrElse { return it.message }
        guardarDireccion(d)
        base = d
        usuario = cuenta.usuario?.takeIf { cuenta.conectadaA(d) }
        pagina = null
        ficha = null
        buscar()
        return null
    }

    /** Baja la version y la deja en la carpeta Mods de la version o el proyecto elegidos. */
    fun instalar(item: ItemWorkshop, version: VersionWorkshop) {
        val a = api() ?: return
        val (carpeta, donde) = hub.carpetaModsActual() ?: return
        if (instalando != null) return
        instalando = item.slug to null
        alcance.launch {
            val r = runCatching {
                withContext(io) {
                    InstalarWorkshop.instalar(
                        a, cuenta, version, carpeta, hub.rutas.descargas.resolve("workshop"), fuente,
                        progreso = { recibidos, total -> instalando = item.slug to (if (total > 0) recibidos.toFloat() / total else null) },
                    )
                }
            }
            instalando = null
            r.onSuccess { hub.mensaje = EstadoHub.resumenAgregados(listOf(it), donde) }
                .onFailure {
                    if (it is SesionVencida) usuario = null
                    hub.mensaje = "${item.titulo} no se instaló: ${it.message}"
                }
            hub.recargar()
        }
    }

    /** Abre una pagina del propio Workshop; cualquier otra direccion que mande la API se ignora. */
    fun abrirUrl(url: String) {
        val b = base ?: return
        if (url == b || url.startsWith("$b/")) hub.abrirWeb(url)
    }

    fun abrirEnWeb(slug: String) { api()?.let { hub.abrirWeb(it.urlFicha(slug)) } }

    companion object {
        /** El Workshop de la organizacion todavia no tiene dominio: se completa cuando lo tenga. */
        const val POR_DEFECTO = ""

        fun nombreEquipo(): String =
            runCatching { InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Funshi Hub"
    }
}
