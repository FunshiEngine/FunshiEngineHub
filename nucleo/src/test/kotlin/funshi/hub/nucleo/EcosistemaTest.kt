package funshi.hub.nucleo

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.Duration
import java.time.Instant
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

private const val API = "https://api.github.com/repos/FunshiEngine"
private const val DESCARGAS = "https://github.com/FunshiEngine"

private fun releasesUrl(repo: String) = "$API/$repo/releases?per_page=${CatalogoGitHub.POR_PAGINA}"

/** JSON de un asset como lo devuelve la API de GitHub. */
private fun asset(repo: String, tag: String, nombre: String, sha: String?, tamano: Long = 10): String {
    val digest = if (sha != null) """, "digest": "sha256:$sha"""" else ""
    return """{"name": "$nombre", "browser_download_url": "$DESCARGAS/$repo/releases/download/$tag/$nombre", "size": $tamano$digest, "content_type": "application/zip"}"""
}

private fun release(tag: String, assets: List<String>, prerelease: Boolean = false, draft: Boolean = false) =
    """{"tag_name": "$tag", "draft": $draft, "prerelease": $prerelease, "published_at": "2026-12-01T10:00:00Z",
        "html_url": "https://github.com/x/releases/tag/$tag", "body": "Notas de $tag", "assets": [${assets.joinToString(",")}]}"""

class CatalogoGitHubTest {
    private val a = "a".repeat(64)
    private val b = "b".repeat(64)
    private val c = "c".repeat(64)

    /** Releases de ejemplo: el motor con y sin paquete portable, AI, MCP y CLI. */
    private fun fuente(): FuenteMemoria {
        val gl = "FunshiEngineOpenGL"
        val motor = "[" + listOf(
            release("v0.7.0-beta", listOf(asset(gl, "v0.7.0-beta", "FunshiEngineGL-0.7.0-beta-linux-x64.tar.gz", a)), prerelease = true),
            release("v0.6.32", listOf(
                asset(gl, "v0.6.32", "FunshiEngineGL-0.6.32-windows-x64.zip", a),
                // Sin digest: el sha sale de SHA256SUMS.txt.
                asset(gl, "v0.6.32", "FunshiEngineGL-0.6.32-linux-x64.tar.gz", null),
                asset(gl, "v0.6.32", "SHA256SUMS.txt", null),
                asset(gl, "v0.6.32", "hub.json", null),
                asset(gl, "v0.6.32", "FunshiEngineGL-0.6.32-release-setup.exe", a),
            )),
            // Solo instaladores, como hasta v0.6.31: no se ofrece.
            release("v0.6.31", listOf(
                asset(gl, "v0.6.31", "FunshiEngineGL-0.6.31-release-setup.exe", a),
                asset(gl, "v0.6.31", "FunshiEngineGL-0.6.31-linux-x64.run", a),
            )),
            release("v0.6.40", listOf(asset(gl, "v0.6.40", "FunshiEngineGL-0.6.40-linux-x64.tar.gz", a)), draft = true),
        ).joinToString(",") + "]"
        val ai = "[" + listOf(
            release("v1.2.0", listOf(asset("FunshiEngineAI", "v1.2.0", "FunshiEngineAI-linux-x64.tar.gz", b),
                asset("FunshiEngineAI", "v1.2.0", "FunshiEngineAI-windows-x64.zip", b))),
            release("v1.1.2", listOf(asset("FunshiEngineAI", "v1.1.2", "FunshiEngineAI-linux-x64.tar.gz", c))),
        ).joinToString(",") + "]"
        val mcp = "[" + release("v0.1.1", listOf(asset("FunshiEngineMCP", "v0.1.1", "FunshiEngineMCP-linux-x64.tar.gz", c))) + "]"
        val cli = "[" + release("v0.6.2", listOf(asset("FunshiEngineCLI", "v0.6.2", "FunshiEngineCLI-linux-x64.tar.gz", null))) + "]"
        return FuenteMemoria(mutableMapOf(
            releasesUrl(gl) to motor.toByteArray(),
            releasesUrl("FunshiEngineAI") to ai.toByteArray(),
            releasesUrl("FunshiEngineMCP") to mcp.toByteArray(),
            releasesUrl("FunshiEngineCLI") to cli.toByteArray(),
            releasesUrl("FunshiEngineHub") to ("[" + release("v0.1.0", listOf(
                asset("FunshiEngineHub", "v0.1.0", "FunshiHub-0.1.0-windows-x64.msi", a),
                asset("FunshiEngineHub", "v0.1.0", "FunshiHub-0.1.0-linux-x64.deb", a))) + "]").toByteArray(),
            // Assets no responde: el catalogo sale igual, sin esa app.
            "$DESCARGAS/$gl/releases/download/v0.6.32/SHA256SUMS.txt" to
                "$a  FunshiEngineGL-0.6.32-windows-x64.zip\n$c *FunshiEngineGL-0.6.32-linux-x64.tar.gz\n".toByteArray(),
            "$DESCARGAS/$gl/releases/download/v0.6.32/hub.json" to
                """{"esquema":1,"motor":"0.6.32","apps":{"ai":"1.1.2","mcp":"v0.1.1","cli":"9.9.9"},"jdk":"17"}""".toByteArray(),
        ))
    }

