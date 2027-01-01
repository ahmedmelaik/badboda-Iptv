package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.focusScale
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import com.badboda.iptv.ui.theme.LocalAppStyle
import com.badboda.iptv.ui.theme.softCard
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.Library
import com.badboda.iptv.data.ResumeEntry
import com.badboda.iptv.ui.Initials
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** Material icons that are not in material-icons-core. */
object AppIcons {
    private fun icon(name: String, d: String) = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(pathData = addPathNodes(d), fill = SolidColor(Color.Black)).build()

    val LiveTv = icon(
        "LiveTv",
        "M21 6h-7.59l3.29-3.29L16 2l-4 4-4-4-.71.71L10.59 6H3c-1.1 0-2 .89-2 2v12c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V8c0-1.11-.9-2-2-2zm0 14H3V8h18v12zM9 10v8l7-4z",
    )
    val Movie = icon(
        "Movie",
        "M18 4l2 4h-3l-2-4h-2l2 4h-3l-2-4H8l2 4H7L5 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V4h-4z",
    )
    val Subtitles = icon(
        "Subtitles",
        "M20 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zM4 12h4v2H4v-2zm10 6H4v-2h10v2zm6 0h-4v-2h4v2zm0-4H10v-2h10v2z",
    )
    val Pause = icon("Pause", "M6 19h4V5H6v14zm8-14v14h4V5h-4z")
    val Replay = icon("Replay", "M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 8s8-3.58 8-8-3.58-8-8-8z")
    val Forward = icon("Forward", "M12 5V1l5 5-5 5V7c-3.31 0-6 2.69-6 6s2.69 6 6 6 6-2.69 6-6h2c0 4.42-3.58 8-8 8s-8-3.58-8-8 3.58-8 8-8z")
    val VolumeUp = icon(
        "VolumeUp",
        "M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z",
    )
    val VolumeOff = icon(
        "VolumeOff",
        "M16.5 12c0-1.77-1.02-3.29-2.5-4.03v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51C20.63 14.91 21 13.5 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3L3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06c1.38-.31 2.63-.95 3.69-1.81L19.73 21 21 19.73l-9-9L4.27 3zM12 4L9.91 6.09 12 8.18V4z",
    )
    val SkipNext = icon("SkipNext", "M6 18L14.5 12L6 6Z M16 6H18V18H16Z")
    val SkipPrevious = icon("SkipPrevious", "M6 6H8V18H6Z M9.5 12L18 18V6Z")
    val Mic = icon(
        "Mic",
        "M12 14c1.66 0 2.99-1.34 2.99-3L15 5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z",
    )
    val Timer = icon(
        "Timer",
        "M15 1H9v2h6V1zm-4 13h2V8h-2v6zm8.03-6.61l1.42-1.42c-.43-.51-.9-.99-1.41-1.41l-1.42 1.42C16.07 4.74 14.12 4 12 4c-4.97 0-9 4.03-9 9s4.02 9 9 9 9-4.03 9-9c0-2.12-.74-4.07-1.97-5.61zM12 20c-3.87 0-7-3.13-7-7s3.13-7 7-7 7 3.13 7 7-3.13 7-7 7z",
    )
    val Audio = icon("Audio", "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z")
    val Cast = icon(
        "Cast",
        "M21 3H3c-1.1 0-2 .9-2 2v3h2V5h18v14h-7v2h7c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zM1 18v3h3c0-1.66-1.34-3-3-3zm0-4v2c2.76 0 5 2.24 5 5h2c0-3.87-3.13-7-7-7zm0-4v2c4.97 0 9 4.03 9 9h2c0-6.08-4.93-11-11-11z",
    )
    val OpenInNew = icon(
        "OpenInNew",
        "M19 19H5V5h7V3H5c-1.11 0-2 .9-2 2v14c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z",
    )
    val AspectRatio = icon(
        "AspectRatio",
        "M19 12h-2v3h-3v2h5v-5zM7 9h3V7H5v5h2V9zm14-6H3c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16.01H3V4.99h18v14.02z",
    )
    val Pip = icon(
        "Pip",
        "M19 7h-8v6h8V7zm2-4H3c-1.1 0-2 .9-2 2v14c0 1.1.9 1.98 2 1.98h18c1.1 0 2-.88 2-1.98V5c0-1.1-.9-2-2-2zm0 16.01H3V4.98h18v14.03z",
    )
    val Download = icon("Download", "M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z")
    val Series = icon(
        "Series",
        "M4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6zm16-4H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-8 12.5v-9l6 4.5-6 4.5z",
    )
}

