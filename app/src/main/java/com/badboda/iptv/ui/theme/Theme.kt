package com.badboda.iptv.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.FontStyle
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.badboda.iptv.R

/** Dark: "Afterglow" — deep violet night with lavender accents and glass cards. */
val DarkColors = darkColorScheme(
    primary = Color(0xFFC3B2FF),
    onPrimary = Color(0xFF1B1340),
    primaryContainer = Color(0xFF3A2C78),
    onPrimaryContainer = Color(0xFFE9E2FF),
    secondary = Color(0xFFE2A9FF),
    onSecondary = Color(0xFF2A0F3A),
    secondaryContainer = Color(0xFFDCD0FF),
    onSecondaryContainer = Color(0xFF1E1640),
    background = Color(0xFF0D0A19),
    onBackground = Color(0xFFF2EEFF),
    surface = Color(0xFF1B1630),
    onSurface = Color(0xFFF2EEFF),
    surfaceVariant = Color(0xFF2A2342),
    onSurfaceVariant = Color(0xFFA9A1C8),
    surfaceContainer = Color(0xFF1E1835),
    surfaceContainerHigh = Color(0xFF241D3E),
    surfaceContainerHighest = Color(0xFF2A2347),
    outline = Color(0x2EFFFFFF),
    outlineVariant = Color(0x1FFFFFFF),
    error = Color(0xFFFF8A9A),
)

/** AMOLED: true black (pixels off), so it saves power on OLED screens. */
val AmoledColors = DarkColors.copy(
    background = Color.Black,
    surface = Color(0xFF0B0B0F),
    surfaceVariant = Color(0xFF16161C),
    surfaceContainer = Color(0xFF0B0B0F),
    surfaceContainerHigh = Color(0xFF111116),
    surfaceContainerHighest = Color(0xFF17171D),
    surfaceContainerLow = Color(0xFF060608),
    surfaceContainerLowest = Color.Black,
)

/** Dusk: deep wine night with gold (film-poster look on phones, gold glass buttons). */
val DuskColors = darkColorScheme(
    primary = Color(0xFFE2B454),
    onPrimary = Color(0xFF2A1700),
    primaryContainer = Color(0xFF5A3A14),
    onPrimaryContainer = Color(0xFFFFE8B8),
    secondary = Color(0xFFF1D28A),
    onSecondary = Color(0xFF2A1700),
    secondaryContainer = Color(0xFF3A1826),
    onSecondaryContainer = Color(0xFFF6D783),
    background = Color(0xFF14080D),
    onBackground = Color(0xFFF5EDE4),
    surface = Color(0xFF1E0E16),
    onSurface = Color(0xFFF5EDE4),
    surfaceVariant = Color(0xFF2E1620),
    onSurfaceVariant = Color(0xFFC4A9B0),
    surfaceContainer = Color(0xFF1C0C14),
    surfaceContainerHigh = Color(0xFF24111A),
    surfaceContainerHighest = Color(0xFF2E1620),
    outline = Color(0x2EFFFFFF),
    outlineVariant = Color(0x1AFFFFFF),
    error = Color(0xFFFF8A80),
)

/** True while the Dusk theme is on: phone screens switch to full-bleed pictures and serif titles. */
val LocalDusk = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Serif for Dusk titles (the system serif; Arabic falls back to the system Arabic font). */
val DuskSerif: FontFamily = FontFamily.Serif

/** Light: soft neumorphic lavender-white, like the white reference screens. */
val LightColors = lightColorScheme(
    primary = Color(0xFF8C7AF2),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4DEFF),
    onPrimaryContainer = Color(0xFF2B1F6B),
    secondary = Color(0xFFA46CF0),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF8C7AF2),
    onSecondaryContainer = Color.White,
    background = Color(0xFFECEEF6),
    onBackground = Color(0xFF1E2036),
    surface = Color(0xFFF1F2F9),
    onSurface = Color(0xFF1E2036),
    surfaceVariant = Color(0xFFE3E5F0),
    onSurfaceVariant = Color(0xFF777B95),
    surfaceContainer = Color(0xFFF1F2F9),
    surfaceContainerHigh = Color(0xFFF3F4FA),
    surfaceContainerHighest = Color(0xFFF6F7FC),
    outline = Color(0xFFD3D6E6),
    outlineVariant = Color(0xFFE0E2EE),
    error = Color(0xFFE5484D),
)

/**
 * App fonts: Ubuntu for Latin text, Noto Kufi Arabic for Arabic.
 * On Android 10+ both are chained in one typeface, so mixed text such as
 * "MBC مصر HD" gets Ubuntu for the Latin letters and Kufi for the Arabic.
 * Older versions use Noto Kufi Arabic for everything (it also has Latin glyphs).
 */
class AppFonts(val regular: FontFamily, val medium: FontFamily, val bold: FontFamily) {
    companion object {
        @Volatile
        private var cached: AppFonts? = null

        fun get(context: Context): AppFonts =
            cached ?: synchronized(this) {
                cached ?: build(context.applicationContext).also { cached = it }
            }

        private fun build(context: Context): AppFonts {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { return buildWithFallback(context) }
            }
            return AppFonts(
                regular = FontFamily(Font(R.font.noto_kufi_arabic_regular, FontWeight.Normal)),
                medium = FontFamily(Font(R.font.noto_kufi_arabic_medium, FontWeight.Medium)),
                bold = FontFamily(Font(R.font.noto_kufi_arabic_bold, FontWeight.Bold)),
            )
        }

