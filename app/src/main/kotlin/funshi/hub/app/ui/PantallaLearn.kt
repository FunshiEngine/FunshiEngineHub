package funshi.hub.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import funshi.hub.app.estado.EstadoHub
import funshi.hub.nucleo.EntradaSitio
import funshi.hub.nucleo.OrigenCatalogo
import funshi.hub.nucleo.SitioCargado

/**
 * Learn: las guias de la web, agrupadas por seccion. Cada una se abre en el
 * navegador.
 */
@Composable
fun PantallaLearn(estado: EstadoHub) {
    val sitio = estado.sitio
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TituloPantalla("Learn", "Guias y documentacion de FunshiEngine") {
            BotonWeb(estado, EstadoHub.DOCS, "Abrir la documentacion")
        }
        AvisoSitio(sitio)
        val secciones = sitio?.guiasPorSeccion().orEmpty()
        if (secciones.isEmpty()) {
            Tarjeta(Modifier.fillMaxWidth()) {
                Vacio(
                    Icons.Outlined.School,
                    if (sitio == null) "Cargando las guias" else "No hay guias para mostrar",
                    if (sitio == null) "Se bajan de la web de FunshiEngine." else "La documentacion completa sigue en la web.",
                )
            }
            return@Column
        }
        for ((seccion, guias) in secciones) {
            Tarjeta(Modifier.fillMaxWidth()) {
                TituloBloque(seccion)
                guias.forEachIndexed { i, g ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FilaEnlace(estado, g)
                }
            }
        }
    }
}

/** Una pagina de la web: titulo, resumen y un icono que indica que abre el navegador. */
@Composable
fun FilaEnlace(estado: EstadoHub, e: EntradaSitio) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
            .clickable { estado.abrirWeb(e.enlace) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(e.titulo, fontWeight = FontWeight.Medium)
            if (e.descripcion.isNotEmpty()) {
                Text(
                    e.descripcion,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Abrir en el navegador", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BotonWeb(estado: EstadoHub, url: String, texto: String) {
    OutlinedButton(onClick = { estado.abrirWeb(url) }) {
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(texto)
    }
}

/** Aviso cuando la web no respondio y se muestra la ultima copia (o nada). */
@Composable
fun AvisoSitio(sitio: SitioCargado?) {
    if (sitio == null || sitio.origen == OrigenCatalogo.RED) return
    val texto = if (sitio.origen == OrigenCatalogo.CACHE)
        "No se pudo conectar con la web. Se muestra lo que se bajo la ultima vez."
    else "No se pudo conectar con la web."
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.CloudOff, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        TextoSecundario(texto)
    }
}
