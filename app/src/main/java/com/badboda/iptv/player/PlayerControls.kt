@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.badboda.iptv.player

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.badboda.iptv.ui.screens.AppIcons

private val Accent = Color(0xFF8B6CFF)
private val AccentLight = Color(0xFFB9A6FF)

/** What the controls can do; the player activity provides it. */
internal class ControlsActions(
    val playPause: () -> Unit,
    val seekBy: (Long) -> Unit,
    val seekTo: (Long) -> Unit,
    val previous: () -> Unit,
    val next: () -> Unit,
    val options: () -> Unit,
    val aspect: () -> Unit,
    val channelList: (() -> Unit)?,
    /** Any touch / key on the controls: keeps them on screen a little longer. */
    val bump: () -> Unit,
    val hide: () -> Unit,
)

/**
 * The player's own controls (instead of Media3's): big round buttons, a seek bar, and on TV a
 * row with options / picture size. With the remote: ←/→ between buttons, ↓ to the seek bar
 * (where ←/→ seek), ↓ again to the bottom row, ↑ back up.
 */
@Composable
internal fun BoxScope.PlayerControls(
    visible: Boolean,
    tv: Boolean,
    live: Boolean,
    playing: Boolean,
    buffering: Boolean,
    position: Long,
    duration: Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    /** Changes when the controls should open with the focus on the seek bar (↓ on the remote). */
    focusSeekRequest: Int,
    actions: ControlsActions,
) {
    val playFocus = remember { FocusRequester() }
    val seekFocus = remember { FocusRequester() }
    var lastSeekRequest by remember { mutableStateOf(focusSeekRequest) }
    LaunchedEffect(visible, focusSeekRequest) {
        if (!visible || !tv) return@LaunchedEffect
        val toSeek = focusSeekRequest != lastSeekRequest && !live && duration > 0
        lastSeekRequest = focusSeekRequest
        runCatching { if (toSeek) seekFocus.requestFocus() else playFocus.requestFocus() }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.matchParentSize(),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.fillMaxSize()) {
                // Dim the picture a bit; tapping the empty area hides the controls.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.55f),
                                0.3f to Color.Black.copy(alpha = 0.15f),
                                0.6f to Color.Black.copy(alpha = 0.2f),
                                1f to Color.Black.copy(alpha = 0.8f),
                            ),
                        )
                        .pointerInput(Unit) { detectTapGestures { actions.hide() } },
                )

                // Centre: previous · -10 · play / pause · +10 · next
                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(if (tv) 28.dp else 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ControlButton(AppIcons.SkipPrevious, size = 56.dp, enabled = hasPrevious, modifier = Modifier.focusProperties { left = FocusRequester.Cancel }) { actions.bump(); actions.previous() }
                    if (!live) {
                        ControlButton(AppIcons.Replay, label = "10", size = 60.dp) { actions.bump(); actions.seekBy(-10_000) }
                    }
                    PlayButton(playing, buffering, Modifier.focusRequester(playFocus)) { actions.bump(); actions.playPause() }
                    if (!live) {
                        ControlButton(AppIcons.Forward, label = "10", size = 60.dp) { actions.bump(); actions.seekBy(10_000) }
                    }
                    ControlButton(AppIcons.SkipNext, size = 56.dp, enabled = hasNext, modifier = Modifier.focusProperties { right = FocusRequester.Cancel }) { actions.bump(); actions.next() }
                }

                // Bottom: seek bar (movies / episodes), then options on TV
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = if (tv) 48.dp else 20.dp, vertical = if (tv) 28.dp else 16.dp),
                ) {
                    if (!live) {
                        SeekBar(
                            position = position,
                            duration = duration,
                            modifier = Modifier.focusRequester(seekFocus),
                            actions = actions,
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(Color(0xFFFF4D5E), CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Text("LIVE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                    if (tv) {
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            PillButton(if (live) AppIcons.Timer else AppIcons.Subtitles, Modifier.focusProperties { left = FocusRequester.Cancel }) { actions.bump(); actions.options() }
                            val list = actions.channelList
                            PillButton(
                                AppIcons.AspectRatio,
                                if (list == null) Modifier.focusProperties { right = FocusRequester.Cancel } else Modifier,
                            ) { actions.bump(); actions.aspect() }
                            if (list != null) {
                                PillButton(Icons.Filled.Menu, Modifier.focusProperties { right = FocusRequester.Cancel }) { actions.bump(); list() }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Shared look: soft glass circle; focused = purple with a white ring, bigger, glowing. */
@Composable
private fun rememberButtonLook(source: MutableInteractionSource): Triple<Boolean, Boolean, Float> {
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else if (focused) 1.14f else 1f, label = "btn")
    return Triple(focused, pressed, scale)
}

@Composable
private fun ControlButton(
    icon: ImageVector,
    label: String? = null,
    size: Dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val (focused, pressed, scale) = rememberButtonLook(source)
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled || focused) 1f else 0.4f
                shadowElevation = if (focused) 18.dp.toPx() else 0f
                shape = CircleShape
                spotShadowColor = Accent
                ambientShadowColor = Accent
            }
            .clip(CircleShape)
            .background(
                when {
                    pressed -> Brush.linearGradient(listOf(AccentLight, Accent))
                    focused -> Brush.linearGradient(listOf(Color(0xFFA48BFF), Color(0xFF6A47F0)))
                    else -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.08f)))
                },
            )
            .border(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.25f), CircleShape)
            .clickable(interactionSource = source, indication = null) { if (enabled) onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.62f))
        if (label != null) {
            Text(
                label,
                color = Color.White,
                fontSize = (size.value * 0.15f).sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.offset(y = 1.5.dp),
            )
        }
    }
}

