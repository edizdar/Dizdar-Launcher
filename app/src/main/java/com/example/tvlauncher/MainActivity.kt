package com.example.tvlauncher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.tvlauncher.services.LauncherAccessibilityService
import com.example.tvlauncher.theme.TvLauncherTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
    )
    setContent {
      TvLauncherTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background
        ) {
          MainNavigation()
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    val isHomeIntent = intent.action == Intent.ACTION_MAIN ||
      intent.hasCategory(Intent.CATEGORY_HOME) ||
      intent.getBooleanExtra(EXTRA_HOME_PRESS, false)
    if (isHomeIntent) {
      dispatchHomeIntent()
    }
  }

  override fun onResume() {
    super.onResume()
    isForeground = true
    LauncherAccessibilityService.onLauncherResumed()
  }

  override fun onPause() {
    super.onPause()
    isForeground = false
  }

  companion object {
    const val EXTRA_HOME_PRESS = "extra_home_press"

    @Volatile
    var isForeground: Boolean = false

    private val _homeIntentCounter = MutableStateFlow(0L)
    val homeIntentCounter: StateFlow<Long> = _homeIntentCounter.asStateFlow()

    fun dispatchHomeIntent() {
      _homeIntentCounter.update { it + 1L }
    }
  }
}