    @Test
    fun armaElCatalogoConLasReleases() {
        val f = fuente()
        val cat = CatalogoGitHub(f).cargar()
        assertEquals(emptyList(), cat.validar())

        assertEquals(listOf("0.7.0-beta", "0.6.32"), cat.motores.map { it.version })
        val beta = cat.motor("0.7.0-beta")!!
        assertEquals("beta", beta.canal)
        val m = cat.motor("0.6.32")!!
        assertEquals("estable", m.canal)
        assertEquals("2026-12-01", m.fecha)
        assertEquals("$DESCARGAS/FunshiEngineOpenGL/releases/download/v0.6.32/FunshiEngineGL-0.6.32-windows-x64.zip",
            m.paquetes["windows-x64"]!!.url)
        assertEquals(c, m.paquetes["linux-x64"]!!.sha256)

        // hub.json fija AI y MCP; la CLI 9.9.9 no existe y se descarta.
        assertEquals(mapOf("ai" to AppFijada("1.1.2"), "mcp" to AppFijada("0.1.1")), m.apps)
        assertEquals(mapOf("jdk" to "17"), m.requiere)
        assertEquals("1.1.2", cat.appPara(m, Herramienta.AI, Plataforma.LINUX_X64)?.version)
        assertEquals(listOf("1.2.0", "1.1.2"), cat.apps["ai"]!!.map { it.version })

        // CLI sin digest ni SHA256SUMS: no hay paquete que verificar.
        assertNull(cat.apps["cli"])
        assertNull(cat.apps["assets"])
        // El borrador no se baja ni aparece.
        assertNull(cat.motor("0.6.40"))
        assertTrue(f.pedidos.none { "v0.6.40" in it })
        // La ultima release del Hub, para avisar cuando salga otra.
        assertEquals("0.1.0", cat.hub?.version)
        assertEquals(setOf("windows-x64", "linux-x64"), cat.hub?.instaladores?.keys)
        // Las apps sin paquete para Windows no se ofrecen ahi.
        assertNull(cat.appPara(m, Herramienta.MCP, Plataforma.WINDOWS_X64))
    }

    @Test
    fun sinElMotorNoHayCatalogo() {
        val f = fuente()
        f.archivos.remove(releasesUrl("FunshiEngineOpenGL"))
        val r = runCatching { CatalogoGitHub(f).cargar() }
        assertTrue(r.isFailure)
        assertTrue("FunshiEngineOpenGL" in r.exceptionOrNull()!!.message!!)
    }

    @Test
    fun leeSumas() {
        val s = CatalogoGitHub.leerSumas("$a  uno.zip\r\n${b.uppercase()} *dos.tar.gz\nbasura\n")
        assertEquals(mapOf("uno.zip" to a, "dos.tar.gz" to b), s)
    }

