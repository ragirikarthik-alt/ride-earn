package com.rideearn.re.ui

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rideearn.re.App
import com.rideearn.re.R
import com.rideearn.re.data.MotionStyle
import com.rideearn.re.data.Settings
import com.rideearn.re.data.ThemeMode

val Black = Color(0xFF111111)

@Immutable
class Palette(
    val dark: Boolean, val accent: Color,
    val bg: Color, val card: Color, val field: Color, val line: Color, val ink: Color, val onInk: Color, val sub: Color,
    val bar: Color, val barInner: Color, val dots: Color, val groove: Color, val red: Color,
    val pink: Color, val onPink: Color, val mint: Color, val onMint: Color, val olive: Color, val onOlive: Color,
)

private fun day(accent: Color) = Palette(
    false, accent, Color(0xFFEFEFEF), Color.White, Color(0xFFEFEFEF), Color(0xFFDEDEDE), Black, Color.White, Color(0xFF626262),
    Black, Color(0xFF363636), Color(0xFFD2D2D2), Color.White, Color(0xFFDD4B35),
    Color(0xFFF9CFC7), Color(0xFFD0432E), Color(0xFFCDEBE5), Color(0xFF1F6B5C), Color(0xFFE6E7B4), Color(0xFF66660F),
)

private fun night(accent: Color) = Palette(
    true, accent, Color(0xFF0A0A0A), Color(0xFF171717), Color(0xFF242424), Color(0xFF2E2E2E), Color(0xFFF4F4F4), Black, Color(0xFFA6A6A6),
    Color(0xFF262626), Color(0xFF454545), Color(0xFF3A3A3A), Color(0xFF2A2A2A), Color(0xFFFF6B54),
    Color(0xFF45251F), Color(0xFFFFAD9E), Color(0xFF17352F), Color(0xFF8FDCCB), Color(0xFF38391A), Color(0xFFDDE08E),
)

/** Every animation takes its spring from here, so the Motion setting changes the whole app at once. */
@Immutable
class Motion(private val style: MotionStyle) {
    val on get() = style != MotionStyle.Off
    fun <T> spring(stiffness: Float = 380f): FiniteAnimationSpec<T> =
        if (on) spring(dampingRatio = style.damping, stiffness = stiffness * style.stiffness) else snap()
    /** For opacity and colour, where overshoot would flicker. */
    fun <T> flat(stiffness: Float = 380f): FiniteAnimationSpec<T> =
        if (on) spring(dampingRatio = 1f, stiffness = stiffness * style.stiffness) else snap()
}

private val LocalPalette = staticCompositionLocalOf { day(Color.Yellow) }
private val LocalMotion = staticCompositionLocalOf { Motion(MotionStyle.Smooth) }
/** Flips dark and light, revealing the new theme from the given point on screen. */
val LocalThemeFlip = staticCompositionLocalOf<(androidx.compose.ui.geometry.Offset) -> Unit> { {} }
val LocalHaptics = staticCompositionLocalOf { true }

val C: Palette @Composable get() = LocalPalette.current
val M: Motion @Composable get() = LocalMotion.current

private fun face(res: Int, weight: Int) = android.graphics.fonts.FontFamily.Builder(
    android.graphics.fonts.Font.Builder(App.instance.resources, res).setWeight(weight).setFontVariationSettings("'wght' $weight").build(),
).build()

/** Instrument Sans and JetBrains Mono have no ₹, and Samsung's stand-in is a thin one. Nunito's, at the same weight, fills in. */
private fun family(res: Int, weight: Int) = FontFamily(
    android.graphics.Typeface.CustomFallbackBuilder(face(res, weight)).addCustomFallback(face(R.font.nunito, minOf(weight + 100, 900)))
        .setStyle(android.graphics.fonts.FontStyle(weight, android.graphics.fonts.FontStyle.FONT_SLANT_UPRIGHT)).build(),
)

private val Sans = R.font.instrument_sans
private val Round = R.font.nunito
private val Mono = R.font.jetbrains_mono

object T {
    private fun s(f: Int, w: Int, size: Double, spacing: Double = 0.0) =
        TextStyle(fontFamily = family(f, w), fontWeight = FontWeight(w), fontSynthesis = FontSynthesis.None, fontSize = size.sp, letterSpacing = spacing.sp, fontFeatureSettings = "tnum")
    val screen = s(Round, 800, 29.0)
    val subtitle = s(Sans, 600, 15.5)
    val head = s(Sans, 600, 16.0)
    val strong = s(Sans, 600, 14.0)
    val body = s(Sans, 500, 14.0)
    val label = s(Sans, 500, 12.5)
    val huge = s(Sans, 700, 36.0, -0.5)
    val big = s(Sans, 700, 32.0, -0.5)
    val monoBig = s(Mono, 700, 20.0, -0.5)
    val monoMid = s(Mono, 700, 16.0)
    val mono = s(Mono, 500, 12.5, -0.3)
    val monoBold = s(Mono, 700, 12.0)
}

@Composable
fun AppTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Light -> false; ThemeMode.Dark -> true }
    val palette = remember(dark, settings.accent) { Color(settings.accent.argb).let { if (dark) night(it) else day(it) } }
    val motion = remember(settings.motion) { Motion(settings.motion) }
    // Only the Material pickers, dialogs and sheet read this scheme.
    val scheme = with(palette) {
        (if (dark) darkColorScheme() else lightColorScheme()).copy(
            primary = ink, onPrimary = onInk, primaryContainer = accent, onPrimaryContainer = Black,
            tertiaryContainer = accent, onTertiaryContainer = Black, secondaryContainer = accent, onSecondaryContainer = Black,
            surface = card, onSurface = ink, onSurfaceVariant = sub, surfaceContainerLow = card, surfaceContainer = card,
            surfaceContainerHigh = card, surfaceContainerHighest = field, background = bg, onBackground = ink, outline = line, outlineVariant = line,
        )
    }
    CompositionLocalProvider(LocalPalette provides palette, LocalMotion provides motion, LocalHaptics provides settings.haptics) {
        MaterialTheme(scheme, content = content)
    }
}
