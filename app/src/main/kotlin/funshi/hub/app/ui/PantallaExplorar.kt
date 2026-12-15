package funshi.hub.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import funshi.hub.app.estado.EstadoHub
import funshi.hub.app.estado.EstadoWorkshopWeb
import funshi.hub.app.estado.TipoWorkshop
import funshi.hub.app.tema.TemaHub
import funshi.hub.nucleo.CompatibilidadWorkshop
import funshi.hub.nucleo.EstadoEnCarpeta
import funshi.hub.nucleo.ItemWorkshop
import funshi.hub.nucleo.OrdenWorkshop
import funshi.hub.nucleo.VersionWorkshop

/** Cuenta del Workshop en la cabecera: conectar, o quien esta conectado y su menu. */
@Composable
fun BotonCuenta(web: EstadoWorkshopWeb, menuAbierto: Boolean = false) {
    val u = web.usuario
    when {
        web.base == null -> Unit
        web.conectando -> OutlinedButton(onClick = { web.cancelarConectar() }) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text("Confirmá en el navegador · Cancelar")
        }
        u == null -> OutlinedButton(onClick = { web.conectar() }) {
            Icon(Icons.Outlined.AccountCircle, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Conectar cuenta")
        }
        else -> {
            var abierto by remember { mutableStateOf(menuAbierto) }
            Box {
                OutlinedButton(onClick = { abierto = true }, contentPadding = PaddingValues(start = 8.dp, end = 16.dp)) {
                    Avatar(u.nombre)
                    Spacer(Modifier.width(10.dp))
                    Text(u.nombre)
                }
                DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Cuenta del Workshop", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(u.nombre, fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider()
                    u.urlPerfil?.let { url ->
                        DropdownMenuItem(
                            text = { Text("Ver mi perfil en la web") },
                            leadingIcon = { Icon(Icons.Outlined.Person, null) },
                            onClick = { abierto = false; web.abrirUrl(url) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Desconectar de este Hub") },
                        leadingIcon = { Icon(Icons.Outlined.Logout, null) },
                        onClick = { abierto = false; web.desconectar() },
                    )
                }
            }
        }
    }
}

@Composable
private fun Avatar(nombre: String) {
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(nombre.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}

/** Pestaña Explorar: busqueda, filtros y lista, o la ficha abierta. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContenidoExplorar(estado: EstadoHub, confirmarAlAbrir: Pair<ItemWorkshop, VersionWorkshop>? = null) {
    val web = estado.web
    var aInstalar by remember { mutableStateOf(confirmarAlAbrir) }
    var cambiarDireccion by remember { mutableStateOf(false) }

    if (web.base == null) {
        Tarjeta(Modifier.fillMaxWidth()) {
            Vacio(
                Icons.Outlined.CloudOff,
                "El Workshop de la web todavía no está en línea",
                "Cuando tenga su dirección, acá vas a ver los mods publicados e instalarlos con tu cuenta. Para probar con el sitio en desarrollo, poné su dirección.",
            ) { OutlinedButton(onClick = { cambiarDireccion = true }) { Text("Poner dirección") } }
        }
    } else {
        val f = web.ficha
        if (f != null) {
            VistaFicha(estado) { item, version -> aInstalar = item to version }
        } else {
            Lista(estado) { item, version -> aInstalar = item to version }
        }
    }

    aInstalar?.let { (item, version) ->
        val (_, donde) = estado.carpetaModsActual() ?: return@let
        AlertDialog(
            onDismissRequest = { aInstalar = null },
            title = { Text("¿Instalar ${item.titulo} ${version.version}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Va a la carpeta Mods de $donde. Las demás versiones y proyectos no cambian.")
                    Row {
                        Icon(Icons.Outlined.WarningAmber, null, Modifier.padding(top = 2.dp).size(18.dp), tint = TemaHub.aviso)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Los mods traen código que corre con los mismos permisos que FunshiEngine. Instalá los de autores en los que confíes.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = { Button(onClick = { aInstalar = null; web.instalar(item, version) }) { Text("Instalar") } },
            dismissButton = { TextButton(onClick = { aInstalar = null }) { Text("Cancelar") } },
        )
    }

    if (cambiarDireccion) {
        var texto by remember { mutableStateOf(web.base ?: "https://") }
        var problema by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { cambiarDireccion = false },
            title = { Text("Dirección del Workshop") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(texto, { texto = it; problema = null }, singleLine = true, isError = problema != null, modifier = Modifier.fillMaxWidth())
                    TextoSecundario(problema ?: "Tiene que empezar con https://, salvo que el sitio corra en esta computadora.")
                }
            },
            confirmButton = {
                Button(onClick = { problema = web.cambiarDireccion(texto); if (problema == null) cambiarDireccion = false }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { cambiarDireccion = false }) { Text("Cancelar") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Lista(estado: EstadoHub, instalar: (ItemWorkshop, VersionWorkshop) -> Unit) {
    val web = estado.web
    val v = estado.versionActiva ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            web.busqueda,
            { web.busqueda = it },
            singleLine = true,
            placeholder = { Text("Buscar en el Workshop") },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            modifier = Modifier.fillMaxWidth().onKeyEvent { if (it.key == Key.Enter) { web.buscar(); true } else false },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in TipoWorkshop.entries) FilterChip(web.tipo == t, { web.elegirTipo(t) }, { Text(t.nombre) })
            Spacer(Modifier.width(12.dp))
            for (o in OrdenWorkshop.entries) FilterChip(web.orden == o, { web.elegirOrden(o) }, { Text(o.nombre) })
            Spacer(Modifier.width(12.dp))
            FilterChip(web.soloCompatibles, { web.alternarCompatibles() }, { Text("Solo para el motor ${v.motor.version}") })
        }
    }

    val p = web.pagina
    when {
        web.error != null && p == null -> Tarjeta(Modifier.fillMaxWidth()) {
            Vacio(Icons.Outlined.CloudOff, "No se pudo leer el Workshop", web.error.orEmpty()) {
                OutlinedButton(onClick = { web.buscar() }) { Text("Reintentar") }
            }
        }
        p == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        p.items.isEmpty() -> Tarjeta(Modifier.fillMaxWidth()) {
            Vacio(Icons.Outlined.Search, "No hay nada con esos filtros", "Probá con otra búsqueda o mostrá también lo que es para otras versiones del motor.")
        }
        else -> {
            val diseno = LocalDisenoVentana.current
            val enGrilla = diseno.explorarGrilla && p.items.size > 1
            if (enGrilla) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TituloBloque(if (p.total == 1) "1 publicación" else "${p.total} publicaciones", Icons.Outlined.Extension)
                    if (web.cargando) {
                        Spacer(Modifier.width(10.dp))
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                }
                GrillaAdaptativa(p.items, dosColumnas = true) { item, mod ->
                    Tarjeta(mod) {
                        FilaPublicacion(estado, item, { web.abrirFicha(item) }, instalar, compacta = false)
                    }
                }
            } else {
                Tarjeta(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TituloBloque(if (p.total == 1) "1 publicación" else "${p.total} publicaciones", Icons.Outlined.Extension)
                        if (web.cargando) {
                            Spacer(Modifier.width(10.dp))
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                    }
                    val compacta = diseno.filaApilada
                    p.items.forEachIndexed { i, item ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FilaPublicacion(estado, item, { web.abrirFicha(item) }, instalar, compacta = compacta)
                    }
                }
            }
        }
    }
}

@Composable
private fun Miniatura(web: EstadoWorkshopWeb, url: String?, modifier: Modifier) {
    val img = web.imagen(url)
    Box(modifier.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Crop)
        else Icon(Icons.Outlined.Image, null, tint = MaterialTheme.colorScheme.outline)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilaPublicacion(
    estado: EstadoHub,
    item: ItemWorkshop,
    abrir: () -> Unit,
    instalar: (ItemWorkshop, VersionWorkshop) -> Unit,
    compacta: Boolean = false,
) {
    if (compacta) {
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = abrir).padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Miniatura(estado.web, item.miniaturaUrl, Modifier.width(116.dp).aspectRatio(16f / 9f))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(item.titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        item.ultima?.let { Etiqueta(it.version) }
                        if (!item.esMod) Etiqueta(TipoWorkshop.entries.firstOrNull { it.clave == item.tipo }?.nombre ?: item.tipo)
                    }
                    TextoSecundario("${item.creador.nombre} · ${descargas(item.descargas)} · ${precio(item)}")
                    EstadoPublicacion(estado, item)
                }
            }
            if (item.resumen.isNotEmpty()) Text(item.resumen, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            AccionPublicacion(estado, item, item.ultima, instalar)
        }
    } else {
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = abrir).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Miniatura(estado.web, item.miniaturaUrl, Modifier.width(144.dp).aspectRatio(16f / 9f))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(item.titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    item.ultima?.let { Etiqueta(it.version) }
                    if (!item.esMod) Etiqueta(TipoWorkshop.entries.firstOrNull { it.clave == item.tipo }?.nombre ?: item.tipo)
                }
                if (item.resumen.isNotEmpty()) Text(item.resumen, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                TextoSecundario("${item.creador.nombre} · ${descargas(item.descargas)} · ${precio(item)}")
                EstadoPublicacion(estado, item)
            }
            Spacer(Modifier.width(12.dp))
            AccionPublicacion(estado, item, item.ultima, instalar)
        }
    }
}

/** Una linea con lo que pasa con la publicacion en la carpeta elegida. */
@Composable
private fun EstadoPublicacion(estado: EstadoHub, item: ItemWorkshop) {
    val v = estado.versionActiva ?: return
    val u = item.ultima ?: return
    val motivo = CompatibilidadWorkshop.motivo(u, v.motor.version, estado.plataforma)
    val (icono, texto, color) = when {
        motivo != null -> Triple(Icons.Outlined.ErrorOutline, if (motivo.startsWith("Es para el motor")) "$motivo, y esta versión tiene ${v.motor.version}" else motivo, MaterialTheme.colorScheme.error)
        else -> when (CompatibilidadWorkshop.estado(u.modId, u.version, estado.mods)) {
            EstadoEnCarpeta.INSTALADO -> Triple(Icons.Outlined.CheckCircle, "Instalado", TemaHub.bien)
            EstadoEnCarpeta.DESACTIVADO -> Triple(Icons.Outlined.PauseCircleOutline, "Instalado y desactivado", MaterialTheme.colorScheme.outline)
            EstadoEnCarpeta.ACTUALIZABLE -> Triple(Icons.Outlined.WarningAmber, "Tenés ${instalada(estado, u.modId)}; hay ${u.version}", TemaHub.aviso)
            EstadoEnCarpeta.NO_ESTA -> return
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icono, null, Modifier.size(16.dp), tint = color)
        Spacer(Modifier.width(6.dp))
        Text(texto, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

private fun instalada(estado: EstadoHub, id: String?): String =
    estado.mods.firstOrNull { it.paquete.manifiesto?.id == id }?.paquete?.manifiesto?.version.orEmpty()

@Composable
private fun AccionPublicacion(estado: EstadoHub, item: ItemWorkshop, version: VersionWorkshop?, instalar: (ItemWorkshop, VersionWorkshop) -> Unit) {
    val web = estado.web
    val v = estado.versionActiva ?: return
    val enCurso = web.instalando
    when {
        enCurso?.first == item.slug -> Column(Modifier.width(132.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Instalando", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            val f = enCurso.second
            if (f != null) LinearProgressIndicator({ f }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        !item.esMod || !item.esGratis || version == null -> OutlinedButton(onClick = { web.abrirEnWeb(item.slug) }) {
            Text("Ver en la web")
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp))
        }
        CompatibilidadWorkshop.motivo(version, v.motor.version, estado.plataforma) != null -> Unit
        else -> when (CompatibilidadWorkshop.estado(version.modId, version.version, estado.mods)) {
            EstadoEnCarpeta.INSTALADO, EstadoEnCarpeta.DESACTIVADO -> Unit
            EstadoEnCarpeta.ACTUALIZABLE -> BotonInstalar(web, "Actualizar", enCurso != null) { instalar(item, version) }
            EstadoEnCarpeta.NO_ESTA -> BotonInstalar(web, "Instalar", enCurso != null) { instalar(item, version) }
        }
    }
}

@Composable
private fun BotonInstalar(web: EstadoWorkshopWeb, texto: String, ocupado: Boolean, accion: () -> Unit) {
    if (web.usuario == null) {
        OutlinedButton(onClick = { web.conectar() }, enabled = !web.conectando) {
            Icon(Icons.Outlined.Link, null, Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Conectá tu cuenta")
        }
    } else {
        Button(onClick = accion, enabled = !ocupado) { Text(texto) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VistaFicha(estado: EstadoHub, instalar: (ItemWorkshop, VersionWorkshop) -> Unit) {
    val web = estado.web
    val f = web.ficha ?: return
    val item = f.comoItem()
    TextButton(onClick = { web.cerrarFicha() }, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Volver a Explorar")
    }
    Tarjeta(Modifier.fillMaxWidth()) {
        FilaAdaptativa(
            principal = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(f.titulo, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        f.ultima?.let { Etiqueta(it.version) }
                    }
                    TextoSecundario("De ${f.creador.nombre} · ${descargas(f.descargas)} · ${precio(item)}")
                    EstadoPublicacion(estado, item)
                }
            },
            acciones = {
                AccionPublicacion(estado, item, f.ultima, instalar)
            },
        )
        val capturas = f.capturas.map { it.url }.ifEmpty { listOfNotNull(f.miniaturaUrl) }
        if (capturas.isNotEmpty()) {
            Miniatura(web, capturas.first(), Modifier.widthIn(max = 720.dp).fillMaxWidth().aspectRatio(16f / 9f))
            if (capturas.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in capturas.drop(1).take(4)) Miniatura(web, c, Modifier.width(150.dp).aspectRatio(16f / 9f))
                }
            }
        }
        if (f.descripcion.isNotBlank()) Text(f.descripcion, style = MaterialTheme.typography.bodyLarge)
        if (f.etiquetas.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (e in f.etiquetas) Etiqueta(e) }
        }
    }
    if (f.versiones.isNotEmpty()) {
        Tarjeta(Modifier.fillMaxWidth()) {
            TituloBloque("Versiones", Icons.Outlined.Extension)
            f.versiones.forEachIndexed { i, ver ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(ver.version, fontWeight = FontWeight.SemiBold)
                        if (ver.creada.length >= 10) TextoSecundario(fecha(ver.creada))
                    }
                    TextoSecundario(
                        listOfNotNull(
                            funshi.hub.nucleo.RangoMotor.leer(ver.rangoMotor)?.let { "Motor ${it.legible()}" },
                            ver.plataformas.takeIf { it.isNotEmpty() }?.joinToString(" y ") { if (it == "windows") "Windows" else "Linux" },
                            ver.licencia.takeIf { it.isNotBlank() },
                            ver.tamano?.let { EstadoHub.megas(it) },
                        ).joinToString(" · "),
                    )
                    if (ver.notas.isNotBlank()) Text(ver.notas, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    TextButton(onClick = { web.abrirEnWeb(f.slug) }) {
        Text("Ver la ficha completa en la web")
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp))
    }
}

private fun descargas(n: Long): String = when {
    n == 1L -> "1 descarga"
    else -> "%,d descargas".format(java.util.Locale.forLanguageTag("es-AR"), n)
}

private fun precio(i: ItemWorkshop): String =
    if (i.esGratis) "Gratis" else "$ %,.2f".format(java.util.Locale.forLanguageTag("es-AR"), i.precioCentavos / 100.0)

private val MESES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
private fun fecha(iso: String): String = runCatching {
    val d = java.time.LocalDate.parse(iso.take(10))
    "${d.dayOfMonth} ${MESES[d.monthValue - 1]} ${d.year}"
}.getOrDefault(iso.take(10))
