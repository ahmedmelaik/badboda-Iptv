package com.badboda.iptv.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.badboda.iptv.R
import com.badboda.iptv.ui.theme.LocalLightEffects
import com.badboda.iptv.ui.theme.focusScale
import kotlin.math.cos
import kotlin.math.sin

/** Colours of a section poster: top → bottom of the gradient, and the art's accent. */
private data class Palette(val top: Color, val mid: Color, val bottom: Color, val accent: Color)

private val livePalette = Palette(Color(0xFF3FD6C8), Color(0xFF1C8FB0), Color(0xFF123A5C), Color(0xFFFF4D5E))
private val moviesPalette = Palette(Color(0xFFFFD27A), Color(0xFFF0973A), Color(0xFF7A3418), Color(0xFFFFF4D6))
private val seriesPalette = Palette(Color(0xFFF58AD8), Color(0xFFB64AC9), Color(0xFF3E1C6B), Color(0xFFFFE3F6))
private val favoritesPalette = Palette(Color(0xFFFFB199), Color(0xFFF2557A), Color(0xFF5B1838), Color(0xFFFFE08A))

/**
 * Tall picture card for a section on the TV home (Live TV, Movies, Series, Favorites): its own
 * drawn scene, the name and count over it. Focused: grows, golden frame and glow; the others dim.
 */
