package com.fieldnote.music.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

internal enum class DeskOrientation(val title: String, val request: Int) {
    SYSTEM("跟随系统", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    LANDSCAPE("横屏", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
    PORTRAIT("竖屏", ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT)
}

private tailrec fun Context.hostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.hostActivity()
    else -> null
}

/** Scope immersive flags, rotation requests and keep-awake to the desk screen. */
@Composable
internal fun DeskWindow(fullScreen: Boolean, stayAwake: Boolean, orientation: DeskOrientation) {
    val context = LocalContext.current
    val activity = remember(context) { context.hostActivity() } ?: return
    val window = activity.window
    val view = LocalView.current
    val bars = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    val originalOrientation = rememberSaveable { activity.requestedOrientation }
    // Remember visibility across the Activity recreation caused by switching orientation.
    // MainActivity owns light/dark system icon contrast for every screen.
    val statusShown = rememberSaveable {
        ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.statusBars()) != false
    }
    val navigationShown = rememberSaveable {
        ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.navigationBars()) != false
    }
    DisposableEffect(activity, bars) {
        val behavior = bars.systemBarsBehavior
        val oldFlags = window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {
            if (oldFlags == 0) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            bars.systemBarsBehavior = behavior
            val status = WindowInsetsCompat.Type.statusBars()
            val navigation = WindowInsetsCompat.Type.navigationBars()
            if (statusShown) bars.show(status) else bars.hide(status)
            if (navigationShown) bars.show(navigation) else bars.hide(navigation)
            // A rotation recreates Activity. Let its replacement retain our requested mode.
            restoredOrientation(
                originalOrientation, activity.requestedOrientation,
                activity.isChangingConfigurations, activity.isFinishing || activity.isDestroyed
            )?.let { activity.requestedOrientation = it }
        }
    }
    LaunchedEffect(activity, orientation) {
        if (activity.requestedOrientation != orientation.request) {
            activity.requestedOrientation = orientation.request
        }
    }
    DisposableEffect(window, stayAwake) {
        if (stayAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { }
    }
    DisposableEffect(bars, fullScreen) {
        if (fullScreen) bars.hide(WindowInsetsCompat.Type.systemBars())
        else bars.show(WindowInsetsCompat.Type.systemBars())
        onDispose { }
    }
}