@Composable
private fun PlayButton(playing: Boolean, buffering: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val (focused, pressed, scale) = rememberButtonLook(source)
    Box(
        modifier
            .size(88.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (focused) 26.dp.toPx() else 8.dp.toPx()
                shape = CircleShape
                spotShadowColor = Accent
                ambientShadowColor = Accent
            }
            .clip(CircleShape)
            .background(
                when {
                    pressed -> Brush.linearGradient(listOf(AccentLight, Accent))
                    focused -> Brush.linearGradient(listOf(Color(0xFFA48BFF), Color(0xFF6A47F0)))
                    else -> Brush.linearGradient(listOf(Color.White, Color(0xFFE8E3FF)))
                },
            )
            .border(if (focused) 4.dp else 0.dp, Color.White, CircleShape)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (focused || pressed) Color.White else Color(0xFF241B4D)
        if (buffering) {
            CircularProgressIndicator(Modifier.size(40.dp), color = tint, strokeWidth = 3.dp)
        } else {
            Icon(
                if (playing) AppIcons.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(46.dp),
            )
        }
    }
}

@Composable
private fun PillButton(icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val (focused, pressed, scale) = rememberButtonLook(source)
    Box(
        modifier
            .height(46.dp)
            .width(76.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(23.dp))
            .background(
                when {
                    pressed -> AccentLight
                    focused -> Accent
                    else -> Color.White.copy(alpha = 0.14f)
                },
            )
            .border(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.25f), RoundedCornerShape(23.dp))
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

private fun time(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/**
 * Seek bar. Remote: when focused, ←/→ seek 10 s (30 s when held), OK plays / pauses.
 * Touch: tap or drag.
 */
@Composable
private fun SeekBar(position: Long, duration: Long, modifier: Modifier, actions: ControlsActions) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var dragFraction by remember { mutableFloatStateOf(-1f) }
    val dur = duration.coerceAtLeast(1L)
    val fraction = if (dragFraction >= 0f) dragFraction else (position.toFloat() / dur).coerceIn(0f, 1f)
    val shown = if (dragFraction >= 0f) (dragFraction * dur).toLong() else position
    val thumb by animateFloatAsState(if (focused) 11f else 7f, label = "thumb")
    val track by animateFloatAsState(if (focused) 8f else 5f, label = "track")

    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(if (focused) Accent.copy(alpha = 0.22f) else Color.Transparent)
                .border(if (focused) 2.dp else 0.dp, if (focused) Accent else Color.Transparent, RoundedCornerShape(17.dp))
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val n = e.nativeKeyEvent
                    val step = if (n.repeatCount > 2) 30_000L else 10_000L
                    when (n.keyCode) {
                        NativeKeyEvent.KEYCODE_DPAD_LEFT -> { actions.bump(); actions.seekBy(-step); true }
                        NativeKeyEvent.KEYCODE_DPAD_RIGHT -> { actions.bump(); actions.seekBy(step); true }
                        NativeKeyEvent.KEYCODE_DPAD_CENTER, NativeKeyEvent.KEYCODE_ENTER -> { actions.bump(); actions.playPause(); true }
                        else -> false
                    }
                }
                .focusable(interactionSource = source)
                .pointerInput(duration) {
                    detectTapGestures { o ->
                        actions.bump()
                        actions.seekTo(((o.x / size.width).coerceIn(0f, 1f) * dur).toLong())
                    }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> dragFraction = (o.x / size.width).coerceIn(0f, 1f); actions.bump() },
                        onHorizontalDrag = { change, _ ->
                            dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                            actions.bump()
                        },
                        onDragEnd = {
                            actions.seekTo((dragFraction * dur).toLong())
                            dragFraction = -1f
                        },
                        onDragCancel = { dragFraction = -1f },
                    )
                }
                .padding(horizontal = 14.dp)
                .drawBehind {
                    val y = size.height / 2f
                    val t = track.dp.toPx()
                    val r = CornerRadius(t / 2f)
                    drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(0f, y - t / 2f), Size(size.width, t), r)
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(AccentLight, Accent)),
                        Offset(0f, y - t / 2f),
                        Size(size.width * fraction, t),
                        r,
                    )
                    val x = size.width * fraction
                    if (focused) drawCircle(Accent.copy(alpha = 0.35f), radius = thumb.dp.toPx() * 1.9f, center = Offset(x, y))
                    drawCircle(Color.White, radius = thumb.dp.toPx(), center = Offset(x, y))
                },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp)) {
            Text(time(shown), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text(
                if (duration > 0) "-" + time((duration - shown).coerceAtLeast(0)) else "--:--",
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 15.sp,
            )
        }
    }
}
