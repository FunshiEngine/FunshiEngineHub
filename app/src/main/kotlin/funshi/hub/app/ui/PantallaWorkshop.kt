package funshi.hub.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.estado.PestanaWorkshop
import funshi.hub.app.estado.Seccion
import funshi.hub.app.tema.TemaHub
import funshi.hub.nucleo.GravedadAviso
import funshi.hub.nucleo.ModInstalado
import java.awt.FileDialog
import java.awt.Frame
import java.net.URI
import java.nio.file.Path

/**
 * Workshop: los mods de la version elegida o de uno de sus proyectos. Cada
 * version y cada proyecto tienen su carpeta Mods; se agregan eligiendo
 * archivos, soltandolos en la ventana o copiandolos a la carpeta, como siempre.
 */
/** Como abre la pantalla: sirve para dibujar en las capturas el arrastre y la confirmacion. */
data class InicioWorkshop(
    val arrastrando: Boolean = false,
    val quitar: ModInstalado? = null,
    /** Publicacion cuya confirmacion de instalar aparece abierta. */
    val instalar: Pair<funshi.hub.nucleo.ItemWorkshop, funshi.hub.nucleo.VersionWorkshop>? = null,
    val menuCuenta: Boolean = false,
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PantallaWorkshop(estado: EstadoHub, inicio: InicioWorkshop = InicioWorkshop()) {
    val v = estado.versionActiva
    var arrastrando by remember { mutableStateOf(inicio.arrastrando) }
    var aQuitar by remember { mutableStateOf(inicio.quitar) }
    val destino = remember(estado) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { arrastrando = true }
            override fun onExited(event: DragAndDropEvent) { arrastrando = false }
            override fun onEnded(event: DragAndDropEvent) { arrastrando = false }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                arrastrando = false
                val archivos = (event.dragData() as? DragData.FilesList)?.readFiles()
                    ?.mapNotNull { runCatching { Path.of(URI(it)) }.getOrNull() }
                    .orEmpty()
                estado.agregarMods(archivos)
                return archivos.isNotEmpty()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        val explorar = estado.web.pestana == PestanaWorkshop.EXPLORAR
        TituloPantalla("Workshop", "Mods de cada versión y del Workshop de la web") {
            if (v != null && !explorar) {
                OutlinedButton(onClick = { estado.abrirCarpetaMods() }) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Carpeta Mods")
                }
                Button(onClick = { estado.agregarMods(elegirMods()) }) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Agregar mods")
                }
            }
            BotonCuenta(estado.web, inicio.menuCuenta)
        }
        SingleChoiceSegmentedButtonRow {
            val opciones = listOf(PestanaWorkshop.INSTALADOS to "Instalados", PestanaWorkshop.EXPLORAR to "Explorar")
            opciones.forEachIndexed { i, (p, texto) ->
                SegmentedButton(
                    selected = estado.web.pestana == p,
                    onClick = { if (p == PestanaWorkshop.EXPLORAR) estado.web.abrirExplorar() else estado.web.pestana = p },
                    shape = SegmentedButtonDefaults.itemShape(i, opciones.size),
                ) { Text(texto) }
            }
        }
        if (v == null) {
            Tarjeta(Modifier.fillMaxWidth()) {
                Vacio(
                    Icons.Outlined.Inventory2,
                    "Todavía no hay una versión de FunshiEngine",
                    "Los mods se guardan por versión. Instalá una desde Installs para empezar.",
                ) { Button(onClick = { estado.seccion = Seccion.INSTALLS }) { Text("Ir a Installs") } }
            }
            return@Column
        }

        val proyecto = estado.proyectoMods
        val donde = proyecto?.nombre ?: v.nombre
        Tarjeta(Modifier.fillMaxWidth()) {
            Text("Versión", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SelectorVersion(estado)
            if (estado.proyectos.isNotEmpty()) {
                Spacer(Modifier.size(2.dp))
                Text("Mods de", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipAmbito("Toda la versión", estado.cuentaMods[null] ?: 0, proyecto == null) { estado.elegirMods(null) }
                    for (p in estado.proyectos) {
                        ChipAmbito(p.nombre, estado.cuentaMods[p.carpeta] ?: 0, proyecto?.carpeta == p.carpeta) { estado.elegirMods(p) }
                    }
                }
            }
            TextoSecundario(
                if (explorar) "Lo que instales del Workshop va a la carpeta Mods de $donde."
                else resumen(estado.mods, v.motor.version, proyecto?.nombre, estado.cuentaMods[null] ?: 0),
            )
        }
        if (explorar) {
            ContenidoExplorar(estado, inicio.instalar)
            return@Column
        }

        ZonaSoltar(
            Modifier.dragAndDropTarget(shouldStartDragAndDrop = { it.dragData() is DragData.FilesList }, target = destino),
            arrastrando,
            donde,
            if (proyecto == null) "esta versión" else "este proyecto",
        )

        val activos = remember(estado.mods) { estado.mods.filter { it.activo } }
        val apagados = remember(estado.mods) { estado.mods.filter { !it.activo } }
        if (activos.isNotEmpty()) {
            Tarjeta(Modifier.fillMaxWidth()) {
                TituloBloque("Mods de $donde", Icons.Outlined.Extension)
                activos.forEachIndexed { i, m ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FilaMod(m, { estado.alternarMod(m) }) { aQuitar = m }
                }
            }
        }
        if (apagados.isNotEmpty()) {
            Tarjeta(Modifier.fillMaxWidth()) {
                TituloBloque("Desactivados", Icons.Outlined.PauseCircleOutline)
                TextoSecundario("Están guardados en la carpeta Desactivados y el motor no los carga.")
                apagados.forEach { m ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FilaMod(m, { estado.alternarMod(m) }) { aQuitar = m }
                }
            }
        }
    }

    aQuitar?.let { m ->
        val nombre = m.manifiesto?.nombre ?: m.paquete.archivo.fileName.toString()
        AlertDialog(
            onDismissRequest = { aQuitar = null },
            title = { Text("¿Quitar $nombre?") },
            text = {
                val p = estado.proyectoMods
                Text(
                    if (p == null) "Se borra ${m.paquete.archivo.fileName} de la carpeta Mods de ${v?.nombre}. Las demás versiones y los proyectos no cambian."
                    else "Se borra ${m.paquete.archivo.fileName} de la carpeta Mods de ${p.nombre}. La versión y los otros proyectos no cambian.",
                )
            },
            confirmButton = {
                Button(
                    onClick = { aQuitar = null; estado.quitarMod(m) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Quitar") }
            },
            dismissButton = { TextButton(onClick = { aQuitar = null }) { Text("Cancelar") } },
        )
    }
}

private fun resumen(todos: List<ModInstalado>, motor: String, proyecto: String?, deLaVersion: Int): String {
    val mods = todos.filter { it.activo }
    val apagados = when (val n = todos.size - mods.size) {
        0 -> ""
        1 -> " 1 más está desactivado."
        else -> " $n más están desactivados."
    }
    val cierre = if (proyecto == null) {
        " Los cambios se ven la próxima vez que abras FunshiEngine."
    } else {
        when (deLaVersion) {
            0 -> ""
            1 -> " Al abrir el proyecto también se carga el mod de la versión."
            else -> " Al abrir el proyecto también se cargan los $deLaVersion mods de la versión."
        }
    }
    val inicio = if (proyecto == null) "Motor $motor" else "Proyecto $proyecto"
    if (mods.isEmpty()) {
        val nada = when {
            todos.isNotEmpty() -> "sin mods activos."
            proyecto == null -> "sin mods."
            else -> "sin mods propios."
        }
        return "$inicio · $nada$apagados$cierre"
    }
    val cargan = mods.count { it.seCarga }
    val texto = if (mods.size == 1) "1 mod" else "${mods.size} mods"
    val estado = when (cargan) {
        mods.size -> if (mods.size == 1) "se carga" else "se cargan todos"
        0 -> "ninguno se carga"
        1 -> "1 se carga y ${mods.size - 1} no"
        else -> "$cargan se cargan y ${mods.size - cargan} no"
    }
    return "$inicio · $texto, $estado.$apagados$cierre"
}

@Composable
private fun ZonaSoltar(modifier: Modifier, arrastrando: Boolean, donde: String, carpeta: String) {
    val cs = MaterialTheme.colorScheme
    val color = if (arrastrando) cs.primary else cs.outline
    Box(
        modifier
            .fillMaxWidth()
            .background(if (arrastrando) cs.primary.copy(alpha = 0.10f) else cs.surfaceContainerLow, MaterialTheme.shapes.large)
            .border(
                androidx.compose.foundation.BorderStroke(1.5.dp, color.copy(alpha = if (arrastrando) 1f else 0.6f)),
                MaterialTheme.shapes.large,
            )
            .padding(vertical = 22.dp, horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.FileDownload, null, Modifier.size(26.dp), tint = color)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    if (arrastrando) "Soltalos para agregarlos a $donde" else "Arrastrá archivos .fmod acá",
                    fontWeight = FontWeight.Medium,
                    color = if (arrastrando) cs.primary else cs.onSurface,
                )
                TextoSecundario("También podés copiarlos a la carpeta Mods de $carpeta.")
            }
        }
    }
}

