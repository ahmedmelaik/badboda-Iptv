package com.badboda.iptv.player

import com.badboda.iptv.ui.theme.tvFocusRing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.badboda.iptv.R
import com.badboda.iptv.ui.TvTextField
import com.badboda.iptv.data.SubtitleQuery
import com.badboda.iptv.data.Subtitles
import kotlinx.coroutines.launch

private val PanelBg = Color(0xF0120E22)

/**
 * Side panel in the player: subtitles in the video, Off, text size, and a search on
 * OpenSubtitles (Arabic by default) that downloads the chosen file and turns it on.
 */
@Composable
internal fun SubtitleSheet(
    tracks: List<PlayerActivity.TextTrack>,
    textDisabled: Boolean,
    sizeStep: Int,
    query: SubtitleQuery,
    videoUrl: String,
    onSelect: (PlayerActivity.TextTrack) -> Unit,
    onOff: () -> Unit,
    onSize: (Int) -> Unit,
    onDownloaded: (Subtitles.Saved) -> Unit,
    onClose: () -> Unit,
    onPickLocal: () -> Unit = {},
    live: Boolean = false,
    speed: Float = 1f,
    onSpeed: (Float) -> Unit = {},
    sleepOption: Int = 0,
    sleepEndsAt: Long = 0L,
    onSleep: (Int) -> Unit = {},
    previousChannel: String? = null,
    onPreviousChannel: () -> Unit = {},
    audioTracks: List<AudioTrack> = emptyList(),
    onAudio: (AudioTrack) -> Unit = {},
    streamInfo: Boolean = false,
    onStreamInfo: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    // Search text: "Name" or "Name S01E03" (the episode part is read back out of it).
    val initialText = remember(query) {
        if (query.season != null && query.episode != null) {
            "%s S%02dE%02d".format(java.util.Locale.ROOT, query.title, query.season, query.episode)
        } else query.title
    }
    var text by remember(query) { mutableStateOf(initialText) }
    var langs by remember { mutableStateOf(Subtitles.searchLanguages(context)) }
    var results by remember(query) { mutableStateOf<List<Subtitles.Result>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var downloadingId by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun errorText(e: Throwable): String = when ((e as? Subtitles.SubtitleException)?.reason) {
        Subtitles.Reason.NO_KEY -> context.getString(R.string.subs_no_key)
        Subtitles.Reason.BAD_KEY -> context.getString(R.string.subs_bad_key)
        Subtitles.Reason.LOGIN_FAILED -> context.getString(R.string.subs_login_failed)
        Subtitles.Reason.LIMIT -> context.getString(R.string.subs_limit)
        else -> context.getString(R.string.subs_network)
    }

    fun search() {
        if (searching) return
        searching = true
        error = null
        scope.launch {
            val m = Regex("""(?i)\bS(\d{1,2})\s*E(\d{1,3})\b""").find(text)
            val name = text.replace(Regex("""(?i)\bS\d{1,2}\s*E\d{1,3}\b"""), " ").trim()
            // Keep the TMDB id only while the search text is the one we suggested.
            val q = SubtitleQuery(
                title = name,
                season = m?.groupValues?.get(1)?.toInt(),
                episode = m?.groupValues?.get(2)?.toInt(),
                tmdbId = query.tmdbId.takeIf { text == initialText },
            )
            runCatching { Subtitles.search(context, q, langs) }
                .onSuccess { results = it }
                .onFailure { error = errorText(it) }
            searching = false
        }
    }

    Column(
        Modifier
            .width(380.dp)
            .fillMaxHeight()
            .background(PanelBg)
            .padding(top = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.player_options),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.close), tint = Color.White) }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (previousChannel != null) {
                item {
                    SheetRow(
                        text = "↺  " + stringResource(R.string.previous_channel_fmt, previousChannel),
                        selected = false,
                        onClick = onPreviousChannel,
                    )
                }
            }
            // ---- Sleep timer (also for channels)
            item { SectionTitle(stringResource(R.string.sleep_timer) + sleepRemaining(sleepEndsAt)) }
            item {
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val options = buildList {
                        add(0 to stringResource(R.string.sleep_off))
                        listOf(15, 30, 60, 90).forEach { add(it to stringResource(R.string.sleep_min_fmt, it)) }
                        if (!live) add(PlayerActivity.SLEEP_END_OF_ITEM to stringResource(R.string.sleep_end))
                    }
                    options.forEachIndexed { i, (value, label) ->
                        FilterChip(
                            selected = sleepOption == value,
                            onClick = { onSleep(value) },
                            label = { Text(label) },
                            modifier = Modifier.tvFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).then(if (i == 0) Modifier.focusRequester(firstFocus) else Modifier),
                        )
                    }
                }
            }
            // ---- Audio language / dub (only when there's a choice)
            if (audioTracks.size > 1) {
                item { SectionTitle(stringResource(R.string.audio_tracks)) }
                items(audioTracks, key = { "a${it.group.mediaTrackGroup.id}/${it.index}" }) { t ->
                    SheetRow(text = t.label, selected = t.selected, onClick = { onAudio(t) })
                }
            }
            // ---- Stream info box on / off
            item {
                SheetRow(
                    text = "ⓘ  " + stringResource(R.string.stream_info),
                    selected = streamInfo,
                    onClick = { onStreamInfo(!streamInfo) },
                )
            }
            if (!live) {
                // ---- Speed
                item { SectionTitle(stringResource(R.string.playback_speed)) }
                item {
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                            FilterChip(
                    modifier = Modifier.tvFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                selected = speed == s,
                                onClick = { onSpeed(s) },
                                label = { Text(if (s == 1f) stringResource(R.string.speed_normal) else "${s}x".replace(".0x", "x")) },
                            )
                        }
                    }
                }
                item { SectionTitle(stringResource(R.string.subtitles)) }
            }
            if (!live) item {
                SheetRow(
                    text = stringResource(R.string.subs_off),
                    selected = textDisabled || tracks.none { it.selected },
                    onClick = onOff,
                )
            }
            if (!live) {
            items(tracks, key = { "${it.group.mediaTrackGroup.id}/${it.index}" }) { t ->
                SheetRow(text = t.label, selected = !textDisabled && t.selected, onClick = { onSelect(t) })
            }
            // A file from the device: phone storage, a USB drive, a network folder…
            item {
                SheetRow(text = stringResource(R.string.subs_local), selected = false, onClick = onPickLocal)
            }

            item { SectionTitle(stringResource(R.string.subs_size)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(R.string.subs_size_s, R.string.subs_size_m, R.string.subs_size_l, R.string.subs_size_xl)
                        .forEachIndexed { i, label ->
                            FilterChip(
                    modifier = Modifier.tvFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                selected = sizeStep == i,
                                onClick = { onSize(i) },
                                label = { Text(stringResource(label)) },
                            )
                        }
                }
            }

            item { SectionTitle(stringResource(R.string.subs_online)) }
            if (!Subtitles.enabled(context)) {
                item {
                    Text(
                        stringResource(R.string.subs_no_key),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            } else {
                item {
                    TvTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.subs_search_hint)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            unfocusedLabelColor = Color.White.copy(alpha = 0.7f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf("ar" to "العربية", "en" to "English").forEach { (code, label) ->
                            FilterChip(
                    modifier = Modifier.tvFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                selected = code in langs,
                                onClick = {
                                    val next = if (code in langs) langs - code else langs + code
                                    if (next.isNotEmpty()) {
                                        langs = next
                                        Subtitles.setSearchLanguages(context, next)
                                    }
                                },
                                label = { Text(label) },
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = { search() }, enabled = !searching) {
                            if (searching) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.search))
                        }
                    }
                }
                error?.let { msg ->
                    item {
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                results?.let { list ->
                    if (list.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.subs_none_found),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f),
                            )
                        }
                    }
                    items(list.take(40), key = { "r${it.fileId}" }) { r ->
                        ResultRow(r, loading = downloadingId == r.fileId) {
                            if (downloadingId != null) return@ResultRow
                            downloadingId = r.fileId
                            error = null
                            scope.launch {
                                runCatching { Subtitles.download(context, videoUrl, r) }
                                    .onSuccess {
                                        onDownloaded(it)
                                        onClose()
                                    }
                                    .onFailure { error = errorText(it) }
                                downloadingId = null
                            }
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.subs_credit),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 4.dp),
    )
}

@Composable
private fun focusBorder(source: MutableInteractionSource): Modifier {
    val focused by source.collectIsFocusedAsState()
    return if (focused) Modifier.border(2.dp, Color.White, RoundedCornerShape(10.dp)) else Modifier
}

@Composable
private fun SheetRow(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color.White.copy(alpha = 0.10f) else Color.Transparent)
            .then(focusBorder(source))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ResultRow(r: Subtitles.Result, loading: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .then(focusBorder(source))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                r.release,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    append(Subtitles.languageLabel(r.language))
                    append(" · ↓ ")
                    append(r.downloads)
                    if (r.hearingImpaired) append(" · CC")
                },
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.6f),
            )
        }
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    }
}

/** " · 23 min" left on the sleep timer, or "". */
@Composable
private fun sleepRemaining(endsAt: Long): String {
    if (endsAt <= 0L) return ""
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) {
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(15_000)
        }
    }
    val min = ((endsAt - now) / 60_000L + 1).coerceAtLeast(1)
    return " · " + stringResource(R.string.sleep_left_fmt, min)
}
