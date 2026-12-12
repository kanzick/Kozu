package vn.kozu.player

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.util.Log
import androidx.annotation.StringRes
import vn.kozu.R
import vn.kozu.util.AppStrings

class AudioEffectsController(
    private val onUnsupported: (String) -> Unit,
) {
    private val bassBoost =
        Slot(
            labelRes = R.string.bass_boost,
            create = { BassBoost(0, it) },
            configure = { effect, value ->
                if (!effect.strengthSupported) {
                    false
                } else {
                    effect.setStrength(value.coerceIn(0, MAX_STRENGTH).toShort())
                    true
                }
            },
        )

    @Suppress("DEPRECATION")
    private val virtualizer =
        Slot(
            labelRes = R.string.s_virtualizer,
            create = { Virtualizer(0, it) },
            configure = { effect, value ->
                if (!effect.strengthSupported) {
                    false
                } else {
                    effect.setStrength(value.coerceIn(0, MAX_STRENGTH).toShort())
                    true
                }
            },
        )

    private val loudness =
        Slot(
            labelRes = R.string.loudness_enhancer,
            create = { LoudnessEnhancer(it) },
            configure = { effect, value ->
                effect.setTargetGain(value.coerceIn(0, MAX_STRENGTH))
                true
            },
        )

    fun apply(
        audioSessionId: Int,
        bassBoost: Int,
        virtualizer: Int,
        loudness: Int,
    ) {
        this.bassBoost.apply(audioSessionId, bassBoost)
        this.virtualizer.apply(audioSessionId, virtualizer)
        this.loudness.apply(audioSessionId, loudness)
    }

    fun release() {
        bassBoost.release()
        virtualizer.release()
        loudness.release()
    }

    private inner class Slot<T : AudioEffect>(
        @param:StringRes private val labelRes: Int,
        private val create: (Int) -> T,
        private val configure: (T, Int) -> Boolean,
    ) {
        private var effect: T? = null
        private var sessionId = 0
        private var failedSessionId = 0
        private var reported = false

        fun apply(
            audioSessionId: Int,
            value: Int,
        ) {
            if (value <= 0 || audioSessionId <= 0) {
                release()
                return
            }

            if (effect == null || sessionId != audioSessionId) {
                release()
                if (failedSessionId == audioSessionId) return
                try {
                    effect = create(audioSessionId)
                    sessionId = audioSessionId
                } catch (error: RuntimeException) {
                    fail(audioSessionId, error)
                    return
                }
            }

            val current = effect ?: return
            try {
                if (configure(current, value)) {
                    current.enabled = true
                } else {
                    release()
                    fail(audioSessionId, null)
                }
            } catch (error: RuntimeException) {
                release()
                fail(audioSessionId, error)
            }
        }

        fun release() {
            val current = effect ?: return
            effect = null
            sessionId = 0
            try {
                current.release()
            } catch (error: RuntimeException) {
                Log.w(TAG, "Could not release effect ${AppStrings.get(labelRes)}", error)
            }
        }

        private fun fail(
            audioSessionId: Int,
            error: RuntimeException?,
        ) {
            failedSessionId = audioSessionId
            Log.w(TAG, "${AppStrings.get(labelRes)} is not available on this device", error)
            if (!reported) {
                reported = true
                onUnsupported(
                    AppStrings.get(
                        R.string.s_isn_t_supported_by_this_device,
                        AppStrings.get(labelRes),
                    ),
                )
            }
        }
    }

    private companion object {
        const val TAG = "AudioEffects"
        const val MAX_STRENGTH = 1000
    }
}
