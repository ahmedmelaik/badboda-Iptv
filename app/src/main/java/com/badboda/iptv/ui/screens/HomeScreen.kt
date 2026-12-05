package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.appBackground
import android.widget.Toast
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.badboda.iptv.data.ResumeStore
import com.badboda.iptv.data.ResumeEntry
import com.badboda.iptv.data.Downloads
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.favKey
import com.badboda.iptv.player.PlayItem
import com.badboda.iptv.player.PlayerActivity
import com.badboda.iptv.ui.FocusCard
import com.badboda.iptv.ui.Initials
import com.badboda.iptv.ui.LoadingBox
import com.badboda.iptv.ui.MainViewModel
import com.badboda.iptv.ui.MessageBox
import com.badboda.iptv.ui.UiState
import com.badboda.iptv.ui.isTv

enum class Tab(val label: Int) {
    HOME(R.string.home),
    LIVE(R.string.tab_live),
    MOVIES(R.string.tab_movies),
    SERIES(R.string.tab_series),
    FAVORITES(R.string.tab_favorites),
}

@Composable
fun HomeScreen(
    state: UiState,
    vm: MainViewModel,
    onAddSource: () -> Unit,
    onManageSources: () -> Unit,
    onOpenSeries: (Item) -> Unit,
    onOpenMovie: (Item) -> Unit,
    onOpenDownloads: () -> Unit = {},
) {
    if (!state.initialized) {
        LoadingBox(stringResource(R.string.loading))
        return
    }
    if (state.sources.isEmpty()) {
        WelcomeScreen(onAddSource)
        return
    }

    val context = LocalContext.current
    val tv = remember { context.isTv() }
    val wide = LocalConfiguration.current.screenWidthDp >= 720

    val phone = !tv && !wide
    var tab by rememberSaveable { mutableStateOf(com.badboda.iptv.ui.DemoLaunch.tab ?: Tab.HOME) }
    var resume by remember { mutableStateOf(ResumeStore.all(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resume = ResumeStore.all(context) }
    // Positions saved on another device.
    val synced = com.badboda.iptv.data.CloudSync.resumeVersion.intValue
    androidx.compose.runtime.LaunchedEffect(synced) { if (synced > 0) resume = ResumeStore.all(context) }
    var category by rememberSaveable(tab) { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var sectionQuery by rememberSaveable(tab) { mutableStateOf("") }
    var pickCategory by rememberSaveable { mutableStateOf(false) }

    val lib = state.library
    val tabItems: List<Item> = remember(lib, tab, state.favorites) {
        when (tab) {
            Tab.HOME -> lib?.let { it.live + it.movies + it.series }.orEmpty()
            Tab.LIVE -> lib?.live.orEmpty()
            Tab.MOVIES -> lib?.movies.orEmpty()
            Tab.SERIES -> lib?.series.orEmpty()
            Tab.FAVORITES -> lib?.let { l ->
                (l.live + l.movies + l.series).filter { favKey(l.sourceId, it) in state.favorites }
            }.orEmpty()
        }
    }
    val categories = remember(tabItems, tab) {
        if (tab == Tab.FAVORITES || tab == Tab.HOME) emptyList() else tabItems.asSequence().map { it.group }.distinct().toList()
    }
    val visible = remember(tabItems, category, query, sectionQuery, phone) {
        val q = if (phone) sectionQuery.trim() else query.trim()
        tabItems.filter { item ->
            val inCategory = (!phone && q.isNotEmpty()) || category == null || item.group == category
            inCategory && (q.isEmpty() || item.name.contains(q, ignoreCase = true))
        }
    }

    BackHandler(enabled = tab != Tab.HOME && !searching && query.isEmpty()) {
        tab = Tab.HOME
    }
    BackHandler(enabled = searching || query.isNotEmpty()) {
        query = ""
        searching = false
    }
    val bottomInset = if (phone) 100.dp else 0.dp

    val play: (List<Item>, Int) -> Unit = { list, i ->
        val item = list[i]
        if (item.url.isEmpty() && item.seriesId != null) {
            onOpenSeries(item)
        } else if (item.kind == ContentKind.MOVIE) {
            onOpenMovie(item)
        } else {
            val live = item.kind == ContentKind.LIVE
            // Live: queue the whole visible list so channel up/down works. VOD: just this item.
            val queue = if (live) list.filter { it.kind == ContentKind.LIVE && it.url.isNotEmpty() } else listOf(item)
            val index = if (live) queue.indexOf(item).coerceAtLeast(0) else 0
            PlayerActivity.start(
                context = context,
                items = queue.map { PlayItem(it.name, it.url) },
                index = index,
                isLive = live,
                userAgent = state.active?.userAgent.orEmpty(),
            )
        }
    }
    val toggleFav: (Item) -> Unit = { item ->
        val wasFav = vm.isFavorite(item)
        vm.toggleFavorite(item)
        Toast.makeText(
            context,
            if (wasFav) R.string.fav_removed else R.string.fav_added,
            Toast.LENGTH_SHORT,
        ).show()
    }

    val favoriteItems = remember(lib, state.favorites) {
        lib?.let { l -> (l.movies + l.series + l.live).filter { favKey(l.sourceId, it) in state.favorites } }.orEmpty()
    }
    val removeResume: (ResumeEntry) -> Unit = { e ->
        ResumeStore.remove(context, e.url)
        resume = ResumeStore.all(context)
    }
    val playResume: (ResumeEntry) -> Unit = { e ->
        PlayerActivity.start(
            context = context,
            items = listOf(PlayItem(e.title, e.url, e.image, Downloads.localUri(context, e.url))),
            index = 0,
            isLive = false,
            userAgent = state.active?.userAgent.orEmpty(),
        )
    }

    // TV, tablets and landscape: side rail + glowing cards.
    if (!phone) {
        TvLayout(
            state = state,
            tab = tab,
            onTab = { tab = it; query = "" },
            categories = categories,
            category = category,
            onCategory = { category = it },
            visible = visible,
            query = query,
            onQuery = { query = it },
            resume = resume,
            favorites = favoriteItems,
            onResume = playResume,
            onRemoveResume = removeResume,
            onPlay = play,
            onLongPress = toggleFav,
            onDownloads = onOpenDownloads,
            onSettings = onManageSources,
            onRefresh = { vm.refresh() },
            requestInitialFocus = tv,
            counts = remember(tabItems) { tabItems.groupingBy { it.group }.eachCount() },
            sectionCounts = mapOf(
                Tab.LIVE to (lib?.live?.size ?: 0),
                Tab.MOVIES to (lib?.movies?.size ?: 0),
                Tab.SERIES to (lib?.series?.size ?: 0),
                Tab.FAVORITES to favoriteItems.size,
            ),
        )
        return
    }

    Box(Modifier.fillMaxSize().appBackground()) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        TopBar(
            sourceName = state.active?.name.orEmpty(),
            searching = searching && !phone,
            query = query,
            onQuery = { query = it },
            onSearch = { searching = true },
            onCloseSearch = { query = ""; searching = false },
            onRefresh = vm::refresh,
            onSettings = onManageSources,
            showSearch = !phone,
            onFavorites = if (phone) ({ tab = Tab.FAVORITES }) else null,
            onDownloads = onOpenDownloads,
        )
        if (!phone) TabsRow(tab = tab, onTab = { tab = it }, requestInitialFocus = tv, includeHome = !tv)

        when {
            lib == null && state.loading -> LoadingBox(stringResource(R.string.loading))
            lib == null && state.error != null -> MessageBox(
                title = stringResource(R.string.error_title),
                body = state.error,
                actionLabel = stringResource(R.string.retry),
                onAction = vm::refresh,
            )
            tab == Tab.HOME && query.isBlank() -> {
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                HomeFeed(
                    lib = lib,
                    resume = resume,
                    favorites = remember(lib, state.favorites) {
                        lib?.let { l -> (l.movies + l.series + l.live).filter { favKey(l.sourceId, it) in state.favorites } }.orEmpty()
                    },
                    bottomInset = bottomInset,
                    onPlayItem = { item -> play(listOf(item), 0) },
                    onRemoveResume = { e ->
                        ResumeStore.remove(context, e.url)
                        resume = ResumeStore.all(context)
                    },
                    onResume = { e ->
                        PlayerActivity.start(
                            context = context,
                            items = listOf(PlayItem(e.title, e.url, e.image, Downloads.localUri(context, e.url))),
                            index = 0,
                            isLive = false,
                            userAgent = state.active?.userAgent.orEmpty(),
                        )
                    },
                    onTab = { tab = it },
                )
            }
            else -> {
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                val showCategories = categories.size > 1 && query.isBlank()
                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        if (showCategories) {
                            CategoryList(
                                categories = categories,
                                selected = category,
                                onSelect = { category = it },
                                modifier = Modifier.width(250.dp).fillMaxHeight(),
                            )
                        }
                        ContentArea(visible, tab, wide, state, play, toggleFav, Modifier.weight(1f), bottomInset)
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        if (phone && tab != Tab.HOME) {
                            SectionHeader(
                                title = stringResource(tab.label),
                                total = tabItems.size,
                                category = category,
                                showCategory = categories.size > 1,
                                onPickCategory = { pickCategory = true },
                                query = sectionQuery,
                                onQuery = { sectionQuery = it },
                                shown = visible.size,
                            )
                        } else if (showCategories) {
                            CategoryChips(categories, category) { category = it }
                        }
                        ContentArea(visible, tab, wide, state, play, toggleFav, Modifier.weight(1f), bottomInset)
                    }
                }
            }
        }
    }
    if (pickCategory) {
        CategoryPickerDialog(
            categories = categories,
            counts = remember(tabItems) { tabItems.groupingBy { it.group }.eachCount() },
            total = tabItems.size,
            selected = category,
            onSelect = { category = it; pickCategory = false },
            onDismiss = { pickCategory = false },
        )
    }
    if (phone && searching) {
        GlobalSearchOverlay(
            lib = lib,
            query = query,
            onQuery = { query = it },
            onClose = { query = ""; searching = false },
            state = state,
            onPlay = play,
            onLongPress = toggleFav,
        )
    }
    if (phone && !searching) {
        BottomBar(
            tab = tab,
            onTab = { tab = it; query = ""; searching = false },
            onSearch = { searching = true },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
    }
}

@Composable
private fun TopBar(
    sourceName: String,
    searching: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onRefresh: () -> Unit,
    onSettings: () -> Unit,
    showSearch: Boolean = true,
    onFavorites: (() -> Unit)? = null,
    onDownloads: () -> Unit = {},
) {
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(searching) {
        if (searching) runCatching { searchFocus.requestFocus() }
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Badboda", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(" IPTV", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary)
        Spacer(Modifier.width(16.dp))
        if (searching) {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                trailingIcon = {
                    IconButton(onClick = onCloseSearch) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close))
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).focusRequester(searchFocus),
            )
        } else {
            Text(
                sourceName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (showSearch) {
                IconButton(onClick = onSearch) {
                    Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search))
                }
            }
            if (onFavorites != null) {
                IconButton(onClick = onFavorites) {
                    Icon(Icons.Filled.Favorite, contentDescription = stringResource(R.string.tab_favorites))
                }
            }
        }
        IconButton(onClick = onDownloads) {
            Icon(AppIcons.Download, contentDescription = stringResource(R.string.downloads))
        }
        IconButton(onClick = onRefresh) {
            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.refresh))
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.playlists))
        }
        ProfileButton()
    }
}

