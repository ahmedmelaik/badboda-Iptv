package com.badboda.iptv.ui

import com.badboda.iptv.ui.theme.focusScale
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.compositeOver
import com.badboda.iptv.ui.theme.LocalAppStyle
import com.badboda.iptv.ui.theme.softCard

fun Context.isTv(): Boolean {
    val ui = getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
}

/**
 * Clickable card that works with touch and with a TV remote:
 * it grows and gets a colored border when focused with the D-pad.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    corner: Dp = 18.dp,
    shape: Shape = RoundedCornerShape(corner),
    focusedScale: Float = 1.04f,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val light = com.badboda.iptv.ui.theme.LocalLightEffects.current
    val animated by animateFloatAsState(if (focused) focusedScale else 1f, label = "focusScale")
    val colors = MaterialTheme.colorScheme
    val style = LocalAppStyle.current
    val fill = when {
        focused -> colors.primary.copy(alpha = if (style.dark) 0.26f else 0.18f)
        selected -> colors.primary.copy(alpha = if (style.dark) 0.22f else 0.16f)
        else -> null
    }
    Box(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .focusScale { if (light) 1f else animated }
            .softCard(shape, corner, fill?.let { if (style.dark) it else it.compositeOver(style.card) })
            .border(BorderStroke(2.dp, if (focused) colors.primary else Color.Transparent), shape)
            .combinedClickable(
                interactionSource = interaction,
                // The border already shows the focus; skip the ripple layer in light mode.
                indication = if (light) null else LocalIndication.current,
                onLongClick = onLongClick,
                onClick = onClick,
            ),
    ) {
        content(focused)
    }
}

/** First letters of a name, shown when a logo is missing or still loading. */
@Composable
fun Initials(name: String, modifier: Modifier = Modifier) {
    val text = name.trim().split(' ').filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.take(1) }.uppercase()
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * First load of a playlist (nothing saved yet): grey shapes where the rows will appear,
 * gently pulsing, instead of an empty screen with a spinner. Still in light-effects mode.
 */
@Composable
fun SkeletonFeed(modifier: Modifier = Modifier, tall: Boolean = false) {
    val light = com.badboda.iptv.ui.theme.LocalLightEffects.current
    val pulse = if (light) {
        0.10f
    } else {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
        val a by t.animateFloat(
            initialValue = 0.07f,
            targetValue = 0.16f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(900),
                androidx.compose.animation.core.RepeatMode.Reverse,
            ),
            label = "skeletonAlpha",
        )
        a
    }
    val block = MaterialTheme.colorScheme.onSurface
    @Composable
    fun Bone(w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp, corner: androidx.compose.ui.unit.Dp = 14.dp) {
        Box(
            Modifier
                .size(w, h)
                .graphicsLayer { alpha = pulse }
                .clip(RoundedCornerShape(corner))
                .background(block),
        )
    }
    Column(
        modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Big tiles / carousel, then two rows of cards with their titles.
        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { Bone(if (tall) 180.dp else 300.dp, if (tall) 250.dp else 160.dp, 24.dp) }
        }
        repeat(2) {
            Spacer(Modifier.height(4.dp))
            Bone(160.dp, 20.dp, 8.dp)
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(8) { Bone(122.dp, 180.dp) }
            }
        }
    }
}

@Composable
fun LoadingBox(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MessageBox(
    title: String,
    body: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 480.dp),
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}
