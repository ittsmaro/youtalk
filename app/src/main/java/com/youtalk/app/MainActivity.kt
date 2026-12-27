package com.youtalk.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youtalk.app.data.prefs.AppPrefs
import com.youtalk.app.ui.navigation.BootSplash
import com.youtalk.app.ui.navigation.YouTalkNav
import com.youtalk.app.ui.theme.YouTalkTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = YouTalkApp.container(this)
        if (BuildConfig.DEBUG) {
            DemoRoute.screen = intent?.getStringExtra("yt_screen")
            DemoRoute.caption = intent?.getStringExtra("yt_caption")
            DemoRoute.theme = intent?.getStringExtra("yt_theme")
            DemoRoute.accent = intent?.getStringExtra("yt_accent")
            DemoRoute.debrief = intent?.getStringExtra("yt_debrief")
            val theme = DemoRoute.theme
            val accent = DemoRoute.accent
            if (theme != null || accent != null) {
                kotlinx.coroutines.MainScope().launch {
                    runCatching {
                        if (theme != null) container.prefs.setTheme(
                            com.youtalk.app.core.theme.SurfaceTheme.valueOf(theme.uppercase())
                        )
                        if (accent != null) container.prefs.setAccent(
                            com.youtalk.app.core.theme.AccentColor.valueOf(accent.uppercase())
                        )
                    }
                }
            }
        }
        setContent {
            val prefs by container.prefs.prefs.collectAsStateWithLifecycle(initialValue = null)
            val resolved = prefs ?: AppPrefs()
            // API Setup is locked to Dark + Solar Yellow; every other screen follows the saved theme.
            val lockedDark = !resolved.hasApiKey
            val dark = lockedDark || resolved.theme == com.youtalk.app.core.theme.SurfaceTheme.DARK
            val view = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect {
                val barColor = if (dark) 0xFF0D0D10.toInt() else 0xFFF7F5F0.toInt()
                window.statusBarColor = barColor
                window.navigationBarColor = barColor
                androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            YouTalkTheme(theme = resolved.theme, accent = resolved.accent) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (prefs == null) {
                        BootSplash()
                    } else {
                        YouTalkNav(container = container, prefs = resolved)
                    }
                }
            }
        }
    }
}
