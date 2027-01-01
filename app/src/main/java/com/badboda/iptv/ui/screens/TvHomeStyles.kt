package com.badboda.iptv.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.badboda.iptv.BadbodaApp
import com.badboda.iptv.R
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.Library
import com.badboda.iptv.data.ResumeEntry
import com.badboda.iptv.data.favKey
import com.badboda.iptv.ui.UiState
import com.badboda.iptv.ui.theme.LocalAppStyle
import com.badboda.iptv.ui.theme.LocalLightEffects
import com.badboda.iptv.ui.theme.focusScale
import kotlinx.coroutines.delay

// The two extra TV home looks (picked in Settings): "Cinematic" (a big film backdrop at the top,
// rows under it) and "Glass" (colour blobs, a floating rail and one rounded glass panel).
// Both are cheap to draw: no live blur, gradients drawn once, one backdrop image at a time.

/** What the hero shows: TMDB backdrop / story when there's a token, else the poster alone. */
internal data class HeroInfo(
    val item: Item,
    val backdrop: String?,
    val plot: String?,
    val meta: String,
)

/** Today's featured titles: movies and series with artwork, a fresh mix each day. */
@Composable
internal fun rememberHeroPicks(lib: Library?): List<Item> = remember(lib) {
    val day = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR).toLong()
    val recent = recentItems(lib, 40).filter { !it.logo.isNullOrBlank() }
    val pool = recent.ifEmpty {
        lib?.let { (it.movies + it.series).filter { i -> !i.logo.isNullOrBlank() } }.orEmpty()
    }
    pool.shuffled(java.util.Random(day)).take(8)
}

@Composable
internal fun rememberHeroInfo(item: Item): HeroInfo {
    val context = LocalContext.current
    val basic = remember(item) {
        HeroInfo(item, null, null, listOf(kindLabel(context, item), item.group).filter { it.isNotBlank() }.joinToString(" · "))
    }
    val info by produceState(basic, item) {
        // The same slot can be given another title (rotating banners): start from its own basics.
        value = basic
        val tmdb = (context.applicationContext as BadbodaApp).repo.tmdb
        if (!tmdb.enabled) return@produceState
        runCatching {
            val tv = item.kind == ContentKind.SERIES
            val m = tmdb.match(item.name, tv) ?: return@runCatching
            val d = (if (tv) tmdb.tv(m.id) else tmdb.movie(m.id)) ?: return@runCatching
            val meta = listOfNotNull(
                kindLabel(context, item),
                d.genre?.substringBefore(',')?.substringBefore('،')?.trim(),
                d.year,
                d.rating?.let { "★ $it" },
            ).filter { it.isNotBlank() }.joinToString(" · ")
            value = HeroInfo(item, d.backdrop, d.plot, meta)
        }
    }
    return info
}

private fun kindLabel(context: android.content.Context, item: Item): String = context.getString(
    if (item.kind == ContentKind.SERIES) R.string.badge_series else R.string.badge_movie,
)

/** Moves to the next featured title every 8 s, unless the remote is on the hero's buttons. */
@Composable
private fun rememberHeroIndex(count: Int, paused: Boolean): androidx.compose.runtime.MutableIntState {
    val index = remember(count) { mutableIntStateOf(0) }
    LaunchedEffect(count, paused, index.intValue) {
        if (count < 2 || paused) return@LaunchedEffect
        delay(8000)
        index.intValue = (index.intValue + 1) % count
    }
    return index
}

// ------------------------------------------------------------------ buttons

