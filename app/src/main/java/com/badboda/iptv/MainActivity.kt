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
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.badboda.iptv.ui.MainViewModel
import com.badboda.iptv.ui.screens.AddSourceScreen
import com.badboda.iptv.ui.screens.HomeScreen
import com.badboda.iptv.ui.screens.DownloadsScreen
import com.badboda.iptv.ui.screens.LocalEpgLoader
import androidx.compose.runtime.CompositionLocalProvider
import com.badboda.iptv.ui.screens.MovieScreen
import com.badboda.iptv.ui.screens.SeriesScreen
import com.badboda.iptv.ui.screens.SourcesScreen
import com.badboda.iptv.ui.theme.BadbodaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Status / navigation bar icons follow the phone's dark or light mode, like the app.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            BadbodaTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation(vm: MainViewModel = viewModel()) {
    val nav = rememberNavController()
    val state by vm.state.collectAsStateWithLifecycle()

    NavHost(
        navController = nav,
        startDestination = "home",
        modifier = Modifier.fillMaxSize().appBackground(),
    ) {
        composable("home") {
            CompositionLocalProvider(LocalEpgLoader provides { item, limit -> vm.epg(item, limit) }) {
            HomeScreen(
                state = state,
                vm = vm,
                onAddSource = { nav.navigate("edit") },
                onManageSources = { nav.navigate("sources") },
                onOpenSeries = { item ->
                    vm.openSeries(item)
                    nav.navigate("series")
                },
                onOpenMovie = { item ->
                    vm.openMovie(item)
                    nav.navigate("movie")
                },
                onOpenDownloads = { nav.navigate("downloads") },
            )
            }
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
        composable("movie") {
            MovieScreen(item = vm.selectedMovie, vm = vm, onBack = { nav.popBackStack() })
        }
        composable("series") {
            SeriesScreen(item = vm.selectedSeries, vm = vm, onBack = { nav.popBackStack() })
        }
    }
}
