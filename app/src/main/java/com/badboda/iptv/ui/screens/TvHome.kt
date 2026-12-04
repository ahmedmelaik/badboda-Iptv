package com.badboda.iptv.ui.screens

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed as listItemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.Library
import com.badboda.iptv.data.ResumeEntry
import com.badboda.iptv.data.favKey
import com.badboda.iptv.ui.FocusCard
import com.badboda.iptv.ui.Initials
import com.badboda.iptv.ui.LoadingBox
import com.badboda.iptv.ui.MessageBox
import com.badboda.iptv.ui.UiState
import com.badboda.iptv.ui.theme.LocalAppStyle
import com.badboda.iptv.ui.theme.appBackground
import com.badboda.iptv.ui.theme.softCard
import kotlin.math.absoluteValue

/**
 * TV / tablet / landscape layout: a rail of big section icons on the side, a search pill and
 * category chips on top, and big glowing cards (each tinted with its own colour).
 */
@Composable
internal fun TvLayout(
    state: UiState,
    tab: Tab,
    onTab: (Tab) -> Unit,
    categories: List<String>,
    category: String?,
    onCategory: (String?) -> Unit,
    visible: List<Item>,
    query: String,
    onQuery: (String) -> Unit,
    resume: List<ResumeEntry>,
    favorites: List<Item>,
    onResume: (ResumeEntry) -> Unit,
    onRemoveResume: (ResumeEntry) -> Unit,
    onPlay: (List<Item>, Int) -> Unit,
    onLongPress: (Item) -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
    onRefresh: () -> Unit,
    requestInitialFocus: Boolean,
) {
    val lib = state.library
    val searchFocus = remember { FocusRequester() }
    Row(Modifier.fillMaxSize().appBackground().statusBarsPadding()) {
        NavRail(
            tab = tab,
            onTab = onTab,
            onSearch = { runCatching { searchFocus.requestFocus() } },
            onDownloads = onDownloads,
            onSettings = onSettings,
            requestInitialFocus = requestInitialFocus,
        )
        Column(Modifier.weight(1f).fillMaxHeight().padding(end = 20.dp)) {
            TvTopBar(
                title = stringResource(tab.label),
                count = if (tab == Tab.HOME && query.isBlank()) null else visible.size,
                sourceName = state.active?.name.orEmpty(),
                query = query,
                onQuery = onQuery,
                searchFocus = searchFocus,
                onRefresh = onRefresh,
            )
            when {
                lib == null && state.loading -> LoadingBox(stringResource(R.string.loading))
                lib == null && state.error != null -> MessageBox(
                    title = stringResource(R.string.error_title),
                    body = state.error,
                    actionLabel = stringResource(R.string.retry),
                    onAction = onRefresh,
                )
                tab == Tab.HOME && query.isBlank() -> TvHomeFeed(
                    lib = lib,
                    state = state,
                    resume = resume,
                    favorites = favorites,
                    onResume = onResume,
                    onRemoveResume = onRemoveResume,
                    onPlay = onPlay,
                    onLongPress = onLongPress,
                )
                else -> {
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (categories.size > 1 && query.isBlank()) CategoryPills(categories, category, onCategory)
                    GlowGrid(visible, state, onPlay, onLongPress)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ side rail

@Composable
private fun NavRail(
    tab: Tab,
    onTab: (Tab) -> Unit,
    onSearch: () -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
    requestInitialFocus: Boolean,
) {
    val style = LocalAppStyle.current
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (requestInitialFocus) runCatching { first.requestFocus() } }
    Column(
        Modifier
            .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 16.dp)
            .width(92.dp)
            .fillMaxHeight()
            .softCard(RoundedCornerShape(30.dp), 30.dp, if (style.dark) Color(0x22FFFFFF) else null)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Logo tile
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(style.accent),
            contentAlignment = Alignment.Center,
        ) {
            Text("B", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimary)
        }
        Spacer(Modifier.height(6.dp))
        RailButton(R.string.home, tab == Tab.HOME, Modifier.focusRequester(first), { onTab(Tab.HOME) }) { sel, tint ->
            NavIcon(0, sel, tint, 28.dp)
        }
        RailButton(R.string.tab_live, tab == Tab.LIVE, onClick = { onTab(Tab.LIVE) }) { sel, tint -> NavIcon(1, sel, tint, 28.dp) }
        RailButton(R.string.tab_movies, tab == Tab.MOVIES, onClick = { onTab(Tab.MOVIES) }) { sel, tint -> NavIcon(2, sel, tint, 28.dp) }
        RailButton(R.string.tab_series, tab == Tab.SERIES, onClick = { onTab(Tab.SERIES) }) { sel, tint -> NavIcon(3, sel, tint, 28.dp) }
        RailButton(R.string.tab_favorites, tab == Tab.FAVORITES, onClick = { onTab(Tab.FAVORITES) }) { _, tint ->
            Icon(Icons.Filled.Favorite, null, tint = tint, modifier = Modifier.size(26.dp))
        }
        RailButton(R.string.search, false, onClick = onSearch) { _, tint ->
            Icon(Icons.Filled.Search, null, tint = tint, modifier = Modifier.size(26.dp))
        }
        RailButton(R.string.downloads, false, onClick = onDownloads) { _, tint ->
            Icon(AppIcons.Download, null, tint = tint, modifier = Modifier.size(26.dp))
        }
        RailButton(R.string.playlists, false, onClick = onSettings) { _, tint ->
            Icon(Icons.Filled.Settings, null, tint = tint, modifier = Modifier.size(26.dp))
        }
    }
}

/** Big rounded-square section button: glows in the accent colour when selected, grows when focused. */
@Composable
private fun RailButton(
    label: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable (selected: Boolean, tint: Color) -> Unit,
) {
    val style = LocalAppStyle.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.12f else 1f, label = "rail")
    val glow = style.accentEnd
    val tint = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        focused -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier
                .size(60.dp)
                .zIndex(if (focused) 1f else 0f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    if (selected) {
                        shadowElevation = 22.dp.toPx()
                        shape = RoundedCornerShape(20.dp)
                        ambientShadowColor = glow
                        spotShadowColor = glow
                    }
                }
                .clip(RoundedCornerShape(20.dp))
                .background(if (selected) style.accent else SolidColor(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)))
                .border(
                    2.dp,
                    if (focused) MaterialTheme.colorScheme.primary else Color.Transparent,
                    RoundedCornerShape(20.dp),
                )
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            icon(selected, tint)
        }
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected || focused) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp).width(84.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

// ------------------------------------------------------------------ top bar

@Composable
private fun TvTopBar(
    title: String,
    count: Int?,
    sourceName: String,
    query: String,
    onQuery: (String) -> Unit,
    searchFocus: FocusRequester,
    onRefresh: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
                if (count != null) {
                    Text(
                        "  ·  " + stringResource(R.string.items_count_fmt, count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            Text(
                "Badboda IPTV  ·  $sourceName",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Search pill
        Row(
            Modifier
                .width(360.dp)
                .height(52.dp)
                .softCard(RoundedCornerShape(26.dp), 26.dp)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        stringResource(R.string.search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onBackground),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        IconButton(
            onClick = onRefresh,
            modifier = Modifier.size(52.dp).softCard(CircleShape, 26.dp),
        ) {
            Icon(Icons.Filled.Refresh, stringResource(R.string.refresh))
        }
    }
}

// ------------------------------------------------------------------ chips + grid

@Composable
private fun CategoryPills(categories: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    val other = stringResource(R.string.other)
    LazyRow(
        contentPadding = PaddingValues(bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Pill(stringResource(R.string.all), selected == null) { onSelect(null) } }
        items(categories) { c -> Pill(c.ifBlank { other }, selected == c) { onSelect(c) } }
    }
}

@Composable
private fun Pill(label: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    val colors = MaterialTheme.colorScheme
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected || focused) colors.onBackground else colors.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) colors.onBackground.copy(alpha = 0.10f) else colors.onBackground.copy(alpha = 0.04f))
            .border(
                if (selected || focused) 1.5.dp else 1.dp,
                when {
                    focused -> colors.primary
                    selected -> colors.onBackground.copy(alpha = 0.85f)
                    else -> colors.outline
                },
                shape,
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

@Composable
private fun GlowGrid(items: List<Item>, state: UiState, onPlay: (List<Item>, Int) -> Unit, onLongPress: (Item) -> Unit) {
    if (items.isEmpty()) {
        MessageBox(title = stringResource(R.string.empty))
        return
    }
    val live = items.first().kind == ContentKind.LIVE
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (live) 230.dp else 180.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 40.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(items) { i, item ->
            GlowCard(
                item = item,
                favorite = favKey(state.active?.id.orEmpty(), item) in state.favorites,
                onClick = { onPlay(items, i) },
                onLongClick = { onLongPress(item) },
            )
        }
    }
}

// ------------------------------------------------------------------ cards

private val cardTints = listOf(
    Color(0xFF6D4AFF), Color(0xFF1FB5A3), Color(0xFFE0527A),
    Color(0xFFE5A13A), Color(0xFF3D7BFF), Color(0xFF3FBF6B),
)

/** Each title gets its own colour, so the grid looks like the reference's tinted cards. */
private fun tintFor(item: Item): Color = cardTints[(item.name.hashCode()).absoluteValue % cardTints.size]

/**
 * Big card: tinted glow behind the artwork, a small badge on top, and a glass panel at the bottom
 * with the name and (for channels) what's on now.
 */
@Composable
internal fun GlowCard(
    item: Item,
    favorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = null,
) {
    val live = item.kind == ContentKind.LIVE
    val tint = tintFor(item)
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        corner = 24.dp,
        focusedScale = 1.06f,
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .aspectRatio(if (live) 1.05f else 0.68f),
    ) { focused ->
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(tint.copy(alpha = if (focused) 0.95f else 0.75f), tint.copy(alpha = 0.28f), Color(0xFF0D0A19).copy(alpha = 0.6f)),
                ),
            ),
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Initials(item.name)
        }
        if (!item.logo.isNullOrBlank()) {
            AsyncImage(
                model = item.logo,
                contentDescription = null,
                contentScale = if (live) ContentScale.Fit else ContentScale.Crop,
                modifier = if (live) {
                    Modifier.fillMaxWidth().aspectRatio(1.6f).padding(28.dp).align(Alignment.TopCenter)
                } else {
                    Modifier.fillMaxSize()
                },
            )
        }
        // Badge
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
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
        if (favorite) {
            Icon(
                Icons.Filled.Favorite,
                null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(18.dp),
            )
        }
        // Glass panel
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0D0A19).copy(alpha = 0.62f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                item.name,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (live) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides Color.White,
                ) { NowNext(item) }
            } else if (item.group.isNotBlank()) {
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

// ------------------------------------------------------------------ home

@Composable
private fun TvHomeFeed(
    lib: Library?,
    state: UiState,
    resume: List<ResumeEntry>,
    favorites: List<Item>,
    onResume: (ResumeEntry) -> Unit,
    onRemoveResume: (ResumeEntry) -> Unit,
    onPlay: (List<Item>, Int) -> Unit,
    onLongPress: (Item) -> Unit,
) {
    val recent = remember(lib) { recentItems(lib, 20) }
    val because = remember(lib, resume) { becauseYouWatched(lib, resume) }
    val channels = remember(lib) { lib?.live.orEmpty().take(24) }
    val favIds = state.favorites
    val sourceId = state.active?.id.orEmpty()
    val titleFavorites = stringResource(R.string.tab_favorites)
    val titleLive = stringResource(R.string.tab_live)
    val titleRecent = stringResource(R.string.recently_added)
    val titleBecause = because?.let { stringResource(R.string.because_you_watched_fmt, it.first) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        fun cardRow(list: List<Item>, title: String) {
            if (list.isEmpty()) return
            item { TvSection(title) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    listItemsIndexed(list, key = { _, it -> it.id }) { i, item ->
                        GlowCard(
                            item = item,
                            favorite = favKey(sourceId, item) in favIds,
                            onClick = { onPlay(list, i) },
                            onLongClick = { onLongPress(item) },
                            width = if (item.kind == ContentKind.LIVE) 220.dp else 170.dp,
                        )
                    }
                }
            }
        }

        if (resume.isNotEmpty()) {
            item { TvSection(stringResourceSafe(R.string.continue_watching)) }
            item {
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
        cardRow(favorites, titleFavorites)
        cardRow(channels, titleLive)
        cardRow(recent, titleRecent)
        if (because != null && titleBecause != null) cardRow(because.second, titleBecause)
    }
}

/** stringResource for use inside item { } (which is composable). */
@Composable
private fun stringResourceSafe(id: Int): String = stringResource(id)

@Composable
private fun TvSection(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp),
    )
}
