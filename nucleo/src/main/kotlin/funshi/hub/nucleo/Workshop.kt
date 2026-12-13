package funshi.hub.nucleo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant

/*
 * Cliente de la API del Workshop de la web (`/api/v1`). El catalogo y las
 * fichas son publicos; bajar algo y ver la biblioteca piden la cuenta
 * conectada desde el Hub (ver CuentaWorkshop y ConexionNavegador).
 */

@Serializable
data class CreadorWorkshop(
    val nombre: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
data class VersionWorkshop(
    val id: String,
    val version: String,
    @SerialName("rango_motor") val rangoMotor: String = "",
    val plataformas: List<String> = emptyList(),
    @SerialName("codigo_nativo") val codigoNativo: Boolean = false,
    /** Id del manifiesto (Autor.Nombre): une la publicacion con el `.fmod` instalado. */
    @SerialName("mod_id") val modId: String? = null,
    val licencia: String = "",
    val notas: String = "",
    val tamano: Long? = null,
    val sha256: String? = null,
    val creada: String = "",
)

@Serializable
data class ItemWorkshop(
    val slug: String,
    val tipo: String,
    val titulo: String,
    val resumen: String = "",
    val creador: CreadorWorkshop = CreadorWorkshop(),
    @SerialName("precio_centavos") val precioCentavos: Long = 0,
    val moneda: String = "ARS",
    val descargas: Long = 0,
    @SerialName("miniatura_url") val miniaturaUrl: String? = null,
    val actualizada: String = "",
    /** Ultima version aprobada. */
    val ultima: VersionWorkshop? = null,
) {
    val esMod: Boolean get() = tipo == TIPO_MOD
    val esGratis: Boolean get() = precioCentavos == 0L

    companion object {
        const val TIPO_MOD = "mod"
    }
}

@Serializable
data class PaginaWorkshop(
    val items: List<ItemWorkshop> = emptyList(),
    val pagina: Int = 1,
    val total: Int = 0,
)

@Serializable
data class CapturaWorkshop(val url: String, val ancho: Int = 0, val alto: Int = 0)

@Serializable
data class FichaWorkshop(
    val slug: String,
    val tipo: String,
    val titulo: String,
    val resumen: String = "",
    val creador: CreadorWorkshop = CreadorWorkshop(),
    @SerialName("precio_centavos") val precioCentavos: Long = 0,
    val moneda: String = "ARS",
    val descargas: Long = 0,
    @SerialName("miniatura_url") val miniaturaUrl: String? = null,
    val actualizada: String = "",
    val ultima: VersionWorkshop? = null,
    val descripcion: String = "",
    val etiquetas: List<String> = emptyList(),
    val capturas: List<CapturaWorkshop> = emptyList(),
    val versiones: List<VersionWorkshop> = emptyList(),
) {
    fun comoItem() = ItemWorkshop(slug, tipo, titulo, resumen, creador, precioCentavos, moneda, descargas, miniaturaUrl, actualizada, ultima)
}

@Serializable
data class UsuarioWorkshop(
    val id: String,
    val nombre: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("url_perfil") val urlPerfil: String? = null,
)

@Serializable
data class TokensWorkshop(
    val acceso: String,
    val renovar: String,
    @SerialName("expira_en") val expiraEn: Long = 900,
    val usuario: UsuarioWorkshop,
)

@Serializable
data class DescargaWorkshop(
    val url: String,
    val sha256: String,
    val tamano: Long,
    val nombre: String = "",
    val expira: String = "",
)

@Serializable
data class EntradaBiblioteca(
    val slug: String,
    val titulo: String = "",
    val tipo: String = "",
    @SerialName("mod_id") val modId: String? = null,
    @SerialName("ultima_version") val ultimaVersion: String? = null,
    val agregada: String = "",
)

@Serializable
private data class ErrorJson(val error: String = "", val mensaje: String = "")

/** La API respondio con un error. `codigo` es el estado HTTP. */
open class ErrorWorkshop(val codigo: Int, mensaje: String) : IOException(mensaje)

/** El token de renovar ya no sirve: hay que conectar la cuenta de nuevo. */
class SesionVencida : ErrorWorkshop(401, "La sesión del Workshop se cerró. Conectá tu cuenta de nuevo.")

enum class OrdenWorkshop(val clave: String, val nombre: String) {
    DESCARGAS("descargas", "Más bajados"),
    RECIENTES("recientes", "Recientes"),
}

private val JsonApi = Json { ignoreUnknownKeys = true; explicitNulls = false }

/**
 * Direccion base del Workshop. Solo https, salvo en la propia computadora
 * (`localhost` o `127.0.0.1`) para probar el sitio en desarrollo.
 */
object DireccionWorkshop {
    fun normalizar(texto: String): String {
        val t = texto.trim().trimEnd('/')
        val u = runCatching { URI(t) }.getOrNull()
        require(u != null && u.host != null && u.rawQuery == null && u.rawFragment == null) { "No es una dirección válida: $texto" }
        require(u.scheme == "https" || (u.scheme == "http" && esLocal(u.host))) {
            "El Workshop tiene que usar https (http solo en esta computadora)"
        }
        return t
    }

    fun esLocal(host: String): Boolean = host == "localhost" || host == "127.0.0.1" || host == "[::1]"

    /** Variable que gana sobre lo guardado, para probar contra el sitio en desarrollo. */
    const val VARIABLE = "FUNSHI_WORKSHOP_URL"
}

/** Fuente para las URL firmadas que da el Workshop: https, o http en la propia computadora. */
class FuenteWorkshop(private val cliente: HttpClient = clienteWorkshop()) : Fuente {
    override fun abrir(url: String): Pair<InputStream, Long> {
        val u = URI(url)
        require(u.scheme == "https" || (u.scheme == "http" && DireccionWorkshop.esLocal(u.host ?: ""))) {
            "Solo se baja por https"
        }
        val r = cliente.send(
            HttpRequest.newBuilder(u).header("User-Agent", "FunshiHub").timeout(Duration.ofMinutes(10)).GET().build(),
            HttpResponse.BodyHandlers.ofInputStream(),
        )
        if (r.statusCode() !in 200..299) {
            r.body().close()
            throw IOException("La descarga respondió ${r.statusCode()}")
        }
        return r.body() to r.headers().firstValueAsLong("Content-Length").orElse(-1)
    }
}

fun clienteWorkshop(): HttpClient = HttpClient.newBuilder()
    .followRedirects(HttpClient.Redirect.NORMAL)
    .connectTimeout(Duration.ofSeconds(15))
    .build()

/** Llamadas a `/api/v1`. No guarda nada: la cuenta la maneja [CuentaWorkshop]. */
class ApiWorkshop(base: String, private val cliente: HttpClient = clienteWorkshop()) {
    val base: String = DireccionWorkshop.normalizar(base)

    fun catalogo(
        tipo: String? = null,
        busqueda: String = "",
        motor: String? = null,
        orden: OrdenWorkshop = OrdenWorkshop.DESCARGAS,
        pagina: Int = 1,
    ): PaginaWorkshop {
        val q = buildList {
            tipo?.let { add("tipo" to it) }
            busqueda.trim().takeIf { it.isNotEmpty() }?.let { add("q" to it) }
            motor?.let { add("motor" to it) }
            add("orden" to orden.clave)
            add("pagina" to pagina.toString())
        }
        return leer(get("/api/v1/catalogo", q), PaginaWorkshop.serializer())
    }

    fun ficha(slug: String): FichaWorkshop {
        require(Regex("^[a-z0-9]+(-[a-z0-9]+)*$").matches(slug)) { "Publicación inválida: $slug" }
        return leer(get("/api/v1/publicaciones/$slug"), FichaWorkshop.serializer())
    }

    fun yo(acceso: String): UsuarioWorkshop = leer(get("/api/v1/yo", token = acceso), UsuarioWorkshop.serializer())

    fun biblioteca(acceso: String): List<EntradaBiblioteca> =
        leer(get("/api/v1/biblioteca", token = acceso), kotlinx.serialization.builtins.ListSerializer(EntradaBiblioteca.serializer()))

    fun descarga(acceso: String, version: String): DescargaWorkshop =
        leer(post("/api/v1/descargas", buildJsonObject { put("version", version) }.toString(), acceso), DescargaWorkshop.serializer())

    fun canjear(codigo: String, verificador: String): TokensWorkshop = leer(
        post("/api/v1/hub/token", buildJsonObject { put("tipo", "codigo"); put("codigo", codigo); put("verificador", verificador) }.toString()),
        TokensWorkshop.serializer(),
    )

    fun renovar(renovar: String): TokensWorkshop = leer(
        post("/api/v1/hub/token", buildJsonObject { put("tipo", "renovar"); put("renovar", renovar) }.toString()),
        TokensWorkshop.serializer(),
    )

    fun salir(renovar: String) {
        post("/api/v1/hub/salir", buildJsonObject { put("renovar", renovar) }.toString())
    }

    /** Direccion de la pagina que conecta el Hub con la cuenta. */
    fun urlConectar(puerto: Int, estado: String, desafio: String, equipo: String): String =
        "$base/hub/conectar?puerto=$puerto&estado=${enc(estado)}&desafio=${enc(desafio)}&metodo=S256&nombre=${enc(equipo)}"

    fun urlFicha(slug: String): String = "$base/p/$slug"

    private fun get(ruta: String, consulta: List<Pair<String, String>> = emptyList(), token: String? = null): String {
        val q = if (consulta.isEmpty()) "" else "?" + consulta.joinToString("&") { (k, v) -> "$k=${enc(v)}" }
        return enviar(HttpRequest.newBuilder(URI.create(base + ruta + q)).GET(), token)
    }

    private fun post(ruta: String, cuerpo: String, token: String? = null): String =
        enviar(
            HttpRequest.newBuilder(URI.create(base + ruta))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo)),
            token,
        )

    private fun enviar(b: HttpRequest.Builder, token: String?): String {
        b.header("Accept", "application/json").header("User-Agent", "FunshiHub").timeout(Duration.ofSeconds(30))
        token?.let { b.header("Authorization", "Bearer $it") }
        val r = cliente.send(b.build(), HttpResponse.BodyHandlers.ofInputStream())
        val texto = r.body().use { String(it.readNBytes(MAXIMO), Charsets.UTF_8) }
        if (r.statusCode() in 200..299) return texto
        val e = runCatching { JsonApi.decodeFromString(ErrorJson.serializer(), texto) }.getOrNull()
        val mensaje = e?.mensaje?.takeIf { it.isNotBlank() } ?: when (r.statusCode()) {
            401 -> "Hace falta conectar la cuenta"
            403 -> "Tu cuenta no tiene permiso para esto"
            404 -> "No está en el Workshop"
            429 -> "Demasiados pedidos seguidos. Probá en un rato."
            else -> "El Workshop respondió ${r.statusCode()}"
        }
        throw ErrorWorkshop(r.statusCode(), mensaje)
    }

    private fun <T> leer(texto: String, s: kotlinx.serialization.KSerializer<T>): T =
        runCatching { JsonApi.decodeFromString(s, texto) }
            .getOrElse { throw IOException("El Workshop respondió algo que el Hub no entiende") }

    companion object {
        private const val MAXIMO = 4 * 1024 * 1024
        fun enc(s: String): String = URLEncoder.encode(s, Charsets.UTF_8)
    }
}