private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t

/** Newest movies + series (by "added" date when the provider sends it). */
internal fun recentItems(lib: Library?, count: Int = 15): List<Item> {
    if (lib == null) return emptyList()
    return newestOf(lib).take(count)
}

/** Most this app ever shows of "recently added" (the hero takes 40). */
private const val NEWEST_MAX = 40

/** Newest movies / series per library, worked out once and shared by every home row. */
private val newestCache = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Library, List<Item>>())

/**
 * The [NEWEST_MAX] newest titles without sorting the whole library: one pass keeping the best
 * 40 in a small heap (a big playlist has 100k+ titles; a full sort stalls a TV box).
 */
private fun newestOf(lib: Library): List<Item> = newestCache.getOrPut(lib) {
    val dated = lib.movies.any { it.added > 0 } || lib.series.any { it.added > 0 }
    if (!dated) {
        // No dates: the playlist's own order, last ones first (as before).
        (lib.series.asReversed().asSequence() + lib.movies.asReversed().asSequence()).take(NEWEST_MAX).toList()
    } else {
        // Same order as a full stable sort: newest first, ties in playlist order.
        val worstFirst = compareBy<IndexedValue<Item>>({ it.value.added }, { -it.index })
        val heap = java.util.PriorityQueue(NEWEST_MAX + 1, worstFirst)
        (lib.movies.asSequence() + lib.series.asSequence()).withIndex().forEach { iv ->
            if (heap.size < NEWEST_MAX) heap.add(iv)
            else if (worstFirst.compare(iv, heap.peek()) > 0) { heap.poll(); heap.add(iv) }
        }
        heap.sortedWith(worstFirst.reversed()).map { it.value }
    }
}

/** Suggestions: more from the category of something the user watched recently. */
internal fun becauseYouWatched(lib: Library?, resume: List<ResumeEntry>): Pair<String, List<Item>>? {
    if (lib == null) return null
    for (e in resume.take(6)) {
        val seriesName = e.title.substringBefore(" · ")
        val source = lib.movies.firstOrNull { it.url == e.url }
            ?: lib.series.firstOrNull { it.name == seriesName }
            ?: continue
        if (source.group.isBlank()) continue
        val pool = (if (source.kind == ContentKind.SERIES) lib.series else lib.movies)
            .filter { it.group == source.group && it.id != source.id && !it.logo.isNullOrBlank() }
        if (pool.isEmpty()) continue
        return source.name to pool.shuffled(java.util.Random(source.id.hashCode().toLong())).take(15)
    }
    return null
}

/**
 * Home page, top to bottom: a small poster carousel, Continue watching, Favorites,
 * Recently added, then "Because you watched …" suggestions from the same category.
 */