    @Test
    fun nombresDePaquetes() {
        assertEquals("FunshiEngineGL-0.6.32-windows-x64.zip", CatalogoGitHub.nombrePaqueteMotor("0.6.32", Plataforma.WINDOWS_X64))
        assertEquals("FunshiEngineAssets-linux-x64.tar.gz", CatalogoGitHub.nombrePaqueteApp(Herramienta.ASSETS, Plataforma.LINUX_X64))
    }

    @TempDir lateinit var tmp: Path

    @Test
    fun guardaLaCopiaUnRatoYDespuesVuelveAPedir() {
        val rutas = RutasHub(tmp)
        val f = fuente()
        var ahora = Instant.parse("2026-12-13T12:00:00Z")
        val remoto = CatalogoRemoto(rutas, f) { ahora }

        val primero = remoto.cargar()
        assertEquals(OrigenCatalogo.RED, primero.origen)
        Files.setLastModifiedTime(rutas.catalogoCache, FileTime.from(ahora))
        val pedidos = f.pedidos.size

        ahora = ahora.plus(Duration.ofMinutes(10))
        val segundo = remoto.cargar()
        assertEquals(OrigenCatalogo.RED, segundo.origen)
        assertEquals(pedidos, f.pedidos.size, "Con la copia vigente no se le pide nada a GitHub")
        assertEquals(primero.catalogo!!.motores.map { it.version }, segundo.catalogo!!.motores.map { it.version })

        ahora = ahora.plus(Duration.ofMinutes(40))
        f.archivos.clear()
        val tercero = remoto.cargar()
        assertEquals(OrigenCatalogo.CACHE, tercero.origen)
        assertTrue(f.pedidos.size > pedidos)
        assertEquals("0.6.32", tercero.catalogo!!.motores.last().version)
    }

    @Test
    fun conUrlPropiaNoUsaGitHub() {
        val f = FuenteMemoria(mutableMapOf("https://mio/c.json" to """{"esquema":1,"motores":[{"version":"0.6.1"}]}""".toByteArray()))
        val r = CatalogoRemoto(RutasHub(tmp), f).cargar("https://mio/c.json")
        assertEquals(OrigenCatalogo.RED, r.origen)
        assertEquals(listOf("https://mio/c.json"), f.pedidos)
    }
}

class ActualizacionesTest {
    private val h = "a".repeat(64)
    private fun p() = mapOf("linux-x64" to Paquete("https://x/p", h))
    private val catalogo = Catalogo(
        motores = listOf(
            MotorCatalogo(version = "0.7.0-beta", canal = "beta", paquetes = p()),
            MotorCatalogo(version = "0.6.32", paquetes = p(), apps = mapOf("ai" to AppFijada("1.2.0"))),
            MotorCatalogo(version = "0.6.31", paquetes = p()),
        ),
        apps = mapOf(
            "ai" to listOf(AppCatalogo("1.2.0", paquetes = p()), AppCatalogo("1.3.0", paquetes = p())),
            "mcp" to listOf(AppCatalogo("0.1.1", paquetes = p())),
        ),
    )

    private fun v(id: String, motor: String, vararg apps: Pair<String, String>) =
        VersionInstalada(id = id, motor = PiezaInstalada(motor), apps = apps.associate { it.first to PiezaInstalada(it.second) })

    @Test
    fun motorNuevoSoloSiEsMasNuevoQueTodasYEstable() {
        val m = Actualizaciones.motorNuevo(catalogo, listOf(v("a", "0.6.31"), v("b", "local-algo")), Plataforma.LINUX_X64)
        assertEquals("0.6.32", m?.motor?.version)
        assertEquals("0.6.31", m?.instaladoMasNuevo)
        assertNull(Actualizaciones.motorNuevo(catalogo, listOf(v("a", "0.6.31"), v("b", "0.6.32")), Plataforma.LINUX_X64))
        assertNull(Actualizaciones.motorNuevo(catalogo, emptyList(), Plataforma.LINUX_X64))
        assertNull(Actualizaciones.motorNuevo(catalogo, listOf(v("a", "0.6.31")), Plataforma.WINDOWS_X64))
    }