/** Pill button for the hero: white when it's the main action, glass otherwise; focus = accent + ring. */
@Composable
private fun HeroButton(
    text: String?,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: (Boolean) -> Unit = {},
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocus(focused) }
    val light = LocalLightEffects.current
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "heroBtn")
    val accent = Color(0xFF7A55F5) // strong purple: white text stays readable on it
    val bg = when {
        focused -> accent
        primary -> Color.White
        else -> Color.White.copy(alpha = 0.14f)
    }
    val fg = when {
        focused -> Color.White
        primary -> Color(0xFF140E28)
        else -> Color.White
    }
    Row(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .focusScale { if (light) 1f else scale }
            .height(50.dp)
            .clip(CircleShape)
            .background(bg)
            .border(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = if (text == null) 13.dp else 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        if (text != null) Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
private fun Dots(count: Int, index: Int, modifier: Modifier = Modifier) {
    if (count < 2) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            Box(
                Modifier
                    .height(6.dp)
                    .width(if (i == index) 24.dp else 6.dp)
                    .clip(CircleShape)
                    .background(if (i == index) Color.White else Color.White.copy(alpha = 0.4f)),
            )
        }
    }
}

// ------------------------------------------------------------------ cinematic

/**
 * Cinematic: the featured title's backdrop fills the top of the screen (behind the rail too),
 * fading into the page; its name, story and buttons sit on the left, the usual rows below.
 */