@Composable
fun HomeFeed(
    lib: Library?,
    resume: List<ResumeEntry>,
    favorites: List<Item>,
    bottomInset: Dp,
    onPlayItem: (Item) -> Unit,
    onResume: (ResumeEntry) -> Unit,
    onRemoveResume: (ResumeEntry) -> Unit,
    onTab: (Tab) -> Unit,
) {
    val picks = remember(lib) {
        val day = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR).toLong()
        val withArt = lib?.let { (it.movies + it.series).filter { i -> !i.logo.isNullOrBlank() } }.orEmpty()
        val pool = withArt.ifEmpty { lib?.live?.filter { !it.logo.isNullOrBlank() }.orEmpty() }
        pool.shuffled(java.util.Random(day)).take(10)
    }
    val recent = remember(lib) { recentItems(lib) }
    val because = remember(lib, resume) { becauseYouWatched(lib, resume) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val recentVersion = com.badboda.iptv.data.RecentChannels.version.intValue
    val recentChannels = remember(lib, recentVersion) { com.badboda.iptv.data.RecentChannels.items(context, lib?.live.orEmpty()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomInset + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (picks.isNotEmpty()) {
            item { PosterCarousel(picks, onPlayItem) }
        }
        if (resume.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.continue_watching),
                    trailing = stringResource(R.string.items_count_fmt, resume.size),
                )
            }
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
        if (favorites.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.tab_favorites),
                    trailing = stringResource(R.string.view_all),
                    onTrailing = { onTab(Tab.FAVORITES) },
                )
            }
            item { PosterRow(favorites, onPlayItem) }
        }
        if (recentChannels.isNotEmpty()) {
            item { SectionHeader(title = stringResource(R.string.recent_channels)) }
            item { PosterRow(recentChannels, onPlayItem) }
        }
        if (recent.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.recently_added),
                    trailing = stringResource(R.string.view_all),
                    onTrailing = { onTab(Tab.MOVIES) },
                )
            }
            item { PosterRow(recent, onPlayItem) }
        }
        if (because != null) {
            item { SectionHeader(title = stringResource(R.string.because_you_watched_fmt, because.first)) }
            item { PosterRow(because.second, onPlayItem) }
        }
    }
}

@Composable
private fun SectionHeader(title: String, trailing: String? = null, onTrailing: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                if (onTrailing != null) "$trailing ›" else trailing,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (onTrailing != null) Modifier.clickable(onClick = onTrailing) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
internal fun PosterRow(list: List<Item>, onPlay: (Item) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(list, key = { it.id }) { item -> PosterTile(item) { onPlay(item) } }
    }
}

/** Poster with a MOVIE / SERIES / LIVE badge and the name under it. */
@Composable
internal fun PosterTile(item: Item, modifier: Modifier = Modifier.width(128.dp), onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .softCard(shape, 16.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Initials(item.name)
            if (!item.logo.isNullOrBlank()) {
                AsyncImage(
                    model = item.logo,
                    contentDescription = null,
                    contentScale = if (item.kind == ContentKind.LIVE) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (item.kind == ContentKind.LIVE) 16.dp else 0.dp),
                )
            }
            Text(
                stringResource(
                    when (item.kind) {
                        ContentKind.MOVIE -> R.string.badge_movie
                        ContentKind.SERIES -> R.string.badge_series
                        ContentKind.LIVE -> R.string.badge_live
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Text(
            item.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun PosterCarousel(picks: List<Item>, onPlay: (Item) -> Unit) {
    val pager = rememberPagerState(initialPage = if (picks.size > 2) 1 else 0) { picks.size }
    val accent = MaterialTheme.colorScheme.primary
    // Never taller than about half the screen, so landscape phones still see the rows below.
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val pageHeight = minOf(maxWidth * 0.5f * 1.5f, screenHeight * 0.5f, 420.dp)
        val pageWidth = pageHeight / 1.5f
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = (maxWidth - pageWidth) / 2),
            modifier = Modifier.fillMaxWidth().height(pageHeight),
        ) { page ->
            val item = picks[page]
            val signed = (pager.currentPage - page) + pager.currentPageOffsetFraction
            val off = signed.absoluteValue.coerceIn(0f, 1f)
            val shape = RoundedCornerShape(24.dp)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val sc = lerpF(1f, 0.8f, off)
                        scaleX = sc
                        scaleY = sc
                        translationX = signed.coerceIn(-1.5f, 1.5f) * size.width * 0.09f
                        alpha = lerpF(1f, 0.6f, off)
                    }
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(2.dp, accent.copy(alpha = 1f - off), shape)
                    .clickable { onPlay(item) },
                contentAlignment = Alignment.Center,
            ) {
                Initials(item.name)
                AsyncImage(
                    model = item.logo,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f)),
                    ),
                )
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
                )
            }
        }
    }
}

