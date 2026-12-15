package funshi.hub.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.estado.Seccion
import funshi.hub.app.tema.TemaHub
import funshi.hub.nucleo.Versiones

/**
 * Web: las versiones nuevas del motor (del catalogo) y los proyectos de la
 * organizacion (de la web).
 */
@Composable
fun PantallaWeb(estado: EstadoHub) {
    // Una build propia con el mismo numero no cuenta como la version publicada.
    val instaladas = remember(estado.versiones) {
        estado.versiones.filter { it.origen != "local" }.map { it.motor.version }.toSet()
    }
    val versiones = remember(estado.catalogoActual) {
        estado.catalogoActual?.motores.orEmpty()
            .sortedWith { a, b -> Versiones.comparar(b.version, a.version) }
            .take(MAXIMO_VERSIONES)
    }
    val proyectos = remember(estado.sitio) { estado.sitio?.proyectos().orEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TituloPantalla("Web", "Novedades de FunshiEngine") {
            BotonWeb(estado, EstadoHub.WEB, "Abrir la web")
        }
        AvisoSitio(estado.sitio)
        DosColumnasAdaptativas(
            pesoIzquierda = 1.3f,
            pesoDerecha = 1f,
            izquierda = { mod ->
                Tarjeta(mod) {
                    TituloBloque("Versiones del motor", Icons.Outlined.NewReleases)
                    if (versiones.isEmpty()) {
                        TextoSecundario("Las versiones aparecen cuando se puede bajar el catálogo.")
                    }
                    versiones.forEachIndexed { i, m ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("FunshiEngine ${m.version}", fontWeight = FontWeight.Medium)
                                    Spacer(Modifier.width(8.dp))
                                    if (m.version in instaladas) Etiqueta("Instalada", TemaHub.bien)
                                    else if (i == 0) Etiqueta("Nueva", MaterialTheme.colorScheme.primary, relleno = true)
                                }
                                val linea = listOf(fechaDia(m.fecha), m.canal.takeIf { it != "estable" }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
                                if (linea.isNotEmpty()) TextoSecundario(linea)
                                if (m.notas.isNotEmpty()) Text(m.notas, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (m.version !in instaladas) {
                                TextButton(onClick = { estado.seccion = Seccion.INSTALLS }) { Text("Ir a Installs") }
                            }
                        }
                    }
                }
            },
            derecha = { mod ->
                Tarjeta(mod) {
                    TituloBloque("Proyectos de la organización", Icons.Outlined.Apps)
                    if (proyectos.isEmpty()) TextoSecundario("Se bajan de la web de FunshiEngine.")
                    proyectos.forEachIndexed { i, p ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FilaEnlace(estado, p)
                    }
                }
            },
        )
    }
}

private const val MAXIMO_VERSIONES = 6
