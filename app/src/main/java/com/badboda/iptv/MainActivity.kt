package com.badboda.iptv

import com.badboda.iptv.ui.theme.appBackground
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.Alignment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.badboda.iptv.ui.MainViewModel
import com.badboda.iptv.ui.UpdateDialog
import com.badboda.iptv.ui.DemoLaunch
import com.badboda.iptv.ui.isTv
import com.badboda.iptv.ui.screens.Tab
import androidx.compose.runtime.LaunchedEffect
import com.badboda.iptv.ui.screens.AddSourceScreen
import com.badboda.iptv.ui.screens.HomeScreen
import com.badboda.iptv.ui.screens.PersonScreen
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.Person
import android.net.Uri
import androidx.compose.runtime.remember
import com.badboda.iptv.ui.screens.DownloadsScreen
import androidx.compose.runtime.CompositionLocalProvider
import com.badboda.iptv.ui.screens.MovieScreen
import com.badboda.iptv.ui.screens.SeriesScreen
import com.badboda.iptv.ui.screens.SourcesScreen
import com.badboda.iptv.ui.theme.BadbodaTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.badboda.iptv.data.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Status / navigation bar icons follow the phone's dark or light mode, like the app.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (BuildConfig.SELF_UPDATE && intent?.getBooleanExtra("demo", false) == true) {
            DemoLaunch.active = true
            DemoLaunch.tab = intent.getStringExtra("tab")?.let { t -> Tab.entries.firstOrNull { it.name == t } }
            DemoLaunch.phone = intent.getBooleanExtra("phone", false)
            DemoLaunch.screen = intent.getStringExtra("screen")?.takeIf { it.isNotBlank() && it != "none" }
            intent.getStringExtra("homeStyle")?.takeIf { it.isNotBlank() }?.let {
                com.badboda.iptv.data.AppPrefs.setTvHome(this, it)
            }
            intent.getStringExtra("theme")?.takeIf { it.isNotBlank() }?.let {
                com.badboda.iptv.data.AppPrefs.setThemeMode(this, it)
            }
            // Screenshot tests: "--es lang fr" (or "system").
            intent.getStringExtra("lang")?.takeIf { it.isNotBlank() }?.let {
                com.badboda.iptv.data.AppLanguage.set(this, if (it == "system") "" else it)
            }
        }
        // Splash animation when the app is opened from the launcher (not after a rotation, demo, or a link).
        com.badboda.iptv.player.CastRemote.init(this)
        val showSplash = savedInstanceState == null && !DemoLaunch.active && intent?.data == null
        setContent {
            val mode by com.badboda.iptv.data.AppPrefs.themeMode
            val dark = when (mode) {
                com.badboda.iptv.data.AppPrefs.THEME_DARK, com.badboda.iptv.data.AppPrefs.THEME_AMOLED, com.badboda.iptv.data.AppPrefs.THEME_DUSK -> true
                com.badboda.iptv.data.AppPrefs.THEME_LIGHT -> false
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            // Status / navigation bar icons follow the chosen look.
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            val effects by com.badboda.iptv.data.AppPrefs.effects
            val light = when (effects) {
                com.badboda.iptv.data.AppPrefs.EFFECTS_LIGHT -> true
                com.badboda.iptv.data.AppPrefs.EFFECTS_FULL -> false
                else -> remember { this@MainActivity.isTv() }
            }
            BadbodaTheme(dark = dark, amoled = mode == com.badboda.iptv.data.AppPrefs.THEME_AMOLED, dusk = mode == com.badboda.iptv.data.AppPrefs.THEME_DUSK) {
                androidx.compose.runtime.CompositionLocalProvider(com.badboda.iptv.ui.theme.LocalLightEffects provides light) {
                    AppRoot(showSplash)
                }
            }
        }
        handlePlayLink(intent)
    }

    /** The remote's / keyboard's search key: search by voice. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_SEARCH) {
            com.badboda.iptv.ui.VoiceSearch.requests.intValue++
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handlePlayLink(intent)
    }

    /** badboda://play?url=…&title=… — from the TV home screen's "Play Next" row. */
    private fun handlePlayLink(intent: android.content.Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "badboda") return
        if (data.host == "open") {
            // Opened once the library is loaded (AppNavigation).
            com.badboda.iptv.player.TvChannel.pendingLink.value = data
            setIntent(android.content.Intent(this, MainActivity::class.java))
            return
        }
        if (data.host != "play") return
        val url = data.getQueryParameter("url") ?: return
        val title = data.getQueryParameter("title").orEmpty()
        val image = data.getQueryParameter("image")
        com.badboda.iptv.player.PlayerActivity.start(
            context = this,
            items = listOf(
                com.badboda.iptv.player.PlayItem(title, url, image, com.badboda.iptv.data.Downloads.localUri(this, url)),
            ),
            index = 0,
            isLive = false,
            userAgent = "",
        )
        setIntent(android.content.Intent(this, MainActivity::class.java))
    }
}

