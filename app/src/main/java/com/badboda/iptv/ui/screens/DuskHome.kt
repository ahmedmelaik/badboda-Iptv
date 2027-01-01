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
import androidx.compose.material.icons.filled.Add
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
import com.badboda.iptv.ui.theme.GoldInk
import com.badboda.iptv.ui.theme.GoldText
import com.badboda.iptv.ui.theme.goldGlass
import kotlinx.coroutines.delay

/** Small spaced-out capitals above a title ("SERIES · DRAMA · 2024"). */
private val Tagline = TextStyle(fontSize = 11.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp)

/**
 * Dusk theme, phone home: a full-bleed featured film at the top (swipe or wait for the next),
 * then the same shelves as the usual phone home.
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
    val because = remember(lib, resume) { becauseYouWatched(lib, resume) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val recentVersion = com.badboda.iptv.data.RecentChannels.version.intValue
    val recentChannels = remember(lib, recentVersion) { com.badboda.iptv.data.RecentChannels.items(context, lib?.live.orEmpty()) }
    val sourceId = state.active?.id.orEmpty()
    val heroHeight = (LocalConfiguration.current.screenHeightDp * 0.68f).dp

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomInset + 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
                        DuskHeroPage(picks[page], onFavorite = { onLongPress(picks[page]) }) { onPlay(listOf(picks[page]), 0) }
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
                        color = GoldText,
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
        // After the hero: the same shelves as the usual phone home.
        if (resume.isNotEmpty()) {
            item { DuskSectionTitle(context.getString(R.string.continue_watching), null, context.getString(R.string.items_count_fmt, resume.size)) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(resume, key = { it.url }) { e ->
                        ResumeCard(e, onClick = { onResume(e) }, onRemove = { onRemoveResume(e) })
                    }
                }
            }
        }
        val playOne: (Item) -> Unit = { onPlay(listOf(it), 0) }
        if (favorites.isNotEmpty()) {
            item { DuskSectionTitle(context.getString(R.string.tab_favorites), { onTab(Tab.FAVORITES) }) }
            item { PosterRow(favorites, playOne) }
        }
        if (recentChannels.isNotEmpty()) {
            item { DuskSectionTitle(context.getString(R.string.recent_channels), null) }
            item { PosterRow(recentChannels, playOne) }
        }
        if (recent.isNotEmpty()) {
            item { DuskSectionTitle(context.getString(R.string.recently_added), { onTab(Tab.MOVIES) }) }
            item { PosterRow(recent, playOne) }
        }
        if (because != null) {
            item { DuskSectionTitle(context.getString(R.string.because_you_watched_fmt, because.first), null) }
            item { PosterRow(because.second, playOne) }
        }
    }
}

/** One featured film filling the top of the screen: picture, spaced tagline, big serif title, Watch. */
@Composable
private fun DuskHeroPage(item: Item, onFavorite: () -> Unit, onWatch: () -> Unit) {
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .goldGlass(primary = true)
                        .clickable(onClick = onWatch)
                        .padding(horizontal = 24.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.PlayArrow, null, tint = GoldInk, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.hero_watch), style = MaterialTheme.typography.labelLarge, color = GoldInk)
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(42.dp).goldGlass(primary = false).clickable(onClick = onFavorite),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Add, stringResource(R.string.tab_favorites), tint = GoldText, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun DuskSectionTitle(title: String, onSeeAll: (() -> Unit)?, trailing: String? = null) {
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
        if (trailing != null && onSeeAll == null) {
            Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onSeeAll != null) {
            Text(
                stringResource(R.string.view_all) + " ›",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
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
