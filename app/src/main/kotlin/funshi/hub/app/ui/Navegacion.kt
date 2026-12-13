package funshi.hub.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.School
import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.estado.Seccion
import funshi.hub.app.tema.TemaHub

fun Seccion.icono(): ImageVector = when (this) {
    Seccion.MAIN -> Icons.Outlined.Home
    Seccion.LEARN -> Icons.Outlined.School
    Seccion.WEB -> Icons.Outlined.Language
    Seccion.INSTALLS -> Icons.Outlined.Inventory2
    Seccion.WORKSHOP -> Icons.Outlined.Construction
    Seccion.COMMUNITY -> Icons.Outlined.Forum
}

@Composable
fun Navegacion(estado: EstadoHub) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxHeight().width(220.dp).background(cs.surfaceContainerLow).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(Modifier.padding(start = 6.dp, top = 6.dp, bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    logoHub(),
                    contentDescription = "Logo de FunshiEngine",
                    modifier = Modifier.size(46.dp),
                    colorFilter = ColorFilter.tint(cs.primary),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Funshi Hub",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Versiones de FunshiEngine",
                Modifier.padding(start = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        for (s in Seccion.entries) Item(s, estado.seccion == s) { estado.seccion = s }
        Spacer(Modifier.weight(1f))
        val v = estado.versionActiva
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(cs.surfaceContainer)
                .clickable { estado.seccion = Seccion.INSTALLS }.padding(12.dp),
        ) {
            Text("Versión activa", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Punto(if (v != null) TemaHub.bien else cs.outline)
                Spacer(Modifier.width(8.dp))
                Text(v?.nombre ?: "Ninguna", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
            if (v != null && v.nombre != v.motor.version) {
                Text("Motor ${v.motor.version}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Item(s: Seccion, elegido: Boolean, alPulsar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(if (elegido) cs.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = alPulsar).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(s.icono(), null, Modifier.size(20.dp), tint = if (elegido) cs.onSecondaryContainer else cs.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            s.titulo,
            color = if (elegido) cs.onSecondaryContainer else cs.onSurface,
            fontWeight = if (elegido) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/** Logo de FunshiEngine, el mismo isotipo que usa FunshiEngineOpenGL, suavizado al achicarlo. */
@Composable
fun logoHub(): Painter = remember {
    BitmapPainter(useResource("logo-92.png", ::loadImageBitmap), filterQuality = FilterQuality.High)
}
