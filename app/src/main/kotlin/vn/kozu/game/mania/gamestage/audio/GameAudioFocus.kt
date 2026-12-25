package vn.kozu.game.mania.gamestage.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

internal class GameAudioFocus(context: Context, private val onLoss: () -> Unit) {
    private val manager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var request: AudioFocusRequest? = null

    fun acquire(): Boolean {
        if (request != null) return true
        var current: AudioFocusRequest? = null
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            if (request === current &&
                (change == AudioManager.AUDIOFOCUS_LOSS ||
                    change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                    change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
            ) {
                onLoss()
            }
        }
        current = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(listener, handler)
            .build()
        request = current
        if (manager.requestAudioFocus(current) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return true
        request = null
        return false
    }

    fun abandon() {
        val current = request ?: return
        request = null
        manager.abandonAudioFocusRequest(current)
    }
}