@Composable
internal fun CinematicHome(
    lib: Library?,
    state: UiState,
    resume: List<ResumeEntry>,
    favorites: List<Item>,
    onResume: (ResumeEntry) -> Unit,
    onRemoveResume: (ResumeEntry) -> Unit,
    onPlay: (List<Item>, Int) -> Unit,
    onLongPress: (Item) -> Unit,
    backdrop: (HeroInfo?) -> Unit,
) {
    val picks = rememberHeroPicks(lib)
    var heroFocused by remember { mutableStateOf(false) }
    val index = rememberHeroIndex(picks.size, heroFocused)
    val hero = picks.getOrNull(index.intValue)?.let { rememberHeroInfo(it) }
    LaunchedEffect(hero) { backdrop(hero) }

    HomeRows(
        lib = lib,
        state = state,
        resume = resume,
        favorites = favorites,
        onResume = onResume,
        onRemoveResume = onRemoveResume,
        onPlay = onPlay,
        onLongPress = onLongPress,
        header = {
            // Always the first item (even before the playlist loads), so the page opens at the top.
            item(key = "hero") {
                if (hero == null) {
                    Spacer(Modifier.fillMaxWidth().height(380.dp))
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .height(380.dp)
                            .padding(start = 8.dp, top = 20.dp),
                    ) {
                        Spacer(Modifier.weight(1f))
                        Crossfade(hero, animationSpec = tween(500), label = "heroText") { h ->
                            HeroText(h, Modifier.widthIn(max = 620.dp))
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            HeroButton(
                                stringResource(R.string.hero_watch),
                                Icons.Filled.PlayArrow,
                                primary = true,
                                onClick = { onPlay(listOf(hero.item), 0) },
                                onFocus = { heroFocused = it },
                            )
                            HeroButton(
                                null,
                                Icons.Filled.MoreVert,
                                primary = false,
                                onClick = { onLongPress(hero.item) },
                                onFocus = { heroFocused = it },
                            )
                            if (picks.size > 1) {
                                HeroButton(
                                    null,
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    primary = false,
                                    onClick = { index.intValue = (index.intValue - 1 + picks.size) % picks.size },
                                    onFocus = { heroFocused = it },
                                )
                                HeroButton(
                                    null,
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    primary = false,
                                    onClick = { index.intValue = (index.intValue + 1) % picks.size },
                                    onFocus = { heroFocused = it },
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Dots(picks.size, index.intValue)
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                }
            }
        },
    )
}

@Composable
private fun HeroText(h: HeroInfo, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (h.meta.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.trending),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .background(Color(0xFF7A55F5), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
                Text(h.meta, color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(
            h.item.name,
            color = Color.White,
            fontSize = 46.sp,
            lineHeight = 50.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!h.plot.isNullOrBlank()) {
            Text(
                h.plot,
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 16.sp,
                lineHeight = 24.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The cinematic backdrop: drawn under everything, top of the screen, fading to the page colour. */
@Composable
internal fun BoxScope.CinematicBackdrop(hero: HeroInfo?) {
    val base = LocalAppStyle.current.base
    Crossfade(hero, animationSpec = tween(700), modifier = Modifier.fillMaxWidth().fillMaxHeight(0.72f), label = "backdrop") { h ->
        Box(Modifier.fillMaxSize()) {
            val image = h?.backdrop ?: h?.item?.logo
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier.fillMaxSize().drawWithCache {
                    val side = Brush.horizontalGradient(
                        0f to base.copy(alpha = 0.95f),
                        0.38f to base.copy(alpha = 0.7f),
                        0.7f to base.copy(alpha = 0.1f),
                        1f to Color.Transparent,
                    )
                    val bottom = Brush.verticalGradient(
                        0f to base.copy(alpha = 0.35f),
                        0.55f to Color.Transparent,
                        1f to base,
                    )
                    onDrawBehind {
                        drawRect(side)
                        drawRect(bottom)
                    }
                },
            )
        }
    }
}

// ------------------------------------------------------------------ glass

/** Glass look: soft purple / pink colour blobs (drawn once, no blur). */
internal fun Modifier.glassBackground(): Modifier = this.drawWithCache {
    val w = size.width
    val h = size.height
    val r = maxOf(w, h)
    val blobs = listOf(
        Triple(Offset(w * 0.2f, h * 0.2f), r * 0.45f, Color(0xFF6B3FD6)),
        Triple(Offset(w * 0.85f, h * 0.85f), r * 0.5f, Color(0xFFB0466E)),
        Triple(Offset(w * 0.8f, h * 0.12f), r * 0.32f, Color(0xFF3C1F86)),
    ).map { (c, rad, col) -> Brush.radialGradient(listOf(col.copy(alpha = 0.85f), col.copy(alpha = 0f)), center = c, radius = rad) }
    onDrawBehind {
        drawRect(Color(0xFF1A0F30))
        blobs.forEach { drawRect(it) }
        drawRect(Color(0x590A0714))
    }
}

/** One rounded glass panel: light frosted fill and a thin bright edge. */
internal fun Modifier.glassPanel(corner: Int = 32): Modifier {
    val shape = RoundedCornerShape(corner.dp)
    return this
        .clip(shape)
        .background(Color.White.copy(alpha = 0.07f))
        .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
}

/**
 * Glass home: on the left "New series" tiles and a Continue watching list; on the right the
 * trending card (rotates, with arrows) and "You might like", then the usual rows.
 */
@Composable
internal fun GlassHome(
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
    var heroFocused by remember { mutableStateOf(false) }
    val index = rememberHeroIndex(picks.size, heroFocused)
    val hero = picks.getOrNull(index.intValue)?.let { rememberHeroInfo(it) }
    val newSeries = remember(lib) {
        val s = lib?.series.orEmpty().filter { !it.logo.isNullOrBlank() }
        (if (s.any { it.added > 0 }) s.sortedByDescending { it.added } else s.asReversed()).take(2)
    }
    val because = remember(lib, resume) { becauseYouWatched(lib, resume) }
    val mightLike = remember(lib, because) { because?.second ?: recentItems(lib, 30).drop(8).take(15) }

    // Narrow screens (a tablet held upright): one column, the side lists become rows.
    val twoColumns = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 900
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        // Left column
        if (twoColumns) LazyColumn(
            Modifier.width(290.dp).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 6.dp),
        ) {
            if (newSeries.isNotEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().glassPanel(24).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(stringResource(R.string.new_series), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                        newSeries.forEachIndexed { i, s -> WideTile(s) { onPlay(newSeries, i) } }
                    }
                }
            }
            if (resume.isNotEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().glassPanel(24).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(stringResource(R.string.continue_watching), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                        resume.take(5).forEach { e -> ResumeLine(e) { onResume(e) } }
                    }
                }
            }
        }
        // Right column
        HomeRows(
            lib = lib,
            state = state,
            resume = if (twoColumns) emptyList() else resume, // two columns: shown on the left
            favorites = favorites,
            onResume = onResume,
            onRemoveResume = onRemoveResume,
            onPlay = onPlay,
            onLongPress = onLongPress,
            modifier = Modifier.weight(1f),
            skipRecentAdded = true,
            header = {
                item(key = "hero") {
                    if (hero == null) {
                        Spacer(Modifier.fillMaxWidth().height(320.dp))
                    } else {
                        GlassHeroCard(
                            hero = hero,
                            count = picks.size,
                            index = index.intValue,
                            onWatch = { onPlay(listOf(hero.item), 0) },
                            onMore = { onLongPress(hero.item) },
                            onPrev = { index.intValue = (index.intValue - 1 + picks.size) % picks.size },
                            onNext = { index.intValue = (index.intValue + 1) % picks.size },
                            onFocus = { heroFocused = it },
                        )
                    }
                }
                if (!twoColumns && newSeries.isNotEmpty()) {
                    item(key = "new-title") { TvSection(stringResource(R.string.new_series)) }
                    item(key = "new") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            newSeries.forEachIndexed { i, s ->
                                Box(Modifier.weight(1f)) { WideTile(s) { onPlay(newSeries, i) } }
                            }
                        }
                    }
                }
                if (mightLike.isNotEmpty()) {
                    item(key = "like-title") { TvSection(stringResource(R.string.you_might_like)) }
                    item(key = "like") { CardRow(mightLike, state, onPlay, onLongPress) }
                }
            },
        )
    }
}

@Composable
private fun GlassHeroCard(
    hero: HeroInfo,
    count: Int,
    index: Int,
    onWatch: () -> Unit,
    onMore: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onFocus: (Boolean) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(320.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2A1450), Color(0xFFB0466E), Color(0xFFF29A5C)))),
    ) {
        Crossfade(hero, animationSpec = tween(600), label = "glassHero") { h ->
            Box(Modifier.fillMaxSize()) {
                val image = h.backdrop ?: h.item.logo
                if (image != null) {
                    AsyncImage(
                        model = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(
                            0f to Color(0xD90E091A),
                            0.45f to Color(0x660E091A),
                            0.75f to Color.Transparent,
                        ),
                    ),
                )
                HeroText(h, Modifier.padding(start = 26.dp, top = 22.dp, end = 26.dp).widthIn(max = 520.dp))
            }
        }
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = 26.dp, bottom = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HeroButton(stringResource(R.string.hero_watch), Icons.Filled.PlayArrow, primary = true, onClick = onWatch, onFocus = onFocus)
            HeroButton(null, Icons.Filled.MoreVert, primary = false, onClick = onMore, onFocus = onFocus)
        }
        if (count > 1) {
            Row(
                Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dots(count, index)
                Spacer(Modifier.width(4.dp))
                HeroButton(null, Icons.AutoMirrored.Filled.KeyboardArrowLeft, primary = false, onClick = onPrev, onFocus = onFocus)
                HeroButton(null, Icons.AutoMirrored.Filled.KeyboardArrowRight, primary = false, onClick = onNext, onFocus = onFocus)
            }
        }
    }
}