        @RequiresApi(Build.VERSION_CODES.Q)
        private fun buildWithFallback(context: Context): AppFonts {
            val res = context.resources
            fun font(resId: Int, weight: Int) =
                android.graphics.fonts.Font.Builder(res, resId).setWeight(weight).build()

            fun family(vararg fonts: Pair<Int, Int>): android.graphics.fonts.FontFamily {
                val builder = android.graphics.fonts.FontFamily.Builder(font(fonts[0].first, fonts[0].second))
                for (i in 1 until fonts.size) builder.addFont(font(fonts[i].first, fonts[i].second))
                return builder.build()
            }

            val ubuntu = family(
                R.font.ubuntu_regular to 400,
                R.font.ubuntu_medium to 500,
                R.font.ubuntu_bold to 700,
            )
            val kufi = family(
                R.font.noto_kufi_arabic_regular to 400,
                R.font.noto_kufi_arabic_medium to 500,
                R.font.noto_kufi_arabic_bold to 700,
            )

            fun typeface(weight: Int): FontFamily {
                val tf = Typeface.CustomFallbackBuilder(ubuntu)
                    .addCustomFallback(kufi)
                    .setSystemFallback("sans-serif")
                    .setStyle(FontStyle(weight, FontStyle.FONT_SLANT_UPRIGHT))
                    .build()
                return FontFamily(androidx.compose.ui.text.font.Typeface(tf))
            }

            return AppFonts(typeface(400), typeface(500), typeface(700))
        }
    }
}

private fun appTypography(f: AppFonts): Typography {
    val d = Typography()
    val r = FontWeight.Normal
    val m = FontWeight.Medium
    val b = FontWeight.Bold
    return Typography(
        displayLarge = d.displayLarge.copy(fontFamily = f.bold, fontWeight = b),
        displayMedium = d.displayMedium.copy(fontFamily = f.bold, fontWeight = b),
        displaySmall = d.displaySmall.copy(fontFamily = f.bold, fontWeight = b),
        headlineLarge = d.headlineLarge.copy(fontFamily = f.bold, fontWeight = b),
        headlineMedium = d.headlineMedium.copy(fontFamily = f.bold, fontWeight = b),
        headlineSmall = d.headlineSmall.copy(fontFamily = f.bold, fontWeight = b),
        titleLarge = d.titleLarge.copy(fontFamily = f.bold, fontWeight = b),
        titleMedium = d.titleMedium.copy(fontFamily = f.medium, fontWeight = m),
        titleSmall = d.titleSmall.copy(fontFamily = f.medium, fontWeight = m),
        bodyLarge = d.bodyLarge.copy(fontFamily = f.regular, fontWeight = r),
        bodyMedium = d.bodyMedium.copy(fontFamily = f.regular, fontWeight = r),
        bodySmall = d.bodySmall.copy(fontFamily = f.regular, fontWeight = r),
        labelLarge = d.labelLarge.copy(fontFamily = f.medium, fontWeight = m),
        labelMedium = d.labelMedium.copy(fontFamily = f.medium, fontWeight = m),
        labelSmall = d.labelSmall.copy(fontFamily = f.medium, fontWeight = m),
    )
}

@Composable
fun BadbodaTheme(
    dark: Boolean = isSystemInDarkTheme(),
    amoled: Boolean = false,
    dusk: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val typography = remember(dusk) {
        val t = appTypography(AppFonts.get(context))
        // Dusk: big titles in a serif, like a film poster.
        if (!dusk) t else t.copy(
            displayLarge = t.displayLarge.copy(fontFamily = DuskSerif, fontWeight = FontWeight.Normal),
            displayMedium = t.displayMedium.copy(fontFamily = DuskSerif, fontWeight = FontWeight.Normal),
            displaySmall = t.displaySmall.copy(fontFamily = DuskSerif, fontWeight = FontWeight.Normal),
            headlineLarge = t.headlineLarge.copy(fontFamily = DuskSerif, fontWeight = FontWeight.Normal),
            headlineMedium = t.headlineMedium.copy(fontFamily = DuskSerif, fontWeight = FontWeight.Normal),
            headlineSmall = t.headlineSmall.copy(fontFamily = DuskSerif, fontWeight = FontWeight.Normal),
        )
    }
    val black = dark && amoled
    val colors = if (dusk) DuskColors else if (black) AmoledColors else if (dark) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, typography = typography) {
        // No Surface at the root, so set the default text / icon colour here.
        CompositionLocalProvider(
            LocalAppStyle provides if (dusk) DuskStyle else if (black) AmoledStyle else if (dark) DarkStyle else LightStyle,
            LocalDusk provides dusk,
            LocalContentColor provides colors.onBackground,
            LocalTextStyle provides typography.bodyMedium,
            content = content,
        )
    }
}
