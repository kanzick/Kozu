package vn.kozu.game.mania.gamestage.settings

import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.Properties
import kotlin.math.roundToInt
import vn.kozu.R
import vn.kozu.game.mania.gamestage.engine.NoteScroll
import vn.kozu.game.mania.gamestage.playtype.Landscape3DPerspective
import vn.kozu.game.mania.gamestage.playtype.LandscapeVerticalScrolling
import vn.kozu.game.mania.gamestage.playtype.PlayType
import vn.kozu.game.mania.gamestage.playtype.Portrait
import vn.kozu.util.AppStrings

enum class GameOrientation {
    PORTRAIT,
    LANDSCAPE,
}

data class GameSettings(
    val musicVolume: Int = 80,
    val hitsoundVolume: Int = 70,
    val speed: Double = 8.0,
    val backgroundDim: Int = 60,
    val nodeOffsetMs: Int = 0,
    val judgmentOffsetMs: Int = 0,
    val playerName: String = DEFAULT_PLAYER_NAME,
    val playType: PlayType = Portrait,
    val visualOffsetMs: Int = 0,
) {
    fun coerced(): GameSettings =
        copy(
            musicVolume = musicVolume.coerceIn(0, 100),
            hitsoundVolume = hitsoundVolume.coerceIn(0, 100),
            speed = (NoteScroll.clampSpeed(speed) * 10.0).roundToInt() / 10.0,
            backgroundDim = backgroundDim.coerceIn(0, 100),
            nodeOffsetMs = nodeOffsetMs.coerceIn(OFFSET_MIN, OFFSET_MAX),
            judgmentOffsetMs = judgmentOffsetMs.coerceIn(OFFSET_MIN, OFFSET_MAX),
            visualOffsetMs = visualOffsetMs.coerceIn(OFFSET_MIN, OFFSET_MAX),
            playerName = playerName.trim().take(PLAYER_NAME_MAX).ifEmpty { DEFAULT_PLAYER_NAME },
        )

    companion object {
        const val OFFSET_MIN = -500
        const val OFFSET_MAX = 500
        const val PLAYER_NAME_MAX = 24
        const val DEFAULT_PLAYER_NAME = "Player"
    }
}

class SettingsStore(
    val file: File,
) {
    fun load(): GameSettings {
        if (!file.isFile) return GameSettings()
        val p = Properties()
        try {
            file.reader(Charsets.UTF_8).use { p.load(it) }
        } catch (e: IOException) {
            return GameSettings()
        } catch (e: IllegalArgumentException) {
            return GameSettings()
        }
        val d = GameSettings()
        val savedPlayType =
            PlayType.fromStorageKey(p.getProperty(K_PLAY_TYPE))
                ?: when (p.getProperty(K_ORIENTATION)) {
                    "LANDSCAPE" -> {
                        when (p.getProperty(K_SCROLL_STYLE)) {
                            "PERSPECTIVE_3D" -> Landscape3DPerspective
                            else -> LandscapeVerticalScrolling
                        }
                    }

                    else -> {
                        Portrait
                    }
                }
        return GameSettings(
                musicVolume = p.getProperty(K_MUSIC)?.trim()?.toIntOrNull() ?: d.musicVolume,
                hitsoundVolume =
                    p.getProperty(K_HITSOUND)?.trim()?.toIntOrNull() ?: d.hitsoundVolume,
                speed =
                    p.getProperty(K_SPEED)?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }
                        ?: d.speed,
                backgroundDim = p.getProperty(K_DIM)?.trim()?.toIntOrNull() ?: d.backgroundDim,
                nodeOffsetMs =
                    p.getProperty(K_NODE_OFFSET)?.trim()?.toIntOrNull()
                        ?: p.getProperty(K_LEGACY_OFFSET)?.trim()?.toIntOrNull()
                        ?: d.nodeOffsetMs,
                judgmentOffsetMs =
                    p.getProperty(K_JUDGMENT_OFFSET)?.trim()?.toIntOrNull() ?: d.judgmentOffsetMs,
                visualOffsetMs =
                    p.getProperty(K_VISUAL_OFFSET)?.trim()?.toIntOrNull() ?: d.visualOffsetMs,
                playerName = p.getProperty(K_PLAYER) ?: d.playerName,
                playType = savedPlayType,
            )
            .coerced()
    }

    fun save(settings: GameSettings) {
        val s = settings.coerced()
        val p = Properties()
        p.setProperty(K_MUSIC, s.musicVolume.toString())
        p.setProperty(K_HITSOUND, s.hitsoundVolume.toString())
        p.setProperty(K_SPEED, "%.1f".format(java.util.Locale.ROOT, s.speed))
        p.setProperty(K_DIM, s.backgroundDim.toString())
        p.setProperty(K_NODE_OFFSET, s.nodeOffsetMs.toString())
        p.setProperty(K_JUDGMENT_OFFSET, s.judgmentOffsetMs.toString())
        p.setProperty(K_VISUAL_OFFSET, s.visualOffsetMs.toString())
        p.setProperty(K_PLAYER, s.playerName)
        p.setProperty(K_PLAY_TYPE, s.playType.storageKey)

        file.parentFile?.let {
            if (!it.isDirectory && !it.mkdirs() && !it.isDirectory)
                throw IOException(
                    AppStrings.get(R.string.not_create_settings, it.path),
                )
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writer(Charsets.UTF_8).use { p.store(it, "GameStage settings") }
        if (!tmp.renameTo(file)) {
            file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private companion object {
        const val K_MUSIC = "audio.music"
        const val K_HITSOUND = "audio.hitsound"
        const val K_SPEED = "speed"
        const val K_DIM = "background.dim"
        const val K_NODE_OFFSET = "node.offset.ms"
        const val K_JUDGMENT_OFFSET = "judgment.offset.ms"
        const val K_VISUAL_OFFSET = "visual.offset.ms"
        const val K_LEGACY_OFFSET = "offset.ms"
        const val K_PLAYER = "player.name"
        const val K_ORIENTATION = "screen.orientation"
        const val K_SCROLL_STYLE = "scroll.style"
        const val K_PLAY_TYPE = "play.type"
    }
}
