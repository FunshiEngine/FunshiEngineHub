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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
fun Navegacion(estado: EstadoHub, compacta: Boolean = false, ancho: Dp = if (compacta) 88.dp else 220.dp) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxHeight().width(ancho).background(cs.surfaceContainerLow)
            .padding(horizontal = if (compacta) 8.dp else 12.dp, vertical = 12.dp),
        horizontalAlignment = if (compacta) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = if (compacta) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            for (s in Seccion.entries) {
                if (compacta) ItemCompacto(s, estado.seccion == s) { estado.seccion = s }
                else Item(s, estado.seccion == s) { estado.seccion = s }
            }
        }
        val v = estado.versionActiva
        if (compacta) {
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(cs.surfaceContainer)
                    .clickable { estado.seccion = Seccion.INSTALLS }.padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Punto(if (v != null) TemaHub.bien else cs.outline)
                Text(
                    v?.motor?.version ?: "—",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(cs.surfaceContainer)
                    .clickable { estado.seccion = Seccion.INSTALLS }.padding(12.dp),
            ) {
                Text("Versión activa", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Punto(if (v != null) TemaHub.bien else cs.outline)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        v?.nombre ?: "Ninguna",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (v != null && v.nombre != v.motor.version) {
                    Text(
                        "Motor ${v.motor.version}",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun Item(s: Seccion, elegido: Boolean, alPulsar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(if (elegido) cs.secondaryContainer else Color.Transparent)
            .clickable(onClick = alPulsar).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(s.icono(), null, Modifier.size(20.dp), tint = if (elegido) cs.onSecondaryContainer else cs.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            s.titulo,
            color = if (elegido) cs.onSecondaryContainer else cs.onSurface,
            fontWeight = if (elegido) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ItemCompacto(s: Seccion, elegido: Boolean, alPulsar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(if (elegido) cs.secondaryContainer else Color.Transparent)
            .clickable(onClick = alPulsar).padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(s.icono(), s.titulo, Modifier.size(20.dp), tint = if (elegido) cs.onSecondaryContainer else cs.onSurfaceVariant)
        Text(
            s.titulo,
            color = if (elegido) cs.onSecondaryContainer else cs.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = if (elegido) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
