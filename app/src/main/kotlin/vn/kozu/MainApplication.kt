package vn.kozu

import vn.kozu.util.CrashReport
import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath
import vn.kozu.data.backup.BackupScheduler
import vn.kozu.data.update.UpdateNotifier
import vn.kozu.di.AppContainer
import vn.kozu.util.AppLocaleManager
import vn.kozu.util.AppStrings
import vn.kozu.util.CrashReport

class MainApplication : Application(), SingletonImageLoader.Factory {
    val container: AppContainer by lazy { AppContainer(this) }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()

        CrashReport.install(this)
        AppStrings.init(this)
        AppLocaleManager.currentLanguageTag(this)
        observeImageCacheLimit()
        observeBackgroundWork()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == TRIM_MEMORY_UI_HIDDEN) {
            appScope.launch(Dispatchers.IO) {
                val _ = runCatching { container.cacheCleaner.cleanIfNeeded() }
            }
        }
        if (level >= TRIM_MEMORY_BACKGROUND) {
            SingletonImageLoader.get(this).memoryCache?.clear()
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val limitMb =
            getSharedPreferences(IMAGE_CACHE_PREFS, MODE_PRIVATE)
                .getInt(IMAGE_CACHE_KEY, DEFAULT_IMAGE_CACHE_MB)
                .coerceIn(MIN_IMAGE_CACHE_MB, MAX_IMAGE_CACHE_MB)
        return buildImageLoader(context, limitMb)
    }

    private fun buildImageLoader(context: PlatformContext, limitMb: Int): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.httpClient })) }
            .memoryCache {
                MemoryCache.Builder().maxSizePercent(context, 0.08).build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(limitMb.toLong() * 1024L * 1024L)
                    .build()
            }
            .build()

    private fun observeBackgroundWork() {
        appScope.launch {
            container.settings.settings
                .map {
                    listOf(
                        it.scheduledBackup,
                        it.backupSchedule,
                        it.backupCustomDays,
                        it.backupDirectory,
                        it.updateNotifications,
                        it.updateChannel,
                    )
                }
                .distinctUntilChanged()
                .collect {
                    val current = container.settings.settings.first()
                    BackupScheduler.apply(this@MainApplication, current)
                    UpdateNotifier.apply(this@MainApplication, current)
                }
        }
    }

    @OptIn(FlowPreview::class, DelicateCoilApi::class)
    private fun observeImageCacheLimit() {
        appScope.launch {
            container.settings.settings
                .map { it.imageCacheMb.coerceIn(MIN_IMAGE_CACHE_MB, MAX_IMAGE_CACHE_MB) }
                .distinctUntilChanged()
                .drop(1)
                .debounce(IMAGE_CACHE_APPLY_DELAY_MS)
                .collect { limitMb ->
                    withContext(Dispatchers.IO) {
                        val previous = SingletonImageLoader.get(this@MainApplication)
                        val next = buildImageLoader(this@MainApplication, limitMb)
                        SingletonImageLoader.setUnsafe(next)
                        previous.shutdown()
                    }
                }
        }
    }

    private companion object {
        const val DEFAULT_IMAGE_CACHE_MB = 16
        const val MIN_IMAGE_CACHE_MB = 16
        const val MAX_IMAGE_CACHE_MB = 256
        const val IMAGE_CACHE_PREFS = "kozu_theme_sync"
        const val IMAGE_CACHE_KEY = "image_cache_mb"
        const val IMAGE_CACHE_APPLY_DELAY_MS = 700L
    }
}