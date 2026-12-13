package funshi.hub.app.tema

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * Mismo criterio de colores que FunshiEngineAI: superficies neutras y el
 * acento solo en acciones y seleccion, con contraste comprobado.
 */
object TemaHub {
    const val ACENTO_POR_DEFECTO: Int = 0xFF6200EE.toInt()

    fun esquema(oscuro: Boolean, acento: Int): ColorScheme {
        val a = Color(acento)
        return if (oscuro) oscuro(a) else claro(a)
    }

    private fun oscuro(acento: Color): ColorScheme {
        val fondo = Color(0xFF1A1B1F)
        val barra = Color(0xFF131417)
        val texto = Color(0xFFE7E7EC)
        val primary = conContraste(acento, fondo, 4.5, haciaClaro = true)
        return darkColorScheme(
            primary = primary,
            onPrimary = textoSobre(primary),
            primaryContainer = acento.copy(alpha = 0.32f).compositeOver(fondo),
            onPrimaryContainer = texto,
            secondary = primary,
            onSecondary = textoSobre(primary),
            secondaryContainer = acento.copy(alpha = 0.28f).compositeOver(barra),
            onSecondaryContainer = Color.White,
            tertiary = primary,
            onTertiary = textoSobre(primary),
            background = fondo,
            onBackground = texto,
            surface = fondo,
            onSurface = texto,
            surfaceVariant = Color(0xFF26272D),
            onSurfaceVariant = Color(0xFFB4B5BE),
            surfaceTint = primary,
            surfaceContainerLowest = Color(0xFF0F1013),
            surfaceContainerLow = barra,
            surfaceContainer = Color(0xFF212227),
            surfaceContainerHigh = Color(0xFF292A30),
            surfaceContainerHighest = Color(0xFF32333A),
            outline = Color(0xFF5A5B64),
            outlineVariant = Color(0xFF34353C),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3B0A0A),
            errorContainer = Color(0xFF5C1D1D),
            onErrorContainer = Color(0xFFFFDAD6),
        )
    }

    private fun claro(acento: Color): ColorScheme {
        val fondo = Color.White
        val barra = Color(0xFFF3F3F6)
        val texto = Color(0xFF1B1B20)
        val primary = conContraste(acento, fondo, 4.5, haciaClaro = false)
        return lightColorScheme(
            primary = primary,
            onPrimary = textoSobre(primary),
            primaryContainer = acento.copy(alpha = 0.13f).compositeOver(fondo),
            onPrimaryContainer = texto,
            secondary = primary,
            onSecondary = textoSobre(primary),
            secondaryContainer = acento.copy(alpha = 0.16f).compositeOver(barra),
            onSecondaryContainer = texto,
            tertiary = primary,
            onTertiary = textoSobre(primary),
            background = fondo,
            onBackground = texto,
            surface = fondo,
            onSurface = texto,
            surfaceVariant = Color(0xFFEDEDF1),
            onSurfaceVariant = Color(0xFF50515A),
            surfaceTint = primary,
            surfaceContainerLowest = fondo,
            surfaceContainerLow = barra,
            surfaceContainer = Color(0xFFEEEEF2),
            surfaceContainerHigh = Color(0xFFE8E8ED),
            surfaceContainerHighest = Color(0xFFE2E2E8),
            outline = Color(0xFF8A8B94),
            outlineVariant = Color(0xFFDCDCE2),
            error = Color(0xFFB3261E),
            onError = Color.White,
            errorContainer = Color(0xFFFCE4E2),
            onErrorContainer = Color(0xFF410E0B),
        )
    }

    fun textoSobre(fondo: Color): Color =
        if (contraste(Color.White, fondo) >= contraste(Color(0xFF111114), fondo)) Color.White else Color(0xFF111114)

    fun contraste(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    fun conContraste(color: Color, fondo: Color, minimo: Double, haciaClaro: Boolean): Color {
        val destino = if (haciaClaro) Color.White else Color.Black
        var c = color.copy(alpha = 1f)
        var paso = 0
        while (contraste(c, fondo) < minimo && paso < 20) {
            paso++
            c = destino.copy(alpha = paso * 0.05f).compositeOver(color.copy(alpha = 1f))
        }
        return c
    }

    /** Colores de estado que no dependen del acento. */
    val bien = Color(0xFF4CAF7D)
    val aviso = Color(0xFFE0A33A)
}

@Composable
fun TemaHub(oscuro: Boolean = true, acento: Int = TemaHub.ACENTO_POR_DEFECTO, contenido: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TemaHub.esquema(oscuro, acento),
        shapes = Shapes(
            small = RoundedCornerShape(6.dp),
            medium = RoundedCornerShape(10.dp),
            large = RoundedCornerShape(14.dp),
        ),
        content = contenido,
    )
}