@Composable
internal fun SectionPoster(
    tab: Tab,
    count: Int,
    modifier: Modifier = Modifier,
    onTab: (Tab) -> Unit,
) {
    val palette = when (tab) {
        Tab.LIVE -> livePalette
        Tab.MOVIES -> moviesPalette
        Tab.SERIES -> seriesPalette
        else -> favoritesPalette
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val light = LocalLightEffects.current
    val grow by animateFloatAsState(if (focused) 1.07f else 1f, label = "poster")
    val shape = RoundedCornerShape(22.dp)
    val gold = Color(0xFFF7D58B)
    Box(
        modifier
            .height(250.dp)
            .zIndex(if (focused) 1f else 0f)
            .focusScale { if (light) 1f else grow }
            .graphicsLayer {
                shadowElevation = if (light || !focused) 0f else 28.dp.toPx()
                this.shape = shape
                ambientShadowColor = palette.mid
                spotShadowColor = palette.mid
            }
            .clip(shape)
            .drawWithCache {
                val bg = Brush.verticalGradient(listOf(palette.top, palette.mid, palette.bottom))
                onDrawBehind {
                    drawRect(bg)
                    when (tab) {
                        Tab.LIVE -> drawLiveArt(palette)
                        Tab.MOVIES -> drawMoviesArt(palette)
                        Tab.SERIES -> drawSeriesArt(palette)
                        else -> drawFavoritesArt(palette)
                    }
                    // Darker bottom so the name reads well.
                    drawRect(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.55f),
                        ),
                    )
                }
            }
            .border(
                if (focused) 4.dp else 1.dp,
                if (focused) gold else Color.White.copy(alpha = 0.18f),
                shape,
            )
            .clickable(interactionSource = interaction, indication = null) { onTab(tab) },
    ) {
        // Not focused: a little darker, so the focused one stands out.
        if (!focused) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.12f)))
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(26.dp).background(if (focused) gold else Color.White, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(tab.label),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
            Text(
                stringResource(R.string.items_count_fmt, count),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 14.dp, top = 2.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ scenes

/** Live TV: broadcast waves, a TV with a red LIVE badge, a city skyline. */
private fun DrawScope.drawLiveArt(p: Palette) {
    val w = size.width
    val h = size.height
    // Broadcast waves from the top right.
    val src = Offset(w * 0.82f, h * 0.12f)
    for (i in 1..5) {
        drawCircle(
            Color.White.copy(alpha = 0.22f - i * 0.03f),
            radius = w * 0.14f * i,
            center = src,
            style = Stroke(width = 3.dp.toPx()),
        )
    }
    drawCircle(Color.White.copy(alpha = 0.9f), radius = 5.dp.toPx(), center = src)
    // Skyline.
    val sky = Path().apply {
        moveTo(0f, h * 0.78f)
        val blocks = listOf(0.08f to 0.70f, 0.16f to 0.62f, 0.24f to 0.74f, 0.33f to 0.58f, 0.42f to 0.68f,
            0.52f to 0.55f, 0.60f to 0.66f, 0.70f to 0.60f, 0.80f to 0.72f, 0.90f to 0.64f, 1f to 0.70f)
        var x = 0f
        for ((nx, top) in blocks) {
            lineTo(x, h * top); lineTo(w * nx, h * top); x = w * nx
        }
        lineTo(w, h); lineTo(0f, h); close()
    }
    drawPath(sky, Color.Black.copy(alpha = 0.28f))
    // TV set.
    val tvW = w * 0.62f
    val tvH = tvW * 0.62f
    val tl = Offset((w - tvW) / 2f, h * 0.22f)
    // Antenna.
    drawLine(Color.White.copy(alpha = 0.85f), Offset(w / 2f, tl.y), Offset(w / 2f - tvW * 0.22f, tl.y - tvH * 0.32f), 3.dp.toPx(), StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.85f), Offset(w / 2f, tl.y), Offset(w / 2f + tvW * 0.18f, tl.y - tvH * 0.36f), 3.dp.toPx(), StrokeCap.Round)
    drawRoundRect(Color.White.copy(alpha = 0.95f), tl, Size(tvW, tvH), CornerRadius(14.dp.toPx()))
    val inset = 7.dp.toPx()
    drawRoundRect(
        Brush.linearGradient(listOf(p.mid, p.bottom), tl, tl + Offset(tvW, tvH)),
        tl + Offset(inset, inset),
        Size(tvW - inset * 2, tvH - inset * 2),
        CornerRadius(9.dp.toPx()),
    )
    // Play symbol on the screen.
    val c = tl + Offset(tvW / 2f, tvH / 2f)
    val r = tvH * 0.2f
    drawPath(
        Path().apply {
            moveTo(c.x - r * 0.6f, c.y - r); lineTo(c.x + r, c.y); lineTo(c.x - r * 0.6f, c.y + r); close()
        },
        Color.White.copy(alpha = 0.9f),
    )
    // LIVE badge.
    val badge = Size(tvW * 0.34f, tvH * 0.2f)
    val bt = tl + Offset(tvW - badge.width * 0.75f, -badge.height * 0.45f)
    drawRoundRect(p.accent, bt, badge, CornerRadius(badge.height / 2f))
    drawCircle(Color.White, radius = badge.height * 0.16f, center = bt + Offset(badge.height * 0.5f, badge.height / 2f))
    drawContext.canvas.nativeCanvas.drawText(
        "LIVE",
        bt.x + badge.height * 0.85f,
        bt.y + badge.height * 0.72f,
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = badge.height * 0.62f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            letterSpacing = 0.06f
        },
    )
    // Feet.
    drawLine(Color.White.copy(alpha = 0.9f), Offset(c.x - tvW * 0.2f, tl.y + tvH), Offset(c.x - tvW * 0.27f, tl.y + tvH + 12.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.9f), Offset(c.x + tvW * 0.2f, tl.y + tvH), Offset(c.x + tvW * 0.27f, tl.y + tvH + 12.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
}

/** Movies: a film reel, a clapperboard and a strip of film. */
private fun DrawScope.drawMoviesArt(p: Palette) {
    val w = size.width
    val h = size.height
    // Reel, half off the top right.
    val rc = Offset(w * 0.85f, h * 0.14f)
    val rr = w * 0.42f
    drawCircle(Color.White.copy(alpha = 0.16f), radius = rr, center = rc)
    drawCircle(Color.White.copy(alpha = 0.22f), radius = rr, center = rc, style = Stroke(4.dp.toPx()))
    for (i in 0 until 6) {
        val a = Math.toRadians(i * 60.0 + 15)
        drawCircle(
            p.mid.copy(alpha = 0.85f),
            radius = rr * 0.2f,
            center = rc + Offset((cos(a) * rr * 0.58f).toFloat(), (sin(a) * rr * 0.58f).toFloat()),
        )
    }
    drawCircle(Color.White.copy(alpha = 0.35f), radius = rr * 0.12f, center = rc)
    // Film strip across the bottom.
    rotate(-14f, pivot = Offset(w / 2f, h * 0.72f)) {
        val top = h * 0.64f
        val stripH = h * 0.15f
        drawRect(Color.Black.copy(alpha = 0.55f), Offset(-w * 0.2f, top), Size(w * 1.4f, stripH))
        val hole = stripH * 0.16f
        var x = -w * 0.2f + hole
        while (x < w * 1.2f) {
            drawRoundRect(Color.White.copy(alpha = 0.7f), Offset(x, top + hole * 0.6f), Size(hole, hole), CornerRadius(2f))
            drawRoundRect(Color.White.copy(alpha = 0.7f), Offset(x, top + stripH - hole * 1.6f), Size(hole, hole), CornerRadius(2f))
            x += hole * 2.2f
        }
        var fx = -w * 0.15f
        while (fx < w * 1.15f) {
            drawRect(p.top.copy(alpha = 0.35f), Offset(fx, top + stripH * 0.3f), Size(stripH * 0.62f, stripH * 0.4f))
            fx += stripH * 0.8f
        }
    }
    // Clapperboard.
    val bw = w * 0.5f
    val bh = bw * 0.62f
    val bl = Offset(w * 0.18f, h * 0.27f)
    drawRoundRect(Color(0xFF241A14), bl, Size(bw, bh), CornerRadius(8.dp.toPx()))
    drawRoundRect(Color.White.copy(alpha = 0.85f), bl + Offset(bw * 0.1f, bh * 0.42f), Size(bw * 0.8f, 3.dp.toPx()), CornerRadius(2f))
    drawRoundRect(Color.White.copy(alpha = 0.6f), bl + Offset(bw * 0.1f, bh * 0.62f), Size(bw * 0.55f, 3.dp.toPx()), CornerRadius(2f))
    val armH = bh * 0.24f
    rotate(-14f, pivot = bl) {
        drawRoundRect(Color(0xFF241A14), bl + Offset(0f, -armH + 2.dp.toPx()), Size(bw, armH), CornerRadius(5.dp.toPx()))
        var sx = bl.x + 6.dp.toPx()
        while (sx < bl.x + bw - 10.dp.toPx()) {
            drawPath(
                Path().apply {
                    moveTo(sx, bl.y + 2.dp.toPx()); lineTo(sx + armH * 0.55f, bl.y + 2.dp.toPx())
                    lineTo(sx + armH * 1.0f, bl.y - armH + 2.dp.toPx()); lineTo(sx + armH * 0.45f, bl.y - armH + 2.dp.toPx()); close()
                },
                p.accent,
            )
            sx += armH * 1.1f
        }
    }
    // Sparkles.
    for ((fx, fy, s) in listOf(Triple(0.12f, 0.16f, 5f), Triple(0.78f, 0.48f, 4f), Triple(0.62f, 0.22f, 3f))) {
        sparkle(Offset(w * fx, h * fy), s.dp.toPx(), Color.White.copy(alpha = 0.85f))
    }
}

/** Series: a stack of screens with episodes on them. */
private fun DrawScope.drawSeriesArt(p: Palette) {
    val w = size.width
    val h = size.height
    // Soft rings.
    drawCircle(Color.White.copy(alpha = 0.08f), radius = w * 0.65f, center = Offset(w * 0.1f, h * 0.1f))
    drawCircle(Color.White.copy(alpha = 0.06f), radius = w * 0.4f, center = Offset(w * 0.95f, h * 0.55f))
    val cw = w * 0.56f
    val ch = cw * 0.62f
    val base = Offset(w * 0.16f, h * 0.36f)
    val step = Offset(w * 0.09f, -h * 0.075f)
    // Back to front.
    for (i in 2 downTo 0) {
        val o = base + Offset(step.x * i, step.y * i)
        val alpha = when (i) { 2 -> 0.35f; 1 -> 0.6f; else -> 1f }
        drawRoundRect(Color.White.copy(alpha = 0.95f * alpha), o, Size(cw, ch), CornerRadius(10.dp.toPx()))
        val ins = 5.dp.toPx()
        drawRoundRect(
            Brush.linearGradient(listOf(p.top.copy(alpha = alpha), p.bottom.copy(alpha = alpha)), o, o + Offset(cw, ch)),
            o + Offset(ins, ins),
            Size(cw - ins * 2, ch - ins * 2),
            CornerRadius(7.dp.toPx()),
        )
    }
    // Play button on the front screen.
    val fc = base + Offset(cw / 2f, ch / 2f)
    drawCircle(Color.White.copy(alpha = 0.92f), radius = ch * 0.22f, center = fc)
    val r = ch * 0.1f
    drawPath(
        Path().apply { moveTo(fc.x - r * 0.6f, fc.y - r); lineTo(fc.x + r, fc.y); lineTo(fc.x - r * 0.6f, fc.y + r); close() },
        p.mid,
    )
    // Episode bar under the stack: S1 · E1 E2 E3 …
    val y = base.y + ch + h * 0.07f
    for (i in 0 until 5) {
        val x = w * 0.16f + i * w * 0.13f
        drawRoundRect(
            if (i == 1) p.accent else Color.White.copy(alpha = 0.35f),
            Offset(x, y),
            Size(w * 0.1f, 6.dp.toPx()),
            CornerRadius(3.dp.toPx()),
        )
    }
    sparkle(Offset(w * 0.85f, h * 0.16f), 5.dp.toPx(), Color.White.copy(alpha = 0.9f))
}

/** Favorites: a big heart, small hearts and stars around it. */
private fun DrawScope.drawFavoritesArt(p: Palette) {
    val w = size.width
    val h = size.height
    drawCircle(Color.White.copy(alpha = 0.1f), radius = w * 0.5f, center = Offset(w * 0.5f, h * 0.38f))
    heart(Offset(w * 0.5f, h * 0.38f), w * 0.5f, Color.White.copy(alpha = 0.95f))
    heart(Offset(w * 0.5f, h * 0.385f), w * 0.36f, p.mid)
    heart(Offset(w * 0.18f, h * 0.16f), w * 0.14f, Color.White.copy(alpha = 0.5f))
    heart(Offset(w * 0.84f, h * 0.6f), w * 0.12f, Color.White.copy(alpha = 0.45f))
    heart(Offset(w * 0.8f, h * 0.14f), w * 0.09f, p.accent.copy(alpha = 0.9f))
    for ((fx, fy, s) in listOf(Triple(0.22f, 0.58f, 6f), Triple(0.88f, 0.34f, 4f), Triple(0.64f, 0.1f, 4f), Triple(0.1f, 0.4f, 3f))) {
        sparkle(Offset(w * fx, h * fy), s.dp.toPx(), p.accent)
    }
}

private fun DrawScope.heart(center: Offset, width: Float, color: Color) {
    val s = width / 2f
    val path = Path().apply {
        moveTo(center.x, center.y + s * 0.75f)
        cubicTo(center.x - s * 1.25f, center.y - s * 0.05f, center.x - s * 0.7f, center.y - s * 1.0f, center.x, center.y - s * 0.42f)
        cubicTo(center.x + s * 0.7f, center.y - s * 1.0f, center.x + s * 1.25f, center.y - s * 0.05f, center.x, center.y + s * 0.75f)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.sparkle(c: Offset, r: Float, color: Color) {
    val path = Path().apply {
        moveTo(c.x, c.y - r * 2)
        quadraticTo(c.x, c.y, c.x + r * 2, c.y)
        quadraticTo(c.x, c.y, c.x, c.y + r * 2)
        quadraticTo(c.x, c.y, c.x - r * 2, c.y)
        quadraticTo(c.x, c.y, c.x, c.y - r * 2)
        close()
    }
    drawPath(path, color)
}
