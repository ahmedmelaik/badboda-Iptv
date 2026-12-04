package com.badboda.iptv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.Episode
import com.badboda.iptv.data.Item
import com.badboda.iptv.player.PlayItem
import com.badboda.iptv.player.PlayerActivity
import com.badboda.iptv.ui.FocusCard
import com.badboda.iptv.ui.LoadingBox
import com.badboda.iptv.ui.MainViewModel
import com.badboda.iptv.ui.MessageBox
import kotlin.coroutines.cancellation.CancellationException

@Composable
fun SeriesScreen(item: Item?, vm: MainViewModel, onBack: () -> Unit) {
    if (item == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val context = LocalContext.current
    var episodes by remember(item.id) { mutableStateOf<List<Episode>?>(null) }
    var error by remember(item.id) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(item.id, attempt) {
        error = null
        try {
            episodes = vm.episodes(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        }
    }

    val seasons = remember(episodes) { episodes.orEmpty().map { it.season }.distinct().sorted() }
    var season by remember(seasons) { mutableStateOf(seasons.firstOrNull() ?: 1) }
    val seasonEpisodes = remember(episodes, season) { episodes.orEmpty().filter { it.season == season } }
    val userAgent = vm.state.value.active?.userAgent.orEmpty()

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Spacer(Modifier.width(8.dp))
            AsyncImage(
                model = item.logo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 70.dp, height = 105.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (item.group.isNotBlank()) {
                    Text(item.group, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        when {
            error != null -> MessageBox(
                title = stringResource(R.string.error_title),
                body = error,
                actionLabel = stringResource(R.string.retry),
                onAction = { attempt++ },
            )
            episodes == null -> LoadingBox(stringResource(R.string.loading))
            episodes.isNullOrEmpty() -> MessageBox(title = stringResource(R.string.empty))
            else -> {
                if (seasons.size > 1) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(seasons) { s ->
                            FilterChip(
                                selected = s == season,
                                onClick = { season = s },
                                label = { Text(stringResource(R.string.season_fmt, s)) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(seasonEpisodes) { i, ep ->
                        FocusCard(
                            onClick = {
                                PlayerActivity.start(
                                    context = context,
                                    items = seasonEpisodes.map { PlayItem("${item.name} · ${it.title}", it.url, it.image ?: item.logo) },
                                    index = i,
                                    isLive = false,
                                    userAgent = userAgent,
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            focusedScale = 1.02f,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    stringResource(R.string.episode_fmt, ep.number, ep.title),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
