package com.badboda.iptv.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.Library
import com.badboda.iptv.data.ResumeEntry
import com.badboda.iptv.data.favKey
import com.badboda.iptv.ui.Initials
import com.badboda.iptv.ui.UiState
import com.badboda.iptv.ui.theme.DuskSerif
import kotlinx.coroutines.delay

/** Small spaced-out capitals above a title ("SERIES · DRAMA · 2024"). */
private val Tagline = TextStyle(fontSize = 11.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp)

/**
 * Dusk theme, phone home: a full-bleed featured film at the top (swipe or wait for the next),
 * then poster rows with the names over the pictures, mood chips and the usual shelves.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DuskHomeFeed(
    lib: Library?,
    state: UiState,
    resume: List<ResumeEntry>,
    favorites: List<Item>,
    bottomInset: Dp,
    onPlay: (List<Item>, Int) -> Unit,
    onLongPress: (Item) -> Unit,
    onResume: (ResumeEntry) -> Unit,
    onRemoveResume: (ResumeEntry) -> Unit,
    onTab: (Tab) -> Unit,
    onSearch: () -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
) {
    val picks = rememberHeroPicks(lib)
    val recent = remember(lib) { recentItems(lib, 20) }
    val series = remember(lib) { recentItems(lib?.copy(movies = emptyList(), live = emptyList()), 20) }
    val because = remember(lib, resume) { becauseYouWatched(lib, resume) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val recentVersion = com.badboda.iptv.data.RecentChannels.version.intValue
    val recentChannels = remember(lib, recentVersion) { com.badboda.iptv.data.RecentChannels.items(context, lib?.live.orEmpty()) }
    // Moods = the movie categories with the most titles.
    val moods = remember(lib) {
        lib?.movies.orEmpty().groupingBy { it.group }.eachCount()
            .filterKeys { it.isNotBlank() }.entries.sortedByDescending { it.value }.take(10).map { it.key }
    }
    var mood by rememberSaveable { mutableStateOf<String?>(null) }
    val moodItems = remember(lib, mood) {
        val m = mood
        if (m == null) recentItems(lib?.copy(series = emptyList(), live = emptyList()), 20)
        else lib?.movies.orEmpty().filter { it.group == m }.take(30)
    }
    val sourceId = state.active?.id.orEmpty()
    val heroHeight = (LocalConfiguration.current.screenHeightDp * 0.68f).dp

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomInset + 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        fun posterRow(list: List<Item>, title: String, seeAll: Tab?) {
            if (list.isEmpty()) return
            item { DuskSectionTitle(title, seeAll?.let { { onTab(it) } }) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(list, key = { _, it -> it.id }) { i, item ->
                        if (item.kind == ContentKind.LIVE) {
                            GlowCard(
                                item = item,
                                favorite = favKey(sourceId, item) in state.favorites,
                                onClick = { onPlay(list, i) },
                                onLongClick = { onLongPress(item) },
                                width = 120.dp,
                            )
                        } else {
                            DuskPoster(item, onClick = { onPlay(list, i) }, onLongClick = { onLongPress(item) })
                        }
                    }
                }
            }
        }

        item {
            Box(Modifier.fillMaxWidth().height(heroHeight)) {
                if (picks.isNotEmpty()) {
                    val pager = rememberPagerState { picks.size }
                    LaunchedEffect(pager.currentPage, pager.isScrollInProgress) {
                        if (picks.size < 2 || pager.isScrollInProgress) return@LaunchedEffect
                        delay(8000)
                        pager.animateScrollToPage((pager.currentPage + 1) % picks.size)
                    }
                    HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                        DuskHeroPage(picks[page]) { onPlay(listOf(picks[page]), 0) }
                    }
                    Row(
                        Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        picks.indices.forEach { i ->
                            val on = i == pager.currentPage
                            Box(
                                Modifier
                                    .size(if (on) 18.dp else 6.dp, 4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (on) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.35f)),
                            )
                        }
                    }
                }
                // Top bar over the picture.
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 12.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "BOD TV",
                        style = TextStyle(fontFamily = DuskSerif, fontSize = 20.sp, letterSpacing = 5.sp),
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Filled.Search, stringResource(R.string.search), tint = Color.White)
                    }
                    IconButton(onClick = onDownloads) {
                        Icon(AppIcons.Download, stringResource(R.string.downloads), tint = Color.White)
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Settings, stringResource(R.string.playlists), tint = Color.White)
                    }
                    ProfileButton(size = 32.dp)
                }
            }
        }
        if (resume.isNotEmpty()) {
            item { DuskSectionTitle(context.getString(R.string.continue_watching), null) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(resume, key = { it.url }) { e ->
                        WideResumeCard(e, onClick = { onResume(e) }, onRemove = { onRemoveResume(e) })
                    }
                }
            }
        }
        posterRow(recent, context.getString(R.string.dusk_trending), Tab.MOVIES)
        if (moods.size > 1) {
            item { DuskSectionTitle(context.getString(R.string.dusk_mood), null) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { MoodChip(context.getString(R.string.all), mood == null) { mood = null } }
                    items(moods) { m -> MoodChip(m, mood == m) { mood = m } }
                }
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(moodItems, key = { _, it -> it.id }) { i, item ->
                        DuskPoster(item, onClick = { onPlay(moodItems, i) }, onLongClick = { onLongPress(item) })
                    }
                }
            }
        }
        posterRow(favorites, context.getString(R.string.tab_favorites), Tab.FAVORITES)
        posterRow(series, context.getString(R.string.new_series), Tab.SERIES)
        posterRow(recentChannels, context.getString(R.string.recent_channels), Tab.LIVE)
        if (because != null) posterRow(because.second, context.getString(R.string.because_you_watched_fmt, because.first), null)
    }
}

/** One featured film filling the top of the screen: picture, spaced tagline, big serif title, Watch. */
@Composable
private fun DuskHeroPage(item: Item, onWatch: () -> Unit) {
    val hero = rememberHeroInfo(item)
    val bg = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize().clickable(onClick = onWatch)) {
        AsyncImage(
            model = hero.backdrop ?: item.logo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.45f),
                    0.25f to Color.Transparent,
                    0.55f to bg.copy(alpha = 0.35f),
                    0.85f to bg.copy(alpha = 0.92f),
                    1f to bg,
                ),
            ),
        )
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.82f).padding(start = 24.dp, bottom = 26.dp)) {
            if (hero.meta.isNotBlank()) {
                Text(hero.meta.uppercase(), style = Tagline, color = Color.White.copy(alpha = 0.8f), maxLines = 2)
                Spacer(Modifier.height(10.dp))
            }
            Text(
                item.name,
                style = TextStyle(fontFamily = DuskSerif, fontSize = 40.sp, lineHeight = 44.sp),
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onWatch)
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.hero_watch), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
private fun DuskSectionTitle(title: String, onSeeAll: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = TextStyle(fontFamily = DuskSerif, fontSize = 21.sp),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onSeeAll != null) {
            Text(
                stringResource(R.string.dusk_see_all),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSeeAll).padding(8.dp),
            )
        }
    }
}

