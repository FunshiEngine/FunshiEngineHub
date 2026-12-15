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
 * Mismo criterio de colores que FunshiEngineAI: superficies con un tinte
 * violeta suave y el acento solo en acciones y seleccion, con contraste
 * comprobado. Sin verdes ni azules, para que todo acompañe al violeta.
 */
object TemaHub {
    const val ACENTO_POR_DEFECTO: Int = 0xFF6200EE.toInt()

    fun esquema(oscuro: Boolean, acento: Int): ColorScheme {
        val a = Color(acento)
        return if (oscuro) oscuro(a) else claro(a)
    }

    private fun oscuro(acento: Color): ColorScheme {
        val fondo = Color(0xFF1C1822)
        val barra = Color(0xFF141118)
        val texto = Color(0xFFEDE7F1)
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
            surfaceVariant = Color(0xFF2A2430),
            onSurfaceVariant = Color(0xFFBDB2C6),
            surfaceTint = primary,
            surfaceContainerLowest = Color(0xFF100D13),
            surfaceContainerLow = barra,
            surfaceContainer = Color(0xFF231E29),
            surfaceContainerHigh = Color(0xFF2C2632),
            surfaceContainerHighest = Color(0xFF363039),
            outline = Color(0xFF62586B),
            outlineVariant = Color(0xFF38313F),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3B0A0A),
            errorContainer = Color(0xFF5C1D1D),
            onErrorContainer = Color(0xFFFFDAD6),
        )
    }

    private fun claro(acento: Color): ColorScheme {
        val fondo = Color.White
        val barra = Color(0xFFF6F2F8)
        val texto = Color(0xFF1D1820)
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
            surfaceVariant = Color(0xFFF0EAF3),
            onSurfaceVariant = Color(0xFF564C5D),
            surfaceTint = primary,
            surfaceContainerLowest = fondo,
            surfaceContainerLow = barra,
            surfaceContainer = Color(0xFFF2ECF5),
            surfaceContainerHigh = Color(0xFFEDE6F0),
            surfaceContainerHighest = Color(0xFFE6DFEA),
            outline = Color(0xFF8E8494),
            outlineVariant = Color(0xFFDFD7E3),
            error = Color(0xFFB3261E),
            onError = Color.White,
            errorContainer = Color(0xFFFCE4E2),
            onErrorContainer = Color(0xFF410E0B),
        )
    }

    fun textoSobre(fondo: Color): Color =
        if (contraste(Color.White, fondo) >= contraste(Color(0xFF120E15), fondo)) Color.White else Color(0xFF120E15)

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

    /** Colores de estado que no dependen del acento: rosa para lo que está bien, ámbar para los avisos. */
    val bien = Color(0xFFF07CC8)
    val aviso = Color(0xFFE0A33A)
}

private val FormasHub = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
)

@Composable
fun TemaHub(oscuro: Boolean = true, acento: Int = TemaHub.ACENTO_POR_DEFECTO, contenido: @Composable () -> Unit) {
    val esquema = androidx.compose.runtime.remember(oscuro, acento) { TemaHub.esquema(oscuro, acento) }
    MaterialTheme(
        colorScheme = esquema,
        shapes = FormasHub,
        content = contenido,
    )
}
