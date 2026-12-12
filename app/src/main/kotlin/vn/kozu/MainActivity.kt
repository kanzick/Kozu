package vn.kozu

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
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
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyLaunchTheme()
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        applyRefreshRate((application as MainApplication).container.settings.cachedRefreshRate)
        if (savedInstanceState == null) handleIncomingIntent(intent)
        setContent { App() }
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
                dark && amoled -> R.style.Theme_Kozu_PureBlack
                dark -> R.style.Theme_Kozu_Dark
                else -> R.style.Theme_Kozu_Light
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

    private fun collectClipUris(
        intent: Intent,
        into: MutableSet<Uri>,
    ) {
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
                        title = AppStrings.get(R.string.s_beatmap, id),
                        artist = "",
                    )
            container.playback.playQueue(listOf(beatmap), 0)
        }
    }

    fun applyRefreshRate(hertz: Int) {
        val modes = supportedDisplayModes(this)
        val current = displayCompat(this)?.mode
        val match =
            if (hertz > 0) {
                modes
                    .filter { kotlin.math.abs(it.refreshRate - hertz) < 1f }
                    .sortedByDescending {
                        if (current != null && it.physicalWidth == current.physicalWidth) 1 else 0
                    }
                    .firstOrNull()
            } else {
                null
            }
        val attributes = window.attributes
        val modeId = match?.modeId ?: 0
        val rate = if (match != null) match.refreshRate else 0f
        if (
            attributes.preferredDisplayModeId != modeId || attributes.preferredRefreshRate != rate
        ) {
            window.attributes = attributes.apply {
                preferredDisplayModeId = modeId
                preferredRefreshRate = rate
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun displayCompat(activity: Activity): android.view.Display? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display
    else activity.windowManager.defaultDisplay

private fun supportedDisplayModes(activity: Activity): List<android.view.Display.Mode> =
    displayCompat(activity)?.supportedModes?.toList().orEmpty()

fun supportedRefreshRates(activity: Activity): List<Int> =
    supportedDisplayModes(activity)
        .map { Math.round(it.refreshRate) }
        .filter { it > 0 }
        .distinct()
        .sorted()
