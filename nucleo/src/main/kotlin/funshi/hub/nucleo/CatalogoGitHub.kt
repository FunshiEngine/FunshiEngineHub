package funshi.hub.nucleo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/** Una release de GitHub, con lo que el Hub usa de la API. */
@Serializable
data class ReleaseGitHub(
    @SerialName("tag_name") val tag: String,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("published_at") val publicada: String? = null,
    @SerialName("html_url") val pagina: String = "",
    val body: String? = null,
    val assets: List<ArchivoGitHub> = emptyList(),
) {
    /** La version del tag sin la `v` del principio, o null si no es X.Y.Z. */
    val version: String? get() = tag.removePrefix("v").takeIf { Versiones.esValida(it) }

    fun archivo(nombre: String): ArchivoGitHub? = assets.firstOrNull { it.nombre == nombre }
}

/** Un archivo de una release. `digest` lo da la API como `sha256:<hex>`. */
@Serializable
data class ArchivoGitHub(
    @SerialName("name") val nombre: String,
    @SerialName("browser_download_url") val url: String,
    @SerialName("size") val tamano: Long = 0,
    val digest: String? = null,
) {
    val sha256: String?
        get() = digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase()
            ?.takeIf { SHA.matches(it) }

    private companion object {
        val SHA = Regex("^[0-9a-f]{64}$")
    }
}

/**
 * `hub.json` que publica cada release del motor: las apps con las que se probo
 * esa version y el JDK que pide.
 */
@Serializable
data class AppsDelMotor(
    val esquema: Int = 1,
    val motor: String = "",
    /** Clave de [Herramienta] -> version. */
    val apps: Map<String, String> = emptyMap(),
    val jdk: String = "",
)

/**
 * Arma el [Catalogo] leyendo las releases de los repos de la organizacion.
 *
 * Son 5 pedidos a la API (uno por repo), asi que alcanza con el limite sin
 * token de GitHub mientras se guarde la copia un rato ([CatalogoRemoto]). Los
 * `hub.json` y `SHA256SUMS.txt` se bajan por la URL de descarga, que no cuenta
 * para ese limite.
 */
