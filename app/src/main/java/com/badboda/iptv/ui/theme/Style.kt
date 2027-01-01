package com.badboda.iptv.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The look of the two themes.
 * Dark ("Afterglow"): violet glow behind everything, glass cards with a thin light edge.
 * Light (neumorphic): soft lavender-white page, cards lifted by a light and a dark shadow.
 */
@Immutable
data class AppStyle(
    val dark: Boolean,
    val base: Color,
    val glowA: Color,
    val glowB: Color,
    val card: Color,
    val cardEdgeTop: Color,
    val cardEdgeBottom: Color,
    val shadowLight: Color,
    val shadowDark: Color,
    val accentStart: Color,
    val accentEnd: Color,
    val bar: Color,
) {
    val accent: Brush get() = Brush.linearGradient(listOf(accentStart, accentEnd))
}

val DarkStyle = AppStyle(
    dark = true,
    base = Color(0xFF0D0A19),
    glowA = Color(0xFF6B3FD6),
    glowB = Color(0xFF3C1F86),
    card = Color(0x14FFFFFF),
    cardEdgeTop = Color(0x33FFFFFF),
    cardEdgeBottom = Color(0x0AFFFFFF),
    shadowLight = Color.Transparent,
    shadowDark = Color(0x66000000),
    accentStart = Color(0xFFEDE6FF),
    accentEnd = Color(0xFFB59CFF),
    bar = Color(0xCC1A1530),
)

/** True black background, no glow (OLED pixels stay off); cards are a faint grey. */
val AmoledStyle = DarkStyle.copy(
    base = Color.Black,
    glowA = Color.Transparent,
    glowB = Color.Transparent,
    card = Color(0x10FFFFFF),
    cardEdgeTop = Color(0x22FFFFFF),
    cardEdgeBottom = Color(0x08FFFFFF),
    bar = Color(0xF0000000),
)

/** Dusk: deep wine page with a faint red glow; gold accent. */
val DuskStyle = DarkStyle.copy(
    base = Color(0xFF14080D),
    glowA = Color(0xFF5A2136),
    glowB = Color(0xFF2A0F19),
    card = Color(0x12FFFFFF),
    cardEdgeTop = Color(0x26F6D783),
    cardEdgeBottom = Color(0x08FFFFFF),
    accentStart = Color(0xFFF3D99A),
    accentEnd = Color(0xFFC99A45),
    bar = Color(0xF21E0C15),
)

val LightStyle = AppStyle(
    dark = false,
    base = Color(0xFFECEEF6),
    glowA = Color(0xFFDCD4FF),
    glowB = Color(0xFFE9F0FF),
    card = Color(0xFFF1F2F9),
    cardEdgeTop = Color(0xCCFFFFFF),
    cardEdgeBottom = Color(0x14000000),
    shadowLight = Color(0xFFFFFFFF),
    shadowDark = Color(0x33A3A9C7),
    accentStart = Color(0xFFB4A7FF),
    accentEnd = Color(0xFF8C7AF2),
    bar = Color(0xFFF1F2F9),
)

val LocalAppStyle = staticCompositionLocalOf { DarkStyle }

/** Full-screen page background: violet glow (dark) or soft lavender-white (light). */
@Composable
fun Modifier.appBackground(): Modifier {
    val s = LocalAppStyle.current
    // Light effects (TVs): one flat colour, nothing to recompute while scrolling.
    if (LocalLightEffects.current) return this.drawBehind { drawRect(s.base) }
    return this.drawWithCache {
        val w = size.width
        val h = size.height
        val a = Brush.radialGradient(
            listOf(s.glowA.copy(alpha = if (s.dark) 0.55f else 0.7f), Color.Transparent),
            center = Offset(w * 0.85f, h * 0.05f),
            radius = maxOf(w, h) * 0.6f,
        )
        val b = Brush.radialGradient(
            listOf(s.glowB.copy(alpha = if (s.dark) 0.45f else 0.8f), Color.Transparent),
            center = Offset(w * 0.05f, h * 0.55f),
            radius = maxOf(w, h) * 0.55f,
        )
        onDrawBehind {
            drawRect(s.base)
            drawRect(a)
            drawRect(b)
        }
    }
}

/**
 * Grows the drawing only (not the layout): lists and grids keep seeing the card's real size,
 * so moving the focus doesn't make them scroll a little on every animation frame (the "shake").
 */
fun Modifier.focusScale(scale: () -> Float): Modifier =
    this.drawWithContent {
        // Read while drawing: the animation only redraws, it doesn't recompose.
        val k = scale()
        if (k == 1f) {
            drawContent()
        } else {
            drawContext.transform.scale(k, k, center)
            drawContent()
        }
    }

/** True when shadows, glows and grow-on-focus animations are off (faster on TVs). */
val LocalLightEffects = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Two soft shadows (light up-left, dark down-right) — the neumorphic "lifted" look. */
fun Modifier.neuShadow(style: AppStyle, corner: Dp, distance: Dp = 6.dp, blur: Dp = 14.dp): Modifier =
    if (style.dark) this else this.drawBehind {
        val r = corner.toPx()
        val d = distance.toPx()
        val b = blur.toPx()
        drawIntoCanvas { canvas ->
            val paint = Paint().asFrameworkPaint().apply {
                isAntiAlias = true
                color = style.card.toArgb()
            }
            paint.setShadowLayer(b, d, d, style.shadowDark.toArgb())
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, paint)
            paint.setShadowLayer(b, -d, -d, style.shadowLight.toArgb())
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, paint)
        }
    }

/** A card: glass with a thin light edge (dark) or neumorphic (light). */
@Composable
fun Modifier.softCard(shape: Shape, corner: Dp, fill: Color? = null): Modifier {
    val s = LocalAppStyle.current
    if (LocalLightEffects.current) {
        // Flat card, no shadow or gradient edge.
        return this.clip(shape).background(fill ?: s.card)
    }
    return this
        .neuShadow(s, corner)
        .clip(shape)
        .background(fill ?: s.card)
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(s.cardEdgeTop, s.cardEdgeBottom)),
            shape = shape,
        )
}

/**
 * A settings card that lights up while the remote focus is on anything inside it:
 * purple tint and a thick purple border, so it's clear which setting you're on.
 */
@androidx.compose.runtime.Composable
fun Modifier.settingsCard(): Modifier {
    var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    val accent = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val base = LocalAppStyle.current.card
    return this
        .onFocusChanged { focused = it.hasFocus }
        .softCard(shape, 18.dp, fill = if (focused) accent.copy(alpha = 0.16f).compositeOver(base) else null)
        .then(
            if (focused) Modifier.border(3.dp, accent, shape) else Modifier,
        )
}

/**
 * A clear remote-control focus for small controls (chips, buttons): a white ring, an accent
 * tint and a slight grow while focused. Harmless on touch screens (nothing is focused there).
 */
@androidx.compose.runtime.Composable
fun Modifier.tvFocusRing(
    shape: androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
): Modifier {
    var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val light = LocalLightEffects.current
    val dusk = LocalDusk.current // the gold buttons fill themselves, so only the ring is needed
    val ring = if (dusk) androidx.compose.foundation.shape.CircleShape else shape // Dusk buttons and chips are pills
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (focused && !light) 1.06f else 1f,
        label = "focusRing",
    )
    return this
        .onFocusChanged { focused = it.hasFocus }
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .then(
            if (focused) {
                Modifier
                    .background(if (dusk) Color.Transparent else Color(0xFF7A55F5).copy(alpha = 0.45f), ring)
                    .border(3.dp, Color.White, ring)
            } else {
                Modifier
            },
        )
}
