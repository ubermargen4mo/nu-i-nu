package dev.myfiles

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5EEAD4),
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF134E4A),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF3B2A00),
    secondaryContainer = Color(0xFF4A3600),
    onSecondaryContainer = Color(0xFFFDE68A),
    background = Color(0xFF0F1417),
    onBackground = Color(0xFFE2E8EA),
    surface = Color(0xFF0F1417),
    onSurface = Color(0xFFE2E8EA),
    surfaceVariant = Color(0xFF1B2328),
    onSurfaceVariant = Color(0xFF9FB0B6),
    outline = Color(0xFF3A484E),
    surfaceContainer = Color(0xFF161D21),
    surfaceContainerHigh = Color(0xFF1B2328),
    surfaceContainerHighest = Color(0xFF222B30),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF042F2E),
    secondary = Color(0xFFB45309),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFDE68A),
    onSecondaryContainer = Color(0xFF3B2A00),
    background = Color(0xFFF6FAFA),
    onBackground = Color(0xFF111B1D),
    surface = Color(0xFFF6FAFA),
    onSurface = Color(0xFF111B1D),
    surfaceVariant = Color(0xFFE3ECEC),
    onSurfaceVariant = Color(0xFF4A5C60),
    outline = Color(0xFFB7C6C8),
    surfaceContainer = Color(0xFFEAF1F1),
    surfaceContainerHigh = Color(0xFFE3ECEC),
    surfaceContainerHighest = Color(0xFFDCE6E6),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun FilesTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = AppShapes,
        content = content,
    )
}
