package com.multiapp.ui

import android.app.Activity
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import com.multiapp.data.ColorMath
import com.multiapp.data.Look
import com.multiapp.data.Store

private val Light = lightColorScheme(
    primary = Color(0xFF3755C3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF001356),
    secondaryContainer = Color(0xFFDDE1FF),
    onSecondaryContainer = Color(0xFF001356),
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1A1B21),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1A1B21),
    onSurfaceVariant = Color(0xFF45464F),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F3FB),
    surfaceContainer = Color(0xFFEFF0FA),
    surfaceContainerHigh = Color(0xFFE9E9F3),
    surfaceContainerHighest = Color(0xFFE3E3ED),
    outline = Color(0xFF757780),
    outlineVariant = Color(0xFFC5C6D0),
    error = Color(0xFFBA1A1A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB8C4FF),
    onPrimary = Color(0xFF0A2A86),
    primaryContainer = Color(0xFF1E3DAA),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondaryContainer = Color(0xFF2C3A75),
    onSecondaryContainer = Color(0xFFDDE1FF),
    background = Color(0xFF121318),
    onBackground = Color(0xFFE3E2E9),
    surface = Color(0xFF121318),
    onSurface = Color(0xFFE3E2E9),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceContainerLowest = Color(0xFF1B1C22),
    surfaceContainerLow = Color(0xFF1E1F25),
    surfaceContainer = Color(0xFF222329),
    surfaceContainerHigh = Color(0xFF2D2E34),
    surfaceContainerHighest = Color(0xFF38393F),
    outline = Color(0xFF8F909A),
    outlineVariant = Color(0xFF45464F),
    error = Color(0xFFFFB4AB),
)

/** Accent colours to pick in Settings › Aussehen (index 0 = the original blue). */
val Accents = listOf(
    "Blau" to Color(0xFF3755C3), "Türkis" to Color(0xFF00838F), "Grün" to Color(0xFF2E7D32), "Gelb" to Color(0xFFB08A00),
    "Orange" to Color(0xFFE65100), "Rot" to Color(0xFFC62828), "Pink" to Color(0xFFC2185B), "Lila" to Color(0xFF6A3FB5),
)

private fun hsl(c: Color): FloatArray { val o = FloatArray(3); ColorUtils.colorToHSL(c.toArgb(), o); return o }
private fun tone(c: Color, l: Float, satMul: Float = 1f): Color {
    val h = hsl(c); h[2] = l; h[1] = (h[1] * satMul).coerceIn(0f, 1f); return Color(ColorUtils.HSLToColor(h))
}

/**
 * Light/dark schemes tinted by [seed]; the neutral surfaces get a faint hint of the accent.
 * The accent is made deeper (light) or its text darker (dark) until text on buttons reaches 4.5 : 1.
 */
private fun schemeFor(seed: Color, dark: Boolean, black: Boolean): ColorScheme {
    if (!dark) return Light.copy(
        primary = Color(ColorMath.readableTone(seed.toArgb(), .45f, Color.White.toArgb())), onPrimary = Color.White,
        primaryContainer = tone(seed, .91f), onPrimaryContainer = tone(seed, .12f),
        secondaryContainer = tone(seed, .91f, .6f), onSecondaryContainer = tone(seed, .12f),
        background = tone(seed, .985f, .5f), surface = tone(seed, .985f, .5f),
        surfaceContainerLow = tone(seed, .965f, .35f), surfaceContainer = tone(seed, .95f, .35f),
        surfaceContainerHigh = tone(seed, .93f, .3f), surfaceContainerHighest = tone(seed, .91f, .3f),
    )
    val darkPrimary = tone(seed, .82f)
    val base = Dark.copy(
        primary = darkPrimary, onPrimary = Color(ColorMath.readableTone(seed.toArgb(), .2f, darkPrimary.toArgb())),
        primaryContainer = tone(seed, .36f), onPrimaryContainer = tone(seed, .92f),
        secondaryContainer = tone(seed, .3f, .45f), onSecondaryContainer = tone(seed, .92f),
        background = tone(seed, .075f, .15f), surface = tone(seed, .075f, .15f),
        surfaceContainerLowest = tone(seed, .115f, .12f), surfaceContainerLow = tone(seed, .125f, .12f),
        surfaceContainer = tone(seed, .14f, .12f), surfaceContainerHigh = tone(seed, .19f, .1f),
        surfaceContainerHighest = tone(seed, .23f, .1f),
    )
    return if (!black) base else base.copy(
        background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color(0xFF0B0B0D),
        surfaceContainerLow = Color(0xFF111114), surfaceContainer = Color(0xFF16171A),
    )
}

