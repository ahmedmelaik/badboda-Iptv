package com.badboda.iptv.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.Library
import com.badboda.iptv.data.ResumeEntry
import com.badboda.iptv.data.favKey
import com.badboda.iptv.ui.Initials
import com.badboda.iptv.ui.UiState
import kotlinx.coroutines.delay

/**
 * Home for a phone held sideways (short screen): a small featured banner with the four sections
 * beside it, then slim rows, so more than one row fits without scrolling.
 */
@Composable
internal fun CompactHomeFeed(
    sectionCounts: Map<Tab, Int>,
    onTab: (Tab) -> Unit,
    lib: Library?,
    state: UiState,
    resume: List<ResumeEntry>,
    favorites: List<Item>,
    onResume: (ResumeEntry) -> Unit,
    onRemoveResume: (ResumeEntry) -> Unit,
    onPlay: (List<Item>, Int) -> Unit,
    onLongPress: (Item) -> Unit,
) {
    val picks = rememberHeroPicks(lib)
    val recent = remember(lib) { recentItems(lib, 20) }
    val because = remember(lib, resume) { becauseYouWatched(lib, resume) }
    val channels = remember(lib) { lib?.live.orEmpty().take(24) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val recentVersion = com.badboda.iptv.data.RecentChannels.version.intValue
    val recentChannels = remember(lib, recentVersion) { com.badboda.iptv.data.RecentChannels.items(context, lib?.live.orEmpty()) }
    val favIds = state.favorites
    val sourceId = state.active?.id.orEmpty()
    val titleFavorites = stringResource(R.string.tab_favorites)
    val titleRecentChannels = stringResource(R.string.recent_channels)
    val titleLive = stringResource(R.string.tab_live)
    val titleRecent = stringResource(R.string.recently_added)
    val titleResume = stringResource(R.string.continue_watching)
    val titleBecause = because?.let { stringResource(R.string.because_you_watched_fmt, it.first) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        fun row(list: List<Item>, title: String) {
            if (list.isEmpty()) return
            item { CompactTitle(title) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(list, key = { _, it -> it.id }) { i, item ->
                        GlowCard(
                            item = item,
                            favorite = favKey(sourceId, item) in favIds,
                            onClick = { onPlay(list, i) },
                            onLongClick = { onLongPress(item) },
                            width = if (item.kind == ContentKind.LIVE) 112.dp else 92.dp,
                        )
                    }
                }
            }
        }

        item {
            // The banner and the sections fill the whole first screen; the rows are below.
            Row(
                Modifier.fillMaxWidth().fillParentMaxHeight().padding(top = 2.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (picks.isNotEmpty()) {
                    CompactHero(picks, Modifier.weight(1f).fillMaxHeight()) { onPlay(listOf(it), 0) }
                }
                Column(
                    Modifier.then(if (picks.isEmpty()) Modifier.weight(1f) else Modifier.width(300.dp)).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionChip(Tab.LIVE, sectionCounts[Tab.LIVE] ?: 0, Color(0xFF1FB5A3), Modifier.weight(1f), onTab)
                        SectionChip(Tab.MOVIES, sectionCounts[Tab.MOVIES] ?: 0, Color(0xFFE5A13A), Modifier.weight(1f), onTab)
                    }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionChip(Tab.SERIES, sectionCounts[Tab.SERIES] ?: 0, Color(0xFF8B6CFF), Modifier.weight(1f), onTab)
                        SectionChip(Tab.FAVORITES, sectionCounts[Tab.FAVORITES] ?: 0, Color(0xFFE0527A), Modifier.weight(1f), onTab)
                    }
                }
            }
        }
        if (resume.isNotEmpty()) {
            item { CompactTitle(titleResume) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(resume, key = { it.url }) { e ->
                        WideResumeCard(e, onClick = { onResume(e) }, onRemove = { onRemoveResume(e) })
                    }
                }
            }
        }
        row(favorites, titleFavorites)
        row(recentChannels, titleRecentChannels)
        row(recent, titleRecent)
        row(channels, titleLive)
        if (because != null && titleBecause != null) row(because.second, titleBecause)
    }
}