@Composable
internal fun ResumeCard(e: ResumeEntry, onClick: () -> Unit, onRemove: () -> Unit) {
    val seriesName = e.title.substringBefore(" · ", "")
    val episodeName = if (seriesName.isNotEmpty()) e.title.substringAfter(" · ") else e.title
    // Visible focus for the TV remote: grows a little and gets an accent border.
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val light = com.badboda.iptv.ui.theme.LocalLightEffects.current
    val animated by animateFloatAsState(if (focused) 1.07f else 1f, label = "resumeFocus")
    Column(
        Modifier
            .width(150.dp)
            .zIndex(if (focused) 1f else 0f)
            .focusScale { if (light) 1f else animated }
            .softCard(RoundedCornerShape(16.dp), 16.dp)
            .border(2.dp, if (focused) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(MaterialTheme.colorScheme.surfaceVariant),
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
                Modifier.size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(26.dp))
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(R.string.remove_from_continue),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp)
                    .background(Color.Black.copy(alpha = 0.5f)),
            ) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(e.progress)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                episodeName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (seriesName.isNotEmpty()) {
                Text(
                    seriesName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Floating bottom bar: Home · Live · [Search] · Movies · Series.
 * Like NoteMe's bar, each icon is an outline that fills in from the middle and bounces when chosen.
 */
@Composable
fun BottomBar(tab: Tab, onTab: (Tab) -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    val style = LocalAppStyle.current
    Box(
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(Color.Transparent, style.base.copy(alpha = 0.9f))),
            )
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 10.dp)
            .height(88.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(68.dp)
                .then(
                    if (com.badboda.iptv.ui.theme.LocalDusk.current)
                        Modifier.background(style.bar, RoundedCornerShape(34.dp))
                            .border(1.2.dp, Brush.verticalGradient(listOf(Color(0xFFF3D99A), Color(0xFFC99A45), Color(0xFFE2BE6E))), RoundedCornerShape(34.dp))
                    else Modifier.softCard(RoundedCornerShape(34.dp), 34.dp, style.bar),
                ),
        )
        Row(
            Modifier.fillMaxWidth().height(88.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom,
        ) {
            NavItem(0, R.string.home, tab == Tab.HOME) { onTab(Tab.HOME) }
            NavItem(1, R.string.tab_live, tab == Tab.LIVE) { onTab(Tab.LIVE) }
            SearchButton(onSearch)
            NavItem(2, R.string.tab_movies, tab == Tab.MOVIES) { onTab(Tab.MOVIES) }
            NavItem(3, R.string.tab_series, tab == Tab.SERIES) { onTab(Tab.SERIES) }
        }
    }
}

