package vn.kozu.game.mania.gamestage.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import java.io.File
import vn.kozu.game.mania.gamestage.engine.AudioAnchor

class GameAudio {
    private val thread = HandlerThread("GameAudio").apply { start() }
    private val handler = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())

    private var player: MediaPlayer? = null
    private var startedNano = 0L
    private var polling = false
    private var playbackRate = 1f

    @Volatile private var pauseRequested = false
    private var resumeAfterPause = false

    @Volatile
    var anchor: AudioAnchor? = null
        private set

    @Volatile
    var failure: String? = null
        private set

    @Volatile
    var completed: Boolean = false
        private set

    fun prepare(
        file: File,
        volume: Float,
        rate: Float = 1f,
        onDone: (String?) -> Unit,
    ) {
        require(rate.isFinite() && rate > 0f)
        handler.post {
            var mp: MediaPlayer? = null
            try {
                mp = MediaPlayer()
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                mp.setDataSource(file.absolutePath)
                mp.prepare()
                playbackRate = rate
                mp.setVolume(volume, volume)
                mp.setOnCompletionListener { completed = true }
                mp.setOnErrorListener { _, what, extra ->
                    failure = "MediaPlayer error (what=$what, extra=$extra)"
                    true
                }
                player = mp
                main.post { onDone(null) }
            } catch (e: Exception) {
                try {
                    mp?.release()
                } catch (releaseError: Exception) {
                    e.addSuppressed(releaseError)
                }
                val msg = e.message ?: e.javaClass.simpleName
                main.post { onDone(msg) }
            }
        }
    }

    fun start() {
        handler.post {
            val mp = player ?: return@post
            try {
                mp.seekTo(0)
                startedNano = System.nanoTime()
                mp.start()
                if (playbackRate != 1f) {
                    mp.playbackParams = mp.playbackParams.setSpeed(playbackRate).setPitch(1f)
                }
                if (!polling) {
                    polling = true
                    handler.post(poll)
                }
            } catch (e: Exception) {
                failure = e.message ?: e.javaClass.simpleName
            }
        }
    }

    fun pause() {
        pauseRequested = true
        anchor = null
        handler.post {
            try {
                val mp = player
                resumeAfterPause = mp?.isPlaying == true
                if (resumeAfterPause) mp?.pause()
            } catch (e: Exception) {
                failure = e.message ?: e.javaClass.simpleName
            }
        }
    }

    fun resume() {
        handler.post {
            try {
                val mp = player ?: return@post
                if (resumeAfterPause && !mp.isPlaying) mp.start()
                resumeAfterPause = false
                pauseRequested = false
            } catch (e: Exception) {
                failure = e.message ?: e.javaClass.simpleName
            }
        }
    }

    private val poll =
        object : Runnable {
            override fun run() {
                val mp = player
                if (mp == null) {
                    polling = false
                    return
                }
                if (pauseRequested) {
                    handler.postDelayed(this, POLL_MS)
                    return
                }
                try {
                    val now = System.nanoTime()
                    val ts = mp.timestamp
                    if (
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                            ts != null &&
                            ts.mediaClockRate.isFinite() &&
                            ts.mediaClockRate > 0f &&
                            ts.anchorSystemNanoTime <= now &&
                            now - ts.anchorSystemNanoTime <= TIMESTAMP_MAX_AGE_MS * 1_000_000L
                    ) {
                        if (!pauseRequested) anchor =
                            AudioAnchor(
                                mediaTimeMs = ts.anchorMediaTimeUs / 1000.0,
                                systemNano = ts.anchorSystemNanoTime,
                                rate = ts.mediaClockRate.toDouble(),
                                precise = true,
                            )
                    } else if (
                        now - startedNano >
                                COARSE_FALLBACK_DELAY_MS * 1_000_000L &&
                            mp.isPlaying
                    ) {
                        if (!pauseRequested) anchor =
                            AudioAnchor(
                                mp.currentPosition.toDouble(),
                                System.nanoTime(),
                                playbackRate.toDouble(),
                                precise = false,
                            )
                    }
                } catch (e: Exception) {
                    failure = e.message ?: e.javaClass.simpleName
                    Log.e("GameAudio", "Could not read the audio playback position", e)
                    polling = false
                    return
                }
                handler.postDelayed(this, POLL_MS)
            }
        }

    fun release() {
        handler.post {
            polling = false
            handler.removeCallbacksAndMessages(null)
            player?.let {
                try {
                    it.setOnCompletionListener(null)
                    it.setOnErrorListener(null)
                    it.release()
                } catch (e: Exception) {
                    Log.e("GameAudio", "Could not release audio player", e)
                }
            }
            player = null
            thread.quitSafely()
        }
    }

    private companion object {
        const val POLL_MS = 10L
        const val COARSE_FALLBACK_DELAY_MS = 100L
        const val TIMESTAMP_MAX_AGE_MS = 500L
    }
}