@Composable
private fun CompactTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

/** Small featured banner: the TMDB backdrop (or the poster) with the title and a Watch button. */
@Composable
private fun CompactHero(picks: List<Item>, modifier: Modifier, onWatch: (Item) -> Unit) {
    val index = remember(picks.size) { mutableIntStateOf(0) }
    LaunchedEffect(picks.size, index.intValue) {
        if (picks.size < 2) return@LaunchedEffect
        delay(8000)
        index.intValue = (index.intValue + 1) % picks.size
    }
    val item = picks[index.intValue.coerceIn(0, picks.lastIndex)]
    val hero = rememberHeroInfo(item)
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .clip(shape)
            .background(Color(0xFF221C36))
            .border(2.dp, if (focused) Color.White else Color.White.copy(alpha = 0.08f), shape)
            .clickable(interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current) { onWatch(item) },
    ) {
        Crossfade(hero.backdrop ?: item.logo, label = "compactHero") { art ->
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                // Dark behind the text: on the left, or on the right in Arabic.
                Brush.horizontalGradient(
                    listOf(Color(0xEE120E1E), Color(0x99120E1E), Color.Transparent).let {
                        if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) it.reversed() else it
                    },
                ),
            ),
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth(0.72f).padding(18.dp),
        ) {
            Text(
                item.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (hero.meta.isNotBlank()) {
                Text(
                    hero.meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            hero.plot?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (focused) MaterialTheme.colorScheme.primary else Color.White)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = if (focused) Color.White else Color(0xFF1A1530)
                Icon(Icons.Filled.PlayArrow, null, tint = ink, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.hero_watch), style = MaterialTheme.typography.labelMedium, color = ink)
            }
        }
        if (picks.size > 1) {
            Row(
                Modifier.align(Alignment.TopEnd).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                picks.indices.forEach { i ->
                    Box(
                        Modifier
                            .size(if (i == index.intValue) 14.dp else 5.dp, 5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White.copy(alpha = if (i == index.intValue) 0.95f else 0.4f)),
                    )
                }
            }
        }
    }
}

/** One of the four section buttons beside the banner: icon, name and count on its colour. */
@Composable
private fun SectionChip(tab: Tab, count: Int, color: Color, modifier: Modifier, onTab: (Tab) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxHeight()
            .clip(shape)
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.45f), Color(0xFF1A1530))))
            .border(2.dp, if (focused) Color.White else Color.White.copy(alpha = 0.12f), shape)
            .clickable(interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current) { onTab(tab) }
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (tab == Tab.FAVORITES) {
            Icon(Icons.Filled.Favorite, null, tint = Color.White, modifier = Modifier.size(30.dp))
        } else {
            NavIcon(tab.ordinal, true, Color.White, 30.dp)
        }
        Column {
            Text(
                stringResource(tab.label),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.items_count_fmt, count),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
            )
        }
    }
}

/** "Continue watching" as a short wide card, so three or four fit across. */
@Composable
internal fun WideResumeCard(e: ResumeEntry, onClick: () -> Unit, onRemove: () -> Unit) {
    val seriesName = e.title.substringBefore(" · ", "")
    val episodeName = if (seriesName.isNotEmpty()) e.title.substringAfter(" · ") else e.title
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.width(168.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(88.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(2.dp, if (focused) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
                .clickable(interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Initials(e.title)
            if (e.image != null) {
                AsyncImage(
                    model = e.image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(17.dp)).background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(R.string.remove_from_continue),
                    tint = Color.White,
                    modifier = Modifier.size(15.dp),
                )
            }
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                    .background(Color.Black.copy(alpha = 0.5f)),
            ) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(e.progress).background(MaterialTheme.colorScheme.primary))
            }
        }
        Text(
            episodeName,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
    }
}
