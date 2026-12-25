package vn.kozu.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.kozu.MainActivity
import vn.kozu.MainApplication
import vn.kozu.R
import vn.kozu.data.mirror.StreamResolver
import vn.kozu.data.mirror.ZipAudioDataSource
import vn.kozu.data.remote.osu.OsuApiFactory
import vn.kozu.domain.model.AppSettings
import vn.kozu.util.AppStrings

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var mediaCache: SimpleCache? = null
    private val queueShuffle = QueueShuffle()
    private var mediaEvictor: DynamicLruEvictor? = null
    private var streamResolver: StreamResolver? = null
    private var player: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var equalizerSessionId = 0
    private var audioEffects: AudioEffectsController? = null
    private var crossfade: CrossfadeController? = null
    private var tickerJob: Job? = null
    private var playbackSessionSaveJob: Job? = null
    private var audioManager: AudioManager? = null
    private var currentSettings = AppSettings()
    private var equalizerErrorReported = false
    private var taskWasRemoved = false
    private var pausedForNoisy = false
    private var hiFiAtBuild = false
    private var mediaSourceFactory: DefaultMediaSourceFactory? = null
    private var loadControl: DefaultLoadControl? = null
    private val playbackSessionStore by lazy { PlaybackSessionStore(this) }

    private val scope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Main.immediate,
        )

    private val audioDeviceCallback =
        object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (addedDevices.any { it.isSink && isHeadsetOutput(it.type) }) {
                    resumeAfterReconnect()
                }
            }
        }

    private val playerListener =
        object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                applyAudioEffects()
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                applyAudioEffects()
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int,
            ) {
                crossfade?.onMediaItemTransition(reason)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (
                    reason == Player.DISCONTINUITY_REASON_SEEK ||
                        reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
                ) {
                    crossfade?.onSeek()
                }
            }

            override fun onPlayWhenReadyChanged(
                playWhenReady: Boolean,
                reason: Int,
            ) {
                pausedForNoisy =
                    !playWhenReady &&
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
                crossfade?.tick()
                if (taskWasRemoved && !playWhenReady) {
                    stopSelf()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                crossfade?.tick()
                if (taskWasRemoved && playbackState == Player.STATE_ENDED) {
                    stopSelf()
                }
            }

            override fun onEvents(
                player: Player,
                events: Player.Events,
            ) {
                schedulePlaybackSessionSave(player)
            }
        }

    override fun onCreate() {
        super.onCreate()

        val container = (application as MainApplication).container
        val streams = container.streams
        streamResolver = streams

        val cacheDirectory = File(cacheDir, MEDIA_CACHE_DIRECTORY)
        val databaseProvider = StandaloneDatabaseProvider(this)

        val initialSettings = container.settings.cachedSettings
        currentSettings = initialSettings
        hiFiAtBuild = initialSettings.hiFiMode
        val configuredCacheMb = initialSettings.streamCacheMb.coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)

        val cacheLimitBytes =
            configuredCacheMb.toLong() * BYTES_PER_MEGABYTE * MEDIA_CACHE_SHARE_PERCENT / 100L

        val evictor = DynamicLruEvictor(cacheLimitBytes)
        mediaEvictor = evictor
        val cache =
            SimpleCache(
                cacheDirectory,
                evictor,
                databaseProvider,
            )
        mediaCache = cache
        liveCache = cache
        if (initialSettings.autoCleanCache) {
            scope.launch(Dispatchers.IO) { trimStaleMedia() }
        }

        val playbackClient =
            container.httpClient
                .newBuilder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .callTimeout(0, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(true)
                .build()
        val http = OkHttpDataSource.Factory(playbackClient).setUserAgent(OsuApiFactory.USER_AGENT)
        val upstream = DefaultDataSource.Factory(this, http)

        val routedUpstream = DataSource.Factory {
            RoutingDataSource(upstream, streams)
        }

        val cachedDataSource =
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(routedUpstream)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val localFiles = FileDataSource.Factory()
        val localAware = DataSource.Factory {
            LocalAwareDataSource(
                localFiles.createDataSource(),
                ContentDataSource(applicationContext),
                cachedDataSource.createDataSource(),
            )
        }

        val resolving =
            ResolvingDataSource.Factory(
                localAware,
                object : ResolvingDataSource.Resolver {
                    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
                        if (dataSpec.uri.scheme != PlaybackController.SET_SCHEME) {
                            return dataSpec
                        }

                        val id =
                            dataSpec.uri.host?.toLongOrNull()
                                ?: throw IOException(
                                    AppStrings.get(R.string.invalid_song_reference),
                                )

                        return dataSpec.withUri(streams.resolve(id).uri)
                    }
                },
            )

        val loadControl =
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    10_000,
                    45_000,
                    800,
                    1_500,
                )
                .build()

        mediaSourceFactory = DefaultMediaSourceFactory(resolving)
        this.loadControl = loadControl

        val player = createPlayer(initialSettings, initialSettings.hiFiMode)
        this.player = player

        SleepFade.gain = 1f
        val effects = AudioEffectsController { Log.w(TAG, it) }
        audioEffects = effects
        crossfade = CrossfadeController(player) { SleepFade.gain }

        player.addListener(playerListener)
        restorePlaybackSession(player, initialSettings.rememberShuffle)
        queueShuffle.attach(player)
        applySettings(player, initialSettings)

        scope.launch {
            while (true) {
                delay(5_000L)
                this@PlaybackService.player?.let(::schedulePlaybackSessionSave)
            }
        }

        tickerJob = scope.launch {
            while (isActive) {
                val ramping = crossfade?.tick() ?: false
                delay(
                    when {
                        ramping -> RAMP_TICK_MS
                        this@PlaybackService.player?.isPlaying == true -> PLAYING_TICK_MS
                        else -> IDLE_TICK_MS
                    },
                )
            }
        }

        scope.launch {
            container.settings.settings.distinctUntilChanged().collect { settings ->
                this@PlaybackService.player?.let { applySettings(it, settings) }
                updateCacheLimit(settings)
                if (settings.hiFiMode != hiFiAtBuild) rebuildPlayer(settings.hiFiMode)
            }
        }

        registerAudioDeviceCallback()

        val openApp =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        session = MediaSession.Builder(this, player).setSessionActivity(openApp).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    private fun applySettings(
        player: ExoPlayer,
        settings: AppSettings,
    ) {
        currentSettings = settings
        player.skipSilenceEnabled = settings.skipSilence
        player.setHandleAudioBecomingNoisy(settings.pauseOnHeadsetDisconnect)
        player.setAudioAttributes(buildAudioAttributes(settings), true)
        applyOffload(player, settings.hardwareOffload)
        applyPreload(player, settings.preloadNext)
        crossfade?.setFadeMs(settings.crossfade.millis)
        applyAudioEffects()
    }

    private fun buildAudioAttributes(settings: AppSettings): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setSpatializationBehavior(
                if (settings.virtualizer > 0) {
                    C.SPATIALIZATION_BEHAVIOR_AUTO
                } else {
                    C.SPATIALIZATION_BEHAVIOR_NEVER
                },
            )
            .build()

    private fun applyOffload(
        player: ExoPlayer,
        enabled: Boolean,
    ) {
        val mode =
            if (enabled) {
                TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
            } else {
                TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
            }
        val parameters = player.trackSelectionParameters
        if (parameters.audioOffloadPreferences.audioOffloadMode == mode) return

        val preferences =
            TrackSelectionParameters.AudioOffloadPreferences.Builder()
                .setAudioOffloadMode(mode)
                .setIsGaplessSupportRequired(true)
                .build()
        player.trackSelectionParameters =
            parameters.buildUpon().setAudioOffloadPreferences(preferences).build()
    }

    private fun applyPreload(
        player: ExoPlayer,
        enabled: Boolean,
    ) {
        val configuration =
            if (enabled) {
                ExoPlayer.PreloadConfiguration(PRELOAD_DURATION_US)
            } else {
                ExoPlayer.PreloadConfiguration.DEFAULT
            }
        if (
            player.preloadConfiguration.targetPreloadDurationUs ==
                configuration.targetPreloadDurationUs
        )
            return
        player.preloadConfiguration = configuration
    }

    private fun createPlayer(
        settings: AppSettings,
        hiFi: Boolean,
    ): ExoPlayer =
        ExoPlayer.Builder(this, DefaultRenderersFactory(this).setEnableAudioFloatOutput(hiFi))
            .setMediaSourceFactory(checkNotNull(mediaSourceFactory))
            .setLoadControl(checkNotNull(loadControl))
            .setAudioAttributes(buildAudioAttributes(settings), true)
            .setHandleAudioBecomingNoisy(settings.pauseOnHeadsetDisconnect)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

    private fun rebuildPlayer(hiFi: Boolean) {
        val old = player ?: return
        val items = List(old.mediaItemCount) { old.getMediaItemAt(it) }
        val index = old.currentMediaItemIndex.coerceAtLeast(0)
        val position = old.currentPosition
        val resume = old.playWhenReady
        val repeat = old.repeatMode
        val shuffle = old.shuffleModeEnabled
        val parameters = old.playbackParameters
        val volume = old.volume
        savePlaybackSession(old)

        val next = createPlayer(currentSettings, hiFi)
        next.addListener(playerListener)
        next.repeatMode = repeat
        next.shuffleModeEnabled = shuffle
        next.playbackParameters = parameters
        next.volume = volume

        crossfade?.release()
        crossfade = CrossfadeController(next) { SleepFade.gain }
        player = next
        session?.player = next
        old.removeListener(playerListener)
        old.release()

        if (items.isNotEmpty()) {
            next.setMediaItems(items, index, position)
            next.prepare()
        }
        queueShuffle.attach(next)
        next.playWhenReady = resume
        hiFiAtBuild = hiFi
        applySettings(next, currentSettings)
    }

    private fun applyAudioEffects() {
        val player = player ?: return
        val settings = currentSettings
        applyEqualizer(player, settings)
        val effectsOn = settings.equalizerEnabled
        audioEffects?.apply(
            audioSessionId = player.audioSessionId,
            bassBoost = if (effectsOn) settings.bassBoost else 0,
            virtualizer = if (effectsOn) settings.virtualizer else 0,
            loudness = if (effectsOn) settings.loudness else 0,
        )
    }

    private fun registerAudioDeviceCallback() {
        val manager = getSystemService(AudioManager::class.java) ?: return
        audioManager = manager
        manager.registerAudioDeviceCallback(audioDeviceCallback, Handler(Looper.getMainLooper()))
    }

    private fun resumeAfterReconnect() {
        val player = player ?: return
        if (!pausedForNoisy || !currentSettings.resumeOnHeadset) return
        pausedForNoisy = false
        if (
            player.mediaItemCount > 0 &&
                !player.playWhenReady &&
                player.playbackState != Player.STATE_IDLE &&
                player.playbackState != Player.STATE_ENDED
        ) {
            player.play()
        }
    }

    private fun isHeadsetOutput(type: Int): Boolean =
        when (type) {
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_HEARING_AID -> true

            else -> isBleOutput(type)
        }

    private fun isBleOutput(type: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        if (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
            return true
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            type == AudioDeviceInfo.TYPE_BLE_BROADCAST
    }

    private fun applyEqualizer(
        player: ExoPlayer,
        settings: AppSettings,
    ) {
        if (!settings.equalizerEnabled) {
            equalizer?.enabled = false
            return
        }

        val audioSessionId = player.audioSessionId
        if (audioSessionId <= 0) return

        if (audioSessionId != equalizerSessionId) {
            equalizer?.release()
            equalizer = null
            equalizerSessionId = 0
            try {
                equalizer = Equalizer(0, audioSessionId)
                equalizerSessionId = audioSessionId
            } catch (error: RuntimeException) {
                reportEqualizerFailure(error)
                return
            }
        }

        val effect = equalizer ?: return
        try {
            val range = effect.bandLevelRange
            val minimum = range[0].toInt()
            val maximum = range[1].toInt()
            for (index in 0 until effect.numberOfBands.toInt()) {
                val frequencyHz = effect.getCenterFreq(index.toShort()) / 1_000f
                val normalized =
                    EqualizerProfile.gainAt(
                        frequencyHz,
                        settings.equalizerGains,
                    )
                val level = EqualizerProfile.gainToMilliBel(normalized).coerceIn(minimum, maximum)
                effect.setBandLevel(index.toShort(), level.toShort())
            }
            effect.enabled = true
            equalizerErrorReported = false
        } catch (error: RuntimeException) {
            equalizer?.release()
            equalizer = null
            equalizerSessionId = 0
            reportEqualizerFailure(error)
        }
    }

    private fun reportEqualizerFailure(error: RuntimeException) {
        Log.e(TAG, "Could not apply the device equalizer", error)
        if (!equalizerErrorReported) {
            Log.w(TAG, "The equalizer is not supported by this device")
            equalizerErrorReported = true
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        taskWasRemoved = true
        val player = session?.player

        if (!currentSettings.keepPlayingAfterClose) {
            if (player != null) {
                player.pause()
                savePlaybackSession(player)
                player.stop()
            }
            pauseAllPlayersAndStopSelf()
            return
        }

        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    private fun updateCacheLimit(settings: AppSettings) {
        val evictor = mediaEvictor ?: return
        val cache = mediaCache ?: return
        val limitMb = settings.streamCacheMb.coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)
        val newLimit = limitMb.toLong() * BYTES_PER_MEGABYTE * MEDIA_CACHE_SHARE_PERCENT / 100L
        if (evictor.maxBytes == newLimit) return
        evictor.maxBytes = newLimit
        scope.launch(Dispatchers.IO) {
            try {
                synchronized(cache) { evictor.trim(cache) }
                streamResolver?.trimTo(limitMb)
            } catch (e: Exception) {
                Log.w(TAG, "Could not apply the new cache limit", e)
            }
        }
    }

    override fun onDestroy() {
        playbackSessionSaveJob?.cancel()
        playbackSessionSaveJob = null
        scope.cancel()
        tickerJob = null
        audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)
        audioManager = null
        audioEffects?.release()
        audioEffects = null
        crossfade?.release()
        crossfade = null
        SleepFade.gain = 1f
        equalizer?.release()
        equalizer = null
        equalizerSessionId = 0

        session?.run {
            savePlaybackSession(player)
            player.removeListener(playerListener)
            player.release()
            release()
        }
        session = null
        player = null

        liveCache = null
        mediaCache?.release()
        mediaCache = null
        mediaEvictor = null

        streamResolver = null

        super.onDestroy()
    }

    private fun restorePlaybackSession(
        player: ExoPlayer,
        restoreModes: Boolean,
    ) {
        val saved = playbackSessionStore.load() ?: return
        player.setMediaItems(
            saved.queue.map { it.toMediaItem() },
            saved.queueIndex,
            saved.positionMs,
        )
        player.shuffleModeEnabled = restoreModes && saved.shuffleEnabled
        player.repeatMode = if (restoreModes) saved.repeatMode else Player.REPEAT_MODE_OFF
        player.prepare()
    }

    private fun schedulePlaybackSessionSave(player: Player) {
        if (this.player !== player) return
        playbackSessionSaveJob?.cancel()
        playbackSessionSaveJob = scope.launch {
            delay(SESSION_SAVE_DEBOUNCE_MS)
            if (this@PlaybackService.player !== player) return@launch
            val mediaItems = List(player.mediaItemCount) { index -> player.getMediaItemAt(index) }
            val currentIndex = player.currentMediaItemIndex
            val positionMs = player.currentPosition
            val shuffleEnabled = player.shuffleModeEnabled
            val repeatMode = player.repeatMode
            withContext(Dispatchers.IO) {
                val queue = ArrayList<vn.kozu.domain.model.Beatmap>(mediaItems.size)
                var queueIndex = 0
                mediaItems.forEachIndexed { index, item ->
                    val beatmap = item.toBeatmap() ?: return@forEachIndexed
                    if (index == currentIndex) queueIndex = queue.size
                    queue += beatmap
                }
                playbackSessionStore.save(
                    PlaybackSessionSnapshot(
                        queue = queue,
                        queueIndex = queueIndex,
                        positionMs = positionMs,
                        shuffleEnabled = shuffleEnabled,
                        repeatMode = repeatMode,
                    ),
                )
            }
        }
    }

    private fun savePlaybackSession(player: Player) {
        playbackSessionSaveJob?.cancel()
        playbackSessionStore.save(playbackSessionSnapshot(player))
    }

    private fun playbackSessionSnapshot(player: Player): PlaybackSessionSnapshot {
        val queue = ArrayList<vn.kozu.domain.model.Beatmap>(player.mediaItemCount)
        var queueIndex = 0
        for (index in 0 until player.mediaItemCount) {
            val beatmap = player.getMediaItemAt(index).toBeatmap() ?: continue
            if (index == player.currentMediaItemIndex) queueIndex = queue.size
            queue += beatmap
        }
        return PlaybackSessionSnapshot(
            queue = queue,
            queueIndex = queueIndex,
            positionMs = player.currentPosition,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
        )
    }

    companion object {
        private const val TAG = "PlaybackService"
        private const val MEDIA_CACHE_DIRECTORY = "kozu-media3-cache"
        private const val MIN_CACHE_MB = 64
        private const val STALE_CACHE_MS = 3L * 24L * 60L * 60L * 1000L
        private const val MAX_CACHE_MB = 2048
        private const val BYTES_PER_MEGABYTE = 1024L * 1024L
        private const val MEDIA_CACHE_SHARE_PERCENT = 25L

        @Volatile private var liveCache: SimpleCache? = null
        private const val PRELOAD_DURATION_US = 10_000_000L
        private const val RAMP_TICK_MS = 40L
        private const val PLAYING_TICK_MS = 250L
        private const val IDLE_TICK_MS = 500L
        private const val SESSION_SAVE_DEBOUNCE_MS = 450L

        fun mediaCacheBytes(context: android.content.Context): Long {
            val directory =
                File(
                    context.applicationContext.cacheDir,
                    MEDIA_CACHE_DIRECTORY,
                )
            return directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }

        fun dropCachedResource(key: String) {
            val cache = liveCache ?: return
            try {
                cache.removeResource(key)
            } catch (e: Exception) {
                Log.w(TAG, "Could not drop the duplicate playback cache entry", e)
            }
        }

        fun trimStaleMedia() {
            val cache = liveCache ?: return
            val cutoff = System.currentTimeMillis() - STALE_CACHE_MS
            try {
                for (key in HashSet(cache.keys)) {
                    val spans = cache.getCachedSpans(key)
                    if (spans.isNotEmpty() && spans.all { it.lastTouchTimestamp < cutoff }) {
                        cache.removeResource(key)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not trim stale playback cache entries", e)
            }
        }

        fun clearMediaCache(context: android.content.Context) {
            val cache = liveCache
            if (cache == null) {
                clearMediaCacheIfUnlocked(context)
                return
            }
            try {
                for (key in HashSet(cache.keys)) cache.removeResource(key)
            } catch (e: Exception) {
                Log.w(TAG, "Could not clear the playback cache", e)
            }
        }

        fun clearMediaCacheIfUnlocked(context: android.content.Context) {
            val appContext = context.applicationContext
            val directory = File(appContext.cacheDir, MEDIA_CACHE_DIRECTORY)
            if (SimpleCache.isCacheFolderLocked(directory)) return

            Thread(
                    {
                        try {
                            SimpleCache.delete(
                                directory,
                                StandaloneDatabaseProvider(appContext),
                            )
                        } catch (_: Exception) {}
                    },
                    "media-cache-clear",
                )
                .start()
        }
    }
}

@OptIn(UnstableApi::class)
private class RoutingDataSource(
    private val upstreamFactory: DataSource.Factory,
    private val streams: StreamResolver,
) : DataSource {
    private val listeners = ArrayList<TransferListener>()
    private var delegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        delegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val source =
            if (dataSpec.uri.scheme == StreamResolver.ZIP_AUDIO_SCHEME) {
                ZipAudioDataSource(streams)
            } else {
                upstreamFactory.createDataSource()
            }

        listeners.forEach(source::addTransferListener)
        delegate = source
        return source.open(dataSpec)
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int = delegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): android.net.Uri? = delegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        delegate?.responseHeaders ?: emptyMap()

    override fun close() {
        val source = delegate
        delegate = null
        source?.close()
    }
}

@OptIn(UnstableApi::class)
private class LocalAwareDataSource(
    private val local: DataSource,
    private val content: DataSource,
    private val remote: DataSource,
) : DataSource {
    private val listeners = ArrayList<TransferListener>()
    private var delegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        delegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val source =
            when (dataSpec.uri.scheme) {
                "file" -> local
                "content" -> content
                else -> remote
            }
        listeners.forEach(source::addTransferListener)
        delegate = source
        return source.open(dataSpec)
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int = delegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): android.net.Uri? = delegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        delegate?.responseHeaders ?: emptyMap()

    override fun close() {
        val source = delegate
        delegate = null
        source?.close()
    }
}

