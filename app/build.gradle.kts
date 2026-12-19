import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}

dependencies {
    implementation(project(":nucleo"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.3")
}

// La version de appVersion queda como recurso para que el Hub sepa cual es.
val versionHub = tasks.register("versionHub") {
    val version = providers.gradleProperty("appVersion")
    val salida = layout.buildDirectory.dir("generated/version")
    inputs.property("version", version)
    outputs.dir(salida)
    doLast {
        val archivo = salida.get().file("funshi-hub.version").asFile
        archivo.parentFile.mkdirs()
        archivo.writeText(version.get())
    }
}
sourceSets.main { resources.srcDir(versionHub) }

tasks.test {
    useJUnitPlatform()
    // Las capturas se dibujan fuera de pantalla: no hace falta escritorio.
    systemProperty("java.awt.headless", "true")
    systemProperty("funshi.capturas", layout.buildDirectory.dir("capturas").get().asFile.absolutePath)
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

compose.desktop {
    application {
        mainClass = "funshi.hub.app.MainKt"
        javaHome = javaToolchains.launcherFor {
            languageVersion = JavaLanguageVersion.of(21)
        }.get().metadata.installationPath.asFile.absolutePath
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "FunshiHub"
            description = "Lanzador de versiones de FunshiEngine"
            vendor = "FunshiEngine"
            packageVersion = providers.gradleProperty("appVersion").get()
            includeAllModules = true
            val recursosNativos = project.layout.projectDirectory.dir("recursos-nativos")
            if (recursosNativos.asFile.isDirectory) {
                appResourcesRootDir.set(recursosNativos)
            }
            linux {
                iconFile.set(project.file("empaquetado/FunshiHub.png"))
                menuGroup = "Development"
                shortcut = true
                debMaintainer = "FunshiEngine <contacto@funshiengine.org>"
            }
            windows {
                iconFile.set(project.file("empaquetado/FunshiHub.ico"))
                menu = true
                shortcut = true
                perUserInstall = true
                // Fija: las actualizaciones reemplazan la instalacion anterior.
                upgradeUuid = "6f3c1f8e-2a4b-4c6d-9e1f-5b7a8c9d0e21"
            }
        }
    }
}
