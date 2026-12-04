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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.badboda.iptv.R

val BadbodaColors = darkColorScheme(
    primary = Color(0xFFFF5A36),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A1E15),
    onPrimaryContainer = Color(0xFFFFDAD0),
    secondary = Color(0xFFFFB547),
    onSecondary = Color(0xFF1F1500),
    background = Color(0xFF1B1819),
    onBackground = Color(0xFFF3EEEC),
    surface = Color(0xFF242021),
    onSurface = Color(0xFFF3EEEC),
    surfaceVariant = Color(0xFF2E292A),
    onSurfaceVariant = Color(0xFFA9A1A0),
    outline = Color(0xFF3F3839),
    error = Color(0xFFFF6B6B),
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
fun BadbodaTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val typography = remember { appTypography(AppFonts.get(context)) }
    MaterialTheme(colorScheme = BadbodaColors, typography = typography) {
        // Without a Surface the default text/icon color is black, which is unreadable on the dark
        // background. Make light text the default everywhere.
        CompositionLocalProvider(
            LocalContentColor provides BadbodaColors.onBackground,
            LocalTextStyle provides typography.bodyMedium,
            content = content,
        )
    }
}