@Composable
private fun ChipAmbito(texto: String, cuenta: Int, elegido: Boolean, elegir: () -> Unit) {
    FilterChip(
        selected = elegido,
        onClick = elegir,
        label = { Text(if (cuenta > 0) "$texto · $cuenta" else texto) },
        leadingIcon = if (elegido) ({ Icon(Icons.Outlined.Check, null, Modifier.size(16.dp)) }) else null,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilaMod(m: ModInstalado, alternar: () -> Unit, quitar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val man = m.manifiesto
    val (icono, color) = when {
        !m.activo -> Icons.Outlined.PauseCircleOutline to cs.outline
        !m.seCarga -> Icons.Outlined.ErrorOutline to cs.error
        m.avisos.isNotEmpty() -> Icons.Outlined.WarningAmber to TemaHub.aviso
        else -> Icons.Outlined.CheckCircle to TemaHub.bien
    }
    FilaAdaptativa(
        principal = {
            Row(verticalAlignment = Alignment.Top) {
                Icon(icono, null, Modifier.padding(top = 2.dp).size(20.dp), tint = color)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(man?.nombre ?: m.paquete.archivo.fileName.toString(), fontWeight = FontWeight.SemiBold)
                        if (man != null) Etiqueta(man.version)
                        if (m.activo && !m.seCarga) Etiqueta("No se carga", cs.error)
                    }
                    TextoSecundario(
                        buildString {
                            if (man != null) {
                                append(man.id)
                                if (man.autor.isNotEmpty()) append(" · ${man.autor}")
                            } else {
                                append("Archivo")
                            }
                            append(" · ${EstadoHub.megas(m.paquete.bytes)}")
                        },
                    )
                    if (man != null && man.descripcion.isNotEmpty()) {
                        Text(man.descripcion, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                    }
                    for (a in m.avisos) {
                        Text(
                            a.texto,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (a.gravedad == GravedadAviso.ERROR) cs.error else TemaHub.aviso,
                        )
                    }
                }
            }
        },
        acciones = {
            if (man != null) {
                TextButton(onClick = alternar, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text(if (m.activo) "Desactivar" else "Activar")
                }
            }
            TextButton(onClick = quitar, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Quitar") }
        },
    )
}

/** Selector de archivos del sistema, filtrado a `.fmod`. */
private fun elegirMods(): List<Path> {
    val dialogo = FileDialog(null as Frame?, "Agregar mods", FileDialog.LOAD).apply {
        isMultipleMode = true
        file = "*.fmod"
        setFilenameFilter { _, nombre -> nombre.endsWith(".fmod", ignoreCase = true) }
    }
    dialogo.isVisible = true
    return dialogo.files.map { it.toPath() }
}
