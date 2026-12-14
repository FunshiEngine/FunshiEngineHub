package funshi.hub.nucleo

/** Un motor mas nuevo que todos los instalados. */
data class MotorNuevo(val motor: MotorCatalogo, val instaladoMasNuevo: String)

/** Una app de una version que tiene una version mas nueva para su motor. */
data class AppNueva(val version: String, val herramienta: Herramienta, val instalada: String, val nueva: AppCatalogo)

/** Una version de Funshi Hub mas nueva que la que corre, con su instalador si lo hay. */
data class HubNuevo(val version: String, val instalador: String?, val pagina: String)

/**
 * Lo que hay para actualizar: el motor, las apps de cada version y el propio
 * Hub. No baja ni instala nada; la pantalla decide que ofrecer.
 */
object Actualizaciones {
    /**
     * El motor estable mas nuevo del catalogo si es mas nuevo que todas las
     * versiones instaladas (las importadas cuentan, las beta del catalogo no).
     */
    fun motorNuevo(c: Catalogo, instaladas: List<VersionInstalada>, p: Plataforma): MotorNuevo? {
        val ultimo = c.motoresPara(p).firstOrNull { it.canal == "estable" } ?: return null
        val masNuevo = instaladas.map { it.motor.version }.filter { Versiones.esValida(it) }
            .maxWithOrNull { a, b -> Versiones.comparar(a, b) }
            ?: return null
        return if (Versiones.comparar(ultimo.version, masNuevo) > 0) MotorNuevo(ultimo, masNuevo) else null
    }

    /**
     * Apps de `v` para las que el catalogo recomienda una version mas nueva:
     * la que fija el motor de `v`, o la ultima publicada si no fija ninguna.
     */
    fun appsNuevas(c: Catalogo, v: VersionInstalada, p: Plataforma): List<AppNueva> {
        val motor = c.motor(v.motor.version)
        return v.apps.mapNotNull { (clave, pieza) ->
            val h = Herramienta.desdeClave(clave)?.takeIf { it.esApp } ?: return@mapNotNull null
            val nueva = (if (motor != null) c.appPara(motor, h, p) else c.ultimaApp(h, p)) ?: return@mapNotNull null
            if (Versiones.comparar(nueva.version, pieza.version) > 0) AppNueva(v.id, h, pieza.version, nueva) else null
        }
    }

    /** La ultima release estable de Funshi Hub, con el MSI y el DEB que publica. */
    fun ultimoHub(releases: List<ReleaseGitHub>): HubCatalogo? {
        val ultima = releases.filter { !it.draft && !it.prerelease && it.version != null }
            .maxWithOrNull { a, b -> Versiones.comparar(a.version!!, b.version!!) } ?: return null
        val version = ultima.version!!
        val instaladores = Plataforma.entries.mapNotNull { p ->
            ultima.archivo(nombreInstaladorHub(version, p))?.url?.takeIf { it.startsWith("https://") }?.let { p.clave to it }
        }.toMap()
        return HubCatalogo(version, ultima.pagina.takeIf { it.startsWith("https://") }.orEmpty(), instaladores)
    }

    /** El Hub del catalogo, si es mas nuevo que `actual` (la version que corre). */
    fun hubNuevo(c: Catalogo, actual: String, p: Plataforma): HubNuevo? {
        val hub = c.hub ?: return null
        if (!Versiones.esValida(actual) || Versiones.comparar(hub.version, actual) <= 0) return null
        return HubNuevo(hub.version, hub.instaladores[p.clave], hub.pagina)
    }

    /** Lo que publica el release del Hub: `FunshiHub-<version>-windows-x64.msi` o `-linux-x64.deb`. */
    fun nombreInstaladorHub(version: String, p: Plataforma): String =
        "FunshiHub-$version-${p.clave}." + if (p.esWindows) "msi" else "deb"

    const val REPO_HUB = "FunshiEngineHub"
}
