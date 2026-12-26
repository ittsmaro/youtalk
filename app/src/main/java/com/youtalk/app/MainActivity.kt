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

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = YouTalkApp.container(this)
        setContent {
            val prefs by container.prefs.prefs.collectAsStateWithLifecycle(initialValue = null)
            val resolved = prefs ?: AppPrefs()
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
