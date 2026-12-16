package funshi.hub.nucleo

/** Un motor mas nuevo que todos los instalados. */
data class MotorNuevo(val motor: MotorCatalogo, val instaladoMasNuevo: String)

/** Una app de una version que tiene una version mas nueva para su motor. */
data class AppNueva(val version: String, val herramienta: Herramienta, val instalada: String, val nueva: AppCatalogo)

/** Una version de Funshi Hub mas nueva que la que corre, con su instalador si lo hay. */
data class HubNuevo(
    val version: String,
    val instalador: String?,
    val pagina: String,
    val paquete: Paquete? = null,
)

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
     * Apps de `v` para las que hay una version mas nueva publicada en el catalogo.
     */
    fun appsNuevas(c: Catalogo, v: VersionInstalada, p: Plataforma): List<AppNueva> {
        val motor = c.motor(v.motor.version)
        return v.apps.mapNotNull { (clave, pieza) ->
            val h = Herramienta.desdeClave(clave)?.takeIf { it.esApp } ?: return@mapNotNull null
            val nueva = c.appMasNueva(motor, h, p) ?: return@mapNotNull null
            if (Versiones.comparar(nueva.version, pieza.version) > 0) AppNueva(v.id, h, pieza.version, nueva) else null
        }
    }

    /** La ultima release estable de Funshi Hub, con el MSI y el DEB que publica y sus sha256. */
    fun ultimoHub(releases: List<ReleaseGitHub>, leer: (String) -> String? = { null }): HubCatalogo? {
        val ultima = releases.filter { !it.draft && !it.prerelease && it.version != null }
            .maxWithOrNull { a, b -> Versiones.comparar(a.version!!, b.version!!) } ?: return null
        val version = ultima.version!!
        val encontrados = Plataforma.entries.mapNotNull { p ->
            ultima.archivo(nombreInstaladorHub(version, p))
                ?.takeIf { it.url.startsWith("https://") }
                ?.let { p to it }
        }
        val instaladores = encontrados.associate { (p, a) -> p.clave to a.url }
        val sumas by lazy {
            CatalogoGitHub.SUMAS.firstNotNullOfOrNull { n -> ultima.archivo(n)?.let { leer(it.url) } }
                ?.let(CatalogoGitHub::leerSumas).orEmpty()
        }
        val paquetes = encontrados.mapNotNull { (p, a) ->
            val sha = a.sha256 ?: sumas[a.nombre] ?: return@mapNotNull null
            p.clave to Paquete(url = a.url, sha256 = sha, tamano = a.tamano)
        }.toMap()
        return HubCatalogo(
            version = version,
            pagina = ultima.pagina.takeIf { it.startsWith("https://") }.orEmpty(),
            instaladores = instaladores,
            paquetes = paquetes,
        )
    }

    /** El Hub del catalogo, si es mas nuevo que `actual` (la version que corre). */
    fun hubNuevo(c: Catalogo, actual: String, p: Plataforma): HubNuevo? {
        val hub = c.hub ?: return null
        if (!Versiones.esValida(actual) || Versiones.comparar(hub.version, actual) <= 0) return null
        val paquete = hub.paquetes[p.clave]
        return HubNuevo(hub.version, paquete?.url ?: hub.instaladores[p.clave], hub.pagina, paquete)
    }

    /** Lo que publica el release del Hub: `FunshiHub-<version>-windows-x64.msi` o `-linux-x64.deb`. */
    fun nombreInstaladorHub(version: String, p: Plataforma): String =
        "FunshiHub-$version-${p.clave}." + if (p.esWindows) "msi" else "deb"

    const val REPO_HUB = "FunshiEngineHub"
}
