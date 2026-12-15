package funshi.hub.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Estados discretos de diseño segun el ancho de la ventana.
 * Solo cambia al cruzar un punto de quiebre, evitando recomponer toda la app
 * en cada pixel al redimensionar la ventana.
 */
@Immutable
data class DisenoVentana(
    val barraCompacta: Boolean,
    val anchoBarra: Dp,
    val padHorizontal: Dp,
    val padVertical: Dp,
    val cabeceraApilada: Boolean,
    val filaApilada: Boolean,
    val versionApilada: Boolean,
    val dosColumnas: Boolean,
    val grillaAmplia: Boolean,
    val explorarGrilla: Boolean,
) {
    companion object {
        fun para(anchoVentana: Dp): DisenoVentana {
            val compacta = anchoVentana < 840.dp
            val anchoBarra = when {
                compacta -> 88.dp
                anchoVentana >= 1480.dp -> 244.dp
                else -> 220.dp
            }
            val disponible = (anchoVentana - anchoBarra - 1.dp).coerceAtLeast(312.dp)
            val padH = when {
                disponible < 680.dp -> 16.dp
                disponible < 1200.dp -> 28.dp
                else -> 36.dp
            }
            val padV = if (disponible < 680.dp) 18.dp else 28.dp
            val contenido = (disponible - padH * 2).coerceAtLeast(280.dp)
            return DisenoVentana(
                barraCompacta = compacta,
                anchoBarra = anchoBarra,
                padHorizontal = padH,
                padVertical = padV,
                cabeceraApilada = contenido < 660.dp,
                filaApilada = contenido < 640.dp,
                versionApilada = contenido < 700.dp,
                dosColumnas = contenido >= 760.dp,
                grillaAmplia = contenido >= 1120.dp,
                explorarGrilla = contenido >= 1240.dp,
            )
        }
    }
}

val LocalDisenoVentana = compositionLocalOf { DisenoVentana.para(1240.dp) }

/** Etiqueta chica de estado ("Activa", "Local", "AI 1.1.2"). */
@Composable
fun Etiqueta(texto: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, relleno: Boolean = false) {
    val forma = RoundedCornerShape(50)
    Box(
        Modifier
            .then(if (relleno) Modifier.background(color.copy(alpha = 0.18f), forma) else Modifier)
            .border(1.dp, color.copy(alpha = 0.55f), forma)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(texto, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Punto(color: Color) {
    Box(Modifier.size(8.dp).background(color, CircleShape))
}

/** Bloque con borde suave, la unidad visual de las pantallas. */
@Composable
fun Tarjeta(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = contenido)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TituloPantalla(
    titulo: String,
    subtitulo: String? = null,
    acciones: (@Composable FlowRowScope.() -> Unit)? = null,
) {
    if (LocalDisenoVentana.current.cabeceraApilada) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth()) {
                Text(titulo, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                if (subtitulo != null) {
                    Spacer(Modifier.size(2.dp))
                    Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (acciones != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    content = acciones,
                )
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                if (subtitulo != null) {
                    Spacer(Modifier.size(2.dp))
                    Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (acciones != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    content = acciones,
                )
            }
        }
    }
}

/**
 * Dos paneles lado a lado cuando hay lugar, o uno arriba del otro en ventanas
 * angostas. Ambos llenan el ancho completo disponible.
 */
@Composable
fun DosColumnasAdaptativas(
    enDosColumnas: Boolean = LocalDisenoVentana.current.dosColumnas,
    pesoIzquierda: Float = 1f,
    pesoDerecha: Float = 1f,
    espacio: Dp = 18.dp,
    izquierda: @Composable (Modifier) -> Unit,
    derecha: @Composable (Modifier) -> Unit,
) {
    if (enDosColumnas) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(espacio)) {
            izquierda(Modifier.weight(pesoIzquierda))
            derecha(Modifier.weight(pesoDerecha))
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(espacio)) {
            izquierda(Modifier.fillMaxWidth())
            derecha(Modifier.fillMaxWidth())
        }
    }
}

/**
 * Contenido principal + acciones a la derecha cuando hay lugar, o apilados en
 * ventanas angostas para no aplastar el texto ni cortar botones.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilaAdaptativa(
    apilada: Boolean = LocalDisenoVentana.current.filaApilada,
    espacio: Dp = 12.dp,
    principal: @Composable () -> Unit,
    acciones: @Composable FlowRowScope.() -> Unit,
) {
    if (!apilada) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(espacio),
        ) {
            Box(Modifier.weight(1f)) { principal() }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                content = acciones,
            )
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(espacio)) {
            principal()
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                content = acciones,
            )
        }
    }
}

/**
 * Distribuye elementos en 2 columnas en pantallas amplias y en 1 columna en
 * pantallas medianas o angostas.
 */
@Composable
fun <T> GrillaAdaptativa(
    items: List<T>,
    dosColumnas: Boolean = LocalDisenoVentana.current.grillaAmplia,
    espacio: Dp = 18.dp,
    celda: @Composable (T, Modifier) -> Unit,
) {
    if (!dosColumnas || items.size <= 1) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(espacio)) {
            for (item in items) celda(item, Modifier.fillMaxWidth())
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(espacio)) {
            for (fila in items.chunked(2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(espacio)) {
                    celda(fila[0], Modifier.weight(1f))
                    if (fila.size > 1) celda(fila[1], Modifier.weight(1f))
                    else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun TituloBloque(texto: String, icono: ImageVector? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icono != null) {
            Icon(icono, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
        }
        Text(texto, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun TextoSecundario(texto: String, modifier: Modifier = Modifier) {
    Text(texto, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Pantalla vacia con un mensaje y una accion opcional. */
@Composable
fun Vacio(icono: ImageVector, titulo: String, texto: String, accion: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icono, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(
            texto,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (accion != null) {
            Spacer(Modifier.size(4.dp))
            accion()
        }
    }
}

private val LOCALE_ES: Locale = Locale.forLanguageTag("es")
private val FORMATO_FECHA_CORTA: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", LOCALE_ES).withZone(ZoneId.systemDefault())
private val FORMATO_FECHA_DIA: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", LOCALE_ES)

fun fechaCorta(instante: Instant): String = FORMATO_FECHA_CORTA.format(instante)

fun fechaIso(texto: String): String =
    runCatching { fechaCorta(Instant.parse(texto)) }.getOrDefault(texto)

/** "2026-12-12" -> "12 dic 2026". Si no es una fecha, la deja como esta. */
fun fechaDia(texto: String): String =
    runCatching { FORMATO_FECHA_DIA.format(LocalDate.parse(texto)) }.getOrDefault(texto)