@Composable
private fun NavItem(icon: Int, label: Int, selected: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tint",
    )
    Column(
        Modifier
            .height(68.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NavIcon(icon, selected, tint)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun SearchButton(onClick: () -> Unit) {
    val style = LocalAppStyle.current
    val bounce = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val glow = style.accentEnd
    Box(
        Modifier
            .padding(bottom = 30.dp)
            .size(58.dp)
            .graphicsLayer {
                scaleX = bounce.value
                scaleY = bounce.value
                shadowElevation = 18.dp.toPx()
                shape = CircleShape
                ambientShadowColor = glow
                spotShadowColor = glow
            }
            .clip(CircleShape)
            .background(style.accent)
            .border(3.dp, if (style.dark) Color.White.copy(alpha = 0.18f) else Color.White, CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                scope.launch {
                    bounce.snapTo(0.78f)
                    bounce.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = Spring.StiffnessMediumLow))
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Search,
            stringResource(R.string.search),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(28.dp),
        )
    }
}

/**
 * Bottom-bar icons drawn on a 24×24 grid (0 home, 1 live TV, 2 movies, 3 series).
 * Outline always; when selected the shape fills from its middle, details flip to the bar colour,
 * and the icon bounces.
 */
@Composable
internal fun NavIcon(index: Int, selected: Boolean, tint: Color, iconSize: androidx.compose.ui.unit.Dp = 24.dp) {
    val fill by animateFloatAsState(
        if (selected) 1f else 0f,
        tween(280, easing = FastOutSlowInEasing),
        label = "fill",
    )
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected) {
            bounce.snapTo(0.7f)
            bounce.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    val barColor = LocalAppStyle.current.let { if (it.dark) Color(0xFF1A1530) else it.bar }
    Canvas(Modifier.size(iconSize).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }) {
        val u = size.width / 24f
        val line = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val detail = lerp(tint, barColor, fill)
        fun o(x: Float, y: Float) = Offset(x * u, y * u)
        fun rr(l: Float, t: Float, r: Float, b: Float, rad: Float) =
            Path().apply { addRoundRect(RoundRect(l * u, t * u, r * u, b * u, CornerRadius(rad * u))) }
        fun triangle(x: Float, y: Float, w: Float, h: Float) = Path().apply {
            moveTo(x * u, y * u); lineTo((x + w) * u, (y + h / 2) * u); lineTo(x * u, (y + h) * u); close()
        }

        when (index) {
            0 -> { // house with a door
                val house = Path().apply {
                    moveTo(4f * u, 10.4f * u)
                    lineTo(12f * u, 3.8f * u)
                    lineTo(20f * u, 10.4f * u)
                    lineTo(20f * u, 18.6f * u)
                    quadraticTo(20f * u, 20.5f * u, 18.1f * u, 20.5f * u)
                    lineTo(5.9f * u, 20.5f * u)
                    quadraticTo(4f * u, 20.5f * u, 4f * u, 18.6f * u)
                    close()
                }
                drawBody(house, tint, line, fill, o(12f, 13f))
                drawPath(rr(10f, 14.2f, 14f, 20.5f, 1.2f), detail)
            }
            1 -> { // TV with antenna and a play mark
                drawLine(tint, o(8.5f, 2.8f), o(12f, 6.2f), 1.8f * u, StrokeCap.Round)
                drawLine(tint, o(15.5f, 2.8f), o(12f, 6.2f), 1.8f * u, StrokeCap.Round)
                drawBody(rr(2.5f, 6.2f, 21.5f, 19.8f, 2.8f), tint, line, fill, o(12f, 13f))
                drawPath(triangle(10.3f, 10.2f, 4.4f, 5.6f), detail)
            }
            2 -> { // film frame with sprocket holes
                drawBody(rr(3.5f, 3.5f, 20.5f, 20.5f, 2.6f), tint, line, fill, o(12f, 12f))
                listOf(7f, 12f, 17f).forEach { y ->
                    drawCircle(detail, 1.05f * u, o(6.6f, y))
                    drawCircle(detail, 1.05f * u, o(17.4f, y))
                }
                drawLine(detail, o(9.6f, 5f), o(9.6f, 19f), 1.4f * u)
                drawLine(detail, o(14.4f, 5f), o(14.4f, 19f), 1.4f * u)
            }
            3 -> { // stacked episodes
                drawPath(rr(7f, 3f, 21f, 15f, 2.4f), tint, style = line)
                drawBody(rr(3f, 7.5f, 17f, 20.5f, 2.4f), tint, line, fill, o(10f, 14f))
                drawPath(triangle(8.4f, 11.3f, 4f, 5.4f), detail)
            }
        }
    }
}

/** Outline always, plus the fill growing from [pivot]. */
private fun DrawScope.drawBody(path: Path, tint: Color, line: Stroke, fill: Float, pivot: Offset) {
    drawPath(path, tint, style = line)
    if (fill > 0f) scale(fill, pivot = pivot) { drawPath(path, tint) }
}