/** Splash animation → intro pages (first launch only) → the app. */
@Composable
private fun AppRoot(showSplash: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var splash by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(showSplash) }
    var intro by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(!DemoLaunch.active && !com.badboda.iptv.data.AppPrefs.onboarded(context))
    }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        val picker by com.badboda.iptv.data.Profiles.pickerOpen
        val activeProfile by com.badboda.iptv.data.Profiles.active.collectAsStateWithLifecycle()
        val page = when {
            intro -> "intro"
            picker && !DemoLaunch.active -> "profiles"
            else -> "app"
        }
        androidx.compose.animation.Crossfade(targetState = page, label = "page") { p ->
            when (p) {
                "intro" -> com.badboda.iptv.ui.screens.OnboardingScreen(onFinish = {
                    com.badboda.iptv.data.AppPrefs.setOnboarded(context)
                    intro = false
                })
                "profiles" -> {
                    val canClose by com.badboda.iptv.data.Profiles.pickerCanClose
                    if (canClose) androidx.activity.compose.BackHandler { com.badboda.iptv.data.Profiles.closePicker() }
                    com.badboda.iptv.ui.screens.ProfilesScreen(
                        canClose = canClose,
                        startManaging = com.badboda.iptv.data.Profiles.pickerManage.value,
                        onClose = { com.badboda.iptv.data.Profiles.closePicker() },
                    )
                }
                // A different profile starts again from Home.
                else -> androidx.compose.runtime.key(activeProfile) { AppNavigation() }
            }
        }
        // While something plays on a Cast device: a small bar to get back to its controls.
        if (page == "app") {
            val phoneLayout = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
            com.badboda.iptv.player.CastMiniBar(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = if (phoneLayout) 104.dp else 20.dp),
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = splash,
            enter = androidx.compose.animation.EnterTransition.None,
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(450)) +
                androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(450), targetScale = 1.15f),
        ) {
            com.badboda.iptv.ui.AnimatedSplash(onDone = { splash = false })
        }
    }
}