@OptIn(UnstableApi::class)
private class DynamicLruEvictor(
    @Volatile var maxBytes: Long,
) : CacheEvictor {
    private val leastRecentlyUsed =
        java.util.TreeSet<CacheSpan>(
            Comparator { a, b ->
                val difference = a.lastTouchTimestamp - b.lastTouchTimestamp
                if (difference == 0L) {
                    a.compareTo(b)
                } else if (difference < 0L) {
                    -1
                } else {
                    1
                }
            },
        )
    private var currentSize = 0L

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() = Unit

    override fun onStartFile(
        cache: Cache,
        key: String,
        position: Long,
        length: Long,
    ) {
        if (length != C.LENGTH_UNSET.toLong()) evict(cache, length)
    }

    override fun onSpanAdded(
        cache: Cache,
        span: CacheSpan,
    ) {
        leastRecentlyUsed.add(span)
        currentSize += span.length
        evict(cache, 0L)
    }

    override fun onSpanRemoved(
        cache: Cache,
        span: CacheSpan,
    ) {
        leastRecentlyUsed.remove(span)
        currentSize -= span.length
    }

    override fun onSpanTouched(
        cache: Cache,
        oldSpan: CacheSpan,
        newSpan: CacheSpan,
    ) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    fun trim(cache: Cache) = evict(cache, 0L)

    private fun evict(
        cache: Cache,
        requiredSpace: Long,
    ) {
        while (currentSize + requiredSpace > maxBytes && leastRecentlyUsed.isNotEmpty()) {
            cache.removeSpan(leastRecentlyUsed.first())
        }
    }
}
