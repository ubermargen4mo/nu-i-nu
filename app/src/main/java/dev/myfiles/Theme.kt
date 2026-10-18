package dev.myfiles

import android.graphics.Bitmap
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.graphics.ColorUtils
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Запасная палитра для Android 11 и ниже (там нет системных динамических цветов). */
private val FallbackDark = darkColorScheme(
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

/**
 * Округлый плотный шрифт Nunito (лицензия OFL). Веса сдвинуты на ступень вверх: обычный текст
 * рисуется как Medium, «средний» как SemiBold и так далее, поэтому всё выглядит плотнее.
 */
private val Rounded = FontFamily(
    Font(R.font.nunito_medium, FontWeight.Normal),
    Font(R.font.nunito_semibold, FontWeight.Medium),
    Font(R.font.nunito_bold, FontWeight.SemiBold),
    Font(R.font.nunito_extrabold, FontWeight.Bold),
)

private val RoundedTypography: Typography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = Rounded, fontWeight = FontWeight.Bold),
        displayMedium = t.displayMedium.copy(fontFamily = Rounded, fontWeight = FontWeight.Bold),
        displaySmall = t.displaySmall.copy(fontFamily = Rounded, fontWeight = FontWeight.Bold),
        headlineLarge = t.headlineLarge.copy(fontFamily = Rounded, fontWeight = FontWeight.SemiBold),
        headlineMedium = t.headlineMedium.copy(fontFamily = Rounded, fontWeight = FontWeight.SemiBold),
        headlineSmall = t.headlineSmall.copy(fontFamily = Rounded, fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontFamily = Rounded, fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontFamily = Rounded, fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.copy(fontFamily = Rounded, fontWeight = FontWeight.SemiBold),
        bodyLarge = t.bodyLarge.copy(fontFamily = Rounded),
        bodyMedium = t.bodyMedium.copy(fontFamily = Rounded),
        bodySmall = t.bodySmall.copy(fontFamily = Rounded),
        labelLarge = t.labelLarge.copy(fontFamily = Rounded, fontWeight = FontWeight.SemiBold),
        labelMedium = t.labelMedium.copy(fontFamily = Rounded, fontWeight = FontWeight.SemiBold),
        labelSmall = t.labelSmall.copy(fontFamily = Rounded, fontWeight = FontWeight.SemiBold),
    )
}

/**
 * Только тёмная тема. Акцентные цвета берутся из системы (Material You, Android 12+).
 * Параметр [darkTheme] оставлен для совместимости вызовов и игнорируется.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FilesTheme(@Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = if (Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(ctx) else FallbackDark
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        typography = RoundedTypography,
        content = content,
    )
}

/** Прозрачные системные панели со светлыми значками (фон везде тёмный). */
fun ComponentActivity.edgeToEdgeDark() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
}

// ---------- Палитра по обложке (для плеера) ----------

/** Оттенок и «цветность» (0 — серая обложка, 1 — яркая) по картинке. */
class CoverSeed(val hue: Float, val chroma: Float)

fun coverSeed(cover: ImageBitmap): CoverSeed {
    val small = Bitmap.createScaledBitmap(cover.asAndroidBitmap(), 24, 24, true)
    val hsv = FloatArray(3)
    var x = 0.0
    var y = 0.0
    var weight = 0.0
    var satSum = 0.0
    for (py in 0 until small.height) for (px in 0 until small.width) {
        val c = small.getPixel(px, py)
        if (android.graphics.Color.alpha(c) < 128) continue
        android.graphics.Color.colorToHSV(c, hsv)
        val w = (hsv[1] * hsv[2]).toDouble()
        val rad = Math.toRadians(hsv[0].toDouble())
        x += cos(rad) * w
        y += sin(rad) * w
        weight += w
        satSum += hsv[1] * w
    }
    if (small !== cover.asAndroidBitmap()) small.recycle()
    if (weight < 0.5) return CoverSeed(0f, 0f)
    val hue = ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    val sat = (satSum / weight).toFloat()
    return CoverSeed(hue, (sat / 0.35f).coerceIn(0f, 1f))
}

fun darkSchemeFrom(seed: CoverSeed): ColorScheme {
    val hue = seed.hue
    val k = seed.chroma
    fun tone(h: Float, s: Float, t: Int): Color = Color(
        ColorUtils.HSLToColor(floatArrayOf(((h % 360f) + 360f) % 360f, (s * k).coerceIn(0f, 1f), t / 100f))
    )
    fun p(t: Int) = tone(hue, 0.88f, t)
    fun s(t: Int) = tone(hue, 0.22f, t)
    fun r(t: Int) = tone(hue + 60f, 0.5f, t)
    fun n(t: Int) = tone(hue, 0.08f, t)
    fun nv(t: Int) = tone(hue, 0.10f, t)
    return darkColorScheme(
        primary = p(80), onPrimary = p(20), primaryContainer = p(30), onPrimaryContainer = p(90),
        inversePrimary = p(40),
        secondary = s(80), onSecondary = s(20), secondaryContainer = s(30), onSecondaryContainer = s(90),
        tertiary = r(80), onTertiary = r(20), tertiaryContainer = r(30), onTertiaryContainer = r(90),
        background = n(6), onBackground = n(90),
        surface = n(6), onSurface = n(90), surfaceVariant = nv(30), onSurfaceVariant = nv(80),
        surfaceTint = p(80),
        inverseSurface = n(90), inverseOnSurface = n(20),
        surfaceBright = n(24), surfaceDim = n(6),
        surfaceContainerLowest = n(4), surfaceContainerLow = n(10), surfaceContainer = n(12),
        surfaceContainerHigh = n(17), surfaceContainerHighest = n(22),
        outline = nv(60), outlineVariant = nv(30),
    )
}