@Composable
fun AppNavigation(vm: MainViewModel = viewModel()) {
    val nav = rememberNavController()
    val state by vm.state.collectAsStateWithLifecycle()

    // Movie / series / actor pages are addressed by id, so going from a movie to a similar
    // one (or to an actor and back) keeps every page in the back stack showing the right item.
    val openItem: (Item) -> Unit = { item ->
        if (item.url.isEmpty() && item.seriesId != null) {
            vm.openSeries(item)
            nav.navigate("series/${Uri.encode(item.id)}")
        } else {
            vm.openMovie(item)
            nav.navigate("movie/${Uri.encode(item.id)}")
        }
    }
    val openPerson: (Person) -> Unit = { person ->
        vm.openPerson(person)
        nav.navigate("person/${person.id}")
    }

    // Screenshot / demo mode (debug builds): install the demo playlist, then open the asked-for page.
    LaunchedEffect(Unit) { if (DemoLaunch.active) vm.installDemo() }
    LaunchedEffect(state.library) {
        val lib = state.library ?: return@LaunchedEffect
        when (DemoLaunch.screen) {
            "movie" -> lib.movies.firstOrNull()?.let(openItem)
            "series" -> lib.series.firstOrNull()?.let { s ->
                vm.openSeries(s)
                nav.navigate("series/${Uri.encode(s.id)}")
            }
            "downloads" -> nav.navigate("downloads")
            "sources" -> nav.navigate("sources")
            "guide" -> DemoLaunch.guide = true
        }
        DemoLaunch.screen = null
    }

    UpdateDialog(vm)

    val context = androidx.compose.ui.platform.LocalContext.current
    // A card from the TV home screen's Favorites row: open it once the library is here.
    val link = com.badboda.iptv.player.TvChannel.pendingLink.value
    androidx.compose.runtime.LaunchedEffect(link, state.library) {
        val lib = state.library ?: return@LaunchedEffect
        val uri = link ?: return@LaunchedEffect
        com.badboda.iptv.player.TvChannel.pendingLink.value = null
        val id = uri.getQueryParameter("id") ?: return@LaunchedEffect
        when (uri.getQueryParameter("kind")) {
            "LIVE" -> {
                val i = lib.live.indexOfFirst { it.id == id }
                if (i >= 0) {
                    val queue = lib.live.filter { it.url.isNotEmpty() }
                    com.badboda.iptv.player.PlayerActivity.start(
                        context = context,
                        items = queue.map { com.badboda.iptv.player.PlayItem(it.name, it.url) },
                        index = queue.indexOf(lib.live[i]).coerceAtLeast(0),
                        isLive = true,
                        userAgent = state.active?.userAgent.orEmpty(),
                    )
                }
            }
            "SERIES" -> lib.series.firstOrNull { it.id == id }?.let(openItem)
            else -> lib.movies.firstOrNull { it.id == id }?.let(openItem)
        }
    }
    // Keep the TV home screen's Favorites row (main profile) up to date.
    androidx.compose.runtime.LaunchedEffect(state.library, state.favorites) {
        val lib = state.library ?: return@LaunchedEffect
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val store = (context.applicationContext as BadbodaApp).store
            val keys = store.snapshotFavorites(com.badboda.iptv.data.Profiles.MAIN)
            val favs = (lib.movies + lib.series + lib.live).filter { com.badboda.iptv.data.favKey(lib.sourceId, it) in keys }
            com.badboda.iptv.player.TvChannel.sync(context, favs)
        }
    }

    NavHost(
        navController = nav,
        startDestination = "home",
        modifier = Modifier.fillMaxSize().appBackground(),
    ) {
        composable("home") {
            HomeScreen(
                state = state,
                vm = vm,
                onAddSource = { nav.navigate("edit") },
                onManageSources = { nav.navigate("sources") },
                onOpenSeries = openItem,
                onOpenMovie = openItem,
                onOpenDownloads = { nav.navigate("downloads") },
            )
        }
        composable("downloads") {
            DownloadsScreen(onBack = { nav.popBackStack() })
        }
        composable("sources") {
            SourcesScreen(
                state = state,
                onBack = { nav.popBackStack() },
                onAdd = { nav.navigate("edit") },
                onEdit = { nav.navigate("edit?id=${it.id}") },
                onSelect = { source ->
                    vm.selectSource(source)
                    nav.popBackStack()
                },
                onDelete = { vm.deleteSource(it) },
                tmdbToken = vm.tmdbToken,
                onSaveTmdbToken = { vm.saveTmdbToken(it) },
                updatesEnabled = vm.updatesEnabled,
                updateChecking = vm.update.checking,
                updateMessage = vm.update.message,
                onCheckUpdates = { vm.checkForUpdate(manual = true) },
            )
        }
        composable(
            route = "edit?id={id}",
            arguments = listOf(navArgument("id") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }),
        ) { entry ->
            val id = entry.arguments?.getString("id")
            AddSourceScreen(
                existing = state.sources.firstOrNull { it.id == id },
                onBack = { nav.popBackStack() },
                onSave = { source, done -> vm.saveSource(source, done) },
            )
        }
        composable("movie/{id}") { entry ->
            val id = entry.arguments?.getString("id")
            val item = remember(id, state.library) {
                state.library?.let { lib -> (lib.movies + lib.series).firstOrNull { it.id == id } }
                    ?: vm.selectedMovie?.takeIf { it.id == id }
            }
            MovieScreen(
                item = item,
                vm = vm,
                onBack = { nav.popBackStack() },
                onOpenPerson = openPerson,
                onOpenItem = openItem,
            )
        }
        composable("series/{id}") { entry ->
            val id = entry.arguments?.getString("id")
            val item = remember(id, state.library) {
                state.library?.series?.firstOrNull { it.id == id } ?: vm.selectedSeries?.takeIf { it.id == id }
            }
            SeriesScreen(
                item = item,
                vm = vm,
                onBack = { nav.popBackStack() },
                onOpenPerson = openPerson,
                onOpenItem = openItem,
            )
        }
        composable("person/{id}") { entry ->
            val id = entry.arguments?.getString("id")?.toIntOrNull()
            val person = vm.selectedPerson?.takeIf { it.id == id } ?: id?.let { Person(it, "") }
            PersonScreen(person = person, vm = vm, onBack = { nav.popBackStack() }, onOpen = openItem)
        }
    }
}