    @Test
    fun appsNuevasOfreceLaUltimaPublicada() {
        // Aunque 0.6.32 fije AI 1.2.0, si salio 1.3.0 se ofrece actualizarla.
        val conFijada = Actualizaciones.appsNuevas(catalogo, v("a", "0.6.32", "ai" to "1.1.2", "mcp" to "0.1.1"), Plataforma.LINUX_X64)
        assertEquals(listOf("ai" to "1.3.0"), conFijada.map { it.herramienta.clave to it.nueva.version })
        val conFijadaInstalada = Actualizaciones.appsNuevas(catalogo, v("d", "0.6.32", "ai" to "1.2.0"), Plataforma.LINUX_X64)
        assertEquals(listOf("ai" to "1.3.0"), conFijadaInstalada.map { it.herramienta.clave to it.nueva.version })
        // Ya tiene la ultima publicada: no hay pendientes.
        assertEquals(emptyList(), Actualizaciones.appsNuevas(catalogo, v("e", "0.6.32", "ai" to "1.3.0"), Plataforma.LINUX_X64))
        // 0.6.31 no fija nada y un motor desconocido tambien usan la ultima.
        val libre = Actualizaciones.appsNuevas(catalogo, v("b", "0.6.31", "ai" to "1.2.0"), Plataforma.LINUX_X64)
        assertEquals(listOf("1.3.0"), libre.map { it.nueva.version })
        assertEquals(1, Actualizaciones.appsNuevas(catalogo, v("c", "0.5.0", "ai" to "1.0.0"), Plataforma.LINUX_X64).size)
    }

    @Test
    fun dependenciasDetectaActualizacionesInclusoConMotorFijadoOImportado(@TempDir tmp: Path) {
        val rutas = RutasHub(tmp)
        val ver = v("0.6.32", "0.6.32", "ai" to "1.2.0", "mcp" to "0.1.1")
        val carpeta = rutas.version(ver.id)
        for (h in listOf(Herramienta.AI, Herramienta.MCP)) {
            val exe = h.ejecutableEn(carpeta, Plataforma.LINUX_X64)
            Files.createDirectories(exe.parent)
            exe.writeText("bin")
        }
        val deps = Dependencias.revisar(ver, carpeta, catalogo, Plataforma.LINUX_X64, jdk = tmp)
        val ai = deps.first { it.herramienta == Herramienta.AI }
        assertEquals(EstadoDependencia.DESACTUALIZADA, ai.estado)
        assertEquals("1.3.0", ai.recomendada)
        val mcp = deps.first { it.herramienta == Herramienta.MCP }
        assertEquals(EstadoDependencia.BIEN, mcp.estado)

        // Motor importado que no existe en el catalogo tambien detecta apps mas nuevas.
        val local = v("local", "0.5.0", "ai" to "1.2.0")
        val depsLocal = Dependencias.revisar(local, carpeta, catalogo, Plataforma.LINUX_X64, jdk = tmp)
        assertEquals(EstadoDependencia.DESACTUALIZADA, depsLocal.first { it.herramienta == Herramienta.AI }.estado)
    }

