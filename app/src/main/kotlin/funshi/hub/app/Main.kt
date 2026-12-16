package funshi.hub.app

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.tema.TemaHub
import funshi.hub.nucleo.RutasHub

fun main() {
    // Evita que AWT borre el fondo en cada frame al redimensionar la ventana.
    System.setProperty("sun.awt.noerasebackground", "true")
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Funshi Hub",
            icon = painterResource("logo.png"),
            state = rememberWindowState(size = DpSize(1240.dp, 800.dp)),
        ) {
            window.minimumSize = java.awt.Dimension(640, 520)
            val alcance = rememberCoroutineScope()
            val estado = remember {
                EstadoHub(RutasHub.resolver(), alcance, alSalir = ::exitApplication).also {
                    it.recargar()
                    it.cargarCatalogo()
                    it.cargarSitio()
                }
            }
            TemaHub { HubApp(estado) }
        }
    }
}
