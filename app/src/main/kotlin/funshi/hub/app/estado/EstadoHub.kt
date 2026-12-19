package funshi.hub.app.estado

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import funshi.hub.nucleo.AccesosDirectos
import funshi.hub.nucleo.Actualizaciones
import funshi.hub.nucleo.ActualizadorHub
import funshi.hub.nucleo.Catalogo
import funshi.hub.nucleo.CatalogoCargado
import funshi.hub.nucleo.CatalogoRemoto
import funshi.hub.nucleo.Dependencia
import funshi.hub.nucleo.Dependencias
import funshi.hub.nucleo.EventoInstalacion
import funshi.hub.nucleo.Fuente
import funshi.hub.nucleo.FuenteHttp
import funshi.hub.nucleo.Herramienta
import funshi.hub.nucleo.HubNuevo
import funshi.hub.nucleo.InstalacionPrevia
import funshi.hub.nucleo.Instalador
import funshi.hub.nucleo.Jdk
import funshi.hub.nucleo.Lanzamiento
import funshi.hub.nucleo.Migracion
import funshi.hub.nucleo.AmbitoMod
import funshi.hub.nucleo.ModInstalado
import funshi.hub.nucleo.Mods
import funshi.hub.nucleo.MotorCatalogo
import funshi.hub.nucleo.MotorNuevo
import funshi.hub.nucleo.OrigenCatalogo
import funshi.hub.nucleo.ParteDatos
import funshi.hub.nucleo.Plataforma
import funshi.hub.nucleo.PreviaMigracion
import funshi.hub.nucleo.Proyecto
import funshi.hub.nucleo.Proyectos
import funshi.hub.nucleo.ResolucionConflicto
import funshi.hub.nucleo.ResultadoActualizacionHub
import funshi.hub.nucleo.RutasHub
import funshi.hub.nucleo.SitioCargado
import funshi.hub.nucleo.SitioRemoto
import funshi.hub.nucleo.VersionInstalada
import funshi.hub.nucleo.Versiones
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.net.URI
import java.nio.file.Path

enum class Seccion(val titulo: String) {
    MAIN("Main"),
    LEARN("Learn"),
    WEB("Web"),
    INSTALLS("Installs"),
    WORKSHOP("Workshop"),
    COMMUNITY("Community"),
}

/** Una tarea larga en curso (instalar, migrar). */
data class Trabajo(
    val titulo: String,
    val detalle: String,
    /** 0..1, o null si no se sabe cuanto falta. */
    val fraccion: Float?,
)

/**
 * Estado de la ventana. Las pantallas solo leen estos valores y llaman a
 * los metodos; el trabajo con disco y red va al hilo de IO.
 */
