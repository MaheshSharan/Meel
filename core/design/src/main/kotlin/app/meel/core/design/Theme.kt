package app.meel.core.design

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.meel.core.model.ThemeMode

/** Black, white and greys carry the app. Blue marks live things, green marks goals reached. */
private val Light = lightColorScheme(
    primary = Color.Black, onPrimary = Color.White,
    primaryContainer = Color.Black, onPrimaryContainer = Color.White,
    secondary = Color(0xFF1E7BF0), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFF4FE), onSecondaryContainer = Color(0xFF0B3A94),
    tertiary = Color(0xFF0E8345), onTertiary = Color.White,
    background = Color.White, onBackground = Color.Black,
    surface = Color.White, onSurface = Color.Black, onSurfaceVariant = Color(0xFF5E5E5E),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F6F6),
    surfaceContainer = Color(0xFFF3F3F3), surfaceContainerHigh = Color(0xFFE8E8E8), surfaceContainerHighest = Color(0xFFDDDDDD),
    outline = Color(0xFF868686), outlineVariant = Color(0xFFE8E8E8),
    error = Color(0xFFDE1135), onError = Color.White,
)

private val Dark = darkColorScheme(
    primary = Color.White, onPrimary = Color.Black,
    primaryContainer = Color.White, onPrimaryContainer = Color.Black,
    secondary = Color(0xFF3D94FF), onSecondary = Color.White,
    secondaryContainer = Color(0xFF14263D), onSecondaryContainer = Color(0xFFBBD9FF),
    tertiary = Color(0xFF3EC17A), onTertiary = Color.Black,
    background = Color(0xFF06080D), onBackground = Color.White,
    surface = Color(0xFF06080D), onSurface = Color.White, onSurfaceVariant = Color(0xFFA4AAB8),
    surfaceContainerLowest = Color(0xFF06080D), surfaceContainerLow = Color(0xFF0D1017),
    surfaceContainer = Color(0xFF121621), surfaceContainerHigh = Color(0xFF1D2230), surfaceContainerHighest = Color(0xFF2C3243),
    outline = Color(0xFF7F8697), outlineVariant = Color(0xFF222838),
    error = Color(0xFFFF6B7A), onError = Color.Black,
)

@OptIn(ExperimentalTextApi::class)
private val Mona = FontFamily(
    listOf(400, 500, 600, 700, 800).map { weight ->
        Font(
            R.font.mona_sans,
            FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(100f)),
        )
    },
)

private fun style(size: Int, line: Int, weight: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = Mona,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
)

private val Type = Typography(
    displayLarge = style(84, 84, 800, -0.035),
    displayMedium = style(52, 56, 800, -0.03),
    displaySmall = style(40, 44, 700, -0.025),
    headlineLarge = style(34, 40, 700, -0.02),
    headlineMedium = style(28, 34, 700, -0.02),
    headlineSmall = style(24, 30, 700, -0.015),
    titleLarge = style(20, 26, 700, -0.01),
    titleMedium = style(17, 24, 600),
    titleSmall = style(15, 20, 600),
    bodyLarge = style(17, 25, 400),
    bodyMedium = style(15, 22, 400),
    bodySmall = style(13, 18, 400),
    labelLarge = style(17, 22, 600),
    labelMedium = style(13, 16, 500),
    labelSmall = style(12, 14, 500),
)

private val Corners = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

val LocalIsDark = staticCompositionLocalOf { false }

private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}

    override fun equals(other: Any?) = other === this

    override fun hashCode() = 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeelTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val isDark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    CompositionLocalProvider(LocalIsDark provides isDark) {
        MaterialTheme(if (isDark) Dark else Light, Corners, Type) {
            // No grey wash under a finger. What can be pressed shrinks a little instead, see pressable.
            CompositionLocalProvider(LocalRippleConfiguration provides null, LocalIndication provides NoIndication, content = content)
        }
    }
}
