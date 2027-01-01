package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.goldGlassSafe
import com.badboda.iptv.ui.theme.appBackground
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.badboda.iptv.R
import com.badboda.iptv.data.Details
import com.badboda.iptv.data.Downloads
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.favKey
import com.badboda.iptv.player.PlayItem
import com.badboda.iptv.player.PlayerActivity
import com.badboda.iptv.player.CastHelper
import com.badboda.iptv.player.ExternalPlayer
import com.badboda.iptv.ui.MainViewModel
import com.badboda.iptv.ui.isTv
import kotlin.coroutines.cancellation.CancellationException

/** Movie page: backdrop, poster, year / duration / rating, Play button, story, cast, director. */
@Composable
fun MovieScreen(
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

    var details by remember(item.id) { mutableStateOf<Details?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var enriching by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id, reload) {
        details = null
        // 1) The provider's info right away; 2) TMDB pictures, cast and story on top when they arrive.
        details = try {
            vm.movieQuick(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Details()
        }
        enriching = true
        try {
            details = vm.movieDetails(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // keep what we have
        }
        enriching = false
    }

    val resumePrefs = remember(com.badboda.iptv.data.Profiles.active.value) { com.badboda.iptv.data.ResumeStore.positions(context) }
    var resumeAt by remember { mutableLongStateOf(0L) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeAt = resumePrefs.getLong(item.url, 0L) }

    val favorite = state.active?.let { favKey(it.id, item) in state.favorites } == true
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (tv) runCatching { playFocus.requestFocus() } }

    val d = details ?: Details()
    val meta = listOfNotNull(d.year, d.duration, d.rating?.let { "★ $it" })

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
                Button(
                    onClick = {
                        PlayerActivity.start(
                            context = context,
                            items = listOf(
                                PlayItem(
                                    item.name, item.url, d.poster ?: item.logo, Downloads.localUri(context, item.url),
                                    sub = com.badboda.iptv.data.SubtitleQuery(item.name, tmdbId = d.tmdbId?.takeIf { !d.tmdbTv }),
                                ),
                            ),
                            index = 0,
                            isLive = false,
                            userAgent = state.active?.userAgent.orEmpty(),
                        )
                    },
                    colors = com.badboda.iptv.ui.theme.goldButtonColors(),
                    modifier = Modifier.weight(1f).height(52.dp).goldGlassSafe(true).focusRequester(playFocus),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (resumeAt > 0) stringResource(R.string.resume_from_fmt, formatMs(resumeAt))
                        else stringResource(R.string.play),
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
        item {
            DownloadWideButton(
                url = item.url,
                title = item.name,
                image = d.poster ?: item.logo,
                userAgent = state.active?.userAgent.orEmpty(),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp).height(48.dp),
                folder = item.name,
            )
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { ExternalPlayer.open(context, item.url, item.name, Downloads.localUri(context, item.url)) },
                    colors = com.badboda.iptv.ui.theme.goldButtonColors(false),
                    border = com.badboda.iptv.ui.theme.goldOutline(androidx.compose.material3.ButtonDefaults.outlinedButtonBorder(true)),
                    modifier = Modifier.weight(1f).goldGlassSafe(false),
                ) {
                    Icon(AppIcons.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.open_in_player), maxLines = 1)
                }
                if (!tv) {
                    OutlinedButton(
                        onClick = { CastHelper.cast(context, item.url, item.name, d.poster ?: item.logo, live = false) },
                        colors = com.badboda.iptv.ui.theme.goldButtonColors(false),
                        border = com.badboda.iptv.ui.theme.goldOutline(androidx.compose.material3.ButtonDefaults.outlinedButtonBorder(true)),
                        modifier = Modifier.weight(1f).goldGlassSafe(false),
                    ) {
                        Icon(AppIcons.Cast, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.open_on_tv), maxLines = 1)
                    }
                }
            }
        }
        val trailer = d.trailer
        if (trailer != null) {
            item { TrailerButton(trailer) }
        }
        if (details == null || enriching) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) }
        }
        d.plot?.let { plot ->
            item { InfoSection(stringResource(R.string.story), plot, collapsedLines = 5) }
        }
        if (d.people.isNotEmpty()) {
            item { CastRow(d.people, onOpenPerson) }
        } else {
            d.cast?.let { cast ->
                item { InfoSection(stringResource(R.string.cast), cast) }
            }
        }
        d.director?.let { director ->
            item { InfoSection(stringResource(R.string.director), director) }
        }
        if (item.group.isNotBlank()) {
            item { InfoSection(stringResource(R.string.category), item.group) }
        }
        if (d.tmdbId != null) {
            item { SimilarSection(d, item, vm, onOpenItem) }
        }
        if (vm.tmdbToken.isNotBlank()) {
            item {
                androidx.compose.foundation.layout.Column {
                    TextButton(onClick = { picking = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(stringResource(R.string.tmdb_wrong_movie))
                    }
                    TmdbCredit()
                }
            }
        }
    }

    if (picking) {
        TmdbPickDialog(
            initialQuery = item.name,
            tv = false,
            vm = vm,
            onPick = { id ->
                vm.setTmdbMatch(item, tv = false, id = id)
                picking = false
                reload++
            },
            onDismiss = { picking = false },
        )
    }
}