/** 16:9 picture tile with the title and a white play circle (Glass "New series"). */
@Composable
private fun WideTile(item: Item, onClick: () -> Unit) {
    com.badboda.iptv.ui.FocusCard(onClick = onClick, corner = 16.dp, focusedScale = 1.05f, modifier = Modifier.fillMaxWidth()) { _ ->
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color(0xFF2A1450))) {
            AsyncImage(
                model = item.logo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xCC000000))))
            Text(
                item.name,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 54.dp, bottom = 10.dp),
            )
            PlayCircle(Modifier.align(Alignment.BottomEnd).padding(10.dp))
        }
    }
}

@Composable
private fun PlayCircle(modifier: Modifier = Modifier) {
    Box(modifier.size(34.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.PlayArrow, null, tint = Color(0xFF140E28), modifier = Modifier.size(20.dp))
    }
}

/** Continue watching as a compact list line: thumbnail, title, progress, play circle. */
@Composable
private fun ResumeLine(e: ResumeEntry, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) accent.copy(alpha = 0.35f) else Color.Transparent)
            .border(if (focused) 2.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(width = 64.dp, height = 44.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF3A1446))) {
            if (e.image != null) {
                AsyncImage(e.image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(e.title.substringBefore(" · "), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = e.title.substringAfter(" · ", "")
            if (sub.isNotBlank()) Text(sub, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxWidth(e.progress).fillMaxHeight().background(accent))
            }
        }
        PlayCircle(Modifier.graphicsLayer { scaleX = 0.85f; scaleY = 0.85f })
    }
}

