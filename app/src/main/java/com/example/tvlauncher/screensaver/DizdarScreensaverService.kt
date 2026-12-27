package com.example.tvlauncher.screensaver

import android.content.Context
import android.service.dreams.DreamService
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.tvlauncher.theme.TvLauncherTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DizdarScreensaverService : DreamService() {

    private class DreamLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        override val viewModelStore: ViewModelStore = ViewModelStore()

        override val lifecycle: Lifecycle
            get() = lifecycleRegistry

        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateController.savedStateRegistry

        fun onCreate() {
            savedStateController.performRestore(null)
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }

        fun onStart() {
            lifecycleRegistry.currentState = Lifecycle.State.STARTED
        }

        fun onResume() {
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }

        fun onPause() {
            lifecycleRegistry.currentState = Lifecycle.State.STARTED
        }

        fun onDestroy() {
            lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
            viewModelStore.clear()
        }
    }

    private var dreamLifecycleOwner: DreamLifecycleOwner? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        isScreenBright = true

        val owner = DreamLifecycleOwner().also {
            it.onCreate()
            it.onStart()
            it.onResume()
        }
        dreamLifecycleOwner = owner

        window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(owner)
            decor.setViewTreeSavedStateRegistryOwner(owner)
            decor.setViewTreeViewModelStoreOwner(owner)
        }

        val isEnglish = getSharedPreferences("dizdar_launcher_prefs", Context.MODE_PRIVATE)
            .getString("app_language", "tr") == "en"

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                TvLauncherTheme {
                    var currentTime by remember { mutableStateOf(formatTime()) }
                    var currentDate by remember { mutableStateOf(formatDate(isEnglish)) }

                    LaunchedEffect(isEnglish) {
                        while (true) {
                            currentTime = formatTime()
                            currentDate = formatDate(isEnglish)
                            delay(15_000L)
                        }
                    }

                    ScreensaverSlideshowView(
                        currentTime = currentTime,
                        currentDate = currentDate,
                        isEnglish = isEnglish,
                        onDismiss = { finish() }
                    )
                }
            }
        }
        setContentView(composeView)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        dreamLifecycleOwner?.onResume()
    }

    override fun onDreamingStopped() {
        dreamLifecycleOwner?.onPause()
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        dreamLifecycleOwner?.onDestroy()
        dreamLifecycleOwner = null
        super.onDetachedFromWindow()
    }

    private fun formatTime(): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    private fun formatDate(isEnglish: Boolean): String {
        val locale = if (isEnglish) Locale.ENGLISH else Locale("tr", "TR")
        return SimpleDateFormat("dd MMMM EEEE", locale).format(Date())
    }
}
