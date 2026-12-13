package funshi.hub.app.estado

/** La version de Funshi Hub que corre. */
object VersionHub {
    /**
     * El lanzador de jpackage (MSI y DEB) pone `jpackage.app-version`. Corriendo
     * desde Gradle sale del recurso que arma el build con `appVersion`.
     */
    fun actual(): String =
        System.getProperty("jpackage.app-version")?.trim()?.takeIf { it.isNotEmpty() }
            ?: VersionHub::class.java.getResource("/funshi-hub.version")?.readText()?.trim()?.takeIf { it.isNotEmpty() }
            ?: "desarrollo"
}
