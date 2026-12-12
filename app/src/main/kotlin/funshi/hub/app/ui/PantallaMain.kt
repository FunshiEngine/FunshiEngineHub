package funshi.hub.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.estado.Seccion
import funshi.hub.app.tema.TemaHub
import funshi.hub.nucleo.Dependencia
import funshi.hub.nucleo.EstadoDependencia

/**
 * Main: la version elegida, sus dependencias y sus proyectos. Desde aca se
 * abre el motor; el acceso directo FunshiEngine hace lo mismo sin el Hub.
 */
@Composable
fun PantallaMain(estado: EstadoHub) {
    val v = estado.versionActiva
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TituloPantalla("Main", "Lo que abre FunshiEngine, desde aca o desde su acceso directo")
        if (v == null) {
            Tarjeta(Modifier.fillMaxWidth()) {
                Vacio(
                    Icons.Outlined.Inventory2,
                    "Todavia no hay una version de FunshiEngine",
                    "Instala una desde Installs y aparece aca, lista para abrir.",
                ) { Button(onClick = { estado.seccion = Seccion.INSTALLS }) { Text("Ir a Installs") } }
            }
            return@Column
        }

        Tarjeta(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Version", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SelectorVersion(estado)
                    TextoSecundario("Motor ${v.motor.version} · datos propios en la carpeta de esta version")
                }
                OutlinedButton(onClick = { estado.abrirCarpeta(estado.rutas.version(v.id).datos) }) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Datos")
                }
                Spacer(Modifier.width(10.dp))
                Button(onClick = { estado.abrirMotor() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 22.dp, vertical = 12.dp)) {
                    Icon(Icons.Outlined.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Abrir FunshiEngine", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Tarjeta(Modifier.weight(1.4f)) {
                TituloBloque("Proyectos", Icons.Outlined.ViewInAr)
                if (estado.proyectos.isEmpty()) {
                    TextoSecundario("Esta version no tiene proyectos todavia. Crealos desde el motor, o traelos de otra version en Installs.")
                }
                estado.proyectos.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.nombre, fontWeight = FontWeight.Medium)
                            TextoSecundario(
                                buildString {
                                    append(fechaCorta(p.modificado))
                                    if (p.motor.isNotEmpty() && p.motor != v.motor.version) append(" · guardado con ${p.motor}")
                                },
                            )
                        }
                        TextButton(onClick = { estado.abrirMotor(p) }) { Text("Abrir") }
                    }
                }
            }
            Tarjeta(Modifier.weight(1f)) {
                TituloBloque("Dependencias", Icons.Outlined.Extension)
                estado.dependencias.forEach { FilaDependencia(estado, v.id, it) }
            }
        }
    }
}

@Composable
private fun SelectorVersion(estado: EstadoHub) {
    var abierto by remember { mutableStateOf(false) }
    val v = estado.versionActiva ?: return
    Box {
        TextButton(onClick = { abierto = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text(v.nombre, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Icon(Icons.Outlined.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (otra in estado.versiones) {
                DropdownMenuItem(
                    text = { Text(if (otra.nombre == otra.motor.version) otra.nombre else "${otra.nombre} (${otra.motor.version})") },
                    onClick = {
                        abierto = false
                        estado.activar(otra.id)
                    },
                )
            }
        }
    }
}

@Composable
private fun FilaDependencia(estado: EstadoHub, id: String, d: Dependencia) {
    val cs = MaterialTheme.colorScheme
    val (icono, color) = when (d.estado) {
        EstadoDependencia.BIEN -> Icons.Outlined.CheckCircle to TemaHub.bien
        EstadoDependencia.FALTA -> Icons.Outlined.ErrorOutline to cs.error
        EstadoDependencia.DESACTUALIZADA -> Icons.Outlined.Update to TemaHub.aviso
        EstadoDependencia.OPCIONAL -> Icons.Outlined.RadioButtonUnchecked to cs.outline
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icono, null, Modifier.size(20.dp), tint = color)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(d.nombre, fontWeight = FontWeight.Medium)
            Text(d.detalle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2)
        }
        val h = d.herramienta
        val ocupado = estado.trabajo != null
        when {
            h == null && d.estado == EstadoDependencia.FALTA ->
                TextButton(onClick = { estado.abrirWeb(EstadoHub.ADOPTIUM) }) { Text("Conseguir JDK") }
            h != null && d.estado == EstadoDependencia.OPCIONAL && estado.catalogoActual != null ->
                TextButton(onClick = { estado.ponerApp(id, h) }, enabled = !ocupado) { Text("Instalar") }
            h != null && (d.estado == EstadoDependencia.DESACTUALIZADA || d.estado == EstadoDependencia.FALTA) && estado.catalogoActual != null ->
                TextButton(onClick = { estado.ponerApp(id, h) }, enabled = !ocupado) { Text(if (d.estado == EstadoDependencia.FALTA) "Reparar" else "Actualizar") }
        }
    }
}
