package funshi.hub.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import funshi.hub.app.estado.Trabajo
import funshi.hub.app.tema.TemaHub
import funshi.hub.nucleo.Herramienta
import funshi.hub.nucleo.OrigenCatalogo
import funshi.hub.nucleo.VersionInstalada

/** Dialogo abierto en Installs. */
sealed interface DialogoInstalls {
    data object Agregar : DialogoInstalls
    data object Importar : DialogoInstalls
    data class Apps(val id: String) : DialogoInstalls
    data class Editar(val id: String) : DialogoInstalls
    data class Migrar(val id: String) : DialogoInstalls
    data class Eliminar(val id: String) : DialogoInstalls
}

@Composable
fun PantallaInstalls(estado: EstadoHub, dialogoInicial: DialogoInstalls? = null) {
    var dialogo by remember { mutableStateOf(dialogoInicial) }
    val ocupado = estado.trabajo != null

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TituloPantalla("Installs", "Cada versión tiene su motor, sus apps y sus propios datos") {
            OutlinedButton(
                onClick = { estado.cargarCatalogo(forzar = true) },
                enabled = !ocupado && !estado.actualizandoCatalogo,
            ) {
                Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (estado.actualizandoCatalogo) "Actualizando…" else "Actualizar catálogo")
            }
            OutlinedButton(onClick = { dialogo = DialogoInstalls.Importar }, enabled = !ocupado) {
                Icon(Icons.Outlined.DriveFolderUpload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Importar carpeta")
            }
            Button(onClick = { dialogo = DialogoInstalls.Agregar }, enabled = !ocupado && estado.catalogoActual != null) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Agregar versión")
            }
        }

        EstadoCatalogo(estado)
        estado.trabajo?.let { TarjetaTrabajo(it) { estado.cancelar() } }

        if (estado.versiones.isEmpty()) {
            Tarjeta(Modifier.fillMaxWidth()) {
                Vacio(Icons.Outlined.Inventory2, "No hay versiones instaladas", "Agregá una del catálogo o importá una carpeta con un motor que ya tengas.")
            }
        }
        for (v in estado.versiones) TarjetaVersion(estado, v, v.id == estado.activa) { dialogo = it }
    }

    when (val d = dialogo) {
        null -> Unit
        DialogoInstalls.Agregar -> DialogoAgregar(estado) { dialogo = null }
        DialogoInstalls.Importar -> DialogoImportar(estado) { dialogo = null }
        is DialogoInstalls.Apps -> DialogoApps(estado, d.id) { dialogo = null }
        is DialogoInstalls.Editar -> DialogoEditar(estado, d.id) { dialogo = null }
        is DialogoInstalls.Migrar -> DialogoMigrar(estado, d.id) { dialogo = null }
        is DialogoInstalls.Eliminar -> DialogoEliminar(estado, d.id) { dialogo = null }
    }
}

@Composable
private fun EstadoCatalogo(estado: EstadoHub) {
    val c = estado.catalogo ?: return
    if (c.origen == OrigenCatalogo.RED) return
    Tarjeta(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudOff, null, tint = TemaHub.aviso)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (c.origen == OrigenCatalogo.CACHE) "Se muestra el catálogo guardado" else "No se pudo leer el catálogo de versiones",
                    fontWeight = FontWeight.Medium,
                )
                TextoSecundario(
                    if (c.origen == OrigenCatalogo.CACHE) "No hubo conexión. Las versiones instaladas se pueden usar igual."
                    else "Sin catálogo no se pueden agregar versiones; las instaladas se pueden usar igual.",
                )
            }
            TextButton(onClick = { estado.cargarCatalogo(forzar = true) }) { Text("Reintentar") }
        }
    }
}

@Composable
fun TarjetaTrabajo(t: Trabajo, cancelar: () -> Unit) {
    Tarjeta(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.titulo, fontWeight = FontWeight.Medium)
                TextoSecundario(t.detalle)
            }
            TextButton(onClick = cancelar) { Text("Cancelar") }
        }
        val f = t.fraccion
        if (f != null) LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TarjetaVersion(estado: EstadoHub, v: VersionInstalada, activa: Boolean, abrir: (DialogoInstalls) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ocupado = estado.trabajo != null
    Tarjeta(Modifier.fillMaxWidth()) {
        FilaAdaptativa(
            apilada = LocalDisenoVentana.current.versionApilada,
            principal = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(v.nombre, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        if (activa) Etiqueta("Activa", cs.primary, relleno = true)
                        if (v.origen == "local") Etiqueta("Importada")
                    }
                    TextoSecundario(
                        buildString {
                            append("Motor ${v.motor.version}")
                            if (v.instalada.isNotEmpty()) append(" · instalada el ${fechaIso(v.instalada)}")
                            v.migraciones.lastOrNull()?.let { append(" · datos traídos de ${it.desde}") }
                        },
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (h in Herramienta.apps) {
                            val pieza = v.apps[h.clave]
                            if (pieza != null) Etiqueta("${h.nombre.removePrefix("FunshiEngine")} ${pieza.version}")
                        }
                        if (v.apps.isEmpty()) TextoSecundario("Sin apps")
                    }
                }
            },
            acciones = {
                if (!activa) {
                    OutlinedButton(onClick = { estado.activar(v.id) }, enabled = !ocupado) { Text("Usar") }
                }
                TextButton(onClick = { abrir(DialogoInstalls.Apps(v.id)) }, enabled = !ocupado) { Text("Apps") }
                TextButton(onClick = { abrir(DialogoInstalls.Editar(v.id)) }, enabled = !ocupado) { Text("Edit") }
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Más") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Traer datos de otra versión") },
                            enabled = !ocupado && estado.versiones.size > 1,
                            onClick = { menu = false; abrir(DialogoInstalls.Migrar(v.id)) },
                        )
                        DropdownMenuItem(
                            text = { Text("Abrir carpeta") },
                            onClick = { menu = false; estado.abrirCarpeta(estado.rutas.version(v.id).raiz) },
                        )
                        DropdownMenuItem(
                            text = { Text("Eliminar", color = cs.error) },
                            enabled = !ocupado,
                            onClick = { menu = false; abrir(DialogoInstalls.Eliminar(v.id)) },
                        )
                    }
                }
            },
        )
    }
}
