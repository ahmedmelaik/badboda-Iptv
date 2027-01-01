package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.buttonFocusRing
import com.badboda.iptv.ui.theme.tvFocusRing
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.badboda.iptv.ui.theme.focusScale
import androidx.compose.material.icons.filled.CheckCircle
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.CircularProgressIndicator
import com.badboda.iptv.ui.theme.softCard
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
import com.badboda.iptv.ui.theme.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.badboda.iptv.ui.TvTextField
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
    val tv = remember { context.isTv() } && !com.badboda.iptv.ui.DemoLaunch.phone
    val wide = LocalConfiguration.current.screenWidthDp >= 720

    // Tablets: a chosen home look (Cinematic / Glass) uses the big-screen layout even in portrait.
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val homeLook by com.badboda.iptv.data.AppPrefs.tvHome
    val phone = !tv && !wide && !(tablet && homeLook != com.badboda.iptv.data.AppPrefs.HOME_CLASSIC)
    var tab by rememberSaveable { mutableStateOf(com.badboda.iptv.ui.DemoLaunch.tab ?: Tab.HOME) }
    var resume by remember { mutableStateOf(ResumeStore.all(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resume = ResumeStore.all(context) }
    // Positions saved on another device.
    val synced = com.badboda.iptv.data.CloudSync.resumeVersion.intValue
    androidx.compose.runtime.LaunchedEffect(synced) { if (synced > 0) resume = ResumeStore.all(context) }
    var category by rememberSaveable(tab) { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    // Search key on the remote: listen, then search for what was said.
    val voice = com.badboda.iptv.ui.rememberVoiceSearch { text ->
        query = text
        searching = true
    }
    val voiceRequests = com.badboda.iptv.ui.VoiceSearch.requests.intValue
    val seenVoice = rememberSaveable { mutableStateOf(voiceRequests) }
    androidx.compose.runtime.LaunchedEffect(voiceRequests) {
        if (voiceRequests != seenVoice.value) {
            seenVoice.value = voiceRequests
            voice()
        }
    }
    var sectionQuery by rememberSaveable(tab) { mutableStateOf("") }
    var pickCategory by rememberSaveable { mutableStateOf(false) }

    // Hidden categories (per profile) are left out everywhere.
    val hiddenVersion = com.badboda.iptv.data.HiddenCategories.version.intValue
    val profileId by com.badboda.iptv.data.Profiles.active.collectAsStateWithLifecycle()
    val lib = remember(state.library, hiddenVersion, profileId) {
        com.badboda.iptv.data.HiddenCategories.apply(context, state.library)
    }
    val viewState = remember(state, lib) { if (lib === state.library) state else state.copy(library = lib) }
    var manageCategories by remember { mutableStateOf<Tab?>(null) }
    var guideOpen by remember { mutableStateOf(false) }
    LaunchedEffect(lib) {
        if (lib != null && com.badboda.iptv.ui.DemoLaunch.guide) {
            com.badboda.iptv.ui.DemoLaunch.guide = false
            guideOpen = true
        }
    }
    val favOrder = com.badboda.iptv.data.FavoriteOrder.version.intValue
    val tabItems: List<Item> = remember(lib, tab, state.favorites, favOrder) {
        when (tab) {
            Tab.HOME -> lib?.let { it.live + it.movies + it.series }.orEmpty()
            Tab.LIVE -> lib?.live.orEmpty()
            Tab.MOVIES -> lib?.movies.orEmpty()
            Tab.SERIES -> lib?.series.orEmpty()
            Tab.FAVORITES -> lib?.let { l ->
                com.badboda.iptv.data.FavoriteOrder.sort(
                    context,
                    l.sourceId,
                    (l.live + l.movies + l.series).filter { favKey(l.sourceId, it) in state.favorites },
                )
            }.orEmpty()
        }
    }
    val categories = remember(tabItems, tab) {
        if (tab == Tab.FAVORITES || tab == Tab.HOME) emptyList() else tabItems.asSequence().map { it.group }.distinct().toList()
    }
    // The filter runs when the typing pauses, not on every letter.
    val settledQuery = com.badboda.iptv.ui.rememberDebounced(if (phone) sectionQuery else query)
    val visible = remember(tabItems, category, settledQuery, phone) {
        val q = settledQuery.trim()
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
    // Switching section. Live (if set in Settings): start the last channel watched at once,
    // queued with the rest of its category so channel up / down works.
    val openTab: (Tab) -> Unit = { t ->
        val entering = t == Tab.LIVE && tab != Tab.LIVE
        tab = t
        if (entering && com.badboda.iptv.data.AppPrefs.openLastChannel(context)) {
            val live = lib?.live.orEmpty().filter { it.url.isNotEmpty() }
            com.badboda.iptv.data.RecentChannels.items(context, live).firstOrNull()?.let { last ->
                val queue = live.filter { it.group == last.group }
                play(queue, queue.indexOf(last).coerceAtLeast(0))
            }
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

    val favoriteItems = remember(lib, state.favorites, favOrder) {
        lib?.let { l ->
            com.badboda.iptv.data.FavoriteOrder.sort(
                context,
                l.sourceId,
                (l.movies + l.series + l.live).filter { favKey(l.sourceId, it) in state.favorites },
            )
        }.orEmpty()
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
            state = viewState,
            onManageCategories = { manageCategories = tab },
            onGuide = { guideOpen = true },
            tab = tab,
            onTab = { openTab(it); query = "" },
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
        if (guideOpen) {
            TvGuide(
                channels = visible.filter { it.kind == com.badboda.iptv.data.ContentKind.LIVE },
                userAgent = state.active?.userAgent.orEmpty(),
                onPlay = { list, i -> guideOpen = false; play(list, i) },
                onClose = { guideOpen = false },
            )
        }
        // "Hide / show categories" from the TV category column (it was only drawn on phones).
        manageCategories?.let { t ->
            HideCategoriesDialog(
                tab = t,
                fullLibrary = state.library,
                onDismiss = { manageCategories = null; category = null },
            )
        }
        return
    }

    // Dusk theme on a phone: the home is a full-bleed film page (its own top bar over the picture).
    val duskHome = phone && com.badboda.iptv.ui.theme.LocalDusk.current && tab == Tab.HOME && query.isBlank() && lib != null
    Box(Modifier.fillMaxSize().appBackground()) {
    if (duskHome) DuskHomeFeed(
        lib = lib,
        state = viewState,
        resume = resume,
        favorites = favoriteItems,
        bottomInset = bottomInset,
        onPlay = play,
        onLongPress = toggleFav,
        onResume = playResume,
        onRemoveResume = removeResume,
        onTab = { openTab(it) },
        onSearch = { searching = true },
        onDownloads = onOpenDownloads,
        onSettings = onManageSources,
    ) else Column(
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
        if (!phone) TabsRow(tab = tab, onTab = { openTab(it) }, requestInitialFocus = tv, includeHome = !tv)

        when {
            lib == null && state.loading -> com.badboda.iptv.ui.SkeletonFeed(tall = false)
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
                    onTab = { openTab(it) },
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
                        if (tab == Tab.FAVORITES) FavoriteSortChips(Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        if (tab == Tab.LIVE && visible.isNotEmpty()) {
                            androidx.compose.material3.TextButton(
                                onClick = { guideOpen = true },
                                modifier = Modifier.padding(horizontal = 8.dp).tvFocusRing(),
                            ) { Text("▦  " + stringResource(R.string.guide_title)) }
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
            onManage = { pickCategory = false; manageCategories = tab },
        )
    }
    // Live: programme guide for the channels shown (the chosen category).
    if (guideOpen) {
        val channels = visible.filter { it.kind == com.badboda.iptv.data.ContentKind.LIVE }
        TvGuide(
            channels = channels,
            userAgent = state.active?.userAgent.orEmpty(),
            onPlay = { list, i -> guideOpen = false; play(list, i) },
            onClose = { guideOpen = false },
        )
    }
    manageCategories?.let { t ->
        HideCategoriesDialog(
            tab = t,
            fullLibrary = state.library,
            onDismiss = { manageCategories = null; category = null },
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
            onTab = { openTab(it); query = ""; searching = false },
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
        Text("Bod", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(" Tv", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary)
        Spacer(Modifier.width(16.dp))
        if (searching) {
            TvTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                trailingIcon = {
                    Row {
                        com.badboda.iptv.ui.VoiceButton(onResult = onQuery)
                        IconButton(onClick = onCloseSearch) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close))
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).focusRequester(searchFocus),
                live = true,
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
    val profiles by com.badboda.iptv.data.Profiles.all.collectAsStateWithLifecycle()
    val active by com.badboda.iptv.data.Profiles.active.collectAsStateWithLifecycle()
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
                modifier = Modifier.buttonFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .then(if (i == 0) Modifier.focusRequester(firstFocus) else Modifier),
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
            FilterChip(
                    modifier = Modifier.buttonFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)), selected = selected == null, onClick = { onSelect(null) }, label = { Text(stringResource(R.string.all)) })
        }
        items(categories) { c ->
            FilterChip(
                    modifier = Modifier.buttonFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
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
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val sync = com.badboda.iptv.data.CloudSync
    val st by sync.state
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    // Leaving the screen stops waiting for a phone.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { sync.stopPairing() } }

    Column(
        Modifier
            .fillMaxSize()
            .appBackground()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .statusBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row {
            Text("Boda", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
            Text(" TV", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.secondary)
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.welcome_choose),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))

        val manual: @Composable (Modifier) -> Unit = { m ->
            WelcomeOption(
                icon = { Icon(Icons.Filled.Edit, null, modifier = Modifier.size(34.dp)) },
                title = stringResource(R.string.welcome_manual),
                body = stringResource(R.string.welcome_manual_body),
                modifier = m.focusRequester(first),
                onClick = onAddSource,
            )
        }
        val phone: @Composable (Modifier) -> Unit = { m ->
            val code = st.pairingCode
            WelcomeOption(
                icon = { Icon(AppIcons.Cast, null, modifier = Modifier.size(34.dp)) },
                title = stringResource(R.string.welcome_phone),
                body = when {
                    code != null -> stringResource(R.string.welcome_phone_steps)
                    st.error != null -> st.error.orEmpty()
                    else -> stringResource(R.string.welcome_phone_body)
                },
                modifier = m,
                onClick = { if (code == null && !st.busy) sync.startPairing() },
            ) {
                when {
                    code != null -> {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            code.chunked(3).joinToString(" "),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.sync_waiting), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    st.busy -> {
                        Spacer(Modifier.height(12.dp))
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }

        val showPhone = sync.enabled
        if (wide) {
            Row(
                Modifier.widthIn(max = 820.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                manual(Modifier.weight(1f).fillMaxHeight())
                if (showPhone) phone(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                manual(Modifier.fillMaxWidth())
                if (showPhone) phone(Modifier.fillMaxWidth())
            }
        }

        if (showPhone) {
            Spacer(Modifier.height(20.dp))
            GoogleSyncRow(Modifier.widthIn(max = 820.dp))
        }

        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.disclaimer),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 600.dp),
        )
    }
}

/**
 * "Sign in with Google" on the welcome screen, so it's clear from the start that favorites,
 * continue watching and profiles can follow the user to other devices.
 */
@Composable
private fun GoogleSyncRow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val sync = com.badboda.iptv.data.CloudSync
    val st by sync.state
    Row(
        modifier
            .fillMaxWidth()
            .softCard(RoundedCornerShape(20.dp), 20.dp)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(if (st.signedIn) R.string.welcome_google_on else R.string.welcome_google_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                if (st.signedIn && st.who.isNotBlank()) st.who else stringResource(R.string.welcome_google_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            st.error?.takeIf { !st.signedIn && st.pairingCode == null }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.width(12.dp))
        if (st.signedIn) {
            Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(28.dp))
        } else {
            val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .border(2.dp, if (focused) MaterialTheme.colorScheme.primary else Color(0xFFDADCE0), RoundedCornerShape(50))
                    .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), enabled = !st.busy) {
                        val activity = context.findActivityForSignIn() ?: return@clickable
                        scope.launch { sync.signInWithGoogle(activity) }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (st.busy && st.pairingCode == null) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF4285F4))
                } else {
                    Text("G", color = Color(0xFF4285F4), style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.sync_sign_in_google), color = Color(0xFF1F1F1F), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private fun android.content.Context.findActivityForSignIn(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

/** A big choice card on the welcome screen; grows and gets a border when focused (TV remote). */
@Composable
private fun WelcomeOption(
    icon: @Composable () -> Unit,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val light = com.badboda.iptv.ui.theme.LocalLightEffects.current
    val animated by androidx.compose.animation.core.animateFloatAsState(if (focused) 1.04f else 1f, label = "opt")
    Column(
        modifier
            .focusScale { if (light) 1f else animated }
            .softCard(RoundedCornerShape(24.dp), 24.dp)
            .then(
                if (focused) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(24.dp))
                else Modifier,
            )
            .clip(RoundedCornerShape(24.dp))
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), onClick = onClick)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.primary,
            ) { icon() }
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        extra()
    }
}
