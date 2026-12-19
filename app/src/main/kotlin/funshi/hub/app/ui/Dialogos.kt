package funshi.hub.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import funshi.hub.app.estado.EstadoHub
import funshi.hub.nucleo.Herramienta
import funshi.hub.nucleo.Migracion
import funshi.hub.nucleo.MotorCatalogo
import funshi.hub.nucleo.ParteDatos
import funshi.hub.nucleo.ResolucionConflicto
import funshi.hub.nucleo.Versiones
import java.nio.file.Path
import javax.swing.JFileChooser

private val descripcionApp = mapOf(
    Herramienta.AI to "Asistente y generación de assets con IA",
    Herramienta.MCP to "Servidor MCP para usar el motor desde agentes",
    Herramienta.CLI to "Compilar y exportar proyectos desde la terminal",
    Herramienta.ASSETS to "Generador de texturas, sonidos y mallas",
)

/** Selector simple: un boton con el valor y un menu con las opciones. */
@Composable
private fun <T> Selector(etiqueta: String, opciones: List<T>, elegido: T, texto: (T) -> String, elegir: (T) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(etiqueta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth()) {
                Text(texto(elegido), Modifier.weight(1f))
                Text("▾")
            }
            DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
                for (o in opciones) DropdownMenuItem(text = { Text(texto(o)) }, onClick = { abierto = false; elegir(o) })
            }
        }
    }
}

