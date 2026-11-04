package com.slotted.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.slotted.app.ui.AppViewModel
import com.slotted.app.ui.Screen
import com.slotted.app.ui.detail.GameDetailScreen
import com.slotted.app.ui.home.HomeScreen
import com.slotted.app.ui.search.SearchScreen
import com.slotted.app.ui.settings.SettingsScreen
import com.slotted.app.ui.shelf.ShelfScreen
import com.slotted.app.ui.theme.SlottedTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            SlottedTheme { AppRoot(vm) }
        }
    }

    override fun onResume() { super.onResume(); container.music.onForeground(true) }
    override fun onPause() { super.onPause(); container.music.onForeground(false) }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
}

@Composable
private fun AppRoot(vm: AppViewModel) {
    val context = LocalContext.current
    val toast by vm.toast
    LaunchedEffect(toast) {
        toast?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); vm.toast.value = null }
    }
    BackHandler(enabled = vm.backStack.size > 1) { vm.back() }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = vm.screen,
            transitionSpec = {
                (fadeIn(tween(260)) + scaleIn(tween(320), initialScale = 0.96f)) togetherWith
                    (fadeOut(tween(180)) + scaleOut(tween(240), targetScale = 1.03f))
            },
            label = "screens",
        ) { s ->
            when (s) {
                Screen.Home -> HomeScreen(vm)
                is Screen.Shelf -> ShelfScreen(vm, s.collection)
                is Screen.Detail -> GameDetailScreen(vm, s.gameId)
                Screen.Settings -> SettingsScreen(vm)
                Screen.Search -> SearchScreen(vm)
            }
        }
    }
}
