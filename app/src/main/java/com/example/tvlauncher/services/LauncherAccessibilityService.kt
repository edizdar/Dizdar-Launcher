package com.example.tvlauncher.services

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.example.tvlauncher.MainActivity

class LauncherAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingRetryRunnables = mutableListOf<Runnable>()
    private var overlayView: View? = null
    private val removeOverlayRunnable = Runnable { hideShieldOverlay() }

    private var lastRedirectAttemptTime = 0L
    @Volatile
    private var isStockLauncherActive = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d(TAG, "onServiceConnected() - Accessibility Service Connected successfully!")
        try {
            val info = this.serviceInfo ?: AccessibilityServiceInfo()
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            info.flags = info.flags or
                AccessibilityServiceInfo.DEFAULT or
                AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
            info.notificationTimeout = 0L
            this.serviceInfo = info
            Log.d(TAG, "ServiceInfo configured: eventTypes=${info.eventTypes} flags=${info.flags} feedbackType=${info.feedbackType}")

            // After device boot or service reconnect, if stock launcher is already on screen,
            // no new TYPE_WINDOW_STATE_CHANGED event may arrive. Check once after a short delay.
            mainHandler.postDelayed({
                try {
                    val activePkg = rootInActiveWindow?.packageName?.toString()
                    Log.d(TAG, "Post-connect active window check: activePkg=$activePkg, isForeground=${MainActivity.isForeground}")
                    if (!MainActivity.isForeground && activePkg != null && isHomePackage(activePkg)) {
                        val now = System.currentTimeMillis()
                        if (now - lastSettingsClickTime >= 15000) {
                            isStockLauncherActive = true
                            launchLauncherWithPendingIntent()
                            scheduleVerificationRetries(activePkg)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Post-connect window check failed", e)
                }
            }, 1500L)
        } catch (e: Exception) {
            Log.e(TAG, "Error in onServiceConnected", e)
        }
    }

    override fun onDestroy() {
        cancelPendingRetries()
        hideShieldOverlay()
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    private fun showShieldOverlay() {
        if (overlayView != null) return
        try {
            val wm = getSystemService(WINDOW_SERVICE) as? WindowManager ?: return
            val view = View(this).apply {
                setBackgroundColor(0xFF0A0E17.toInt())
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            wm.addView(view, params)
            overlayView = view
            mainHandler.removeCallbacks(removeOverlayRunnable)
            // Safety timeout so overlay can never get stuck
            mainHandler.postDelayed(removeOverlayRunnable, 5500L)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show shield overlay", e)
        }
    }

    private fun hideShieldOverlay() {
        mainHandler.removeCallbacks(removeOverlayRunnable)
        val view = overlayView ?: return
        overlayView = null
        try {
            val wm = getSystemService(WINDOW_SERVICE) as? WindowManager
            wm?.removeViewImmediate(view)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to hide shield overlay", e)
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_HOME) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                Log.d(TAG, "Intercepted KEYCODE_HOME ACTION_DOWN")
                // User explicitly pressed HOME, clear any settings cooldown
                lastSettingsClickTime = 0L
                if (!MainActivity.isForeground) {
                    launchLauncherWithPendingIntent()
                }
            }
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val eventType = event.eventType
        val packageName = event.packageName?.toString() ?: return
        val className = event.className?.toString() ?: ""
        Log.d(TAG, "onAccessibilityEvent: eventType=$eventType, package=$packageName, class=$className")

        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        // If our own MainActivity came to foreground (ignore our own shield overlay View events),
        // cancel any pending retries and remove the shield overlay
        if (packageName == this.packageName) {
            if (MainActivity.isForeground || className.contains("MainActivity")) {
                isStockLauncherActive = false
                cancelPendingRetries()
                hideShieldOverlay()
            }
            return
        }

        // Ignore transient input methods / overlays so they don't cancel retries
        val lowerPkg = packageName.lowercase()
        if (lowerPkg.contains("inputmethod") || lowerPkg.contains("keyboard") || lowerPkg.contains("gboard")) {
            return
        }

        val lowerClass = className.lowercase()

        val isHome = isHomePackage(packageName)
        Log.d(TAG, "Checking package: $packageName - isHomePackage=$isHome, isForeground=${MainActivity.isForeground}")

        if (!isHome) {
            // Another app or settings opened; stop any pending stock-launcher retries
            isStockLauncherActive = false
            cancelPendingRetries()
            hideShieldOverlay()
            return
        }

        // Bypass redirection for dialogs/settings/quick-settings/Google TV dashboard/volume/permission screens
        if (lowerClass.contains("setting") ||
            lowerClass.contains("setup") ||
            lowerClass.contains("dialog") ||
            lowerClass.contains("preference") ||
            lowerClass.contains("quick") ||
            lowerClass.contains("dashboard") ||
            lowerClass.contains("sidepanel") ||
            lowerClass.contains("panel") ||
            lowerClass.contains("profile") ||
            lowerClass.contains("account") ||
            lowerClass.contains("notification") ||
            lowerClass.contains("volume") ||
            lowerClass.contains("systemui") ||
            lowerClass.contains("resolver") ||
            lowerClass.contains("permission")
        ) {
            Log.d(TAG, "Ignoring stock launcher sub-window: $className")
            return
        }

        val currentTime = System.currentTimeMillis()

        // Skip redirection if Settings was clicked recently (15 seconds cooldown)
        if (currentTime - lastSettingsClickTime < 15000) {
            Log.d(TAG, "Settings button clicked recently. Skipping redirection.")
            return
        }

        isStockLauncherActive = true

        // Short debounce (150ms) to avoid flooding on duplicate rapid events,
        // without blocking legitimate follow-up events if our launcher isn't in foreground yet
        if (currentTime - lastRedirectAttemptTime < 150) {
            Log.d(TAG, "Short debounce active. Retries already scheduled.")
            return
        }

        lastRedirectAttemptTime = currentTime
        Log.d(TAG, "Redirecting from stock launcher ($packageName) to our launcher...")
        showShieldOverlay()
        launchLauncherWithPendingIntent()
        scheduleVerificationRetries(packageName)
    }

    private fun scheduleVerificationRetries(sourcePackage: String) {
        cancelPendingRetries()
        // Verification delays handle Android's stopAppSwitches() (5s HOME key window)
        // and slow Google TV Launcher cold-starts if the immediate launch was blocked.
        val retryDelaysMs = longArrayOf(250L, 700L, 1500L, 2800L, 5150L, 5600L)
        for (delay in retryDelaysMs) {
            val runnable = Runnable {
                if (MainActivity.isForeground || !isStockLauncherActive) {
                    return@Runnable
                }
                val now = System.currentTimeMillis()
                if (now - lastSettingsClickTime < 15000) {
                    cancelPendingRetries()
                    return@Runnable
                }
                Log.d(TAG, "Retry (${delay}ms): stock launcher ($sourcePackage) still active, launching MainActivity...")
                lastRedirectAttemptTime = now
                launchLauncherWithPendingIntent()
            }
            pendingRetryRunnables.add(runnable)
            mainHandler.postDelayed(runnable, delay)
        }
    }

    private fun cancelPendingRetries() {
        for (runnable in pendingRetryRunnables) {
            mainHandler.removeCallbacks(runnable)
        }
        pendingRetryRunnables.clear()
    }

    private var cachedHomePackages = setOf<String>()
    private var lastCacheTime = 0L

    private fun isHomePackage(packageName: String): Boolean {
        if (packageName == this.packageName) return false

        val lowerPkg = packageName.lowercase()
        // Never treat system settings / setup / systemui packages as stock home launchers
        // (e.g., com.android.tv.settings declares FallbackHome for CATEGORY_HOME)
        if (lowerPkg.contains("settings") || lowerPkg.contains("systemui") || lowerPkg.contains("setup")) {
            return false
        }

        if (lowerPkg.contains("launcher") || lowerPkg.contains("tvhome") || lowerPkg.contains("tv.home")) {
            return true
        }

        val stockLaunchers = setOf(
            // Google TV & Android TV (all versions)
            "com.google.android.tvlauncher",
            "com.google.android.apps.tv.launcherx",
            "com.google.android.leanbacklauncher",
            "com.google.android.tv.launcher",
            "com.android.tv.launcher",
            // AOSP & Generic Android Boxes
            "com.android.launcher",
            "com.android.launcher2",
            "com.android.launcher3",
            "com.droidlogic.launcher",
            "com.droidlogic.otalauncher",
            "com.amlogic.launcher",
            "com.rockchip.launcher",
            "com.softwinner.launcher",
            "com.factory.tv.launcher",
            // Fire TV
            "com.amazon.tv.launcher",
            "com.amazon.firehomestarter",
            // Xiaomi / Mi TV / PatchWall
            "com.xiaomi.mitv.tvhome",
            "com.mitv.tvhome",
            // Major TV OEMs (TCL, Hisense, Sony, Philips, Vestel, Skyworth, Coocaa)
            "com.tcl.waterfall",
            "com.tcl.tv",
            "com.tcl.home",
            "com.hisense.tv.launcher",
            "com.hisense.home",
            "com.sony.dtv.homelauncher",
            "com.philips.tv.launcher",
            "com.skyworth.tv.launcher",
            "com.tianci.launcher",
            "com.coocaa.tv.launcher",
            "com.vestel.launcher",
            "com.arcelik.launcher",
            "com.beko.launcher"
        )
        if (stockLaunchers.contains(packageName)) {
            return true
        }

        val currentTime = System.currentTimeMillis()
        if (currentTime - lastCacheTime > 15000 || cachedHomePackages.isEmpty()) {
            try {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                }
                val pm = packageManager
                val resolveInfos = pm.queryIntentActivities(intent, 0)
                cachedHomePackages = resolveInfos.mapNotNull { it.activityInfo?.packageName }.toSet()
                lastCacheTime = currentTime
                Log.d(TAG, "Updated cached home packages: $cachedHomePackages")
            } catch (e: Exception) {
                Log.e(TAG, "Error updating cached home packages", e)
                cachedHomePackages = emptySet()
            }
        }
        return cachedHomePackages.contains(packageName)
    }

    private fun launchLauncherWithPendingIntent() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_HOME)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }

        // Primary: PendingIntent.send() with BAL options on Android 14+
        try {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = PendingIntent.getActivity(this, 0, intent, flags)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= 36) {
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
                } else {
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                }
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(mode)
                pendingIntent.send(this, 0, null, null, null, null, options.toBundle())
            } else {
                pendingIntent.send()
            }
            Log.d(TAG, "PendingIntent.send() called for MainActivity successfully")
            return
        } catch (e: Exception) {
            Log.e(TAG, "PendingIntent.send() failed, falling back to startActivity", e)
        }

        // Fallback: direct startActivity
        try {
            startActivity(intent)
            Log.d(TAG, "Fallback startActivity called for MainActivity successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch our launcher", e)
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "onInterrupt() called")
    }

    companion object {
        private const val TAG = "TvLauncherAccessibility"

        @Volatile
        private var instance: LauncherAccessibilityService? = null

        @Volatile
        var lastSettingsClickTime = 0L

        fun markSettingsClicked() {
            lastSettingsClickTime = System.currentTimeMillis()
            instance?.let {
                it.isStockLauncherActive = false
                it.mainHandler.post {
                    it.cancelPendingRetries()
                    it.hideShieldOverlay()
                }
            }
            Log.d(TAG, "Settings marked as clicked at $lastSettingsClickTime")
        }

        fun onLauncherResumed() {
            instance?.let {
                it.isStockLauncherActive = false
                it.mainHandler.post {
                    it.cancelPendingRetries()
                    it.hideShieldOverlay()
                }
            }
        }
    }
}