class CatalogoGitHub(
    private val fuente: Fuente,
    private val organizacion: String = ORGANIZACION,
    private val api: String = API,
) {
    /** Releases de un repo, sin borradores, de la API de GitHub. */
    fun releases(repo: String): List<ReleaseGitHub> {
        val (entrada, _) = fuente.abrir("$api/repos/$organizacion/$repo/releases?per_page=$POR_PAGINA")
        val texto = entrada.use { String(it.readNBytes(MAXIMO), Charsets.UTF_8) }
        return HubJson.decodeFromString(ListSerializer(ReleaseGitHub.serializer()), texto).filterNot { it.draft }
    }

    fun cargar(): Catalogo {
        val porRepo = mutableMapOf<Herramienta, List<ReleaseGitHub>>()
        val errores = mutableListOf<String>()
        for (h in Herramienta.entries) {
            runCatching { releases(h.repo) }
                .onSuccess { porRepo[h] = it }
                .onFailure { errores += "${h.repo}: ${it.message}" }
        }
        if (porRepo[Herramienta.MOTOR] == null) {
            throw java.io.IOException("No se pudieron leer las releases del motor (${errores.joinToString("; ")})")
        }
        val hub = runCatching { Actualizaciones.ultimoHub(releases(Actualizaciones.REPO_HUB), ::leerTexto) }.getOrNull()
        return armar(porRepo, ::leerTexto).copy(hub = hub)
    }

    private fun leerTexto(url: String): String? = runCatching {
        val (entrada, _) = fuente.abrir(url)
        entrada.use { String(it.readNBytes(MAXIMO_CHICO), Charsets.UTF_8) }
    }.getOrNull()

    companion object {
        const val ORGANIZACION = "FunshiEngine"
        const val API = "https://api.github.com"
        const val POR_PAGINA = 30

        /** Motores, del mas nuevo al mas viejo, de los que se lee `hub.json`. */
        const val MOTORES_CON_HUB_JSON = 3
        private const val MAXIMO = 8 * 1024 * 1024
        private const val MAXIMO_CHICO = 256 * 1024

        /** `FunshiEngineGL-<version>-windows-x64.zip` o `-linux-x64.tar.gz`. */
        fun nombrePaqueteMotor(version: String, p: Plataforma): String =
            "${Herramienta.MOTOR.carpeta}-$version-${p.clave}${p.extensionPaquete}"

        /** Las apps publican con nombre fijo: `FunshiEngineCLI-windows-x64.zip`. */
        fun nombrePaqueteApp(h: Herramienta, p: Plataforma): String = "${h.repo}-${p.clave}${p.extensionPaquete}"

        /**
         * Arma el catalogo con las releases de cada repo. `leer` baja un
         * archivo chico de una release (`hub.json`, `SHA256SUMS.txt`), o null.
         */
        fun armar(porRepo: Map<Herramienta, List<ReleaseGitHub>>, leer: (String) -> String?): Catalogo {
            val apps = Herramienta.apps.associate { h ->
                h.clave to porRepo[h].orEmpty().mapNotNull { r ->
                    val version = r.version ?: return@mapNotNull null
                    val paquetes = paquetes(r, leer) { nombrePaqueteApp(h, it) }
                    if (paquetes.isEmpty()) null
                    else AppCatalogo(version = version, fecha = fecha(r), paquetes = paquetes)
                }.distinctBy { it.version }
            }.filterValues { it.isNotEmpty() }

            val motores = porRepo[Herramienta.MOTOR].orEmpty()
                .mapNotNull { r -> r.version?.let { it to r } }
                .distinctBy { it.first }
                .sortedWith { a, b -> Versiones.comparar(b.first, a.first) }
                .mapNotNull { (version, r) ->
                    val paquetes = paquetes(r, leer) { nombrePaqueteMotor(version, it) }
                    if (paquetes.isEmpty()) null
                    else MotorCatalogo(
                        version = version,
                        canal = if (r.prerelease) "beta" else "estable",
                        fecha = fecha(r),
                        notas = r.body.orEmpty().take(2000),
                        paquetes = paquetes,
                    ) to r
                }
                .mapIndexed { i, (m, r) ->
                    if (i >= MOTORES_CON_HUB_JSON) return@mapIndexed m
                    val hubJson = r.archivo(HUB_JSON)?.let { leer(it.url) }
                        ?.let { runCatching { HubJson.decodeFromString(AppsDelMotor.serializer(), it) }.getOrNull() }
                        ?: return@mapIndexed m
                    // Solo se fijan apps que estan en el catalogo; si no, validar() lo rechazaria entero.
                    val fijadas = hubJson.apps.filter { (clave, v) ->
                        apps[clave].orEmpty().any { it.version == v.removePrefix("v") }
                    }.mapValues { AppFijada(it.value.removePrefix("v")) }
                    m.copy(
                        apps = fijadas,
                        requiere = if (hubJson.jdk.isNotBlank()) mapOf("jdk" to hubJson.jdk) else emptyMap(),
                    )
                }
            return Catalogo(esquema = 1, generado = Versiones.ahora(), motores = motores, apps = apps)
        }

        const val HUB_JSON = "hub.json"
        val SUMAS = listOf("SHA256SUMS.txt", "SHA256SUMS", "sha256sums.txt")

        private fun fecha(r: ReleaseGitHub): String = r.publicada.orEmpty().take(10)

        private fun paquetes(
            r: ReleaseGitHub,
            leer: (String) -> String?,
            nombre: (Plataforma) -> String,
        ): Map<String, Paquete> {
            val encontrados = Plataforma.entries.mapNotNull { p -> r.archivo(nombre(p))?.let { p to it } }
            if (encontrados.isEmpty()) return emptyMap()
            val sumas by lazy {
                SUMAS.firstNotNullOfOrNull { n -> r.archivo(n)?.let { leer(it.url) } }?.let(::leerSumas).orEmpty()
            }
            return encontrados.mapNotNull { (p, a) ->
                if (!a.url.startsWith("https://")) return@mapNotNull null
                val sha = a.sha256 ?: sumas[a.nombre] ?: return@mapNotNull null
                p.clave to Paquete(url = a.url, sha256 = sha, tamano = a.tamano)
            }.toMap()
        }

        /** Lineas `<sha256>  <archivo>` (o `<sha256> *<archivo>`) de `sha256sum`. */
        fun leerSumas(texto: String): Map<String, String> {
            val linea = Regex("^([0-9a-fA-F]{64})\\s+\\*?(.+)$")
            return texto.lineSequence().mapNotNull { linea.matchEntire(it.trim()) }
                .associate { it.groupValues[2].trim() to it.groupValues[1].lowercase() }
        }
    }
}