class EstadoHub(
    val rutas: RutasHub,
    private val alcance: CoroutineScope,
    val plataforma: Plataforma = Plataforma.actual(),
    private val fuente: Fuente = FuenteHttp(),
    private val buscarJdk: () -> Path? = { Jdk.buscar(Plataforma.actual()) },
    private val io: kotlin.coroutines.CoroutineContext = Dispatchers.IO,
    variableWorkshop: String? = System.getenv(funshi.hub.nucleo.DireccionWorkshop.VARIABLE),
    /** Version de este Hub, para avisar cuando sale otra. */
    val versionHub: String = VersionHub.actual(),
    /** Busca la instalacion del instalador viejo del motor. */
    private val buscarPrevias: () -> List<InstalacionPrevia> = { InstalacionPrevia.buscar(Plataforma.actual()) },
    /** Accesos directos en el escritorio para las apps principales (FunshiEngineGL y FunshiEngineAI). */
    private val accesos: AccesosDirectos = AccesosDirectos.delSistema(rutas, plataforma),
    /** Descarga e instalacion en el lugar para actualizaciones de Funshi Hub. */
    private val actualizadorHub: ActualizadorHub = ActualizadorHub(rutas, fuente, plataforma),
    /** Cierra la ventana cuando se aplica una actualizacion del propio Hub. */
    private val alSalir: () -> Unit = {},
) {
    private val versionesStore = Versiones(rutas)
    private val instalador = Instalador(rutas, fuente, plataforma, accesos = accesos)

    var seccion by mutableStateOf(Seccion.MAIN)
    var versiones by mutableStateOf<List<VersionInstalada>>(emptyList())
        private set
    var activa by mutableStateOf("")
        private set
    var catalogo by mutableStateOf<CatalogoCargado?>(null)
        private set
    var actualizandoCatalogo by mutableStateOf(false)
        private set
    /** Guias y proyectos de la web, para Learn y Web. */
    var sitio by mutableStateOf<SitioCargado?>(null)
        private set
    var dependencias by mutableStateOf<List<Dependencia>>(emptyList())
        private set
    var proyectos by mutableStateOf<List<Proyecto>>(emptyList())
        private set
    /** Mods de la version activa o del proyecto elegido, con lo que el motor haria con cada uno. */
    var mods by mutableStateOf<List<ModInstalado>>(emptyList())
        private set
    /** Proyecto cuyos mods muestra el Workshop; null son los de la version. */
    var proyectoMods by mutableStateOf<Proyecto?>(null)
        private set
    /** Cuantos `.fmod` tiene la version y cada proyecto, para los selectores. */
    var cuentaMods by mutableStateOf<Map<Path?, Int>>(emptyMap())
        private set
    var jdk by mutableStateOf<Path?>(null)
        private set
    var trabajo by mutableStateOf<Trabajo?>(null)
        private set
    var mensaje by mutableStateOf<String?>(null)
    /** Instalaciones del instalador viejo del motor que todavia no se importaron. */
    var previas by mutableStateOf<List<InstalacionPrevia>>(emptyList())
        private set
    private var previasBuscadas: List<InstalacionPrevia>? = null

    /** Workshop de la web: catalogo, cuenta conectada e instalacion. */
    val web = EstadoWorkshopWeb(
        this, alcance, io,
        direccionGuardada = { versionesStore.config().workshop },
        guardarDireccion = { d -> versionesStore.guardarConfig(versionesStore.config().copy(workshop = d)) },
        variable = variableWorkshop,
    )

    @Volatile private var cancelarTrabajo = false

    /** Como se nombra una version en selectores y avisos: "Mi build (motor 0.6.32)". */
    fun etiquetaVersion(id: String): String {
        val v = versiones.firstOrNull { it.id == id } ?: return id
        return if (v.nombre == v.motor.version) v.nombre else "${v.nombre} (motor ${v.motor.version})"
    }

    val versionActiva: VersionInstalada? get() = versiones.firstOrNull { it.id == activa }
    val catalogoActual: Catalogo? get() = catalogo?.catalogo

    /** El motor estable mas nuevo que se puede instalar en esta plataforma. */
    val motorRecomendado: MotorCatalogo?
        get() = catalogoActual?.motoresPara(plataforma)?.firstOrNull { it.canal == "estable" }

    /** Un motor mas nuevo que todas las versiones instaladas. */
    val motorNuevo: MotorNuevo? get() = catalogoActual?.let { Actualizaciones.motorNuevo(it, versiones, plataforma) }

    /** Una version de Funshi Hub mas nueva que esta. */
    val hubNuevo: HubNuevo? get() = catalogoActual?.let { Actualizaciones.hubNuevo(it, versionHub, plataforma) }

    /**
     * Las apps que van con un motor: las que fija su `hub.json`, o CLI, AI y
     * MCP (lo mismo que ofrecia el instalador del motor) si no fija ninguna.
     */
    fun appsRecomendadas(m: MotorCatalogo): Set<Herramienta> =
        m.apps.keys.mapNotNull { Herramienta.desdeClave(it) }.toSet()
            .ifEmpty { setOf(Herramienta.CLI, Herramienta.AI, Herramienta.MCP) }

    /** Relee el disco. Rapido: se llama despues de cada cambio. */
    fun recargar() {
        versiones = versionesStore.instaladas()
        activa = versionesStore.config().versionActiva
        if (jdk == null) jdk = buscarJdk()
        val encontradas = previasBuscadas ?: runCatching(buscarPrevias).getOrDefault(emptyList()).also { previasBuscadas = it }
        previas = InstalacionPrevia.sinImportar(encontradas, versiones)
        val v = versionActiva
        if (v == null) {
            dependencias = emptyList()
            proyectos = emptyList()
            mods = emptyList()
            proyectoMods = null
            cuentaMods = emptyMap()
        } else {
            val carpeta = rutas.version(v.id)
            dependencias = Dependencias.revisar(v, carpeta, catalogoActual, plataforma, jdk)
            proyectos = Proyectos.listar(carpeta.proyectos)
            val elegido = proyectoMods?.let { sel -> proyectos.firstOrNull { it.carpeta == sel.carpeta } }
            proyectoMods = elegido
            mods = if (elegido == null) {
                Mods.listar(carpeta.mods, v.motor.version, plataforma)
            } else {
                Mods.listar(
                    listOf(carpeta.mods to AmbitoMod.VERSION, Mods.carpetaProyecto(elegido.carpeta) to AmbitoMod.PROYECTO),
                    v.motor.version, plataforma,
                ).filter { it.ambito == AmbitoMod.PROYECTO }
            }
            cuentaMods = buildMap {
                put(null, Mods.paquetes(carpeta.mods).size)
                for (p in proyectos) put(p.carpeta, Mods.paquetes(Mods.carpetaProyecto(p.carpeta)).size)
            }
        }
        sincronizarAccesos()
    }

    private fun sincronizarAccesos() {
        alcance.launch(io) {
            try {
                accesos.sincronizar(versionesStore)
            } catch (_: Throwable) {
            }
        }
    }

    fun cargarCatalogo(forzar: Boolean = false) {
        if (actualizandoCatalogo) return
        actualizandoCatalogo = true
        alcance.launch {
            try {
                val c = withContext(io) { CatalogoRemoto(rutas, fuente).cargar(versionesStore.config().catalogo, forzar) }
                ponerCatalogo(c)
                if (forzar) {
                    mensaje = when (c.origen) {
                        OrigenCatalogo.RED -> "Catálogo actualizado"
                        OrigenCatalogo.CACHE -> "No hubo conexión; se mantiene el catálogo guardado"
                        OrigenCatalogo.NINGUNO -> "No se pudo consultar el catálogo"
                    }
                }
            } finally {
                actualizandoCatalogo = false
            }
        }
    }

    fun cargarSitio() {
        alcance.launch {
            sitio = withContext(io) { SitioRemoto(rutas, fuente).cargar() }
        }
    }

    fun ponerSitio(s: SitioCargado) {
        sitio = s
    }

    fun ponerCatalogo(c: CatalogoCargado) {
        catalogo = c
        recargar()
    }

    fun activar(id: String) = cambiar { versionesStore.activar(id) }

    fun renombrar(id: String, nombre: String) = cambiar {
        val v = versionesStore.leer(id) ?: return@cambiar
        versionesStore.guardar(v.copy(nombre = nombre.trim().ifEmpty { v.motor.version }))
    }

    fun eliminar(id: String) = enSegundoPlano("Eliminando la versión $id", "Borrando archivos") {
        versionesStore.eliminar(id)
        accesos.sincronizar(versionesStore)
        "Se eliminó la versión $id"
    }

    fun instalar(motor: MotorCatalogo, apps: Set<Herramienta>, nombre: String, traerDatosDe: String?) {
        val c = catalogoActual ?: return
        enSegundoPlano("Instalando FunshiEngine ${motor.version}", "Preparando") {
            val plan = instalador.planPara(c, motor, apps).copy(nombre = nombre.ifBlank { motor.version })
            val v = instalador.instalar(plan, { e -> informar("Instalando FunshiEngine ${motor.version}", e) }, { cancelarTrabajo })
            if (traerDatosDe != null && versionesStore.leer(traerDatosDe) != null) {
                trabajo = Trabajo("Trayendo datos de $traerDatosDe", "Copiando proyectos y configuraciones", null)
                Migracion.migrarVersiones(versionesStore, traerDatosDe, v.id)
            }
            "FunshiEngine ${motor.version} quedó instalado"
        }
    }

    /** Main sin versiones: instala el motor recomendado con sus apps, sin pasar por Installs. */
    fun instalarRecomendado() {
        val m = motorRecomendado ?: return
        instalar(m, appsRecomendadas(m), m.version, null)
    }

    /** Pasa la version activa al motor nuevo con las apps elegidas y sus datos; la vieja queda en Installs. */
    fun actualizarMotor(appsElegidas: Set<Herramienta>? = null) {
        val c = catalogoActual ?: return
        val nuevo = motorNuevo?.motor ?: return
        val v = versionActiva ?: return
        enSegundoPlano("Actualizando a FunshiEngine ${nuevo.version}", "Preparando") {
            instalador.actualizar(
                c,
                v.id,
                nuevo,
                { e -> informar("Actualizando a FunshiEngine ${nuevo.version}", e) },
                { cancelarTrabajo },
                appsElegidas = appsElegidas,
            )
            "FunshiEngine ${nuevo.version} quedó instalado con los proyectos de ${v.nombre}. La versión ${v.id} sigue en Installs."
        }
    }

    /** Importa la instalacion del instalador viejo y trae sus proyectos. */
    fun importarPrevia(p: InstalacionPrevia) =
        enSegundoPlano("Importando FunshiEngine ${p.version}".trimEnd(), "Copiando el motor y los proyectos") {
            val v = instalador.importarPrevia(p)
            "Se agregó la versión ${v.id} con los datos que ya tenías"
        }

    /** Abre en el navegador el instalador del Hub nuevo (o su release). */
    fun bajarHubNuevo() {
        val n = hubNuevo ?: return
        abrirWeb(n.instalador ?: n.pagina.ifEmpty { return })
    }

    /** Descarga el instalador verificado con SHA-256 y actualiza esta instalacion de Funshi Hub en el lugar. */
    fun actualizarHub() {
        val n = hubNuevo ?: return
        if (n.paquete == null) {
            bajarHubNuevo()
            return
        }
        if (trabajo != null) {
            mensaje = "Esperá a que termine: ${trabajo?.titulo}"
            return
        }
        cancelarTrabajo = false
        val titulo = "Actualizando Funshi Hub a ${n.version}"
        trabajo = Trabajo(titulo, "Bajando instalador", null)
        alcance.launch {
            val r = runCatching {
                withContext(io) {
                    val archivo = actualizadorHub.descargar(
                        n,
                        progreso = { rec, tot ->
                            trabajo = Trabajo(
                                titulo,
                                "Bajando instalador" + if (tot > 0) " (${megas(rec)} de ${megas(tot)})" else " (${megas(rec)})",
                                if (tot > 0) (rec.toFloat() / tot).coerceIn(0f, 1f) else null,
                            )
                        },
                        cancelado = { cancelarTrabajo },
                    )
                    trabajo = Trabajo(
                        titulo,
                        if (plataforma.esWindows) "Lanzando el instalador…" else "Instalando paquete (puede pedir tu contraseña)…",
                        null,
                    )
                    actualizadorHub.instalar(archivo)
                }
            }
            trabajo = null
            r.onSuccess { res ->
                when (res) {
                    ResultadoActualizacionHub.Reiniciar -> alSalir()
                    ResultadoActualizacionHub.Cancelado -> mensaje = "Se canceló la actualización de Funshi Hub"
                    is ResultadoActualizacionHub.Manual -> {
                        mensaje = "Instalador bajado en ${res.archivo.parent}. ${res.motivo}."
                        abrirCarpeta(res.archivo.parent)
                    }
                }
            }.onFailure { err ->
                mensaje = if (cancelarTrabajo) "Se canceló" else (err.message ?: "No se pudo actualizar Funshi Hub")
            }
        }
    }

    fun ponerApp(id: String, h: Herramienta, version: String? = null) {
        val c = catalogoActual ?: return
        val v = versionesStore.leer(id) ?: return
        val motor = c.motor(v.motor.version)
        val app = (if (version != null) c.app(h, version)?.takeIf { it.paquetes.containsKey(plataforma.clave) }
            else c.appMasNueva(motor, h, plataforma)) ?: run {
            mensaje = "El catálogo no tiene ${h.nombre} para esta plataforma"
            return
        }
        enSegundoPlano("Instalando ${h.nombre} ${app.version}", "Preparando") {
            instalador.ponerApp(id, h, app, { e -> informar("Instalando ${h.nombre} ${app.version}", e) }, { cancelarTrabajo })
            "${h.nombre} ${app.version} quedó instalado en la versión $id"
        }
    }

    /** Actualiza en lote todas las apps instaladas de la version `id` que tengan una release mas nueva. */
    fun actualizarDependencias(id: String) {
        val c = catalogoActual ?: return
        val v = versionesStore.leer(id) ?: return
        val pendientes = Actualizaciones.appsNuevas(c, v, plataforma)
        if (pendientes.isEmpty()) {
            mensaje = "Todas las dependencias están al día"
            return
        }
        enSegundoPlano("Actualizando dependencias", "Preparando") {
            for (p in pendientes) {
                if (cancelarTrabajo) throw InterruptedException("Descarga cancelada")
                instalador.ponerApp(
                    id,
                    p.herramienta,
                    p.nueva,
                    { e -> informar("Actualizando ${p.herramienta.nombre} ${p.nueva.version}", e) },
                    { cancelarTrabajo },
                )
            }
            if (pendientes.size == 1) {
                val u = pendientes.single()
                "${u.herramienta.nombre} se actualizó a ${u.nueva.version}"
            } else {
                "Se actualizaron ${pendientes.size} dependencias en ${v.nombre}"
            }
        }
    }

    fun quitarApp(id: String, h: Herramienta) = enSegundoPlano("Quitando ${h.nombre}", "Borrando archivos") {
        instalador.quitarApp(id, h)
        "Se quitó ${h.nombre} de la versión $id"
    }

    fun importarMotor(carpeta: Path, version: String, nombre: String) =
        enSegundoPlano("Importando $carpeta", "Copiando el motor") {
            val v = instalador.importarMotor(carpeta, version, nombre)
            "Se agregó la versión ${v.id}"
        }

    fun previaMigracion(desde: String, hacia: String): PreviaMigracion =
        Migracion.previa(rutas.version(desde).home, rutas.version(hacia).home)

    fun migrar(desde: String, hacia: String, partes: Collection<ParteDatos>, resolucion: ResolucionConflicto) =
        enSegundoPlano("Trayendo datos de $desde", "Copiando") {
            val r = Migracion.migrarVersiones(versionesStore, desde, hacia, partes) { resolucion }
            buildString {
                append("Se copiaron ${r.copiados.size} elementos a $hacia")
                if (r.salteados.isNotEmpty()) append(" (${r.salteados.size} ya estaban y se dejaron)")
            }
        }

    /** Elige de donde son los mods del Workshop: la version (null) o un proyecto. */
    fun elegirMods(proyecto: Proyecto?) {
        proyectoMods = proyecto
        recargar()
    }

    /** Carpeta Mods que muestra el Workshop y su nombre para los mensajes. */
    fun carpetaModsActual(): Pair<Path, String>? {
        val v = versionActiva ?: return null
        val p = proyectoMods
        return if (p == null) rutas.version(v.id).mods to v.nombre else Mods.carpetaProyecto(p.carpeta) to p.nombre
    }

    /** Copia los `.fmod` a la carpeta Mods de la version activa o del proyecto elegido. */
    fun agregarMods(archivos: List<Path>) {
        val (carpeta, donde) = carpetaModsActual() ?: return
        if (archivos.isEmpty()) return
        alcance.launch {
            val resultados = withContext(io) {
                archivos.map { a ->
                    runCatching { Mods.agregar(carpeta, a) }
                        .getOrElse { Mods.ResultadoAgregar.Rechazado(a, it.message ?: "no se pudo copiar") }
                }
            }
            mensaje = resumenAgregados(resultados, donde)
            recargar()
        }
    }

    fun quitarMod(m: ModInstalado) {
        val (carpeta, donde) = carpetaModsActual() ?: return
        runCatching { Mods.quitar(carpeta, m.paquete.archivo) }
            .onSuccess { mensaje = "Se quitó ${m.manifiesto?.nombre ?: m.paquete.archivo.fileName} de $donde" }
            .onFailure { mensaje = it.message }
        recargar()
    }

    /** Pasa un mod a `Mods/Desactivados`, o lo trae de vuelta. */
    fun alternarMod(m: ModInstalado) {
        val (carpeta, _) = carpetaModsActual() ?: return
        val nombre = m.manifiesto?.nombre ?: m.paquete.archivo.fileName.toString()
        runCatching {
            if (m.activo) {
                Mods.desactivar(carpeta, m.paquete.archivo)
                "$nombre quedó desactivado"
            } else {
                val apagado = Mods.activar(carpeta, m.paquete.archivo)
                if (apagado == null) "$nombre quedó activado"
                else "$nombre quedó activado y se desactivó la otra copia con el mismo id"
            }
        }.onSuccess { mensaje = it }.onFailure { mensaje = it.message }
        recargar()
    }

    fun abrirCarpetaMods() {
        val (carpeta, _) = carpetaModsActual() ?: return
        runCatching { java.nio.file.Files.createDirectories(carpeta) }
        abrirCarpeta(carpeta)
    }

    fun cancelar() {
        cancelarTrabajo = true
    }

    fun abrirMotor(proyecto: Proyecto? = null) {
        val v = versionActiva ?: return
        val args = proyecto?.let { Lanzamiento.argsAbrir(it.fnep) } ?: emptyList()
        runCatching {
            Lanzamiento.abrir(rutas.version(v.id), args = args, plataforma = plataforma, log = rutas.logs.resolve("motor-${v.id}.log"))
        }.onFailure { mensaje = it.message ?: "No se pudo abrir el motor" }
    }

    fun abrirApp(h: Herramienta) {
        val v = versionActiva ?: return
        runCatching {
            Lanzamiento.abrir(rutas.version(v.id), h = h, plataforma = plataforma, log = rutas.logs.resolve("${h.clave}-${v.id}.log"))
        }.onFailure { mensaje = it.message ?: "No se pudo abrir ${h.nombre}" }
    }

    fun abrirCarpeta(p: Path) {
        runCatching { Desktop.getDesktop().open(p.toFile()) }
            .onFailure { mensaje = "No se pudo abrir $p" }
    }

    fun abrirWeb(url: String) {
        runCatching { Desktop.getDesktop().browse(URI(url)) }
            .onFailure { mensaje = "No se pudo abrir el navegador" }
    }

    private fun informar(titulo: String, e: EventoInstalacion) {
        trabajo = when (e) {
            is EventoInstalacion.Bajando -> Trabajo(
                titulo,
                "Bajando ${e.pieza.nombre}" + if (e.total > 0) " (${megas(e.recibidos)} de ${megas(e.total)})" else " (${megas(e.recibidos)})",
                if (e.total > 0) (e.recibidos.toFloat() / e.total).coerceIn(0f, 1f) else null,
            )
            is EventoInstalacion.Extrayendo -> Trabajo(titulo, "Descomprimiendo ${e.pieza.nombre}", null)
            EventoInstalacion.Preparando -> Trabajo(titulo, "Preparando la carpeta de datos", null)
            is EventoInstalacion.Lista -> Trabajo(titulo, "Listo", 1f)
        }
    }

    private fun cambiar(accion: () -> Unit) {
        runCatching(accion).onFailure { mensaje = it.message }
        recargar()
    }

    private fun enSegundoPlano(titulo: String, detalle: String, accion: suspend () -> String) {
        if (trabajo != null) {
            mensaje = "Esperá a que termine: ${trabajo?.titulo}"
            return
        }
        cancelarTrabajo = false
        trabajo = Trabajo(titulo, detalle, null)
        alcance.launch {
            val r = runCatching { withContext(io) { accion() } }
            trabajo = null
            mensaje = r.getOrElse { if (cancelarTrabajo) "Se canceló" else (it.message ?: "Algo falló") }
            recargar()
        }
    }

    companion object {
        const val WEB = "https://funshiengine.github.io/WebSite/"
        const val DOCS = "https://funshiengine.github.io/WebSite/docs/"
        const val ADOPTIUM = "https://adoptium.net/"

        fun resumenAgregados(r: List<Mods.ResultadoAgregar>, version: String): String {
            val ok = r.filterIsInstance<Mods.ResultadoAgregar.Agregado>()
            val no = r.filterIsInstance<Mods.ResultadoAgregar.Rechazado>()
            val partes = mutableListOf<String>()
            when {
                ok.size == 1 && ok[0].reemplazo != null -> partes += "${ok[0].manifiesto.nombre} se actualizó a ${ok[0].manifiesto.version} en $version"
                ok.size == 1 -> partes += "Se agregó ${ok[0].manifiesto.nombre} a $version"
                ok.size > 1 -> partes += "Se agregaron ${ok.size} mods a $version"
            }
            when {
                no.size == 1 -> partes += "${no[0].archivo.fileName} no se agregó: ${no[0].motivo}"
                no.size > 1 -> partes += "${no.size} archivos no se agregaron (${no.joinToString { it.archivo.fileName.toString() }})"
            }
            return partes.joinToString(". ")
        }

        /** Tamano legible: KB por debajo de 1 MB, para que algo chico no diga "0.0 MB". */
        fun megas(bytes: Long): String =
            if (bytes < 1_048_576) "%d KB".format(maxOf(1L, (bytes + 1023) / 1024)) else "%.1f MB".format(bytes / 1_048_576.0)
    }
}
