package vn.kozu.ui.theme

import android.app.WallpaperManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

@Composable
fun rememberWallpaperSeed(enabled: Boolean): Color? {
    val context = LocalContext.current
    var seed by
        remember(enabled) { mutableStateOf(if (enabled) readWallpaperSeed(context) else null) }
    if (enabled) {
        DisposableEffect(context) {
            val manager = WallpaperManager.getInstance(context)
            val listener =
                WallpaperManager.OnColorsChangedListener { _, _ ->
                    seed = readWallpaperSeed(context)
                }
            manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
            onDispose { manager.removeOnColorsChangedListener(listener) }
        }
        LifecycleResumeEffect(context) {
            seed = readWallpaperSeed(context)
            onPauseOrDispose {}
        }
    }
    return seed
}

private fun readWallpaperSeed(context: Context): Color? =
    runCatching {
            WallpaperManager.getInstance(context)
                .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?.primaryColor
                ?.toArgb()
                ?.let { Color(it) }
        }
        .getOrNull()
