package com.badboda.iptv.player

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.AppPrefs
import com.badboda.iptv.ui.screens.AppIcons
import com.badboda.iptv.ui.theme.BadbodaTheme
import com.badboda.iptv.ui.theme.appBackground
import com.badboda.iptv.ui.theme.softCard

/**
 * Remote control for what's playing on the Cast device: seek, play / pause, -10 s / +30 s,
 * volume, audio and subtitle tracks, stop casting. Opened after "Open on TV", from the mini bar,
 * and from the Cast notification.
 */
class CastControlActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.badboda.iptv.data.AppLanguage.wrap(newBase))
    }


    private val askNotifications =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        CastRemote.init(this)
        // The Cast notification (controls on the lock screen) needs this on Android 13+.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        setContent {
            val mode by AppPrefs.themeMode
            val dark = when (mode) {
                AppPrefs.THEME_DARK, AppPrefs.THEME_AMOLED, AppPrefs.THEME_DUSK -> true
                AppPrefs.THEME_LIGHT -> false
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            BadbodaTheme(dark = dark, amoled = mode == AppPrefs.THEME_AMOLED, dusk = mode == AppPrefs.THEME_DUSK) { CastControlScreen(onBack = { finish() }) }
        }
    }

    companion object {
        fun open(context: Context) {
            context.startActivity(
                Intent(context, CastControlActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
    }
}

private fun time(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@Composable
private fun CastControlScreen(onBack: () -> Unit) {
    val st by CastRemote.state
    // Disconnected (from the notification, or the TV): nothing left to control.
    LaunchedEffect(st.connected) { if (!st.connected) onBack() }

    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var trackDialog by remember { mutableStateOf<String?>(null) } // "audio" / "subs"

    Column(
        Modifier
            .fillMaxSize()
            .appBackground()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Spacer(Modifier.width(4.dp))
            Icon(AppIcons.Cast, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.cast_playing_on_fmt, st.device.ifBlank { "TV" }),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth(0.72f)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            if (st.image != null) {
                AsyncImage(st.image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(AppIcons.Cast, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
            }
            if (st.buffering) CircularProgressIndicator()
        }
        Spacer(Modifier.height(20.dp))
        Text(
            st.title.ifBlank { stringResource(R.string.cast_nothing) },
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(16.dp))

        // Seek bar (left-to-right also in Arabic, like every player)
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(Modifier.fillMaxWidth()) {
                if (st.live) {
                    Text(
                        "● LIVE",
                        color = Color(0xFFFF5252),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                } else {
                    val dur = st.durationMs.coerceAtLeast(1L)
                    val shown = if (dragging) dragValue else (st.positionMs.toFloat() / dur).coerceIn(0f, 1f)
                    Slider(
                        value = shown,
                        onValueChange = { dragging = true; dragValue = it },
                        onValueChangeFinished = {
                            CastRemote.seekTo((dragValue * dur).toLong())
                            dragging = false
                        },
                        enabled = st.durationMs > 0,
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            time(if (dragging) (dragValue * dur).toLong() else st.positionMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            if (st.durationMs > 0) time(st.durationMs) else "--:--",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkipButton(AppIcons.Replay, "10", enabled = !st.live) { CastRemote.seekBy(-10_000) }
                    FilledIconButton(
                        onClick = { CastRemote.togglePlay() },
                        modifier = Modifier.size(76.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(
                            if (st.playing) AppIcons.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(if (st.playing) R.string.pause else R.string.play),
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    SkipButton(AppIcons.Forward, "30", enabled = !st.live) { CastRemote.seekBy(30_000) }
                }
                Spacer(Modifier.height(20.dp))
                // Volume of the TV
                Row(
                    Modifier
                        .fillMaxWidth()
                        .softCard(RoundedCornerShape(18.dp), 18.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { CastRemote.toggleMute() }) {
                        Icon(if (st.muted) AppIcons.VolumeOff else AppIcons.VolumeUp, stringResource(R.string.cast_volume))
                    }
                    Slider(
                        value = st.volume.toFloat(),
                        onValueChange = { CastRemote.setVolume(it.toDouble()) },
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                }
            }
        }

        if (st.audio.size > 1 || st.subtitles.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (st.audio.size > 1) {
                    OutlinedButton(onClick = { trackDialog = "audio" }) {
                        Icon(AppIcons.Audio, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.cast_audio))
                    }
                }
                if (st.subtitles.isNotEmpty()) {
                    OutlinedButton(onClick = { trackDialog = "subs" }) {
                        Icon(AppIcons.Subtitles, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.subtitles))
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        OutlinedButton(onClick = { CastRemote.stopCasting(); onBack() }) {
            Text(stringResource(R.string.cast_stop), color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(24.dp))
    }

    trackDialog?.let { kind ->
        val list = if (kind == "audio") st.audio else st.subtitles
        AlertDialog(
            onDismissRequest = { trackDialog = null },
            title = { Text(stringResource(if (kind == "audio") R.string.cast_audio else R.string.subtitles)) },
            text = {
                Column {
                    if (kind == "subs") {
                        TrackRow(stringResource(R.string.subs_off), list.none { it.active }) {
                            CastRemote.selectTracks(subtitlesOff = true); trackDialog = null
                        }
                    }
                    list.forEach { t ->
                        TrackRow(t.name, t.active) {
                            if (kind == "audio") CastRemote.selectTracks(audio = t.id) else CastRemote.selectTracks(subtitle = t.id)
                            trackDialog = null
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { trackDialog = null }) { Text(stringResource(R.string.close)) } },
        )
    }
}

@Composable
private fun SkipButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(64.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, modifier = Modifier.size(44.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun TrackRow(name: String, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, modifier = Modifier.weight(1f), color = if (active) MaterialTheme.colorScheme.primary else Color.Unspecified)
        if (active) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
    }
}

/** Small bar at the bottom of the app while something plays on the Cast device. */
@Composable
fun CastMiniBar(modifier: Modifier = Modifier) {
    val st by CastRemote.state
    if (!st.connected || !st.hasMedia) return
    val context = LocalContext.current
    Row(
        modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .softCard(RoundedCornerShape(20.dp), 20.dp)
            .clickable { CastControlActivity.open(context) }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) {
            if (st.image != null) AsyncImage(st.image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(AppIcons.Cast, null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(st.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.cast_playing_on_fmt, st.device),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
        IconButton(onClick = { CastRemote.togglePlay() }) {
            Icon(if (st.playing) AppIcons.Pause else Icons.Filled.PlayArrow, null)
        }
        Box(Modifier.size(1.dp).clip(CircleShape))
    }
}