/**
 * Colours for the home-screen widgets when they follow the app (Einstellungen › Widgets › App-Farben):
 * background, accent and button colour, by the same rules as the app's colour scheme.
 */
fun appWidgetColors(ctx: android.content.Context, dark: Boolean): IntArray {
    val s = Store.settings
    val l = Store.look
    val dyn = l.dynamic && Build.VERSION.SDK_INT >= 31
    if (!dyn && s.accent == 0 && l.colorStyle == 0) return if (dark)
        intArrayOf(if (s.black) 0xFF111114.toInt() else 0xFF1E1F25.toInt(), 0xFFB8C4FF.toInt(), 0xFF2C3A75.toInt())
    else intArrayOf(0xFFF4F3FB.toInt(), 0xFF3755C3.toInt(), 0xFFDDE1FF.toInt())
    val base = when {
        Build.VERSION.SDK_INT >= 31 && dyn -> ctx.getColor(android.R.color.system_accent1_500)
        s.accent == Accents.size -> s.customAccent
        else -> Accents.getOrElse(s.accent) { Accents[0] }.second.toArgb()
    }
    val seed = withSat(Color(base), StyleSat[l.colorStyle.coerceIn(0, 3)]).toArgb()
    return if (dark) intArrayOf(if (s.black) 0xFF111114.toInt() else ColorMath.tone(seed, .125f, .12f), ColorMath.tone(seed, .82f), ColorMath.tone(seed, .3f, .45f))
    else intArrayOf(ColorMath.tone(seed, .965f, .35f), ColorMath.readableTone(seed, .45f, Color.White.toArgb()), ColorMath.tone(seed, .91f))
}

/** Rounded shape that follows the corner setting (Einstellungen › Aussehen › Ecken). [dp] is the size at the default. */
fun rs(dp: Int) = RoundedCornerShape((dp * Store.look.corners / 20f).dp)

/** Saturation factor per colour style: Lebhaft, Pastell, Neutral, Mono. */
private val StyleSat = floatArrayOf(1f, .55f, .18f, 0f)

private fun withSat(c: Color, mul: Float): Color { val h = hsl(c); h[1] = (h[1] * mul).coerceIn(0f, 1f); return Color(ColorUtils.HSLToColor(h)) }

/** Whether the app is dark: Einstellungen › Hell/Dunkel, or the phone's setting for "System". */
@Composable
fun isAppDark(): Boolean = when (Store.settings.themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }

/** The look as it is set: accent (or wallpaper), colour style, dark tone, true black, see-through. */
@Composable
fun currentScheme(): ColorScheme {
    val s = Store.settings
    val l = Store.look
    val ctx = LocalContext.current
    val dark = isAppDark()
    val dyn = l.dynamic && Build.VERSION.SDK_INT >= 31
    val accent = if (s.accent == Accents.size) Color(s.customAccent) else Accents.getOrElse(s.accent) { Accents[0] }.second
    var scheme = when {
        dyn && l.colorStyle == 0 && l.bg == 0 -> {
            val d = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            if (dark && s.black) d.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color(0xFF0B0B0D)) else d
        }
        !dyn && s.accent == 0 && !s.black && l.colorStyle == 0 && l.bg == 0 -> if (dark) Dark else Light
        else -> {
            val seed = if (dyn) dynamicLightColorScheme(ctx).primary else accent
            schemeFor(withSat(seed, StyleSat[l.colorStyle.coerceIn(0, 3)]), dark, s.black)
        }
    }
    if (dark && l.bg != 0 && !s.black) {
        val bg = Color(l.bg)
        fun up(k: Float) = Color(ColorUtils.blendARGB(l.bg, 0xFFFFFFFF.toInt(), k))
        scheme = scheme.copy(background = bg, surface = bg, surfaceContainerLowest = up(.04f), surfaceContainerLow = up(.05f),
            surfaceContainer = up(.07f), surfaceContainerHigh = up(.11f), surfaceContainerHighest = up(.15f))
    }
    // the wallpaper's main colour, read once: used to keep text on see-through cards readable
    val wall = remember(l.seeThrough) {
        if (!l.seeThrough) null else runCatching {
            android.app.WallpaperManager.getInstance(ctx).getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb()
        }.getOrNull()
    }
    if (l.seeThrough) {
        val a = seeAlpha()
        var c = (a + .25f).coerceAtMost(.95f)
        // Contrast check (handling pick 13C): when the text would get too faint on a card over this wallpaper,
        // the card gets more solid until it reads at 4.5 : 1 or more
        if (wall != null) {
            val page = ColorUtils.blendARGB(wall, scheme.background.toArgb(), a)
            val card = scheme.surfaceContainerLowest.toArgb()
            val text = scheme.onSurface.toArgb()
            while (c < 1f && com.multiapp.data.ColorMath.contrast(ColorUtils.blendARGB(page, card, c), text) < 4.5) c = (c + .05f).coerceAtMost(1f)
        }
        // The page background is painted once, by MultiTheme; screens and bars on top of it stay clear,
        // so the % in Einstellungen is what you see
        scheme = scheme.copy(
            background = scheme.background.copy(alpha = 0f), surface = scheme.surface.copy(alpha = 0f),
            surfaceContainerLowest = scheme.surfaceContainerLowest.copy(alpha = c), surfaceContainerLow = scheme.surfaceContainerLow.copy(alpha = c),
        )
        // surfaceContainer and above stay solid: menus, dialogs and sheets must never let the app behind them show through
    }
    return scheme
}

