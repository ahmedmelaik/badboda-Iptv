package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.goldGlassSafe
import com.badboda.iptv.ui.theme.goldChipSafe
import com.badboda.iptv.ui.theme.tvFocusRing
import com.badboda.iptv.ui.theme.appBackground
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.Details
import com.badboda.iptv.data.Downloads
import com.badboda.iptv.data.Episode
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.ResumeStore
import com.badboda.iptv.data.SeriesInfo
import com.badboda.iptv.data.favKey
import com.badboda.iptv.player.PlayItem
import com.badboda.iptv.player.PlayerActivity
import com.badboda.iptv.player.CastHelper
import com.badboda.iptv.player.ExternalPlayer
import com.badboda.iptv.ui.FocusCard
import com.badboda.iptv.ui.MainViewModel
import com.badboda.iptv.ui.MessageBox
import com.badboda.iptv.ui.isTv
import kotlin.coroutines.cancellation.CancellationException

/** Series page: hero, story and cast, season chips, then each episode with its picture, name and story. */
@Composable
fun SeriesScreen(
    item: Item?,
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenPerson: (com.badboda.iptv.data.Person) -> Unit = {},
    onOpenItem: (Item) -> Unit = {},
) {
    if (item == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val context = LocalContext.current
    val tv = remember { context.isTv() }
    val state by vm.state.collectAsStateWithLifecycle()

    var info by remember(item.id) { mutableStateOf<SeriesInfo?>(null) }
    var error by remember(item.id) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var enriching by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id, attempt) {
        error = null
        info = null
        // 1) The provider's episodes right away; 2) TMDB names, stories and pictures when they arrive.
        try {
            info = vm.seriesQuick(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = com.badboda.iptv.ui.describeError(context, e)
            return@LaunchedEffect
        }
        enriching = true
        try {
            info = vm.seriesInfo(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // keep the provider's episodes
        }
        enriching = false
    }

    // Progress bars on episodes the user started; refreshed when coming back from the player.
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }
    val progress = remember(resumeTick) { ResumeStore.all(context).associate { it.url to it.progress } }
    val watchedVersion = com.badboda.iptv.data.Watched.version.intValue
    val watched = remember(resumeTick, watchedVersion) { com.badboda.iptv.data.Watched.all(context) }

    val episodes = info?.episodes
    val seasons = remember(episodes) { episodes.orEmpty().map { it.season }.distinct().sorted() }
    var season by remember(seasons) { mutableIntStateOf(seasons.firstOrNull() ?: 1) }
    // Where the viewer is in this series: the episode started most recently, otherwise the one
    // after the last watched episode. Its season opens by itself (also when coming back).
    val resumeTarget = remember(episodes, resumeTick, watchedVersion) {
        val eps = episodes.orEmpty().sortedWith(compareBy({ it.season }, { it.number }))
        if (eps.isEmpty()) return@remember null
        val started = ResumeStore.all(context).associate { it.url to it.time }
        eps.filter { it.url in started }.maxByOrNull { started[it.url] ?: 0L }
            ?: eps.indexOfLast { it.url in watched }.takeIf { it >= 0 }?.let { eps.getOrNull(it + 1) }
    }
    LaunchedEffect(resumeTarget) { resumeTarget?.let { season = it.season } }
    val seasonEpisodes = remember(episodes, season) { episodes.orEmpty().filter { it.season == season } }
    val d = info?.details ?: Details()
    val fallbackImage = d.backdrop ?: d.poster ?: item.logo
    val favorite = state.active?.let { favKey(it.id, item) in state.favorites } == true

    val playFocus = remember { FocusRequester() }
    LaunchedEffect(episodes != null) { if (tv && episodes != null) runCatching { playFocus.requestFocus() } }

    val playEpisode: (Int) -> Unit = { index ->
        PlayerActivity.start(
            context = context,
            items = seasonEpisodes.map {
                PlayItem(
                    "${item.name} · ${it.title}", it.url, it.image ?: fallbackImage, Downloads.localUri(context, it.url),
                    sub = com.badboda.iptv.data.SubtitleQuery(item.name, it.season, it.number, d.tmdbId?.takeIf { d.tmdbTv }),
                )
            },
            index = index,
            isLive = false,
            userAgent = state.active?.userAgent.orEmpty(),
        )
    }

    val meta = listOfNotNull(
        d.year,
        d.rating?.let { "★ $it" },
        if (seasons.size > 1) stringResource(R.string.seasons_count_fmt, seasons.size) else null,
        episodes?.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.episodes_count_fmt, it.size) },
    )

    DetailPage(
        title = item.name,
        poster = d.poster ?: item.logo,
        backdrop = d.backdrop,
        meta = meta,
        genre = d.genre,
        onBack = onBack,
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Continue where the viewer stopped; otherwise the first episode of the season not watched yet.
                val resumeIndex = resumeTarget?.let { t -> seasonEpisodes.indexOfFirst { it.url == t.url } } ?: -1
                val nextIndex = resumeIndex.takeIf { it >= 0 }
                    ?: seasonEpisodes.indexOfFirst { it.url !in watched }.takeIf { it >= 0 } ?: 0
                val resuming = resumeIndex >= 0 && (progress[seasonEpisodes[resumeIndex].url] ?: 0f) > 0f
                Button(
                    onClick = { if (seasonEpisodes.isNotEmpty()) playEpisode(nextIndex) },
                    enabled = seasonEpisodes.isNotEmpty(),
                    colors = com.badboda.iptv.ui.theme.goldButtonColors(),
                    modifier = Modifier.weight(1f).height(52.dp).goldGlassSafe(true).focusRequester(playFocus),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    val first = seasonEpisodes.getOrNull(nextIndex)
                    Text(
                        when {
                            first == null -> stringResource(R.string.play)
                            resuming -> stringResource(R.string.continue_episode_fmt, first.season, first.number)
                            else -> stringResource(R.string.play_episode_fmt, first.season, first.number)
                        },
                        maxLines = 1,
                    )
                }
                FilledTonalIconButton(
                    onClick = {
                        vm.toggleFavorite(item)
                        Toast.makeText(
                            context,
                            if (favorite) R.string.fav_removed else R.string.fav_added,
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    colors = com.badboda.iptv.ui.theme.goldIconButtonColors(),
                    modifier = Modifier.size(52.dp).goldGlassSafe(false),
                ) {
                    Icon(
                        if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(R.string.tab_favorites),
                        tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        d.trailer?.let { trailer -> item { TrailerButton(trailer) } }
        if (enriching) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) }
        }
        d.plot?.let { plot ->
            item { InfoSection(stringResource(R.string.story), plot, collapsedLines = 4) }
        }
        if (d.people.isNotEmpty()) {
            item { CastRow(d.people, onOpenPerson) }
        } else {
            d.cast?.let { cast ->
                item { InfoSection(stringResource(R.string.cast), cast, collapsedLines = 2) }
            }
        }

        when {
            error != null -> item {
                MessageBox(
                    title = stringResource(R.string.error_title),
                    body = error,
                    actionLabel = stringResource(R.string.retry),
                    onAction = { attempt++ },
                    modifier = Modifier.height(260.dp),
                )
            }
            info == null -> item {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            episodes.isNullOrEmpty() -> item {
                MessageBox(title = stringResource(R.string.empty), modifier = Modifier.height(200.dp))
            }
            else -> {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.episodes),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        val allSeen = seasonEpisodes.isNotEmpty() && seasonEpisodes.all { it.url in watched }
                        TextButton(onClick = {
                            com.badboda.iptv.data.Watched.setMany(context, seasonEpisodes.map { it.url }, !allSeen)
                        }) {
                            Text(stringResource(if (allSeen) R.string.season_unmark else R.string.season_mark_watched))
                        }
                    }
                }
                if (seasons.size > 1) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 8.dp),
                        ) {
                            items(seasons) { s ->
                                FilterChip(
                    modifier = Modifier.tvFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .then(if (com.badboda.iptv.ui.theme.LocalDusk.current) Modifier.then(Modifier.goldChipSafe(s == season)) else Modifier),
                                    colors = com.badboda.iptv.ui.theme.goldChipColors(),
                                    border = if (com.badboda.iptv.ui.theme.LocalDusk.current) null else androidx.compose.material3.FilterChipDefaults.filterChipBorder(true, s == season),
                                    shape = if (com.badboda.iptv.ui.theme.LocalDusk.current) androidx.compose.foundation.shape.CircleShape else androidx.compose.material3.FilterChipDefaults.shape,
                                    selected = s == season,
                                    onClick = { season = s },
                                    label = { Text(stringResource(R.string.season_fmt, s)) },
                                )
                            }
                        }
                    }
                }
                itemsIndexed(seasonEpisodes) { i, ep ->
                    EpisodeRow(
                        ep = ep,
                        seriesName = item.name,
                        fallbackImage = fallbackImage,
                        progress = progress[ep.url],
                        watched = ep.url in watched,
                        userAgent = state.active?.userAgent.orEmpty(),
                        onClick = { playEpisode(i) },
                        onLongClick = {
                            val now = ep.url !in watched
                            com.badboda.iptv.data.Watched.set(context, ep.url, now)
                            Toast.makeText(
                                context,
                                if (now) R.string.marked_watched else R.string.marked_unwatched,
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                    )
                }
            }
        }
        if (d.tmdbId != null) {
            item { SimilarSection(d, item, vm, onOpenItem) }
        }
        if (vm.tmdbToken.isNotBlank()) {
            item {
                androidx.compose.foundation.layout.Column {
                    TextButton(onClick = { picking = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(stringResource(R.string.tmdb_wrong_series))
                    }
                    TmdbCredit()
                }
            }
        }
    }

    if (picking) {
        TmdbPickDialog(
            initialQuery = item.name,
            tv = true,
            vm = vm,
            onPick = { id ->
                vm.setTmdbMatch(item, tv = true, id = id)
                picking = false
                attempt++
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun EpisodeRow(
    ep: Episode,
    seriesName: String,
    fallbackImage: String?,
    progress: Float?,
    watched: Boolean,
    userAgent: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        focusedScale = 1.02f,
    ) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .width(150.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = ep.image ?: fallbackImage,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier.size(34.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                if (!ep.duration.isNullOrBlank()) {
                    Text(
                        ep.duration,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                if (watched) {
                    // Watched: dimmed picture with a check.
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp)
                            .size(22.dp)
                            .background(MaterialTheme.colorScheme.secondary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.watched), tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                } else if (progress != null && progress > 0f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Black.copy(alpha = 0.4f),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // Watched: grey title + green "✓ Watched". Started: purple title + amber "Continue from 45 %".
                val started = !watched && progress != null && progress > 0f
                Text(
                    stringResource(R.string.episode_fmt, ep.number, ep.title),
                    style = MaterialTheme.typography.titleSmall,
                    color = when {
                        watched -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        started -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                when {
                    watched -> Text(
                        "✓ " + stringResource(R.string.watched),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF5FD38D),
                    )
                    started -> Text(
                        "▶ " + stringResource(R.string.continue_from_fmt, ((progress ?: 0f) * 100).toInt()),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFB547),
                    )
                }
                if (!ep.rating.isNullOrBlank()) {
                    Text(
                        "★ ${ep.rating}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                if (!ep.plot.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        ep.plot,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                DownloadIconButton(
                    url = ep.url,
                    title = "$seriesName · ${ep.title}",
                    image = ep.image ?: fallbackImage,
                    userAgent = userAgent,
                    // Downloads/Badboda IPTV/<series>/S01E03 - <episode>.mp4
                    folder = seriesName,
                    fileName = "S%02dE%02d - %s".format(java.util.Locale.ROOT, ep.season, ep.number, ep.title),
                )
                EpisodeMenu(ep, "$seriesName · ${ep.title}", ep.image ?: fallbackImage)
            }
        }
    }
}

/** ⋮ menu on an episode: open in another player app, or cast to a TV. */
@Composable
private fun EpisodeMenu(ep: Episode, title: String, image: String?) {
    val context = LocalContext.current
    val tv = remember { context.isTv() }
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.open_in_player)) },
                leadingIcon = { Icon(AppIcons.OpenInNew, contentDescription = null) },
                onClick = {
                    open = false
                    ExternalPlayer.open(context, ep.url, title, Downloads.localUri(context, ep.url))
                },
            )
            if (!tv) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.open_on_tv)) },
                    leadingIcon = { Icon(AppIcons.Cast, contentDescription = null) },
                    onClick = {
                        open = false
                        CastHelper.cast(context, ep.url, title, image, live = false)
                    },
                )
            }
        }
    }
}
