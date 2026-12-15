package funshi.hub.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.estado.Seccion
import funshi.hub.app.ui.DialogoInstalls
import funshi.hub.app.ui.DisenoVentana
import funshi.hub.app.ui.InicioWorkshop
import funshi.hub.app.ui.LocalDisenoVentana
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
    val densidad = LocalDensity.current
    var diseno by remember { mutableStateOf(DisenoVentana.para(1240.dp)) }

    // Surface fija el color de texto por defecto; sin ella los titulos salen negros sobre el fondo oscuro.
    // Se usa onSizeChanged en lugar de BoxWithConstraints para evitar subcomposiciones en cada pixel al redimensionar.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            Modifier.fillMaxSize().onSizeChanged { tam ->
                if (tam.width > 0) {
                    val nuevo = DisenoVentana.para(with(densidad) { tam.width.toDp() })
                    if (nuevo != diseno) diseno = nuevo
                }
            },
        ) {
            ContenidoHub(estado, diseno, dialogoInstalls, inicioWorkshop)
            SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}

@Composable
private fun ContenidoHub(
    estado: EstadoHub,
    diseno: DisenoVentana,
    dialogoInstalls: DialogoInstalls?,
    inicioWorkshop: InicioWorkshop,
) {
    CompositionLocalProvider(LocalDisenoVentana provides diseno) {
        Row(Modifier.fillMaxSize()) {
            Navegacion(estado, compacta = diseno.barraCompacta, ancho = diseno.anchoBarra)
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = diseno.padHorizontal, vertical = diseno.padVertical),
                ) {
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
    }
}