/** Poster with the name written over its lower part, in the serif. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DuskPoster(item: Item, onClick: () -> Unit, onLongClick: () -> Unit, width: Dp = 116.dp) {
    Box(
        Modifier
            .width(width)
            .height(width * 1.5f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Initials(item.name)
        if (!item.logo.isNullOrBlank()) {
            AsyncImage(item.logo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)),
            ),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(
                item.name,
                style = TextStyle(fontFamily = DuskSerif, fontSize = 16.sp, lineHeight = 18.sp),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.group.isNotBlank()) {
                Text(
                    item.group,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MoodChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) colors.onPrimary else colors.onBackground,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) colors.primary else colors.surfaceVariant)
            .border(1.dp, if (selected) Color.Transparent else colors.outline, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** Dusk movie / series page top: the picture from the very top, tagline, serif title, details. */
@Composable
internal fun DuskDetailHero(
    title: String,
    poster: String?,
    backdrop: String?,
    meta: List<String>,
    genre: String?,
    onBack: () -> Unit,
) {
    val bg = MaterialTheme.colorScheme.background
    val height = (LocalConfiguration.current.screenHeightDp * 0.62f).dp
    Box(Modifier.fillMaxWidth().height(height)) {
        AsyncImage(
            model = backdrop ?: poster,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.45f),
                    0.25f to Color.Transparent,
                    0.6f to bg.copy(alpha = 0.4f),
                    0.9f to bg.copy(alpha = 0.95f),
                    1f to bg,
                ),
            ),
        )
        IconButton(
            onClick = onBack,
            modifier = Modifier.statusBarsPadding().padding(8.dp).background(Color.Black.copy(alpha = 0.3f), CircleShape),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = Color.White)
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 8.dp)) {
            if (!genre.isNullOrBlank()) {
                Text(genre.uppercase(), style = Tagline, color = Color.White.copy(alpha = 0.8f), maxLines = 2)
                Spacer(Modifier.height(10.dp))
            }
            Text(
                title,
                style = TextStyle(fontFamily = DuskSerif, fontSize = 38.sp, lineHeight = 42.sp),
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    meta.joinToString("  ·  "),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
