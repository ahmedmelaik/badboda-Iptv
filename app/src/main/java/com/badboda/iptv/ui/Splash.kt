package com.badboda.iptv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SplashBg = Color(0xFF16122C)
private val SplashBgEdge = Color(0xFF0B0816)
private val ScreenPurple = Color(0xFF8B6CFF)
private val PlayOrange = Color(0xFFFFB547)
private val StandWhite = Color(0xFFECECF4)

/**
 * Opening animation (about 1.8 s): glow rings pulse out, the TV screen pops in, the play
 * button spins into place, the stand draws itself, a light sweep crosses the screen, then
 * "Badboda" comes up letter by letter with the "IPTV" badge. Then [onDone].
 */
@Composable
fun AnimatedSplash(onDone: () -> Unit) {
    val ring = remember { Animatable(0f) }
    val screen = remember { Animatable(0f) }
    val play = remember { Animatable(0f) }
    val stand = remember { Animatable(0f) }
    val shine = remember { Animatable(0f) }
    val name = "Badboda"
    val letters = remember { List(name.length) { Animatable(0f) } }
    val badge = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { ring.animateTo(1f, tween(1400, easing = LinearEasing)) }
            launch {
                screen.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
            }
            launch {
                delay(260)
                play.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
            }
            launch {
                delay(420)
                stand.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
            }
            launch {
                delay(700)
                shine.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
            }
            letters.forEachIndexed { i, a ->
                launch {
                    delay(620L + i * 55L)
                    a.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow))
                }
            }
            val last = async {
                delay(1050)
                badge.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
            }
            last.await()
            delay(450)
        }
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(SplashBg, SplashBgEdge), radius = 1400f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(220.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    // Glow rings, one after the other.
                    for (k in 0..1) {
                        val t = ((ring.value - k * 0.3f) / 0.7f).coerceIn(0f, 1f)
                        if (t > 0f && t < 1f) {
                            drawCircle(
                                color = ScreenPurple.copy(alpha = 0.35f * (1f - t)),
                                radius = size.minDimension * (0.18f + 0.34f * t),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6f * (1f - t) + 1f),
                            )
                        }
                    }
                    // Soft light behind the logo.
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(ScreenPurple.copy(alpha = 0.28f * screen.value.coerceIn(0f, 1f)), Color.Transparent),
                            radius = size.minDimension * 0.5f,
                        ),
                        radius = size.minDimension * 0.5f,
                    )
                }
                Canvas(Modifier.size(150.dp)) { drawLogo(screen.value, play.value, stand.value, shine.value) }
            }

            Spacer(Modifier.height(8.dp))
            // Always left-to-right: it's the Latin logo type.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    name.forEachIndexed { i, c ->
                        val a = letters[i].value
                        Text(
                            c.toString(),
                            color = Color.White,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.displaySmall,
                            modifier = Modifier.graphicsLayer {
                                alpha = a.coerceIn(0f, 1f)
                                translationY = (1f - a) * 40f
                                scaleX = 0.7f + 0.3f * a
                                scaleY = 0.7f + 0.3f * a
                            },
                        )
                    }
                    Spacer(Modifier.size(10.dp))
                    Box(
                        Modifier
                            .graphicsLayer {
                                val b = badge.value
                                alpha = b.coerceIn(0f, 1f)
                                scaleX = 0.4f + 0.6f * b
                                scaleY = 0.4f + 0.6f * b
                                rotationZ = (1f - b) * -12f
                            }
                            .background(
                                Brush.linearGradient(listOf(ScreenPurple, PlayOrange)),
                                RoundedCornerShape(10.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text("IPTV", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** The app icon (TV + play button + stand), drawn in the icon's own 108-unit grid. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLogo(
    screenT: Float,
    playT: Float,
    standT: Float,
    shineT: Float,
) {
    // The logo occupies x 24..84, y 28..84 of the 108 grid; scale that area to the canvas.
    val u = size.minDimension / 60f
    fun p(x: Float, y: Float) = Offset((x - 24f) * u, (y - 26f) * u)

    val center = p(54f, 52.5f)
    // Screen: pops in with a bounce.
    scale(screenT.coerceAtLeast(0f), pivot = center) {
        val tl = p(29f, 35f)
        val screenSize = Size(50f * u, 35f * u)
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF9F86FF), ScreenPurple, Color(0xFF6F4FF0)), tl, tl + Offset(screenSize.width, screenSize.height)),
            topLeft = tl,
            size = screenSize,
            cornerRadius = CornerRadius(7f * u),
            alpha = screenT.coerceIn(0f, 1f),
        )
        // Light sweep across the screen.
        if (shineT > 0f && shineT < 1f) {
            val clip = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(tl.x, tl.y, tl.x + screenSize.width, tl.y + screenSize.height, CornerRadius(7f * u)))
            }
            clipPath(clip) {
                val x = tl.x - 20f * u + (screenSize.width + 40f * u) * shineT
                drawRect(
                    brush = Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                        start = Offset(x - 10f * u, tl.y),
                        end = Offset(x + 10f * u, tl.y + screenSize.height),
                    ),
                    topLeft = tl,
                    size = screenSize,
                )
            }
        }
    }
    // Play button: spins and grows into place.
    val playCenter = p(53.5f, 52.5f)
    rotate((1f - playT) * -120f, pivot = playCenter) {
        scale(playT.coerceAtLeast(0f), pivot = playCenter) {
            val tri = Path().apply {
                val a = p(48.5f, 44.5f); val b = p(63.5f, 52.5f); val c = p(48.5f, 60.5f)
                moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close()
            }
            drawPath(tri, PlayOrange, alpha = playT.coerceIn(0f, 1f))
        }
    }
    // Stand: draws out from the middle.
    if (standT > 0f) {
        val half = 9f * standT
        drawLine(
            StandWhite,
            p(54f - half, 76f),
            p(54f + half, 76f),
            strokeWidth = 4f * u,
            cap = StrokeCap.Round,
        )
    }
}
