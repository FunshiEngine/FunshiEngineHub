package funshi.hub.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.estado.Seccion
import funshi.hub.app.ui.DialogoInstalls
import funshi.hub.app.ui.InicioWorkshop
import funshi.hub.app.ui.Navegacion
import funshi.hub.app.ui.PantallaInstalls
import funshi.hub.app.ui.PantallaLearn
import funshi.hub.app.ui.PantallaMain
import funshi.hub.app.ui.PantallaPendiente
import funshi.hub.app.ui.PantallaWeb
import funshi.hub.app.ui.PantallaWorkshop

@Composable
fun HubApp(estado: EstadoHub, dialogoInstalls: DialogoInstalls? = null, inicioWorkshop: InicioWorkshop = InicioWorkshop()) {
    val avisos = remember { SnackbarHostState() }
    LaunchedEffect(estado.mensaje) {
        val m = estado.mensaje ?: return@LaunchedEffect
        avisos.showSnackbar(m)
        estado.mensaje = null
    }
    // Surface fija el color de texto por defecto; sin ella los titulos salen negros sobre el fondo oscuro.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            Navegacion(estado)
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(Modifier.widthIn(max = 1100.dp).padding(horizontal = 32.dp, vertical = 28.dp)) {
                    when (val s = estado.seccion) {
                        Seccion.MAIN -> PantallaMain(estado)
                        Seccion.INSTALLS -> PantallaInstalls(estado, dialogoInstalls)
                        Seccion.LEARN -> PantallaLearn(estado)
                        Seccion.WEB -> PantallaWeb(estado)
                        Seccion.WORKSHOP -> PantallaWorkshop(estado, inicioWorkshop)
                        else -> PantallaPendiente(estado, s)
                    }
                }
            }
        }
        SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    } }
}
