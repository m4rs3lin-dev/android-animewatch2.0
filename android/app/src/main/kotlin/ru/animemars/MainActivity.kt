package ru.animemars

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.animemars.theme.AppBackground
import ru.animemars.theme.AppTheme
import ru.animemars.theme.LocalUi
import ru.animemars.ui.AuthScreen
import ru.animemars.ui.MainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme by app.prefs.theme.collectAsStateWithLifecycle(null)
            val user by app.prefs.userId.collectAsStateWithLifecycle(null)
            val config = theme ?: return@setContent
            AppTheme(config) {
                val dark = LocalUi.current.dark
                LaunchedEffect(dark) {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                AppBackground(Modifier.fillMaxSize()) {
                    when (user) {
                        null -> {}
                        -1L -> AuthScreen()
                        else -> MainScreen()
                    }
                }
            }
        }
    }
}