    @Test
    fun hubNuevo() {
        val releases = listOf(
            ReleaseGitHub("v0.3.0-beta", prerelease = true),
            ReleaseGitHub("v0.2.0", pagina = "https://github.com/FunshiEngine/FunshiEngineHub/releases/tag/v0.2.0", assets = listOf(
                ArchivoGitHub("FunshiHub-0.2.0-windows-x64.msi", "https://github.com/d/FunshiHub-0.2.0-windows-x64.msi", 100, "sha256:$h"),
                ArchivoGitHub("FunshiHub-0.2.0-linux-x64.deb", "https://github.com/d/FunshiHub-0.2.0-linux-x64.deb", 200, null),
                ArchivoGitHub("SHA256SUMS.txt", "https://github.com/d/SHA256SUMS.txt"),
            )),
            ReleaseGitHub("v0.1.0"),
        )
        val b = "b".repeat(64)
        val hub = Actualizaciones.ultimoHub(releases) { url ->
            if (url.endsWith("SHA256SUMS.txt")) "$b  FunshiHub-0.2.0-linux-x64.deb\n" else null
        }!!
        assertEquals("0.2.0", hub.version)
        val c = catalogo.copy(hub = hub)
        assertEquals(emptyList(), c.validar())
        val n = Actualizaciones.hubNuevo(c, "0.1.0", Plataforma.WINDOWS_X64)!!
        assertEquals("0.2.0", n.version)
        assertEquals("https://github.com/d/FunshiHub-0.2.0-windows-x64.msi", n.instalador)
        assertEquals(h, n.paquete?.sha256)
        val linux = Actualizaciones.hubNuevo(c, "0.1.0", Plataforma.LINUX_X64)!!
        assertEquals("https://github.com/d/FunshiHub-0.2.0-linux-x64.deb", linux.instalador)
        assertEquals(b, linux.paquete?.sha256)
        assertNull(Actualizaciones.hubNuevo(c, "0.2.0", Plataforma.WINDOWS_X64))
        assertNull(Actualizaciones.hubNuevo(c, "desarrollo", Plataforma.WINDOWS_X64))
        assertNull(Actualizaciones.hubNuevo(catalogo, "0.1.0", Plataforma.WINDOWS_X64))
        assertNull(Actualizaciones.ultimoHub(listOf(ReleaseGitHub("v0.3.0-beta", prerelease = true))))
    }

    @Test
    fun actualizadorHubLinuxYWindows(@TempDir tmp: Path) {
        val rutas = RutasHub(tmp.resolve("hub"))
        val contenidoDeb = "paquete-deb".toByteArray()
        val urlDeb = "https://github.com/FunshiEngine/FunshiEngineHub/releases/download/v0.2.0/FunshiHub-0.2.0-linux-x64.deb"
        val fuente = FuenteMemoria(mutableMapOf(urlDeb to contenidoDeb))
        val nuevoLinux = HubNuevo("0.2.0", urlDeb, "", Paquete(urlDeb, sha(contenidoDeb), contenidoDeb.size.toLong()))

        val comandos = mutableListOf<List<String>>()
        val relanzados = mutableListOf<List<String>>()
        val falsoBin = tmp.resolve("FunshiHub").apply {
            writeText("#!/bin/sh\n")
            toFile().setExecutable(true)
        }
        val actLinux = ActualizadorHub(
            rutas = rutas,
            fuente = fuente,
            plataforma = Plataforma.LINUX_X64,
            buscarBinario = { nombre -> Path.of("/usr/bin/$nombre") },
            ejecutarEsperando = { cmd -> comandos += cmd; 0 to "" },
            lanzarDesacoplado = { cmd -> relanzados += cmd },
            ejecutableActual = { falsoBin },
        )
        val deb = actLinux.descargar(nuevoLinux)
        assertTrue(Files.isRegularFile(deb))
        assertEquals(ResultadoActualizacionHub.Reiniciar, actLinux.instalar(deb))
        assertEquals(
            listOf(
                Path.of("/usr/bin/pkexec").toString(),
                Path.of("/usr/bin/apt-get").toString(),
                "install",
                "-y",
                deb.toAbsolutePath().normalize().toString(),
            ),
            comandos.single(),
        )
        assertEquals(listOf(falsoBin.toString()), relanzados.single())

        // Cancelado en Polkit (126).
        val actCancel = ActualizadorHub(
            rutas = rutas, fuente = fuente, plataforma = Plataforma.LINUX_X64,
            buscarBinario = { Path.of("/usr/bin/$it") },
            ejecutarEsperando = { 126 to "dismissed" },
            lanzarDesacoplado = {},
        )
        assertEquals(ResultadoActualizacionHub.Cancelado, actCancel.instalar(deb))

        // Sin pkexec: devuelve Manual con el archivo ya bajado.
        val actManual = ActualizadorHub(
            rutas = rutas, fuente = fuente, plataforma = Plataforma.LINUX_X64,
            buscarBinario = { null },
            ejecutarEsperando = { error("no debe correr") },
            lanzarDesacoplado = {},
        )
        assertTrue(actManual.instalar(deb) is ResultadoActualizacionHub.Manual)

        // Windows: genera script con msiexec /i ... /passive y relanza FunshiHub.exe.
        val msi = tmp.resolve("FunshiHub-0.2.0-windows-x64.msi").apply { writeText("msi") }
        val lanzadosWin = mutableListOf<List<String>>()
        val actWin = ActualizadorHub(
            rutas = rutas, fuente = fuente, plataforma = Plataforma.WINDOWS_X64,
            lanzarDesacoplado = { lanzadosWin += it },
            ejecutableActual = { tmp.resolve("FunshiHub.exe") },
        )
        assertEquals(ResultadoActualizacionHub.Reiniciar, actWin.instalar(msi))
        val script = rutas.descargas.resolve("actualizar-funshihub.cmd")
        assertTrue(Files.isRegularFile(script))
        val textoScript = script.readText()
        assertTrue("msiexec /i \"${msi.toAbsolutePath().normalize()}\" /passive" in textoScript)
        assertTrue("FunshiHub.exe" in textoScript)
        assertEquals(listOf("cmd.exe", "/c", script.toAbsolutePath().normalize().toString()), lanzadosWin.single())
    }
}