/** The current profile's avatar; tap to switch profile. */
@Composable
internal fun ProfileButton(size: androidx.compose.ui.unit.Dp = 32.dp) {
    val profiles by com.badboda.iptv.data.Profiles.all.collectAsState()
    val active by com.badboda.iptv.data.Profiles.active.collectAsState()
    val p = profiles.firstOrNull { it.id == active } ?: return
    IconButton(onClick = { com.badboda.iptv.data.Profiles.openPicker() }) {
        ProfileAvatar(p, size, showLock = false)
    }
}

@Composable
private fun TabsRow(tab: Tab, onTab: (Tab) -> Unit, requestInitialFocus: Boolean, includeHome: Boolean) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (requestInitialFocus) runCatching { firstFocus.requestFocus() }
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Tab.entries.filter { includeHome || it != Tab.HOME }.forEachIndexed { i, t ->
            FilterChip(
                selected = t == tab,
                onClick = { onTab(t) },
                label = { Text(stringResource(t.label), modifier = Modifier.padding(vertical = 6.dp)) },
                modifier = if (i == 0) Modifier.focusRequester(firstFocus) else Modifier,
            )
        }
    }
}

@Composable
private fun CategoryList(
    categories: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val other = stringResource(R.string.other)
    val all = stringResource(R.string.all)
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            CategoryRow(all, selected == null) { onSelect(null) }
        }
        items(categories) { c ->
            CategoryRow(c.ifBlank { other }, selected == c) { onSelect(c) }
        }
    }
}

