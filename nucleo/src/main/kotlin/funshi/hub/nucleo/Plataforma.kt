package funshi.hub.nucleo

/** Sistema y arquitectura para los que se bajan paquetes ("windows-x64", "linux-x64"). */
enum class Plataforma(val clave: String, val sufijoEjecutable: String, val extensionPaquete: String) {
    WINDOWS_X64("windows-x64", ".exe", ".zip"),
    LINUX_X64("linux-x64", "", ".tar.gz");

    val esWindows: Boolean get() = this == WINDOWS_X64

    /** `nombre` con la extension de ejecutable de la plataforma. */
    fun ejecutable(nombre: String): String = nombre + sufijoEjecutable

    companion object {
        fun actual(osName: String = System.getProperty("os.name").orEmpty()): Plataforma =
            if (osName.contains("win", ignoreCase = true)) WINDOWS_X64 else LINUX_X64

        fun desdeClave(clave: String): Plataforma? = entries.firstOrNull { it.clave == clave }
    }
}
