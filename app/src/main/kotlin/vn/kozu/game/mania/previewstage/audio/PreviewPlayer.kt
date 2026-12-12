package vn.kozu.game.mania.previewstage.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import androidx.core.net.toUri
import java.io.File
import vn.kozu.R
import vn.kozu.util.AppStrings

class PreviewPlayer(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val audioThread = HandlerThread("PreviewPlayer").apply { start() }
    private val audioHandler = Handler(audioThread.looper)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var player: MediaPlayer? = null

    companion object {
        @Volatile var onAudible: (() -> Unit)? = null
    }

    fun play(
        audio: File,
        previewTimeMs: Int,
        onError: (String) -> Unit = {},
    ) {
        playSource(audio.name, previewTimeMs, onError) { player ->
            player.setDataSource(audio.absolutePath)
        }
    }

    fun playUrl(
        url: String,
        headers: Map<String, String> = emptyMap(),
        onError: (String) -> Unit = {},
    ) {
        playSource(url, 0, onError) { player ->
            player.setDataSource(appContext, url.toUri(), headers)
        }
    }

    private fun playSource(
        sourceName: String,
        previewTimeMs: Int,
        onError: (String) -> Unit,
        setDataSource: (MediaPlayer) -> Unit,
    ) {
        audioHandler.post {
            releaseCurrent()
            val mp = MediaPlayer()
            player = mp
            try {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                setDataSource(mp)
                mp.setOnPreparedListener { p ->
                    if (player !== p) return@setOnPreparedListener
                    val duration = p.duration
                    val start =
                        if (previewTimeMs in 0 until duration) previewTimeMs
                        else (duration * 0.4).toInt()
                    p.setOnSeekCompleteListener { sp ->
                        if (player === sp) {
                            sp.start()

                            mainHandler.post { onAudible?.invoke() }
                        }
                    }
                    p.seekTo(start)
                }
                mp.setOnCompletionListener { p -> if (player === p) releaseCurrent() }
                mp.setOnErrorListener { p, what, extra ->
                    if (player === p) {
                        releaseCurrent()
                        mainHandler.post {
                            onError(
                                AppStrings.get(
                                    R.string.s_mediaplayer_error_what_extra_while_pla,
                                    what,
                                    extra,
                                    sourceName,
                                ),
                            )
                        }
                    }
                    true
                }
                mp.prepareAsync()
            } catch (e: Exception) {
                if (player === mp) releaseCurrent()
                val message = e.message ?: e.javaClass.simpleName
                mainHandler.post { onError(message) }
            }
        }
    }

    fun stop() {
        audioHandler.post { releaseCurrent() }
    }

    private fun releaseCurrent() {
        val mp = player ?: return
        player = null
        runCatching {
                mp.setOnPreparedListener(null)
                mp.setOnSeekCompleteListener(null)
            }
            .fold(onSuccess = {}, onFailure = {})
        runCatching {
                mp.setOnCompletionListener(null)
                mp.setOnErrorListener(null)
            }
            .fold(onSuccess = {}, onFailure = {})
        runCatching { mp.release() }.fold(onSuccess = {}, onFailure = {})
    }
}