@Composable
private fun FilaMarcable(marcado: Boolean, alCambiar: (Boolean) -> Unit, titulo: String, detalle: String? = null, habilitado: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = habilitado) { alCambiar(!marcado) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = marcado, onCheckedChange = alCambiar, enabled = habilitado)
        Column(Modifier.weight(1f)) {
            Text(titulo, fontWeight = FontWeight.Medium)
            if (detalle != null) Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun DialogoAgregar(
    estado: EstadoHub,
    motorInicial: MotorCatalogo? = null,
    cerrar: () -> Unit,
) {
    val catalogo = estado.catalogoActual ?: run { LaunchedEffect(Unit) { cerrar() }; return }
    val motores = catalogo.motoresPara(estado.plataforma)
    if (motores.isEmpty()) {
        AlertDialog(
            onDismissRequest = cerrar,
            confirmButton = { TextButton(onClick = cerrar) { Text("Cerrar") } },
            title = { Text("Agregar versión") },
            text = { Text("El catálogo no tiene motores para ${estado.plataforma.clave}.") },
        )
        return
    }
    var motor by remember { mutableStateOf(motorInicial?.takeIf { it in motores } ?: motores.first()) }
    var nombre by remember { mutableStateOf("") }
    // Ninguna app opcional viene premarcada: el usuario decide que dependencias instalar.
    val apps = remember { mutableStateListOf<Herramienta>() }
    val origenes = listOf<String?>(null) + estado.versiones.map { it.id }
    var traerDe by remember { mutableStateOf(estado.versionActiva?.id ?: estado.versiones.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = cerrar,
        modifier = Modifier.fillMaxWidth().widthIn(max = 580.dp),
        title = { Text("Instalar FunshiEngine") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Selector("Motor", motores, motor, { m -> "FunshiEngine ${m.version}" + if (m.canal != "estable") " (${m.canal})" else "" }) { motor = it }
                if (motor.notas.isNotBlank()) Text(motor.notas, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text("Nombre (opcional)") },
                    placeholder = { Text(motor.version) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Dependencias opcionales",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { apps.clear() }) { Text("Solo motor") }
                        TextButton(onClick = {
                            apps.clear()
                            for (h in Herramienta.apps) {
                                if (catalogo.appMasNueva(motor, h, estado.plataforma) != null) apps.add(h)
                            }
                        }) { Text("Todas") }
                    }
                    Text(
                        "El motor se instala siempre. Elegí qué herramientas adicionales querés instalar ahora (podés agregarlas o quitarlas después).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    for (h in Herramienta.apps) {
                        val app = catalogo.appMasNueva(motor, h, estado.plataforma)
                        FilaMarcable(
                            marcado = h in apps && app != null,
                            alCambiar = { if (it) { if (h !in apps) apps.add(h) } else apps.remove(h) },
                            titulo = h.nombre + (app?.let { " ${it.version}" } ?: ""),
                            detalle = if (app == null) "No está en el catálogo para esta plataforma" else descripcionApp[h],
                            habilitado = app != null,
                        )
                    }
                }
                if (estado.versiones.isNotEmpty()) {
                    Selector("Traer proyectos y configuraciones de", origenes, traerDe, { it?.let { id -> estado.etiquetaVersion(id) } ?: "Ninguna, empezar vacía" }) { traerDe = it }
                    Text(
                        "Se copian; la versión de origen queda igual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                estado.instalar(motor, apps.toSet(), nombre, traerDe)
                cerrar()
            }) { Text("Instalar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
fun DialogoActualizarMotor(estado: EstadoHub, cerrar: () -> Unit) {
    val catalogo = estado.catalogoActual ?: run { LaunchedEffect(Unit) { cerrar() }; return }
    val motor = estado.motorNuevo?.motor ?: run { LaunchedEffect(Unit) { cerrar() }; return }
    val actual = estado.versionActiva ?: run { LaunchedEffect(Unit) { cerrar() }; return }
    val apps = remember(actual.id, motor.version) {
        mutableStateListOf<Herramienta>().apply {
            for (clave in actual.apps.keys) {
                val h = Herramienta.desdeClave(clave)
                if (h != null && catalogo.appMasNueva(motor, h, estado.plataforma) != null) add(h)
            }
        }
    }

    AlertDialog(
        onDismissRequest = cerrar,
        modifier = Modifier.fillMaxWidth().widthIn(max = 580.dp),
        title = { Text("Actualizar a FunshiEngine ${motor.version}") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Se instala al lado de ${actual.nombre} con tus proyectos. Elegí qué dependencias querés incluir en la nueva versión:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (motor.notas.isNotBlank()) Text(motor.notas, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Dependencias opcionales",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { apps.clear() }) { Text("Solo motor") }
                    TextButton(onClick = {
                        apps.clear()
                        for (h in Herramienta.apps) {
                            if (catalogo.appMasNueva(motor, h, estado.plataforma) != null) apps.add(h)
                        }
                    }) { Text("Todas") }
                }
                for (h in Herramienta.apps) {
                    val app = catalogo.appMasNueva(motor, h, estado.plataforma)
                    FilaMarcable(
                        marcado = h in apps && app != null,
                        alCambiar = { if (it) { if (h !in apps) apps.add(h) } else apps.remove(h) },
                        titulo = h.nombre + (app?.let { " ${it.version}" } ?: ""),
                        detalle = if (app == null) "No está en el catálogo para esta plataforma" else descripcionApp[h],
                        habilitado = app != null,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                estado.actualizarMotor(apps.toSet())
                cerrar()
            }) { Text("Actualizar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
fun DialogoApps(estado: EstadoHub, id: String, cerrar: () -> Unit) {
    val v = estado.versiones.firstOrNull { it.id == id } ?: run { LaunchedEffect(Unit) { cerrar() }; return }
    val catalogo = estado.catalogoActual
    val motor = catalogo?.motor(v.motor.version)
    AlertDialog(
        onDismissRequest = cerrar,
        modifier = Modifier.fillMaxWidth().widthIn(max = 580.dp),
        title = { Text("Apps de ${v.nombre}") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Herramienta.apps.forEachIndexed { i, h ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val instalada = v.apps[h.clave]?.version
                    val disponibles = catalogo?.appsPara(h, estado.plataforma).orEmpty()
                    val ultima = disponibles.firstOrNull()
                    val fijada = motor?.apps?.get(h.clave)?.version
                    var elegida by remember(h, disponibles) { mutableStateOf(ultima?.version) }
                    val versionElegida = elegida ?: ultima?.version

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(h.nombre, fontWeight = FontWeight.Medium)
                            Text(
                                when {
                                    instalada != null && ultima != null && Versiones.comparar(ultima.version, instalada) > 0 ->
                                        "Instalada $instalada · nueva ${ultima.version}"
                                    instalada != null -> "Instalada $instalada"
                                    ultima != null -> "Disponible ${ultima.version}"
                                    else -> "No está en el catálogo"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (disponibles.size > 1 && versionElegida != null) {
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(
                                    onClick = { menu = true },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("$versionElegida ▾", style = MaterialTheme.typography.bodySmall)
                                }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    for (op in disponibles) {
                                        val marcas = buildList {
                                            if (op.version == instalada) add("instalada")
                                            if (op.version == fijada) add("del motor")
                                        }
                                        val etiqueta = if (marcas.isEmpty()) op.version else "${op.version} (${marcas.joinToString(", ")})"
                                        DropdownMenuItem(
                                            text = { Text(etiqueta) },
                                            onClick = {
                                                menu = false
                                                elegida = op.version
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        if (instalada != null) {
                            TextButton(onClick = { estado.quitarApp(id, h); cerrar() }) { Text("Quitar") }
                        }
                        if (versionElegida != null && versionElegida != instalada) {
                            val textoAccion = when {
                                instalada == null -> "Instalar"
                                Versiones.comparar(versionElegida, instalada) > 0 -> "Actualizar"
                                else -> "Cambiar"
                            }
                            TextButton(onClick = { estado.ponerApp(id, h, versionElegida); cerrar() }) { Text(textoAccion) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = cerrar) { Text("Listo") } },
    )
}

@Composable
fun DialogoEditar(estado: EstadoHub, id: String, cerrar: () -> Unit) {
    val v = estado.versiones.firstOrNull { it.id == id } ?: run { LaunchedEffect(Unit) { cerrar() }; return }
    var nombre by remember { mutableStateOf(v.nombre) }
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text("Editar versión") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Motor ${v.motor.version} · carpeta ${v.id}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = { estado.renombrar(id, nombre); cerrar() }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
fun DialogoMigrar(estado: EstadoHub, id: String, cerrar: () -> Unit) {
    val otras = estado.versiones.filter { it.id != id }
    if (otras.isEmpty()) { LaunchedEffect(Unit) { cerrar() }; return }
    // Por defecto, la version activa; si no, una del catalogo antes que una build propia.
    var desde by remember {
        mutableStateOf((otras.firstOrNull { it.id == estado.activa } ?: otras.firstOrNull { it.origen != "local" } ?: otras.first()).id)
    }
    val previa = remember(desde) { runCatching { estado.previaMigracion(desde, id) }.getOrNull() }
    val partes = remember { mutableStateListOf<ParteDatos>().apply { addAll(Migracion.PARTES.filter { it.porDefecto }) } }
    var resolucion by remember { mutableStateOf(ResolucionConflicto.SALTEAR) }

    AlertDialog(
        onDismissRequest = cerrar,
        modifier = Modifier.fillMaxWidth().widthIn(max = 580.dp),
        title = { Text("Traer datos a ${estado.etiquetaVersion(id)}") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Selector("Desde", otras.map { it.id }, desde, { estado.etiquetaVersion(it) }) { desde = it }
                Column {
                    for ((parte, bytes) in previa?.partes.orEmpty()) {
                        FilaMarcable(
                            marcado = parte in partes,
                            alCambiar = { if (it) partes.add(parte) else partes.remove(parte) },
                            titulo = parte.titulo,
                            detalle = if (bytes == 0L) "Vacío" else EstadoHub.megas(bytes),
                            habilitado = bytes > 0,
                        )
                    }
                }
                val conflictos = previa?.conflictos.orEmpty()
                if (conflictos.isNotEmpty()) {
                    Text("Ya están en $id: ${conflictos.joinToString()}", fontWeight = FontWeight.Medium)
                    for ((r, texto) in listOf(
                        ResolucionConflicto.SALTEAR to "Dejar los de $id como están",
                        ResolucionConflicto.RENOMBRAR to "Copiarlos con otro nombre",
                        ResolucionConflicto.REEMPLAZAR to "Reemplazarlos por los de ${estado.etiquetaVersion(desde)}",
                    )) {
                        Row(Modifier.fillMaxWidth().clickable { resolucion = r }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = resolucion == r, onClick = { resolucion = r })
                            Text(texto)
                        }
                    }
                }
                Text("Se copian; ${estado.etiquetaVersion(desde)} queda igual.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(onClick = { estado.migrar(desde, id, partes.toList(), resolucion); cerrar() }, enabled = partes.isNotEmpty()) { Text("Traer datos") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
fun DialogoEliminar(estado: EstadoHub, id: String, cerrar: () -> Unit) {
    val v = estado.versiones.firstOrNull { it.id == id } ?: run { LaunchedEffect(Unit) { cerrar() }; return }
    val proyectos = remember(id) { funshi.hub.nucleo.Proyectos.listar(estado.rutas.version(id).proyectos).size }
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text("Eliminar ${v.nombre}") },
        text = {
            Text(
                "Se borra el motor, sus apps y su carpeta de datos" +
                    (if (proyectos > 0) ", con sus $proyectos proyectos" else "") +
                    ". Esto no se puede deshacer. Si querés conservar los proyectos, traelos antes a otra versión.",
            )
        },
        confirmButton = {
            Button(
                onClick = { estado.eliminar(id); cerrar() },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text("Eliminar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
fun DialogoImportar(estado: EstadoHub, cerrar: () -> Unit) {
    var carpeta by remember { mutableStateOf<Path?>(null) }
    var version by remember { mutableStateOf("") }
    var nombre by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = cerrar,
        modifier = Modifier.fillMaxWidth().widthIn(max = 580.dp),
        title = { Text("Importar una carpeta con el motor") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Elegí la carpeta donde está ${estado.plataforma.ejecutable("FunshiEngineGL")}, por ejemplo la de una instalación anterior o un build propio. Se copia y la original queda igual.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(carpeta?.toString() ?: "Ninguna carpeta elegida", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = {
                        val selector = JFileChooser().apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY }
                        if (selector.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) carpeta = selector.selectedFile.toPath()
                    }) { Text("Elegir") }
                }
                OutlinedTextField(version, { version = it }, label = { Text("Versión del motor") }, placeholder = { Text("0.6.31") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                val c = carpeta ?: return@Button
                estado.importarMotor(c, version.trim(), nombre.trim().ifEmpty { version.trim() })
                cerrar()
            }, enabled = carpeta != null && version.isNotBlank()) { Text("Importar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}