@Composable
private fun CategoryRow(label: String, selected: Boolean, onClick: () -> Unit) {
    FocusCard(
        onClick = onClick,
        selected = selected,
        modifier = Modifier.fillMaxWidth(),
        corner = 12.dp,
        focusedScale = 1.02f,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun CategoryChips(categories: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    val other = stringResource(R.string.other)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text(stringResource(R.string.all)) })
        }
        items(categories) { c ->
            FilterChip(
                selected = selected == c,
                onClick = { onSelect(c) },
                label = { Text(c.ifBlank { other }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

@Composable
internal fun ContentArea(
    items: List<Item>,
    tab: Tab,
    wide: Boolean,
    state: UiState,
    onPlay: (List<Item>, Int) -> Unit,
    onLongPress: (Item) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
) {
    if (items.isEmpty()) {
        MessageBox(
            title = stringResource(R.string.empty),
            body = if (tab == Tab.FAVORITES) stringResource(R.string.favorites_hint) else null,
            modifier = modifier,
        )
        return
    }
    val sourceId = state.active?.id.orEmpty()
    val posters = tab == Tab.MOVIES || tab == Tab.SERIES
    val padding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp + bottomInset)

    if (posters) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (wide) 150.dp else 108.dp),
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = modifier.fillMaxSize(),
        ) {
            itemsIndexed(items) { i, item ->
                PosterCard(
                    item = item,
                    favorite = favKey(sourceId, item) in state.favorites,
                    onClick = { onPlay(items, i) },
                    onLongClick = { onLongPress(item) },
                )
            }
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (wide) 320.dp else 280.dp),
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier.fillMaxSize(),
        ) {
            itemsIndexed(items) { i, item ->
                ChannelRow(
                    item = item,
                    favorite = favKey(sourceId, item) in state.favorites,
                    showGroup = tab == Tab.FAVORITES || tab == Tab.HOME,
                    onClick = { onPlay(items, i) },
                    onLongClick = { onLongPress(item) },
                )
            }
        }
    }
}