/** How solid the page is with "Durchsichtig" on (1 − Wie viel durchscheint). */
private fun seeAlpha() = (1f - Store.look.seeAmount).coerceIn(1f - Look.SEE_MAX, .9f)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val Rund = FontFamily(
    Font(com.multiapp.R.font.nunito, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(com.multiapp.R.font.nunito, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(560))),
    Font(com.multiapp.R.font.nunito, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(650))),
    Font(com.multiapp.R.font.nunito, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(750))),
)

fun fontFamily(i: Int): FontFamily? = when (i) { 1 -> Rund; 2 -> FontFamily.Serif; 3 -> FontFamily.Monospace; else -> null }

private fun typography(fam: FontFamily?): Typography {
    val t = Typography()
    if (fam == null) return t
    fun TextStyle.f() = copy(fontFamily = fam)
    return Typography(
        displayLarge = t.displayLarge.f(), displayMedium = t.displayMedium.f(), displaySmall = t.displaySmall.f(),
        headlineLarge = t.headlineLarge.f(), headlineMedium = t.headlineMedium.f(), headlineSmall = t.headlineSmall.f(),
        titleLarge = t.titleLarge.f(), titleMedium = t.titleMedium.f(), titleSmall = t.titleSmall.f(),
        bodyLarge = t.bodyLarge.f(), bodyMedium = t.bodyMedium.f(), bodySmall = t.bodySmall.f(),
        labelLarge = t.labelLarge.f(), labelMedium = t.labelMedium.f(), labelSmall = t.labelSmall.f(),
    )
}

@Composable
fun MultiTheme(content: @Composable () -> Unit) {
    val l = Store.look
    val f = l.corners / 20f
    val shapes = Shapes(
        extraSmall = RoundedCornerShape((4 * f).dp), small = RoundedCornerShape((8 * f).dp), medium = RoundedCornerShape((12 * f).dp),
        large = RoundedCornerShape((16 * f).dp), extraLarge = RoundedCornerShape((28 * f).dp),
    )
    // Clock, battery and navigation icons follow the app's Hell/Dunkel choice, not the phone's
    val view = LocalView.current
    val dark = isAppDark()
    if (!view.isInEditMode) SideEffect {
        var c = view.context
        while (c is ContextWrapper && c !is Activity) c = c.baseContext
        (c as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        }
    }
    val d = LocalDensity.current
    // In-app Textgröße on top of the phone's font size, but together never above 2× (or the phone's own size if larger).
    // At 100 % the phone's density is kept as it is (with Android's own scaling for large text).
    val ts = l.textScale.coerceIn(.8f, 1.4f)
    val density = if (ts == 1f) d else Density(d.density, (d.fontScale * ts).coerceAtMost(maxOf(2f, d.fontScale)))
    CompositionLocalProvider(LocalDensity provides density) {
        val scheme = currentScheme()
        MaterialTheme(colorScheme = scheme, shapes = shapes, typography = typography(fontFamily(l.font))) {
            // "Durchsichtig": the one page layer over the wallpaper (the scheme's background itself is clear then)
            Box(Modifier.fillMaxSize().then(if (l.seeThrough) Modifier.background(scheme.background.copy(alpha = seeAlpha())) else Modifier)) {
                content()
            }
        }
    }
}

/** Note card colors (index 0 = default surface). */
val NoteColors = listOf(
    Color.Unspecified,
    Color(0xFFFFF7D6),
    Color(0xFFE3F0FF),
    Color(0xFFFDE7EF),
    Color(0xFFE6F4EA),
    Color(0xFFEFE6FF),
    Color(0xFFFFE8D6),
    Color(0xFFECEEF6),
)