class ActualizarEImportarTest {
    @TempDir lateinit var tmp: Path

    private fun paquete(f: FuenteMemoria, url: String, entradas: Map<String, String>, exe: String): Map<String, Paquete> {
        val b = tarGz(tmp, entradas, setOf(exe))
        f.archivos[url] = b
        return mapOf("linux-x64" to Paquete(url, sha(b)))
    }

    @Test
    fun actualizarInstalaAlLadoTraeLosDatosYLaActiva() {
        val f = FuenteMemoria()
        val catalogo = Catalogo(
            motores = listOf(
                MotorCatalogo(version = "0.6.31", paquetes = paquete(f, "https://x/m31.tar.gz",
                    mapOf("FunshiEngineGL/FunshiEngineGL" to "31"), "FunshiEngineGL/FunshiEngineGL")),
                MotorCatalogo(version = "0.6.32", paquetes = paquete(f, "https://x/m32.tar.gz",
                    mapOf("FunshiEngineGL/FunshiEngineGL" to "32"), "FunshiEngineGL/FunshiEngineGL"),
                    apps = mapOf("mcp" to AppFijada("0.1.2"))),
            ),
            apps = mapOf("mcp" to listOf(
                AppCatalogo("0.1.1", paquetes = paquete(f, "https://x/mcp1.tar.gz", mapOf("FunshiEngineMCP/FunshiMCP" to "1"), "FunshiEngineMCP/FunshiMCP")),
                AppCatalogo("0.1.2", paquetes = paquete(f, "https://x/mcp2.tar.gz", mapOf("FunshiEngineMCP/FunshiMCP" to "2"), "FunshiEngineMCP/FunshiMCP")),
            )),
        )
        val rutas = RutasHub(tmp.resolve("hub"))
        val inst = Instalador(rutas, f, Plataforma.LINUX_X64)
        val vieja = inst.instalar(PlanInstalacion(catalogo.motor("0.6.31")!!, mapOf(Herramienta.MCP to catalogo.app(Herramienta.MCP, "0.1.1")!!)))
        val proyecto = rutas.version(vieja.id).proyectos.resolve("Mi juego")
        Files.createDirectories(proyecto)
        proyecto.resolve("Mi juego.fnep").writeText("""{"formato":"fnep","version":1,"nombre":"Mi juego","motor":"0.6.31"}""")

        val nueva = inst.actualizar(catalogo, vieja.id, catalogo.motor("0.6.32")!!)

        assertEquals("0.6.32", nueva.motor.version)
        assertEquals("0.1.2", nueva.apps["mcp"]!!.version)
        assertEquals("2", rutas.version(nueva.id).apps.resolve("FunshiEngineMCP/FunshiMCP").readText())
        assertTrue(Files.isRegularFile(rutas.version(nueva.id).proyectos.resolve("Mi juego/Mi juego.fnep")))
        assertEquals(vieja.id, nueva.migraciones.single().desde)
        assertEquals(nueva.id, Versiones(rutas).config().versionActiva)
        // La vieja sigue ahi.
        assertTrue(Files.isRegularFile(rutas.version(vieja.id).motor.resolve("FunshiEngineGL")))
        assertEquals(2, Versiones(rutas).instaladas().size)
    }

