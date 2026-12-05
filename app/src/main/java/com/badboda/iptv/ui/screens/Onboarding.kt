package com.badboda.iptv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.badboda.iptv.R
import com.badboda.iptv.ui.theme.appBackground
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private data class IntroPage(val icon: ImageVector, val title: Int, val body: Int, val tint: Color)

private val pages = listOf(
    IntroPage(AppIcons.LiveTv, R.string.ob1_title, R.string.ob1_body, Color(0xFF8B6CFF)),
    IntroPage(AppIcons.Series, R.string.ob2_title, R.string.ob2_body, Color(0xFFE27BFF)),
    IntroPage(AppIcons.Subtitles, R.string.ob3_title, R.string.ob3_body, Color(0xFFFFB547)),
    IntroPage(AppIcons.Download, R.string.ob4_title, R.string.ob4_body, Color(0xFF4FD1C5)),
)

/** Intro pages shown the first time the app opens: swipe through, or Skip. */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val nextFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { nextFocus.requestFocus() } }
    val last = pager.currentPage == pages.lastIndex

    Column(
        Modifier
            .fillMaxSize()
            .appBackground()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Spacer(Modifier.weight(1f))
            if (!last) TextButton(onClick = onFinish) { Text(stringResource(R.string.ob_skip)) }
            else Spacer(Modifier.height(48.dp))
        }

        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { index ->
            IntroPageContent(pages[index], pager, index)
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Dots(pager.currentPage)
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    if (last) onFinish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                },
                modifier = Modifier.height(52.dp).widthIn(min = 140.dp).focusRequester(nextFocus),
            ) {
                Text(stringResource(if (last) R.string.ob_start else R.string.ob_next))
            }
        }
    }
}

@Composable
private fun IntroPageContent(page: IntroPage, pager: PagerState, index: Int) {
    // Pages fade and shrink a little as they slide away.
    val offset = ((pager.currentPage - index) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
    val float = rememberInfiniteTransition(label = "float")
    val bob by float.animateFloat(
        initialValue = -8f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "bob",
    )
    val spin by float.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000), RepeatMode.Restart),
        label = "spin",
    )
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
            .graphicsLayer {
                alpha = lerp(1f, 0.3f, offset)
                val s = lerp(1f, 0.85f, offset)
                scaleX = s
                scaleY = s
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(240.dp)) {
            // Slowly turning dotted orbit + soft glow.
            Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = spin }) {
                val r = size.minDimension / 2f - 8f
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0)
                    drawCircle(
                        page.tint.copy(alpha = if (i % 3 == 0) 0.9f else 0.35f),
                        radius = if (i % 3 == 0) 6f else 3.5f,
                        center = center + androidx.compose.ui.geometry.Offset(
                            (r * kotlin.math.cos(a)).toFloat(),
                            (r * kotlin.math.sin(a)).toFloat(),
                        ),
                    )
                }
            }
            Box(
                Modifier
                    .size(190.dp)
                    .background(
                        Brush.radialGradient(listOf(page.tint.copy(alpha = 0.35f), Color.Transparent)),
                        CircleShape,
                    ),
            )
            Box(
                Modifier
                    .graphicsLayer { translationY = bob }
                    .size(128.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(page.tint, page.tint.copy(alpha = 0.6f)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(page.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(64.dp))
            }
        }
        Spacer(Modifier.height(32.dp))
        Text(
            stringResource(page.title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(page.body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 460.dp),
        )
    }
}

@Composable
private fun Dots(current: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        pages.indices.forEach { i ->
            val selected = i == current
            val w by animateDpAsState(if (selected) 26.dp else 8.dp, label = "dot")
            val c by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                label = "dotColor",
            )
            Box(Modifier.height(8.dp).width(w).clip(CircleShape).background(c))
        }
    }
}
