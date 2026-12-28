package com.youtalk.app.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.youtalk.app.AppContainer
import com.youtalk.app.data.prefs.AppPrefs
import com.youtalk.app.ui.components.MorphingThreadVisualizer
import com.youtalk.app.ui.components.OrbMode
import com.youtalk.app.ui.screens.apisetup.ApiSetupScreen
import com.youtalk.app.ui.screens.debrief.DebriefScreen
import com.youtalk.app.ui.screens.home.HomeScreen
import com.youtalk.app.ui.screens.liveroom.LiveRoomScreen
import com.youtalk.app.ui.screens.placement.PlacementScreen
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.YouTalkEasing

object Routes {
    const val API_SETUP = "api_setup"
    const val PLACEMENT = "placement"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val LIVE_ROOM = "live_room/{mode}"
    const val DEBRIEF = "debrief/{id}"

    fun liveRoom(mode: String) = "live_room/$mode"
    fun debrief(id: Long) = "debrief/$id"
}

@Composable
fun BootSplash() {
    val colors = LocalYouTalkColors.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MorphingThreadVisualizer(
            mode = OrbMode.IDLE,
            accent = com.youtalk.app.core.theme.AccentColor.YELLOW,
            modifier = Modifier.size(160.dp)
        )
        Text(
            text = "YouTalk",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun YouTalkNav(container: AppContainer, prefs: AppPrefs) {
    val navController: NavHostController = rememberNavController()
    val start = when (com.youtalk.app.DemoRoute.screen) {
        "api" -> Routes.API_SETUP
        "placement" -> Routes.PLACEMENT
        "home" -> Routes.HOME
        "settings" -> Routes.SETTINGS
        "live" -> Routes.liveRoom("FREE_TALK")
        "debrief" -> Routes.debrief(-1L)
        else -> when {
            !prefs.hasApiKey -> Routes.API_SETUP
            !prefs.placementCompleted -> Routes.PLACEMENT
            else -> Routes.HOME
        }
    }

    NavHost(
        navController = navController,
        startDestination = start,
        enterTransition = {
            fadeIn(tween(300, easing = YouTalkEasing)) +
                slideInHorizontally(tween(320, easing = YouTalkEasing)) { it / 14 }
        },
        exitTransition = {
            fadeOut(tween(220, easing = YouTalkEasing)) +
                slideOutHorizontally(tween(280, easing = YouTalkEasing)) { -it / 20 }
        },
        popEnterTransition = {
            fadeIn(tween(280, easing = YouTalkEasing)) +
                slideInHorizontally(tween(300, easing = YouTalkEasing)) { -it / 14 }
        },
        popExitTransition = {
            fadeOut(tween(220, easing = YouTalkEasing)) +
                slideOutHorizontally(tween(280, easing = YouTalkEasing)) { it / 20 }
        }
    ) {
        composable(Routes.API_SETUP) {
            ApiSetupScreen(
                container = container,
                onDone = { goHome ->
                    navController.navigate(if (goHome) Routes.HOME else Routes.PLACEMENT) {
                        popUpTo(Routes.API_SETUP) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.PLACEMENT) {
            PlacementScreen(
                container = container,
                fromSettings = navController.previousBackStackEntry?.destination?.route == Routes.SETTINGS,
                onBack = { navController.popBackStack() },
                onEnterApp = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.PLACEMENT) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.HOME) {
            HomeScreen(
                container = container,
                prefs = prefs,
                onStartSpeaking = { mode -> navController.navigate(Routes.liveRoom(mode)) },
                onRedoPlacement = { navController.navigate(Routes.PLACEMENT) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
            )
        }
        composable(Routes.SETTINGS) {
            com.youtalk.app.ui.screens.settings.SettingsScreen(
                container = container,
                prefs = prefs,
                onBack = { navController.popBackStack() },
                onRedoPlacement = { navController.navigate(Routes.PLACEMENT) }
            )
        }
        composable(
            route = Routes.LIVE_ROOM,
            arguments = listOf(navArgument("mode") { type = NavType.StringType })
        ) { entry ->
            val mode = entry.arguments?.getString("mode") ?: "FREE_TALK"
            LiveRoomScreen(
                container = container,
                mode = mode,
                preview = com.youtalk.app.DemoRoute.screen == "live",
                showDiagnostics = prefs.showLiveDiagnostics,
                onFinished = { id -> navController.navigate(Routes.debrief(id)) },
                onAbort = { navController.popBackStack() },
                onPracticeAgain = {
                    navController.navigate(Routes.liveRoom(mode)) {
                        popUpTo(Routes.LIVE_ROOM) { inclusive = true }
                    }
                }
            )
        }
        composable(
            route = Routes.DEBRIEF,
            arguments = listOf(navArgument("id") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: -1L
            DebriefScreen(
                container = container,
                debriefId = id,
                onPracticeNext = { navController.navigate(Routes.liveRoom("FREE_TALK")) },
                onBackHome = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            )
        }
    }
}