    @Test
    fun encuentraEImportaLaInstalacionDelInstaladorViejo() {
        val casa = tmp.resolve("casa")
        val compartido = casa.resolve(".local/share/FunshiEngine")
        val motor = casa.resolve("Desktop/FunshiEngineGL")
        Files.createDirectories(motor.resolve("lib"))
        motor.resolve("FunshiEngineGL").writeText("motor viejo")
        motor.resolve("lib/libx.so").writeText("so")
        Files.createDirectories(compartido.resolve("registry"))
        compartido.resolve("registry/engine.json").writeText(
            """{"schemaVersion":1,"tool":"engine","version":"0.6.31","executable":"${motor.resolve("FunshiEngineGL").toString().replace("\\", "\\\\")}"}""")
        val proyecto = compartido.resolve("FunshiEngine-DATA/Proyects/Viejo")
        Files.createDirectories(proyecto)
        proyecto.resolve("Viejo.fnep").writeText("{}")
        val env = mapOf<String, String>()

        val encontradas = InstalacionPrevia.buscar(Plataforma.LINUX_X64, env::get, casa.toString())
        val previa = encontradas.single()
        assertEquals(motor, previa.carpeta)
        assertEquals("0.6.31", previa.version)
        assertEquals(compartido, previa.datos)

        val rutas = RutasHub(tmp.resolve("hub"))
        val v = Instalador(rutas, FuenteMemoria(), Plataforma.LINUX_X64).importarPrevia(previa)
        assertEquals("0.6.31", v.id)
        assertEquals("local", v.origen)
        assertEquals("0.6.31 (instalada antes)", v.nombre)
        assertEquals("motor viejo", rutas.version(v.id).motor.resolve("FunshiEngineGL").readText())
        assertTrue(Files.isRegularFile(rutas.version(v.id).proyectos.resolve("Viejo/Viejo.fnep")))
        assertEquals(Instalador.ORIGEN_PREVIA, Versiones(rutas).leer(v.id)!!.migraciones.single().desde)
        assertEquals(motor.toString(), Versiones(rutas).leer(v.id)!!.importadaDe)
        // Ya importada: no se vuelve a ofrecer.
        assertEquals(emptyList(), InstalacionPrevia.sinImportar(encontradas, Versiones(rutas).instaladas()))
        // Lo viejo no se toca.
        assertTrue(Files.isRegularFile(proyecto.resolve("Viejo.fnep")))
        assertTrue(Files.isRegularFile(motor.resolve("FunshiEngineGL")))
    }

    @Test
    fun sinRegistroNoSabeLaVersionYSinMotorNoEncuentraNada() {
        val casa = tmp.resolve("casa")
        assertEquals(emptyList(), InstalacionPrevia.buscar(Plataforma.LINUX_X64, { null }, casa.toString()))
        val motor = casa.resolve("FunshiEngineGL")
        Files.createDirectories(motor)
        motor.resolve("FunshiEngineGL").writeText("x")
        val previa = InstalacionPrevia.buscar(Plataforma.LINUX_X64, { null }, casa.toString()).single()
        assertEquals("", previa.version)
        assertNull(previa.datos)
        assertFalse(previa.carpeta.toString().contains("Desktop"))
    }

    @Test
    fun candidatasEnWindows() {
        val env = mapOf("LOCALAPPDATA" to "C:\\Users\\a\\AppData\\Local", "ProgramFiles" to "C:\\Program Files")
        val c = InstalacionPrevia.candidatas(Plataforma.WINDOWS_X64, env::get, "C:\\Users\\a").map { it.toString() }
        assertEquals(2, c.size)
        assertTrue(c[0].endsWith("FunshiEngineGL") && "Programs" in c[0])
        assertNotNull(InstalacionPrevia.homeCompartido(Plataforma.WINDOWS_X64, env::get, ""))
    }
}