// ------------------------------------------------------------------ shared rows

@Composable
private fun CardRow(list: List<Item>, state: UiState, onPlay: (List<Item>, Int) -> Unit, onLongPress: (Item) -> Unit) {
    val favIds = state.favorites
    val sourceId = state.active?.id.orEmpty()
    LazyRow(
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        itemsIndexed(list, key = { _, it -> it.id }) { i, item ->
            GlowCard(
                item = item,
                favorite = favKey(sourceId, item) in favIds,
                onClick = { onPlay(list, i) },
                onLongClick = { onLongPress(item) },
                width = if (item.kind == ContentKind.LIVE) 150.dp else 122.dp,
            )
        }
    }
}

/** Continue watching, Favorites, Recent channels, Recently added, "Because you watched" — under [header]. */
@Composable
private fun HomeRows(
    lib: Library?,
    state: UiState,
    resume: List<ResumeEntry>,
    favorites: List<Item>,
    onResume: (ResumeEntry) -> Unit,
    onRemoveResume: (ResumeEntry) -> Unit,
    onPlay: (List<Item>, Int) -> Unit,
    onLongPress: (Item) -> Unit,
    modifier: Modifier = Modifier,
    skipRecentAdded: Boolean = false,
    header: LazyListScope.() -> Unit,
) {
    val context = LocalContext.current
    val recent = remember(lib) { recentItems(lib, 20) }
    val because = remember(lib, resume) { becauseYouWatched(lib, resume) }
    val recentVersion = com.badboda.iptv.data.RecentChannels.version.intValue
    val recentChannels = remember(lib, recentVersion) { com.badboda.iptv.data.RecentChannels.items(context, lib?.live.orEmpty()) }
    val tContinue = stringResource(R.string.continue_watching)
    val tFav = stringResource(R.string.tab_favorites)
    val tRecentCh = stringResource(R.string.recent_channels)
    val tRecent = stringResource(R.string.recently_added)
    val tBecause = because?.let { stringResource(R.string.because_you_watched_fmt, it.first) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        header()
        if (resume.isNotEmpty()) {
            item(key = "cont-title") { TvSection(tContinue) }
            item(key = "cont") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(resume, key = { it.url }) { e ->
                        ResumeCard(e, onClick = { onResume(e) }, onRemove = { onRemoveResume(e) })
                    }
                }
            }
        }
        fun row(key: String, title: String, list: List<Item>) {
            if (list.isEmpty()) return
            item(key = "$key-title") { TvSection(title) }
            item(key = key) { CardRow(list, state, onPlay, onLongPress) }
        }
        row("fav", tFav, favorites)
        row("rch", tRecentCh, recentChannels)
        if (!skipRecentAdded) row("recent", tRecent, recent)
        if (because != null && tBecause != null && !skipRecentAdded) row("because", tBecause, because.second)
    }
}
