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
    val Series = icon(
        "Series",
        "M4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6zm16-4H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-8 12.5v-9l6 4.5-6 4.5z",
    )
}

private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t

/** Phone home page: poster carousel, quick tabs, Resume and Recently added. */
@Composable
fun HomeFeed(
    lib: Library?,
    resume: List<ResumeEntry>,
    bottomInset: Dp,
    onPlayItem: (Item) -> Unit,
    onResume: (ResumeEntry) -> Unit,
    onTab: (Tab) -> Unit,
) {
    val picks = remember(lib) {
        val day = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR).toLong()
        val withArt = lib?.let { (it.movies + it.series).filter { i -> !i.logo.isNullOrBlank() } }.orEmpty()
        val pool = withArt.ifEmpty { lib?.live?.filter { !it.logo.isNullOrBlank() }.orEmpty() }
        pool.shuffled(java.util.Random(day)).take(10)
    }
    val recent = remember(lib) {
        fun latest(list: List<Item>) =
            if (list.any { it.added > 0 }) list.sortedByDescending { it.added } else list.asReversed()
        val movies = latest(lib?.movies.orEmpty())
        (movies.ifEmpty { latest(lib?.series.orEmpty()) }).take(6)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomInset + 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (picks.isNotEmpty()) {
            item { PosterCarousel(picks, onPlayItem) }
        }
        item { QuickTabs(onTab) }
        if (resume.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.resume)) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(resume, key = { it.url }) { e -> ResumeCard(e) { onResume(e) } }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.recently_added)) }
            recent.chunked(2).forEach { row ->
                item {
                    Row(
                        Modifier.padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        row.forEach { RecentCard(it, Modifier.weight(1f)) { onPlayItem(it) } }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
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
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun PosterCarousel(picks: List<Item>, onPlay: (Item) -> Unit) {
    val pager = rememberPagerState(initialPage = if (picks.size > 2) 1 else 0) { picks.size }
    val accent = MaterialTheme.colorScheme.primary
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val pageWidth = maxWidth * 0.5f
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = (maxWidth - pageWidth) / 2),
            modifier = Modifier.fillMaxWidth().height(pageWidth * 1.5f),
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

/** "Top Rated · New · Trending"-style text tabs that jump to a section. */
@Composable
private fun QuickTabs(onTab: (Tab) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        items(listOf(Tab.LIVE, Tab.MOVIES, Tab.SERIES, Tab.FAVORITES)) { t ->
            Text(
                stringResource(t.label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (t == Tab.LIVE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onTab(t) }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
            )
        }
    }
}

@Composable
private fun ResumeCard(e: ResumeEntry, onClick: () -> Unit) {
    Column(
        Modifier.width(210.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (e.image != null) {
                AsyncImage(
                    model = e.image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Initials(e.title)
            }
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(26.dp))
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
        Text(
            e.title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp),
        )
    }
}

@Composable
private fun RecentCard(item: Item, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.clip(shape).background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(3f / 4f).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Initials(item.name)
            if (!item.logo.isNullOrBlank()) {
                AsyncImage(
                    model = item.logo,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Icon(
                if (item.kind == ContentKind.SERIES) AppIcons.Series else AppIcons.Movie,
                null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(5.dp)
                    .size(16.dp),
            )
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                item.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.group.isNotBlank()) {
                Text(
                    item.group,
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
