package funshi.hub.nucleo

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** Lo que se va a instalar: un motor del catalogo y las apps elegidas. */
data class PlanInstalacion(
    val motor: MotorCatalogo,
    val apps: Map<Herramienta, AppCatalogo>,
    val nombre: String = motor.version,
)

sealed interface EventoInstalacion {
    data class Bajando(val pieza: Herramienta, val recibidos: Long, val total: Long) : EventoInstalacion
    data class Extrayendo(val pieza: Herramienta) : EventoInstalacion
    data object Preparando : EventoInstalacion
    data class Lista(val version: VersionInstalada) : EventoInstalacion
}

/**
 * Instala versiones en `<HUB>/v/<id>/`. Todo se arma en `v/.tmp-<id>` y se
 * renombra al final: una instalacion cortada no deja una version a medias.
 */
class Instalador(
    private val rutas: RutasHub,
    private val fuente: Fuente = FuenteHttp(),
    private val plataforma: Plataforma = Plataforma.actual(),
    private val enlaces: Enlaces = Enlaces(plataforma),
) {
    private val versiones = Versiones(rutas)

    /** Plan con las apps que pide el motor (o las ultimas) de entre `apps`. */
    fun planPara(catalogo: Catalogo, motor: MotorCatalogo, apps: Set<Herramienta>): PlanInstalacion {
        val elegidas = apps.filter { it.esApp }.mapNotNull { h ->
            catalogo.appPara(motor, h, plataforma)?.let { h to it }
        }.toMap()
        return PlanInstalacion(motor, elegidas)
    }

    fun instalar(
        plan: PlanInstalacion,
        avisar: (EventoInstalacion) -> Unit = {},
        cancelado: () -> Boolean = { false },
    ): VersionInstalada {
        val paqueteMotor = plan.motor.paquetes[plataforma.clave]
            ?: throw IOException("El motor ${plan.motor.version} no tiene paquete para ${plataforma.clave}")
        val id = versiones.idLibre(plan.motor.version)
        val temporal = CarpetaVersion(rutas.versiones.resolve(".tmp-$id"))
        Archivos.borrarArbol(temporal.raiz)
        Files.createDirectories(temporal.raiz)
        try {
            instalarPieza(Herramienta.MOTOR, paqueteMotor, temporal, avisar, cancelado)
            val apps = mutableMapOf<String, PiezaInstalada>()
            for ((h, app) in plan.apps) {
                val p = app.paquetes[plataforma.clave] ?: continue
                instalarPieza(h, p, temporal, avisar, cancelado)
                apps[h.clave] = PiezaInstalada(app.version, p.sha256)
            }
            avisar(EventoInstalacion.Preparando)
            val definitiva = rutas.version(id)
            val v = VersionInstalada(
                id = id,
                nombre = plan.nombre,
                repoMotor = plan.motor.repo,
                motor = PiezaInstalada(plan.motor.version, paqueteMotor.sha256),
                apps = apps,
                origen = "catalogo",
                instalada = Versiones.ahora(),
            )
            Archivos.escribirAtomico(temporal.versionJson, HubJson.encodeToString(VersionInstalada.serializer(), v))
            Files.move(temporal.raiz, definitiva.raiz)
            prepararHome(definitiva, v)
            if (versiones.config().versionActiva.isEmpty()) versiones.activar(id)
            avisar(EventoInstalacion.Lista(v))
            return v
        } catch (e: Throwable) {
            Archivos.borrarArbol(temporal.raiz)
            throw e
        }
    }

    /** Agrega o cambia una app de una version ya instalada (Installs > Apps). */
    fun ponerApp(
        id: String,
        h: Herramienta,
        app: AppCatalogo,
        avisar: (EventoInstalacion) -> Unit = {},
        cancelado: () -> Boolean = { false },
    ): VersionInstalada {
        require(h.esApp)
        val v = versiones.leer(id) ?: throw IOException("La versión $id no está instalada")
        val p = app.paquetes[plataforma.clave]
            ?: throw IOException("${h.nombre} ${app.version} no tiene paquete para ${plataforma.clave}")
        val carpeta = rutas.version(id)
        instalarPieza(h, p, carpeta, avisar, cancelado)
        val nueva = v.copy(apps = v.apps + (h.clave to PiezaInstalada(app.version, p.sha256)))
        versiones.guardar(nueva)
        Registro.escribir(carpeta, Registro.para(h, app.version, carpeta, plataforma), h)
        return nueva
    }

    fun quitarApp(id: String, h: Herramienta): VersionInstalada {
        require(h.esApp)
        val v = versiones.leer(id) ?: throw IOException("La versión $id no está instalada")
        val carpeta = rutas.version(id)
        Archivos.borrarArbol(h.carpetaEn(carpeta))
        Registro.quitar(carpeta, h)
        return v.copy(apps = v.apps - h.clave).also { versiones.guardar(it) }
    }

    /**
     * Agrega como version una carpeta de motor que ya esta en disco (una
     * instalacion hecha con el instalador, o un build propio). Se copia: la
     * carpeta original no se toca.
     */
    fun importarMotor(carpetaMotor: Path, versionMotor: String, nombre: String = versionMotor): VersionInstalada {
        val exe = carpetaMotor.resolve(Herramienta.MOTOR.rutaEjecutable(plataforma))
        if (!Files.isRegularFile(exe)) throw IOException("No está ${exe.fileName} en $carpetaMotor")
        val id = versiones.idLibre(versionMotor.ifBlank { "local" })
        val temporal = CarpetaVersion(rutas.versiones.resolve(".tmp-$id"))
        Archivos.borrarArbol(temporal.raiz)
        try {
            Archivos.copiarArbol(carpetaMotor, temporal.motor)
            val v = VersionInstalada(
                id = id, nombre = nombre, motor = PiezaInstalada(versionMotor),
                origen = "local", instalada = Versiones.ahora(),
            )
            Archivos.escribirAtomico(temporal.versionJson, HubJson.encodeToString(VersionInstalada.serializer(), v))
            Files.move(temporal.raiz, rutas.version(id).raiz)
            prepararHome(rutas.version(id), v)
            if (versiones.config().versionActiva.isEmpty()) versiones.activar(id)
            return v
        } catch (e: Throwable) {
            Archivos.borrarArbol(temporal.raiz)
            throw e
        }
    }

    /** Carpetas de datos, registro y enlace a los modelos compartidos. Se puede repetir. */
    fun prepararHome(carpeta: CarpetaVersion, v: VersionInstalada) {
        for (sub in CARPETAS_DATOS) Files.createDirectories(carpeta.datos.resolve(sub))
        Files.createDirectories(carpeta.registro)
        Files.createDirectories(carpeta.home.resolve("config"))
        Files.createDirectories(rutas.modelosCompartidos)
        enlaces.enlazarCarpeta(carpeta.modelos, rutas.modelosCompartidos)
        Registro.escribir(carpeta, Registro.para(Herramienta.MOTOR, v.motor.version, carpeta, plataforma), Herramienta.MOTOR)
        for ((clave, pieza) in v.apps) {
            val h = Herramienta.desdeClave(clave) ?: continue
            Registro.escribir(carpeta, Registro.para(h, pieza.version, carpeta, plataforma), h)
        }
    }

    private fun instalarPieza(
        h: Herramienta,
        p: Paquete,
        carpeta: CarpetaVersion,
        avisar: (EventoInstalacion) -> Unit,
        cancelado: () -> Boolean,
    ) {
        val archivo = rutas.descargas.resolve(Descargas.nombreDeArchivo(p.url))
        Descargas.bajar(fuente, p.url, p.sha256, archivo, { r, t -> avisar(EventoInstalacion.Bajando(h, r, t)) }, cancelado)
        avisar(EventoInstalacion.Extrayendo(h))
        // Los paquetes de apps traen su carpeta de primer nivel (FunshiEngineAI/...);
        // se quita y se pone con el nombre fijo para que las rutas no dependan del zip.
        Extraccion.extraer(archivo, h.carpetaEn(carpeta), quitarRaiz = true)
        val exe = h.ejecutableEn(carpeta, plataforma)
        if (!Files.isRegularFile(exe)) {
            throw IOException("El paquete de ${h.nombre} no trae ${h.rutaEjecutable(plataforma)}")
        }
    }

    companion object {
        val CARPETAS_DATOS = listOf("Proyects", "Configuraciones", "Exportaciones", "Toolchains", "Mods")
    }
}

/** Enlaces de carpeta: symlink en Linux, junction en Windows (no pide permisos). */
open class Enlaces(private val plataforma: Plataforma) {
    open fun enlazarCarpeta(enlace: Path, destino: Path) {
        if (Files.isSymbolicLink(enlace) || Archivos.esJunction(enlace)) {
            if (runCatching { enlace.toRealPath() == destino.toRealPath() }.getOrDefault(false)) return
            Files.delete(enlace)
        } else if (Files.isDirectory(enlace)) {
            // Ya hay una carpeta real (por ejemplo, de una migracion): se respeta.
            return
        }
        Files.createDirectories(enlace.parent)
        if (plataforma.esWindows) {
            val p = ProcessBuilder("cmd", "/c", "mklink", "/J", enlace.toString(), destino.toString())
                .redirectErrorStream(true).start()
            p.inputStream.readAllBytes()
            if (p.waitFor() != 0) Files.createDirectories(enlace)
        } else {
            try {
                Files.createSymbolicLink(enlace, destino)
            } catch (_: IOException) {
                Files.createDirectories(enlace)
            } catch (_: UnsupportedOperationException) {
                Files.createDirectories(enlace)
            }
        }
    }
}