@Composable
private fun ChannelRow(
    item: Item,
    favorite: Boolean,
    showGroup: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 60.dp, height = 46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center,
            ) {
                Initials(item.name)
                if (item.logo != null) {
                    AsyncImage(
                        model = item.logo,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.number?.let { "$it · ${item.name}" } ?: item.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showGroup && item.group.isNotBlank()) {
                    Text(
                        item.group,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (favorite) {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PosterCard(item: Item, favorite: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    FocusCard(onClick = onClick, onLongClick = onLongClick, modifier = Modifier.fillMaxWidth()) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Initials(item.name)
                if (item.logo != null) {
                    AsyncImage(
                        model = item.logo,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (favorite) {
                    Icon(
                        Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp),
                    )
                }
            }
            Text(
                item.name,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun WelcomeScreen(onAddSource: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .appBackground()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row {
            Text("Badboda", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
            Text(" IPTV", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.secondary)
        }
        Spacer(Modifier.height(8.dp))
        MessageBox(
            title = stringResource(R.string.welcome_title),
            body = stringResource(R.string.welcome_body) + "\n\n" + stringResource(R.string.disclaimer),
            actionLabel = stringResource(R.string.add_playlist),
            onAction = onAddSource,
            modifier = Modifier.height(320.dp),
        )
        // A new TV: link it to the phone, which can send its subscription along.
        if (com.badboda.iptv.data.CloudSync.enabled) {
            SyncSettings(Modifier.widthIn(max = 560.dp))
        }
    }
}
