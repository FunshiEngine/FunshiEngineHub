package funshi.hub.nucleo

import kotlinx.serialization.Serializable

/** Un archivo descargable para una plataforma. */
@Serializable
data class Paquete(
    val url: String,
    val sha256: String,
    val tamano: Long = 0,
)

/** Version de una app recomendada para un motor. */
@Serializable
data class AppFijada(val version: String)

@Serializable
data class MotorCatalogo(
    val repo: String = Herramienta.MOTOR.repo,
    val version: String,
    val canal: String = "estable",
    val fecha: String = "",
    val notas: String = "",
    /** Clave de [Plataforma] -> paquete. */
    val paquetes: Map<String, Paquete> = emptyMap(),
    val requiere: Map<String, String> = emptyMap(),
    /** Clave de [Herramienta] -> version recomendada. */
    val apps: Map<String, AppFijada> = emptyMap(),
)

@Serializable
data class AppCatalogo(
    val version: String,
    val fecha: String = "",
    val paquetes: Map<String, Paquete> = emptyMap(),
)

/** La ultima version estable de Funshi Hub y sus instaladores. */
@Serializable
data class HubCatalogo(
    val version: String,
    val pagina: String = "",
    /** Clave de [Plataforma] -> URL del instalador (MSI o DEB). */
    val instaladores: Map<String, String> = emptyMap(),
    /** Clave de [Plataforma] -> paquete verificado con sha256 del instalador. */
    val paquetes: Map<String, Paquete> = emptyMap(),
)

/**
 * Catalogo de versiones (`catalogo.json`). El Hub lo baja de una URL fija y
 * nunca llama a la API de GitHub.
 */
@Serializable
data class Catalogo(
    val esquema: Int = 1,
    val generado: String = "",
    val motores: List<MotorCatalogo> = emptyList(),
    /** Clave de [Herramienta] -> versiones publicadas. */
    val apps: Map<String, List<AppCatalogo>> = emptyMap(),
    /** La ultima release de Funshi Hub, para avisar que hay una nueva. */
    val hub: HubCatalogo? = null,
) {
    /** Motores con paquete para la plataforma, del mas nuevo al mas viejo. */
    fun motoresPara(p: Plataforma): List<MotorCatalogo> =
        motores.filter { it.paquetes.containsKey(p.clave) }
            .sortedWith { a, b -> Versiones.comparar(b.version, a.version) }

    fun motor(version: String): MotorCatalogo? = motores.firstOrNull { it.version == version }

    fun app(h: Herramienta, version: String): AppCatalogo? =
        apps[h.clave]?.firstOrNull { it.version == version }

    /** Todas las versiones publicadas de la app para la plataforma, de la mas nueva a la mas vieja. */
    fun appsPara(h: Herramienta, p: Plataforma): List<AppCatalogo> =
        apps[h.clave].orEmpty().filter { it.paquetes.containsKey(p.clave) }
            .sortedWith { a, b -> Versiones.comparar(b.version, a.version) }

    fun ultimaApp(h: Herramienta, p: Plataforma): AppCatalogo? = appsPara(h, p).firstOrNull()

    /** La version de la app que va con el motor, o la ultima publicada si el motor no fija ninguna. */
    fun appPara(motor: MotorCatalogo, h: Herramienta, p: Plataforma): AppCatalogo? {
        val fijada = motor.apps[h.clave]?.version
        return if (fijada != null) app(h, fijada)?.takeIf { it.paquetes.containsKey(p.clave) }
        else ultimaApp(h, p)
    }

    /** La version mas nueva disponible para instalar o actualizar: prioriza la ultima publicada. */
    fun appMasNueva(motor: MotorCatalogo?, h: Herramienta, p: Plataforma): AppCatalogo? =
        ultimaApp(h, p) ?: motor?.let { appPara(it, h, p) }

    /** Problemas del catalogo; lista vacia si esta bien. */
    fun validar(): List<String> {
        val problemas = mutableListOf<String>()
        if (esquema != 1) problemas += "esquema $esquema no soportado"
        val sha = Regex("^[0-9a-f]{64}$")
        fun revisar(donde: String, paquetes: Map<String, Paquete>) {
            for ((clave, p) in paquetes) {
                if (Plataforma.desdeClave(clave) == null) problemas += "$donde: plataforma desconocida '$clave'"
                if (!p.url.startsWith("https://")) problemas += "$donde/$clave: la URL no es https"
                if (!sha.matches(p.sha256)) problemas += "$donde/$clave: sha256 inválido"
            }
        }
        motores.groupBy { it.version }.filter { it.value.size > 1 }
            .forEach { problemas += "motor ${it.key} repetido" }
        for (m in motores) {
            if (!Versiones.esValida(m.version)) problemas += "motor: versión inválida '${m.version}'"
            revisar("motor ${m.version}", m.paquetes)
            for ((clave, fijada) in m.apps) {
                val h = Herramienta.desdeClave(clave)
                if (h == null || !h.esApp) problemas += "motor ${m.version}: app desconocida '$clave'"
                else if (app(h, fijada.version) == null)
                    problemas += "motor ${m.version}: ${h.nombre} ${fijada.version} no está en el catálogo"
            }
        }
        hub?.let { hb ->
            if (!Versiones.esValida(hb.version)) problemas += "hub: versión inválida '${hb.version}'"
            for ((clave, url) in hb.instaladores) {
                if (Plataforma.desdeClave(clave) == null) problemas += "hub: plataforma desconocida '$clave'"
                if (!url.startsWith("https://")) problemas += "hub/$clave: la URL no es https"
            }
            revisar("hub ${hb.version}", hb.paquetes)
        }
        for ((clave, lista) in apps) {
            val h = Herramienta.desdeClave(clave)
            if (h == null || !h.esApp) problemas += "app desconocida '$clave'"
            for (a in lista) revisar("$clave ${a.version}", a.paquetes)
        }
        return problemas
    }
}
