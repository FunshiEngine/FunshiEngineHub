package funshi.hub.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.estado.Seccion

/** Secciones que todavia no tienen contenido propio. */
@Composable
fun PantallaPendiente(estado: EstadoHub, s: Seccion) {
    val (subtitulo, texto, enlace) = when (s) {
        Seccion.LEARN -> Triple("Guias y documentacion", "Las guias de FunshiEngine van a aparecer aca. Mientras tanto estan en la web.", EstadoHub.DOCS)
        Seccion.WEB -> Triple("Novedades de FunshiEngine", "Las novedades de la web van a aparecer aca.", EstadoHub.WEB)
        Seccion.WORKSHOP -> Triple("Mods, plantillas y assets", "El Workshop todavia no esta disponible.", null)
        Seccion.COMMUNITY -> Triple("Proyectos y gente de la comunidad", "Community todavia no esta disponible.", null)
        else -> Triple("", "", null)
    }
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TituloPantalla(s.titulo, subtitulo)
        Tarjeta(Modifier.fillMaxWidth()) {
            if (enlace != null) {
                Vacio(s.icono(), "Proximamente", texto) { Button(onClick = { estado.abrirWeb(enlace) }) { Text("Abrir la web") } }
            } else {
                Vacio(s.icono(), "Proximamente", texto)
            }
        }
    }
}