/** `<HUB>/cuenta-workshop.json`: la cuenta conectada. El token de acceso queda solo en memoria. */
@Serializable
data class CuentaGuardada(
    val base: String,
    val renovar: String,
    val usuario: UsuarioWorkshop,
)

/**
 * La cuenta del Workshop conectada en este Hub. Guarda el token de renovar
 * en un archivo que solo lee el usuario y renueva el de acceso cuando vence.
 */
class CuentaWorkshop(
    private val archivo: Path,
    private val ahora: () -> Instant = Instant::now,
) {
    private var guardada: CuentaGuardada? = leerArchivo()
    private var acceso: String? = null
    private var vence: Instant = Instant.EPOCH

    val usuario: UsuarioWorkshop? @Synchronized get() = guardada?.usuario
    fun conectadaA(base: String): Boolean = guardada?.base == base

    @Synchronized
    fun guardar(base: String, t: TokensWorkshop) {
        val c = CuentaGuardada(base, t.renovar, t.usuario)
        Archivos.escribirAtomico(archivo, HubJson.encodeToString(CuentaGuardada.serializer(), c))
        soloDelUsuario(archivo)
        guardada = c
        acceso = t.acceso
        vence = ahora().plusSeconds((t.expiraEn - 30).coerceAtLeast(0))
    }

    /** Token de acceso vigente; lo renueva si hace falta. */
    @Synchronized
    fun acceso(api: ApiWorkshop, forzar: Boolean = false): String {
        val g = guardada?.takeIf { it.base == api.base } ?: throw ErrorWorkshop(401, "Conectá tu cuenta del Workshop")
        acceso?.takeIf { !forzar && ahora().isBefore(vence) }?.let { return it }
        val t = try {
            api.renovar(g.renovar)
        } catch (e: ErrorWorkshop) {
            if (e.codigo == 400 || e.codigo == 401) {
                olvidar()
                throw SesionVencida()
            }
            throw e
        }
        guardar(g.base, t)
        return t.acceso
    }

    /** Corre una llamada con token; si vencio a mitad de camino, renueva y la repite una vez. */
    fun <T> conToken(api: ApiWorkshop, llamada: (String) -> T): T = try {
        llamada(acceso(api))
    } catch (e: ErrorWorkshop) {
        if (e.codigo != 401 || e is SesionVencida) throw e
        llamada(acceso(api, forzar = true))
    }

    /** Desconecta: avisa a la web (si se puede) y borra lo guardado. */
    fun salir(api: ApiWorkshop?) {
        val r = synchronized(this) { guardada?.renovar }
        if (api != null && r != null) runCatching { api.salir(r) }
        olvidar()
    }

    @Synchronized
    private fun olvidar() {
        guardada = null
        acceso = null
        Files.deleteIfExists(archivo)
    }

    private fun leerArchivo(): CuentaGuardada? =
        if (Files.isRegularFile(archivo)) runCatching { HubJson.decodeFromString(CuentaGuardada.serializer(), Files.readString(archivo)) }.getOrNull()
        else null

    private fun soloDelUsuario(p: Path) {
        runCatching {
            Files.setPosixFilePermissions(p, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"))
        }
    }
}

/** En que quedo una publicacion respecto de lo que hay en la carpeta Mods. */
enum class EstadoEnCarpeta { NO_ESTA, INSTALADO, DESACTIVADO, ACTUALIZABLE }

/** Se puede usar en la version elegida? null si si; si no, el motivo. */
object CompatibilidadWorkshop {
    fun motivo(v: VersionWorkshop, versionMotor: String, plataforma: Plataforma): String? {
        if (v.rangoMotor.isNotBlank()) {
            val rango = runCatching { RangoMotor.leer(v.rangoMotor) }.getOrNull()
            val motor = runCatching { VersionMod.leer(versionMotor) }.getOrNull()
            if (rango != null && motor != null && !rango.contiene(motor)) return "Es para el motor ${rango.legible()}"
        }
        if (v.codigoNativo && v.plataformas.isNotEmpty() && plataforma.claveWorkshop !in v.plataformas) {
            return "No está para ${plataforma.nombreWorkshop}"
        }
        return null
    }

    fun estado(modId: String?, ultima: String?, instalados: List<ModInstalado>): EstadoEnCarpeta {
        if (modId == null) return EstadoEnCarpeta.NO_ESTA
        val m = instalados.firstOrNull { it.paquete.manifiesto?.id == modId } ?: return EstadoEnCarpeta.NO_ESTA
        if (!m.activo) return EstadoEnCarpeta.DESACTIVADO
        val local = m.paquete.manifiesto?.version?.let { runCatching { VersionMod.leer(it) }.getOrNull() }
        val remota = ultima?.let { runCatching { VersionMod.leer(it) }.getOrNull() }
        return if (local != null && remota != null && remota > local) EstadoEnCarpeta.ACTUALIZABLE else EstadoEnCarpeta.INSTALADO
    }
}

val Plataforma.claveWorkshop: String get() = if (esWindows) "windows" else "linux"
val Plataforma.nombreWorkshop: String get() = if (esWindows) "Windows" else "Linux"

/** Baja una version del Workshop, la revisa y la deja en una carpeta Mods. */
object InstalarWorkshop {
    /** Mas grande que esto no se baja: el Workshop tampoco lo acepta. */
    const val MAXIMO = 512L * 1024 * 1024

    fun instalar(
        api: ApiWorkshop,
        cuenta: CuentaWorkshop,
        version: VersionWorkshop,
        carpeta: Path,
        temporal: Path,
        fuente: Fuente = FuenteWorkshop(),
        progreso: Progreso = Progreso { _, _ -> },
        cancelado: () -> Boolean = { false },
    ): Mods.ResultadoAgregar.Agregado {
        val d = cuenta.conToken(api) { api.descarga(it, version.id) }
        require(Regex("^[0-9a-fA-F]{64}$").matches(d.sha256)) { "El Workshop no mandó la huella del archivo" }
        if (version.sha256 != null && !version.sha256.equals(d.sha256, ignoreCase = true)) {
            throw ErrorDeVerificacion("La descarga no coincide con la versión publicada")
        }
        if (d.tamano <= 0 || d.tamano > MAXIMO) throw IOException("El archivo pesa demasiado para un mod")
        Files.createDirectories(temporal)
        val archivo = Files.createTempFile(temporal, "workshop-", ".fmod")
        try {
            Descargas.bajar(fuente, d.url, d.sha256, archivo, progreso, cancelado)
            if (Files.size(archivo) != d.tamano) throw ErrorDeVerificacion("El archivo bajado no tiene el tamaño esperado")
            val p = Mods.leerPaquete(archivo)
            val m = p.manifiesto ?: throw IOException("El Workshop entregó un mod que el motor no carga: ${p.error}")
            if (version.modId != null && m.id != version.modId) {
                throw ErrorDeVerificacion("El archivo trae ${m.id} y la publicación es ${version.modId}")
            }
            return when (val r = Mods.agregar(carpeta, archivo)) {
                is Mods.ResultadoAgregar.Agregado -> r
                is Mods.ResultadoAgregar.Rechazado -> throw IOException(r.motivo)
            }
        } finally {
            Files.deleteIfExists(archivo)
        }
    }
}
