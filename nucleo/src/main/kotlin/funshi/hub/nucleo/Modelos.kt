package funshi.hub.nucleo

import kotlinx.serialization.Serializable

/** `<HUB>/hub.json`. */
@Serializable
data class ConfigHub(
    val esquema: Int = 1,
    /** Id de la version que abren los lanzadores. Vacio: ninguna. */
    val versionActiva: String = "",
    val tema: String = "oscuro",
    val acento: String = "",
    val idioma: String = "es",
    /** URL del catalogo de versiones. Vacio: el de la organizacion. */
    val catalogo: String = "",
    /** Direccion del Workshop de la web. Vacio: el de la organizacion, cuando este en linea. */
    val workshop: String = "",
)

/** Una pieza instalada dentro de una version. */
@Serializable
data class PiezaInstalada(
    val version: String,
    val sha256: String = "",
)

@Serializable
data class MigracionHecha(
    val desde: String,
    val fecha: String,
    val copiado: List<String> = emptyList(),
)

/** `<HUB>/v/<id>/version.json`. */
@Serializable
data class VersionInstalada(
    val esquema: Int = 1,
    val id: String,
    val nombre: String = id,
    val repoMotor: String = Herramienta.MOTOR.repo,
    val motor: PiezaInstalada,
    /** Clave de [Herramienta] -> pieza instalada. */
    val apps: Map<String, PiezaInstalada> = emptyMap(),
    /** catalogo | importada | local */
    val origen: String = "catalogo",
    val instalada: String = "",
    val migraciones: List<MigracionHecha> = emptyList(),
    /** Carpeta de la instalacion vieja de la que se importo, o vacio. */
    val importadaDe: String = "",
) {
    fun tieneApp(h: Herramienta): Boolean = apps.containsKey(h.clave)
}

/**
 * `<FUNSHI_HOME>/registry/<tool>.json`: el mismo esquema que escriben y leen
 * el motor, la CLI, AI, MCP y Assets (`schemaVersion` 1).
 */
@Serializable
data class RegistroHerramienta(
    val schemaVersion: Int = 1,
    val tool: String,
    val version: String = "",
    val executable: String = "",
    val dataDir: String = "",
    val command: String = "",
    val args: List<String> = emptyList(),
    val transport: String = "",
    val capabilities: List<String> = emptyList(),
)

/** `<proyecto>/<nombre>.fnep` del motor. */
@Serializable
data class ArchivoFnep(
    val formato: String = "",
    val version: Int = 0,
    val nombre: String = "",
    val motor: String = "",
)

/** Entrada dentro de `<Proyects>/proyectos.json`. */
@Serializable
data class EntradaRegistroProyecto(
    val nombre: String = "",
    val ruta: String = "",
)

/** `<Proyects>/proyectos.json` del motor (formato `funshi-proyectos` v1). */
@Serializable
data class RegistroProyectosArchivo(
    val formato: String = "funshi-proyectos",
    val version: Int = 1,
    val proyectos: List<EntradaRegistroProyecto> = emptyList(),
)
