package vn.kozu

import android.provider.Settings
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import vn.kozu.data.local.SettingsStore
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.ThemeMode
import vn.kozu.ui.App
import vn.kozu.util.AppLocaleManager
import vn.kozu.util.AppStrings

class MainActivity : ComponentActivity() {
    private companion object {
        const val MIN_REFRESH_RATE = 30f
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyLaunchTheme()
        WindowCompat.enableEdgeToEdge(window)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIncomingIntent(intent)
        setContent { App() }
    }

    override fun onResume() {
        super.onResume()
        matchDisplayRefreshRate()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        matchDisplayRefreshRate()
    }

    private fun matchDisplayRefreshRate() {
        @Suppress("DEPRECATION")
        val screen =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display
            else windowManager.defaultDisplay
        val active = screen?.mode ?: return
        val limit =
            runCatching { Settings.System.getFloat(contentResolver, "peak_refresh_rate") }
                .getOrNull()
                ?.takeIf { it.isFinite() && it >= MIN_REFRESH_RATE }
                ?: Float.MAX_VALUE
        val target =
            screen.supportedModes
                .filter {
                    it.physicalWidth == active.physicalWidth &&
                        it.physicalHeight == active.physicalHeight &&
                        it.refreshRate <= limit + 1f
                }
                .maxByOrNull { it.refreshRate } ?: return
        if (window.attributes.preferredDisplayModeId == target.modeId) return
        window.attributes =
            window.attributes.apply {
                preferredDisplayModeId = target.modeId
                preferredRefreshRate = target.refreshRate
            }
    }

    private fun applyLaunchTheme() {
        val systemDark =
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
        val dark =
            when (SettingsStore.initialThemeMode(this)) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
        val amoled =
            getSharedPreferences("kozu_theme_sync", Context.MODE_PRIVATE)
                .getBoolean("amoled", false)
        setTheme(
            when {
                dark && amoled -> R.style.Theme_App_PureBlack
                dark -> R.style.Theme_App_Dark
                else -> R.style.Theme_App_Light
            },
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (!handleArchiveIntent(intent)) handleOAuthIntent(intent)
    }

    private fun handleArchiveIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        val uris = LinkedHashSet<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.let(uris::add)
                collectClipUris(intent, uris)
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(
                        intent,
                        Intent.EXTRA_STREAM,
                        Uri::class.java,
                    )
                    ?.let(uris::addAll)
                collectClipUris(intent, uris)
            }

            Intent.ACTION_VIEW -> {
                val data = intent.data
                if (data != null && (data.scheme == "content" || data.scheme == "file"))
                    uris += data
            }
        }
        if (uris.isEmpty()) return false
        (application as MainApplication).container.lazerImporter.importUris(uris.toList())
        intent.removeExtra(Intent.EXTRA_STREAM)
        intent.clipData = null
        intent.data = null
        intent.action = Intent.ACTION_MAIN
        return true
    }

    private fun collectClipUris(intent: Intent, into: MutableSet<Uri>) {
        val clip = intent.clipData ?: return
        for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(into::add)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        val container = (application as MainApplication).container
        if (data.scheme == "https" && data.host == "osu.ppy.sh") {
            val id = beatmapSetIdFrom(data)
            intent.data = null
            if (id != null) openBeatmapSet(id)
            return
        }
        if (data.scheme != "kozu" || data.host != "oauth") return
        container.accounts.onCallback(
            data.getQueryParameter("code"),
            data.getQueryParameter("state"),
            data.getQueryParameter("error"),
        )
        intent.data = null
    }

    private fun beatmapSetIdFrom(uri: android.net.Uri): Long? {
        val segments = uri.pathSegments
        if (segments.size < 2) return null
        if (segments[0] != "beatmapsets" && segments[0] != "s") return null
        return segments[1].takeWhile { it.isDigit() }.toLongOrNull()?.takeIf { it > 0L }
    }

    private fun openBeatmapSet(id: Long) {
        val container = (application as MainApplication).container
        lifecycleScope.launch {
            val beatmap =
                try {
                    container.catalog.details(id)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                    ?: vn.kozu.domain.model.Beatmap(
                        id = id,
                        title = AppStrings.get(R.string.beatmap, id),
                        artist = "",
                    )
            container.playback.playQueue(listOf(beatmap), 0)
        }
    }
}
