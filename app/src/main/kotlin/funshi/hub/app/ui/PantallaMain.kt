package funshi.hub.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Refresh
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
import funshi.hub.nucleo.Herramienta
import funshi.hub.nucleo.InstalacionPrevia

/**
 * Main: la version elegida, sus dependencias y sus proyectos. Desde aca se
 * abre el motor; el acceso directo FunshiEngine hace lo mismo sin el Hub.
 */
@Composable
fun PantallaMain(estado: EstadoHub) {
    val v = estado.versionActiva
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TituloPantalla("Main", "Lo que abre FunshiEngine, desde acá o desde su acceso directo") {
            OutlinedButton(
                onClick = { estado.cargarCatalogo(forzar = true) },
                enabled = !estado.actualizandoCatalogo && estado.trabajo == null,
            ) {
                Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (estado.actualizandoCatalogo) "Buscando…" else "Buscar actualizaciones")
            }
        }
        estado.trabajo?.let { TarjetaTrabajo(it) { estado.cancelar() } }
        for (p in estado.previas) TarjetaPrevia(estado, p)
        if (v == null) {
            InicioSinVersiones(estado)
            return@Column
        }
        AvisosActualizacion(estado)

        Tarjeta(Modifier.fillMaxWidth()) {
            FilaAdaptativa(
                apilada = LocalDisenoVentana.current.versionApilada,
                principal = {
                    Column {
                        Text("Versión", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SelectorVersion(estado)
                        TextoSecundario("Motor ${v.motor.version} · datos propios en la carpeta de esta versión")
                    }
                },
                acciones = {
                    OutlinedButton(onClick = { estado.abrirCarpeta(estado.rutas.version(v.id).datos) }) {
                        Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Datos")
                    }
                    Button(onClick = { estado.abrirMotor() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 22.dp, vertical = 12.dp)) {
                        Icon(Icons.Outlined.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Abrir FunshiEngine", fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }

        DosColumnasAdaptativas(
            pesoIzquierda = 1.4f,
            pesoDerecha = 1f,
            izquierda = { mod ->
                Tarjeta(mod) {
                    TituloBloque("Proyectos", Icons.Outlined.ViewInAr)
                    if (estado.proyectos.isEmpty()) {
                        TextoSecundario("Esta versión no tiene proyectos todavía. Crealos desde el motor, o traelos de otra versión en Installs.")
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
            },
            derecha = { mod ->
                Tarjeta(mod) {
                    val hayDesactualizadas = estado.dependencias.any { it.estado == EstadoDependencia.DESACTUALIZADA }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { TituloBloque("Dependencias", Icons.Outlined.Extension) }
                        if (hayDesactualizadas && estado.catalogoActual != null) {
                            TextButton(
                                onClick = { estado.actualizarDependencias(v.id) },
                                enabled = estado.trabajo == null,
                            ) { Text("Actualizar todas") }
                        }
                    }
                    estado.dependencias.forEach { FilaDependencia(estado, v.id, it) }
                }
            },
        )
    }
}

/** Sin versiones: abrir el selector de motor y dependencias opcionales, o ir a Installs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InicioSinVersiones(estado: EstadoHub) {
    val m = estado.motorRecomendado
    val c = estado.catalogo
    var mostrarAgregar by remember { mutableStateOf(false) }
    val texto = when {
        m != null -> "Podés instalar FunshiEngine ${m.version} y elegir qué dependencias opcionales querés incluir ahora. " +
            "Cada versión guarda sus proyectos aparte y se abre desde acá o desde su acceso directo."
        c == null -> "Buscando las versiones publicadas de FunshiEngine…"
        c.catalogo == null -> "No se pudieron leer las versiones publicadas. Revisá la conexión, o importá una carpeta del motor desde Installs."
        else -> "Todavía no hay una versión de FunshiEngine publicada para instalar desde el Hub en este sistema."
    }
    Tarjeta(Modifier.fillMaxWidth()) {
        Vacio(Icons.Outlined.Inventory2, "Todavía no hay una versión de FunshiEngine", texto) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (m != null) {
                    Button(onClick = { mostrarAgregar = true }, enabled = estado.trabajo == null) {
                        Icon(Icons.Outlined.Download, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Instalar FunshiEngine ${m.version}")
                    }
                }
                TextButton(onClick = { estado.seccion = Seccion.INSTALLS }) {
                    Text(if (m != null) "Elegir en Installs" else "Ir a Installs")
                }
            }
        }
    }
    if (mostrarAgregar && m != null) {
        DialogoAgregar(estado, cerrar = { mostrarAgregar = false }, motorInicial = m)
    }
}

/** "A, B y C". */
private fun enLista(nombres: List<String>): String =
    if (nombres.size <= 1) nombres.joinToString("") else nombres.dropLast(1).joinToString(", ") + " y " + nombres.last()

/** Una instalacion del instalador viejo del motor, para pasarla al Hub. */
@Composable
private fun TarjetaPrevia(estado: EstadoHub, p: InstalacionPrevia) {
    Tarjeta(Modifier.fillMaxWidth()) {
        FilaAdaptativa(
            principal = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Inventory2, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (p.version.isNotEmpty()) "Tenés FunshiEngine ${p.version} del instalador anterior"
                            else "Tenés FunshiEngine del instalador anterior",
                            fontWeight = FontWeight.Medium,
                        )
                        TextoSecundario(
                            "Se copia como una versión del Hub" + (if (p.datos != null) ", con tus proyectos" else "") +
                                ". La instalación anterior no se toca. ${p.carpeta}",
                        )
                    }
                }
            },
            acciones = {
                Button(onClick = { estado.importarPrevia(p) }, enabled = estado.trabajo == null) { Text("Importar") }
            },
        )
    }
}

/** Motor o Hub nuevos. Las apps nuevas se ven en Dependencias. */
@Composable
private fun AvisosActualizacion(estado: EstadoHub) {
    var mostrarActualizarMotor by remember { mutableStateOf(false) }
    estado.motorNuevo?.let { n ->
        AvisoNuevo(
            "FunshiEngine ${n.motor.version} ya salió",
            "Se instala al lado de ${estado.versionActiva?.nombre ?: n.instaladoMasNuevo}, con tus proyectos, y la versión que usás ahora queda en Installs.",
            "Actualizar",
            enabled = estado.trabajo == null,
        ) { mostrarActualizarMotor = true }
    }
    if (mostrarActualizarMotor) {
        DialogoActualizarMotor(estado, cerrar = { mostrarActualizarMotor = false })
    }
    estado.hubNuevo?.let { n ->
        if (n.paquete != null) {
            AvisoNuevo(
                "Funshi Hub ${n.version} ya salió",
                "Tenés la ${estado.versionHub}. Se descarga y actualiza esta instalación sin tocar tus versiones de FunshiEngine.",
                "Actualizar Hub",
                enabled = estado.trabajo == null,
            ) { estado.actualizarHub() }
        } else {
            AvisoNuevo(
                "Funshi Hub ${n.version} ya salió",
                "Tenés la ${estado.versionHub}. Bajá el instalador y abrilo: reemplaza a esta versión y no toca tus versiones de FunshiEngine.",
                if (n.instalador != null) "Bajar instalador" else "Ver la versión",
            ) { estado.bajarHubNuevo() }
        }
    }
}

@Composable
private fun AvisoNuevo(titulo: String, texto: String, boton: String, enabled: Boolean = true, accion: () -> Unit) {
    Tarjeta(Modifier.fillMaxWidth()) {
        FilaAdaptativa(
            principal = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Update, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(titulo, fontWeight = FontWeight.Medium)
                        TextoSecundario(texto)
                    }
                }
            },
            acciones = {
                Button(onClick = accion, enabled = enabled) { Text(boton) }
            },
        )
    }
}

@Composable
fun SelectorVersion(estado: EstadoHub) {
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
        if (h == Herramienta.AI && (d.estado == EstadoDependencia.BIEN || d.estado == EstadoDependencia.DESACTUALIZADA)) {
            TextButton(onClick = { estado.abrirApp(h) }) { Text("Abrir") }
        }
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
