package com.badboda.iptv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
    val Cast = icon(
        "Cast",
        "M21 3H3c-1.1 0-2 .9-2 2v3h2V5h18v14h-7v2h7c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zM1 18v3h3c0-1.66-1.34-3-3-3zm0-4v2c2.76 0 5 2.24 5 5h2c0-3.87-3.13-7-7-7zm0-4v2c4.97 0 9 4.03 9 9h2c0-6.08-4.93-11-11-11z",
    )
    val OpenInNew = icon(
        "OpenInNew",
        "M19 19H5V5h7V3H5c-1.11 0-2 .9-2 2v14c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z",
    )
    val Series = icon(
        "Series",
        "M4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6zm16-4H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-8 12.5v-9l6 4.5-6 4.5z",
    )
}

private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t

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
    val recent = remember(lib) {
        val all = lib?.let { it.movies + it.series }.orEmpty()
        val sorted = if (all.any { it.added > 0 }) all.sortedByDescending { it.added } else all.asReversed()
        sorted.take(15)
    }
    // Suggestions: more from the category of something the user watched recently.
    val because: Pair<String, List<Item>>? = remember(lib, resume) {
        if (lib == null) return@remember null
        for (e in resume.take(6)) {
            val seriesName = e.title.substringBefore(" · ")
            val source = lib.movies.firstOrNull { it.url == e.url }
                ?: lib.series.firstOrNull { it.name == seriesName }
                ?: continue
            if (source.group.isBlank()) continue
            val pool = (if (source.kind == ContentKind.SERIES) lib.series else lib.movies)
                .filter { it.group == source.group && it.id != source.id && !it.logo.isNullOrBlank() }
            if (pool.isEmpty()) continue
            return@remember source.name to pool.shuffled(java.util.Random(source.id.hashCode().toLong())).take(15)
        }
        null
    }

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
private fun PosterRow(list: List<Item>, onPlay: (Item) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(list, key = { it.id }) { item -> PosterTile(item) { onPlay(item) } }
    }
}

/** Poster with a MOVIE / SERIES / LIVE badge and the name under it. */
@Composable
private fun PosterTile(item: Item, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .width(128.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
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
private fun ResumeCard(e: ResumeEntry, onClick: () -> Unit, onRemove: () -> Unit) {
    val seriesName = e.title.substringBefore(" · ", "")
    val episodeName = if (seriesName.isNotEmpty()) e.title.substringAfter(" · ") else e.title
    Column(
        Modifier
            .width(150.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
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

/** Movie-app bottom bar: Home · Live · [Search] · Movies · Series. */
@Composable
fun BottomBar(tab: Tab, onTab: (Tab) -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background)),
            )
            .navigationBarsPadding()
            .padding(horizontal = 14.dp)
            .padding(bottom = 10.dp)
            .height(82.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(66.dp)
                .graphicsLayer { shadowElevation = 12.dp.toPx(); shape = RoundedCornerShape(30.dp); clip = true }
                .background(MaterialTheme.colorScheme.surface),
        )
        Row(
            Modifier.fillMaxWidth().height(82.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom,
        ) {
            NavItem(Icons.Filled.Home, R.string.home, tab == Tab.HOME) { onTab(Tab.HOME) }
            NavItem(AppIcons.LiveTv, R.string.tab_live, tab == Tab.LIVE) { onTab(Tab.LIVE) }
            SearchButton(onSearch)
            NavItem(AppIcons.Movie, R.string.tab_movies, tab == Tab.MOVIES) { onTab(Tab.MOVIES) }
            NavItem(AppIcons.Series, R.string.tab_series, tab == Tab.SERIES) { onTab(Tab.SERIES) }
        }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: Int, selected: Boolean, onClick: () -> Unit) {
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected) {
            bounce.snapTo(0.72f)
            bounce.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    val tint by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tint",
    )
    Column(
        Modifier
            .height(66.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = stringResource(label),
            tint = tint,
            modifier = Modifier.size(26.dp).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value },
        )
        Box(
            Modifier
                .padding(top = 5.dp)
                .size(width = if (selected) 14.dp else 0.dp, height = 3.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun SearchButton(onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val bounce = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .padding(bottom = 26.dp)
            .size(60.dp)
            .graphicsLayer {
                scaleX = bounce.value
                scaleY = bounce.value
                shadowElevation = 20.dp.toPx()
                shape = RoundedCornerShape(22.dp)
                ambientShadowColor = primary
                spotShadowColor = primary
            }
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFFF7A50), primary)))
            .border(3.dp, MaterialTheme.colorScheme.surface, RoundedCornerShape(22.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                scope.launch {
                    bounce.snapTo(0.78f)
                    bounce.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = Spring.StiffnessMediumLow))
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Search, stringResource(R.string.search), tint = Color.White, modifier = Modifier.size(28.dp))
    }
}
