package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.focusScale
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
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
import com.badboda.iptv.ui.MessageBox
import com.badboda.iptv.ui.isTv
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
    counts: Map<String, Int> = emptyMap(),
    sectionCounts: Map<Tab, Int> = emptyMap(),
    onManageCategories: () -> Unit = {},
    /** Live: opens the programme guide grid. */
    onGuide: (() -> Unit)? = null,
) {
    val lib = state.library
    val searchFocus = remember { FocusRequester() }
    // A phone held sideways: short screen, so a slim rail, a smaller top bar and the compact home.
    val context = androidx.compose.ui.platform.LocalContext.current
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480 &&
        (com.badboda.iptv.ui.DemoLaunch.phone || !remember { context.isTv() })
    val homeStyle by com.badboda.iptv.data.AppPrefs.tvHome
    val glass = homeStyle == com.badboda.iptv.data.AppPrefs.HOME_GLASS
    val cinematicHome = homeStyle == com.badboda.iptv.data.AppPrefs.HOME_CINEMATIC &&
        tab == Tab.HOME && query.isBlank() && lib != null
    var backdrop by remember { mutableStateOf<HeroInfo?>(null) }
    // Glass and Cinematic are dark looks: white text over pictures and colour.
    val forceDark = (glass || homeStyle == com.badboda.iptv.data.AppPrefs.HOME_CINEMATIC) && !LocalAppStyle.current.dark
    MaybeDark(forceDark) {
    Box(Modifier.fillMaxSize().then(if (glass) Modifier.glassBackground() else Modifier.appBackground())) {
    if (cinematicHome && !compact) CinematicBackdrop(backdrop)
    Row(Modifier.fillMaxSize().statusBarsPadding()) {
        NavRail(
            // The rail keeps its full size sideways too (the user's choice); only the content is compact.
            compact = false,
            glass = glass,
            tab = tab,
            onTab = onTab,
            onSearch = { runCatching { searchFocus.requestFocus() } },
            onDownloads = onDownloads,
            onSettings = onSettings,
            requestInitialFocus = requestInitialFocus,
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(
                    if (glass && compact) Modifier.padding(top = 8.dp, bottom = 8.dp, end = 10.dp).glassPanel().padding(horizontal = 12.dp)
                    else if (glass) Modifier.padding(top = 18.dp, bottom = 18.dp, end = 22.dp).glassPanel().padding(horizontal = 20.dp)
                    else Modifier.padding(end = if (compact) 12.dp else 20.dp),
                ),
        ) {
            TvTopBar(
                title = stringResource(tab.label),
                count = if (tab == Tab.HOME && query.isBlank()) null else visible.size,
                sourceName = state.active?.name.orEmpty(),
                query = query,
                onQuery = onQuery,
                searchFocus = searchFocus,
                onRefresh = onRefresh,
                compact = compact,
            )
            when {
                lib == null && state.loading -> com.badboda.iptv.ui.SkeletonFeed(tall = true)
                lib == null && state.error != null -> MessageBox(
                    title = stringResource(R.string.error_title),
                    body = state.error,
                    actionLabel = stringResource(R.string.retry),
                    onAction = onRefresh,
                )
                tab == Tab.HOME && query.isBlank() && compact -> CompactHomeFeed(
                    sectionCounts = sectionCounts,
                    onTab = onTab,
                    lib = lib,
                    state = state,
                    resume = resume,
                    favorites = favorites,
                    onResume = onResume,
                    onRemoveResume = onRemoveResume,
                    onPlay = onPlay,
                    onLongPress = onLongPress,
                )
                tab == Tab.HOME && query.isBlank() && homeStyle == com.badboda.iptv.data.AppPrefs.HOME_CINEMATIC -> CinematicHome(
                    lib = lib,
                    state = state,
                    resume = resume,
                    favorites = favorites,
                    onResume = onResume,
                    onRemoveResume = onRemoveResume,
                    onPlay = onPlay,
                    onLongPress = onLongPress,
                    backdrop = { backdrop = it },
                )
                tab == Tab.HOME && query.isBlank() && glass -> GlassHome(
                    lib = lib,
                    state = state,
                    resume = resume,
                    favorites = favorites,
                    onResume = onResume,
                    onRemoveResume = onRemoveResume,
                    onPlay = onPlay,
                    onLongPress = onLongPress,
                )
                tab == Tab.HOME && query.isBlank() -> TvHomeFeed(
                    sectionCounts = sectionCounts,
                    onTab = onTab,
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
                    Row(Modifier.fillMaxSize()) {
                        if (tab != Tab.FAVORITES && tab != Tab.HOME && query.isBlank()) {
                            CategoryColumn(categories, counts, category, onCategory, onManageCategories, if (tab == Tab.LIVE) onGuide else null, if (compact) 170.dp else 230.dp)
                            Spacer(Modifier.width(if (compact) 10.dp else 16.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            if (tab == Tab.FAVORITES) FavoriteSortChips(Modifier.padding(bottom = 8.dp))
                            Box(Modifier.weight(1f)) { GlowGrid(visible, state, onPlay, onLongPress, compact) }
                        }
                    }
                }
            }
        }
    }
    }
    }
}

@Composable
private fun MaybeDark(on: Boolean, content: @Composable () -> Unit) {
    if (on) com.badboda.iptv.ui.theme.BadbodaTheme(dark = true, content = content) else content()
}

// ------------------------------------------------------------------ side rail

@Composable
private fun NavRail(
    compact: Boolean = false,
    glass: Boolean = false,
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
            .then(
                if (compact) Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 10.dp).width(50.dp)
                else Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 16.dp).width(80.dp),
            )
            .fillMaxHeight()
            .then(
                // Glass: a floating see-through pill; otherwise the usual soft card.
                if (glass) Modifier.glassPanel(40)
                else Modifier.softCard(RoundedCornerShape(30.dp), 30.dp, if (style.dark) Color(0x22FFFFFF) else null),
            )
            .verticalScroll(rememberScrollState())
            .padding(vertical = if (compact) 8.dp else 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
    ) {
        // Current profile: press to switch.
        ProfileButton(size = if (compact) 30.dp else 44.dp)
        Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
        RailButton(compact, R.string.home, tab == Tab.HOME, Modifier.focusRequester(first), { onTab(Tab.HOME) }) { sel, tint ->
            NavIcon(0, sel, tint, 24.dp)
        }
        RailButton(compact, R.string.tab_live, tab == Tab.LIVE, onClick = { onTab(Tab.LIVE) }) { sel, tint -> NavIcon(1, sel, tint, 24.dp) }
        RailButton(compact, R.string.tab_movies, tab == Tab.MOVIES, onClick = { onTab(Tab.MOVIES) }) { sel, tint -> NavIcon(2, sel, tint, 24.dp) }
        RailButton(compact, R.string.tab_series, tab == Tab.SERIES, onClick = { onTab(Tab.SERIES) }) { sel, tint -> NavIcon(3, sel, tint, 24.dp) }
        RailButton(compact, R.string.tab_favorites, tab == Tab.FAVORITES, onClick = { onTab(Tab.FAVORITES) }) { _, tint ->
            Icon(Icons.Filled.Favorite, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        RailButton(compact, R.string.search, false, onClick = onSearch) { _, tint ->
            Icon(Icons.Filled.Search, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        RailButton(compact, R.string.downloads, false, onClick = onDownloads) { _, tint ->
            Icon(AppIcons.Download, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        RailButton(compact, R.string.playlists, false, onClick = onSettings) { _, tint ->
            Icon(Icons.Filled.Settings, null, tint = tint, modifier = Modifier.size(22.dp))
        }
    }
}

/** Big rounded-square section button: glows in the accent colour when selected, grows when focused. */
@Composable
private fun RailButton(
    compact: Boolean,
    label: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable (selected: Boolean, tint: Color) -> Unit,
) {
    val style = LocalAppStyle.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val light = com.badboda.iptv.ui.theme.LocalLightEffects.current
    val animated by animateFloatAsState(if (focused) 1.12f else 1f, label = "rail")
    val glow = style.accentEnd
    val tint = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        focused -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier
                .size(if (compact) 36.dp else 50.dp)
                .zIndex(if (focused) 1f else 0f)
                .focusScale { if (light) 1f else animated }
                .graphicsLayer {
                    if (selected && !light) {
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
        if (!compact) Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected || focused) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp).width(74.dp),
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
    compact: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = if (compact) 6.dp else 18.dp, bottom = if (compact) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(title, style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, maxLines = 1)
                if (count != null) {
                    Text(
                        "  ·  " + stringResource(R.string.items_count_fmt, count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            if (!compact) Text(
                "Bod Tv  ·  $sourceName",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Search pill: OK opens the keyboard (moving over it with the remote doesn't).
        var typing by remember { mutableStateOf(false) }
        val pillSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val pillFocused by pillSource.collectIsFocusedAsState()
        Row(
            Modifier
                .width(if (compact) 260.dp else 320.dp)
                .height(if (compact) 38.dp else 46.dp)
                .softCard(RoundedCornerShape(26.dp), 26.dp)
                .border(2.dp, if (pillFocused) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .focusRequester(searchFocus)
                .clickable(interactionSource = pillSource, indication = null) { typing = true }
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
                if (query.isNotEmpty()) {
                    Text(
                        query,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                    )
                }
            }
        }
        com.badboda.iptv.ui.VoiceButton(onResult = onQuery)
        if (typing) {
            com.badboda.iptv.ui.TextInputDialog(
                initial = query,
                label = { Text(stringResource(R.string.search_hint)) },
                visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
                singleLine = true,
                onChange = onQuery,
                onDone = { typing = false; onQuery(it) },
                onDismiss = { typing = false },
            )
        }
        Spacer(Modifier.width(12.dp))
        IconButton(
            onClick = onRefresh,
            modifier = Modifier.size(if (compact) 40.dp else 52.dp).softCard(CircleShape, 26.dp),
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
private fun GlowGrid(items: List<Item>, state: UiState, onPlay: (List<Item>, Int) -> Unit, onLongPress: (Item) -> Unit, compact: Boolean = false) {
    if (items.isEmpty()) {
        MessageBox(title = stringResource(R.string.empty))
        return
    }
    val live = items.first().kind == ContentKind.LIVE
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (live) (if (compact) 118.dp else 150.dp) else (if (compact) 96.dp else 122.dp)),
        contentPadding = PaddingValues(top = 4.dp, bottom = 40.dp, start = 4.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(items, contentType = { _, _ -> "card" }) { i, item ->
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
 * Card for the TV grid / rows.
 * Movies and series: the poster on a tinted glow, with the name and category under it (never on top of the poster).
 * Channels: the logo on a tinted square with the name and what's on now underneath.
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
    val hasArt = !item.logo.isNullOrBlank()
    val light = com.badboda.iptv.ui.theme.LocalLightEffects.current
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        corner = 18.dp,
        focusedScale = 1.08f,
        modifier = modifier.then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()),
    ) { focused ->
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (live) 1.25f else 2f / 3f)
                    .then(
                        if (light) Modifier.background(tint.copy(alpha = if (focused) 0.75f else 0.45f))
                        else Modifier.background(
                            Brush.verticalGradient(
                                listOf(tint.copy(alpha = if (focused) 0.95f else 0.7f), tint.copy(alpha = 0.25f)),
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (hasArt) {
                    AsyncImage(
                        model = item.logo,
                        contentDescription = null,
                        contentScale = if (live) ContentScale.Fit else ContentScale.Crop,
                        modifier = if (live) Modifier.fillMaxSize().padding(18.dp) else Modifier.fillMaxSize(),
                    )
                } else {
                    Initials(item.name)
                }
                if (!live) {
                    Text(
                        stringResource(if (item.kind == ContentKind.SERIES) R.string.badge_series else R.string.badge_movie),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(7.dp)
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                if (favorite) {
                    Icon(
                        Icons.Filled.Favorite,
                        null,
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(16.dp),
                    )
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleSmall,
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
}

/** Long category lists fit better in a column beside the grid; each shows how many titles it has. */
@Composable
private fun CategoryColumn(
    categories: List<String>,
    counts: Map<String, Int>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onManage: () -> Unit,
    onGuide: (() -> Unit)? = null,
    width: Dp = 230.dp,
) {
    val other = stringResource(R.string.other)
    LazyColumn(
        Modifier.width(width).fillMaxHeight(),
        contentPadding = PaddingValues(top = 2.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (onGuide != null) item { ManageLine("▦  " + stringResource(R.string.guide_title), onGuide, icon = "") }
        item { CategoryLine(stringResource(R.string.all), counts.values.sum(), selected == null) { onSelect(null) } }
        items(categories) { c -> CategoryLine(c.ifBlank { other }, counts[c] ?: 0, selected == c) { onSelect(c) } }
        item { ManageLine(stringResource(R.string.categories_manage), onManage) }
    }
}

/** "Hide / show categories" at the end of the category column. */
@Composable
private fun ManageLine(label: String, onClick: () -> Unit, icon: String = "⚙  ") {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Text(
        icon + label,
        style = MaterialTheme.typography.labelLarge,
        color = if (focused) colors.primary else colors.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(shape)
            .border(1.5.dp, if (focused) colors.primary else colors.outline.copy(alpha = 0.4f), shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    )
}

@Composable
private fun CategoryLine(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val style = LocalAppStyle.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    selected -> style.accent
                    focused -> SolidColor(colors.primary.copy(alpha = 0.22f))
                    else -> SolidColor(colors.onBackground.copy(alpha = 0.05f))
                },
            )
            .border(1.5.dp, if (focused) colors.primary else Color.Transparent, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) colors.onPrimary else colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.onPrimary.copy(alpha = 0.8f) else colors.onSurfaceVariant,
        )
    }
}

// ------------------------------------------------------------------ home

@Composable
private fun TvHomeFeed(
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
    val recent = remember(lib) { recentItems(lib, 20) }
    val because = remember(lib, resume) { becauseYouWatched(lib, resume) }
    val channels = remember(lib) { lib?.live.orEmpty().take(24) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val recentVersion = com.badboda.iptv.data.RecentChannels.version.intValue
    val recentChannels = remember(lib, recentVersion) { com.badboda.iptv.data.RecentChannels.items(context, lib?.live.orEmpty()) }
    val titleRecentChannels = stringResource(R.string.recent_channels)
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
                            width = if (item.kind == ContentKind.LIVE) 150.dp else 122.dp,
                        )
                    }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                SectionPoster(Tab.LIVE, sectionCounts[Tab.LIVE] ?: 0, Modifier.weight(1f), onTab)
                SectionPoster(Tab.MOVIES, sectionCounts[Tab.MOVIES] ?: 0, Modifier.weight(1f), onTab)
                SectionPoster(Tab.SERIES, sectionCounts[Tab.SERIES] ?: 0, Modifier.weight(1f), onTab)
                SectionPoster(Tab.FAVORITES, sectionCounts[Tab.FAVORITES] ?: 0, Modifier.weight(1f), onTab)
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
        cardRow(recentChannels, titleRecentChannels)
        cardRow(channels, titleLive)
        cardRow(recent, titleRecent)
        if (because != null && titleBecause != null) cardRow(because.second, titleBecause)
    }
}

/** stringResource for use inside item { } (which is composable). */
@Composable
private fun stringResourceSafe(id: Int): String = stringResource(id)

/** Big glowing home tile for a section (Live TV, Movies, Series, Favorites) with its count. */
@Composable
private fun SectionTile(
    tab: Tab,
    count: Int,
    color: Color,
    modifier: Modifier,
    onTab: (Tab) -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val light = com.badboda.iptv.ui.theme.LocalLightEffects.current
    val animated by animateFloatAsState(if (focused) 1.06f else 1f, label = "tile")
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier
            .height(150.dp)
            .zIndex(if (focused) 1f else 0f)
            .focusScale { if (light) 1f else animated }
            .graphicsLayer {
                shadowElevation = if (light) 0f else if (focused) 24.dp.toPx() else 10.dp.toPx()
                this.shape = shape
                ambientShadowColor = color
                spotShadowColor = color
            }
            .clip(shape)
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.55f), Color(0xFF1A1530))))
            .border(2.dp, if (focused) Color.White else Color.White.copy(alpha = 0.15f), shape)
            .clickable(interactionSource = interaction, indication = null) { onTab(tab) }
            .padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        icon(Color.White)
        Column {
            Text(stringResource(tab.label), style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1)
            Text(
                stringResource(R.string.items_count_fmt, count),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
internal fun TvSection(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp),
    )
}
