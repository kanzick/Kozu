package vn.kozu.game.mania.gamestage.session

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import vn.kozu.R
import vn.kozu.game.mania.gamestage.audio.GameAudio
import vn.kozu.game.mania.gamestage.audio.GameAudioFocus
import vn.kozu.game.mania.gamestage.audio.HitSoundPlayer
import vn.kozu.game.mania.gamestage.audio.SampleLookup
import vn.kozu.game.mania.gamestage.chart.ChartNote
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.engine.GameCore
import vn.kozu.game.mania.gamestage.engine.JudgementEngine
import vn.kozu.game.mania.gamestage.engine.JudgementEvent
import vn.kozu.game.mania.gamestage.mods.GameMod
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.render.HitExplosion
import vn.kozu.game.mania.gamestage.render.HitExplosionAnimation
import vn.kozu.game.mania.gamestage.scoring.GameResult
import vn.kozu.game.mania.gamestage.scoring.Judgement
import vn.kozu.game.mania.gamestage.scoring.ManiaHealth
import vn.kozu.game.mania.gamestage.settings.GameSettings
import vn.kozu.game.mania.previewstage.model.DifficultyRecord
import vn.kozu.game.mania.previewstage.model.SongEntry
import vn.kozu.game.mania.skin.ManiaSkin
import vn.kozu.game.mania.skin.SkinStore
import vn.kozu.util.AppStrings

class GameSession(
    val song: SongEntry,
    val difficulty: DifficultyRecord,
    val chart: ManiaChart,
    val settings: GameSettings,
    private val defaultHitFile: File,
    private val skins: SkinStore,
    val mods: GameMods = GameMods(),
) : JudgementEngine.Listener {
    enum class Phase {
        LOADING,
        READY,
        PLAYING,
        PAUSED,
        FINISHED,
        FAILED,
    }

    data class HitErrorSample(
        val errorMs: Double,
        val judgement: Judgement,
    )

    val core = GameCore(chart, settings, listener = this, mods = mods)
    private val audio = GameAudio()
    private val hitSounds = HitSoundPlayer()

    var phase by mutableStateOf(Phase.LOADING)
        private set
    var pauseRequiresRestart by mutableStateOf(false)
        private set
    var interruptedByAudio by mutableStateOf(false)
        private set

    var synchronizingAudio by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    internal var skin by mutableStateOf<ManiaSkin?>(null)
        private set

    var preparationLog by mutableStateOf<List<String>>(emptyList())
        private set

    var score by mutableLongStateOf(0L)
        private set

    var combo by mutableIntStateOf(0)
        private set

    var accuracy by mutableDoubleStateOf(1.0)
        private set

    var health by mutableDoubleStateOf(1.0)
        private set

    var failedHealth by mutableStateOf(false)
        private set

    var lastJudgement by mutableStateOf<Judgement?>(null)
        private set

    var judgementSeq by mutableIntStateOf(0)
        private set

    val hitErrorSamples = mutableStateListOf<HitErrorSample>()
    private val hitExplosions = mutableListOf<HitExplosion>()

    internal fun activeHitExplosions(timeMs: Double): List<HitExplosion> {
        hitExplosions.removeAll { timeMs - it.startMs >= HitExplosionAnimation.DURATION_MS }
        return hitExplosions.toList()
    }

    var result: GameResult? = null
        private set

    private var noteSounds: Array<IntArray> = emptyArray()
    private var noteVolumes: FloatArray = FloatArray(0)
    private var lastAnchor: Any? = null
    private var audioRequestNano = 0L
    private var lastValidAnchorNano = 0L
    private var released = false
    private var audioFocus: GameAudioFocus? = null
    private val uptimeToNanoOffset = System.nanoTime() - SystemClock.uptimeMillis() * 1_000_000L
    private lateinit var healthProcessor: ManiaHealth

    internal fun configureAudioFocus(context: Context) {
        check(audioFocus == null)
        audioFocus = GameAudioFocus(context) {
            if (phase == Phase.PLAYING) {
                pause()
                if (phase == Phase.PAUSED) interruptedByAudio = true
            }
        }
    }

    private fun acquireAudioFocus(): Boolean {
        if (audioFocus?.acquire() == true) return true
        failAudio("Audio focus was denied; playback cannot start")
        return false
    }

    suspend fun prepare() {
        try {
            logPreparation(AppStrings.get(R.string.chart, difficulty.title, difficulty.version))
            logPreparation(
                AppStrings.get(R.string.mode_mania_keys, chart.keys, chart.notes.size),
            )
            logPreparation(AppStrings.get(R.string.audio_file, difficulty.audioFilename))

            val recovery =
                withContext(Dispatchers.Default) {
                    val context = coroutineContext
                    context.ensureActive()
                    val cacheKey = "${chart.fingerprint}:${mods.storageKey}:hp-v2"
                    val cached =
                        if (chart.fingerprint.isEmpty()) null
                        else synchronized(recoveryCache) { recoveryCache[cacheKey] }
                    cached ?: ManiaHealth.recoveryMultiplier(chart) { context.ensureActive() }.also {
                        if (chart.fingerprint.isNotEmpty()) {
                            synchronized(recoveryCache) { recoveryCache[cacheKey] = it }
                        }
                    }
                }
            healthProcessor = ManiaHealth(chart.hpDrain, recovery)
            skin =
                withContext(Dispatchers.IO) {
                    skins.selectedId()?.let { ManiaSkin.load(skins.directory(it), chart.keys) }
                }
            val audioFile =
                difficulty.audioFile(song.folder)
                    ?: throw IOException(
                        AppStrings.get(
                            R.string.audio_file_missing,
                            difficulty.audioFilename,
                        ),
                    )
            logPreparation(AppStrings.get(R.string.preparing_hit_sounds))
            val loadedSounds = buildSounds()
            logPreparation(AppStrings.get(R.string.hit_sounds_ready, loadedSounds))

            logPreparation(AppStrings.get(R.string.preparing_audio))
            val err =
                suspendCancellableCoroutine<String?> { cont ->
                    audio.prepare(audioFile, settings.musicVolume / 100f, mods.rate.toFloat()) {
                        if (cont.isActive) cont.resume(it)
                    }
                }
            if (err != null) throw IOException(err)
            logPreparation(AppStrings.get(R.string.audio_ready))
            logPreparation(AppStrings.get(R.string.preparation_complete))
            phase = Phase.READY
        } catch (e: CancellationException) {
            release()
            throw e
        } catch (e: Exception) {
            logPreparation(
                AppStrings.get(R.string.preparation_failed, e.message ?: e.javaClass.simpleName),
            )
            error = e.message ?: e.javaClass.simpleName
            phase = Phase.FAILED
            release()
        }
    }

    fun start() {
        if (phase != Phase.READY) return
        if (!acquireAudioFocus()) return
        core.begin(withAudio = true)
        phase = Phase.PLAYING
    }

    fun pause() {
        if (phase != Phase.PLAYING) return
        val restartRequired = core.resetInput(System.nanoTime())
        if (phase != Phase.PLAYING) return
        core.clock.pause()
        audio.pause()
        hitSounds.stopActive()
        audioFocus?.abandon()
        interruptedByAudio = false
        synchronizingAudio = false
        pauseRequiresRestart = restartRequired
        phase = Phase.PAUSED
    }

    fun resume() {
        if (phase != Phase.PAUSED || pauseRequiresRestart) return
        if (!acquireAudioFocus()) return
        lastAnchor = audio.anchor
        val waitForAudio = audioRequestNano != 0L && !audio.completed
        core.clock.resume(waitForAudio = waitForAudio)
        if (waitForAudio) {
            audioRequestNano = System.nanoTime()
            lastValidAnchorNano = 0L
        }
        audio.resume()
        interruptedByAudio = false
        synchronizingAudio = core.clock.isWaitingForAudio
        phase = Phase.PLAYING
    }

    private fun logPreparation(message: String) {
        preparationLog = preparationLog + message
    }

    private suspend fun buildSounds(): Int {
        val baseDir = File(song.folder, difficulty.osuFile).parentFile ?: song.folder
        val lookup = withContext(Dispatchers.IO) { SampleLookup(baseDir) }
        val (perNote, filesToLoad) =
            withContext(Dispatchers.Default) {
                val resolved = HashMap<String, File?>()
                val uniqueFiles = LinkedHashMap<String, File>()
                val samples = ArrayList<List<File>>(chart.notes.size)

                fun resolve(name: String): File? {
                    if (resolved.containsKey(name)) return resolved[name]
                    val file =
                        lookup.find(name)
                            ?: if (name.contains("hitnormal") || name.contains('.')) defaultHitFile
                            else null
                    resolved[name] = file
                    return file
                }
                for (note in chart.notes) {
                    val noteFiles = note.sample.sampleNames().mapNotNull(::resolve)
                    samples += noteFiles
                    noteFiles.forEach { file -> uniqueFiles.putIfAbsent(file.absolutePath, file) }
                }
                samples to uniqueFiles.values.toList()
            }
        val ids = hitSounds.load(filesToLoad)
        hitSounds.warmUp()
        val (sounds, volumes) =
            withContext(Dispatchers.Default) {
                val noteIds =
                    Array(chart.notes.size) { index ->
                        perNote[index].mapNotNull { ids[it.absolutePath] }.toIntArray()
                    }
                val master = settings.hitsoundVolume / 100f
                val noteGains =
                    FloatArray(chart.notes.size) { index ->
                        chart.notes[index].sample.volume / 100f * master
                    }
                noteIds to noteGains
            }
        noteSounds = sounds
        noteVolumes = volumes
        return ids.size
    }

    override fun onHit(note: ChartNote) {
        if (note.id !in noteSounds.indices || note.id !in noteVolumes.indices) return
        val volume = noteVolumes[note.id]
        for (id in noteSounds[note.id]) hitSounds.play(id, volume)
    }

    override fun shouldContinue(): Boolean = phase == Phase.PLAYING

    override fun onJudgementEvent(event: JudgementEvent) {
        if (phase == Phase.PLAYING && skin?.hitExplosionFrames()?.isNotEmpty() == true) {
            val timeMs = core.chartTimeNow()
            val effect = HitExplosion.fromJudgement(event, timeMs)
            if (effect != null) {
                activeHitExplosions(timeMs)
                hitExplosions.add(effect)
            }
        }
        super.onJudgementEvent(event)
    }

    override fun onJudgement(
        note: ChartNote,
        judgement: Judgement,
        errorMs: Double,
    ) {
        if (phase != Phase.PLAYING) return
        health = healthProcessor.apply(judgement, note.isHold)
        score = (core.tracker.score * mods.scoreMultiplier).roundToLong()
        combo = core.tracker.combo
        accuracy = core.tracker.accuracy
        lastJudgement = judgement
        if (errorMs.isFinite()) {
            hitErrorSamples.add(HitErrorSample(errorMs, judgement))
            if (hitErrorSamples.size > MAX_HIT_ERROR_SAMPLES) hitErrorSamples.removeAt(0)
        }
        judgementSeq++
        if (health <= 0.0 && GameMod.NF !in mods.enabled) {
            failedHealth = true
            phase = Phase.FAILED
            release()
        }
    }

    override fun onComboBreak(note: ChartNote) {
        score = (core.tracker.score * mods.scoreMultiplier).roundToLong()
        combo = core.tracker.combo
        accuracy = core.tracker.accuracy
    }

    fun frame(): Double {
        if (phase != Phase.PLAYING) return core.chartTimeNow()
        val audioError = audio.failure
        if (audioError != null) {
            failAudio(audioError)
            return core.chartTimeNow()
        }
        if (audio.completed) core.clock.audioCompleted()
        val a = audio.anchor
        if (a != null && a !== lastAnchor) {
            lastAnchor = a
            val firstLock = !core.clock.isAudioLocked
            val accepted = core.clock.onAudioAnchor(a)
            if (accepted) lastValidAnchorNano = System.nanoTime()
            if (firstLock && accepted && a.precise && audioRequestNano != 0L) {
                val audioZeroNano = a.systemNano - (a.mediaTimeMs / a.rate * 1e6).toLong()
                learnedLatencyMs = ((audioZeroNano - audioRequestNano) / 1e6).coerceIn(0.0, 500.0)
            }
        }
        if (audioRequestNano == 0L && core.clock.shouldStartAudio(learnedLatencyMs * mods.rate)) {
            audioRequestNano = System.nanoTime()
            audio.start()
        }
        val waitingForAudio = core.clock.isWaitingForAudio
        synchronizingAudio = waitingForAudio
        if (
            waitingForAudio &&
                audioRequestNano != 0L &&
                System.nanoTime() - audioRequestNano > 3_000_000_000L
        ) {
            failAudio(AppStrings.get(R.string.game_audio_sync_timeout))
            return core.chartTimeNow()
        }
        if (waitingForAudio) return core.chartTimeNow()
        if (lastValidAnchorNano != 0L && !audio.completed &&
            System.nanoTime() - lastValidAnchorNano > AUDIO_ANCHOR_TIMEOUT_NANO
        ) {
            failAudio("Audio playback timestamp became stale")
            return core.chartTimeNow()
        }

        val t = core.frame()
        if (phase == Phase.PLAYING && core.isFinished()) finish()
        return t
    }

    private fun failAudio(message: String) {
        synchronizingAudio = false
        error = message
        phase = Phase.FAILED
        release()
    }

    fun eventNano(uptimeMillis: Long): Long = uptimeToNanoOffset + uptimeMillis * 1_000_000L

    fun press(
        column: Int,
        uptimeMillis: Long,
    ) {
        if (phase == Phase.PLAYING && !core.press(column, eventNano(uptimeMillis))) {
            rejectInput()
        }
    }

    fun release(
        column: Int,
        uptimeMillis: Long,
    ) {
        if (phase == Phase.PLAYING && !core.release(column, eventNano(uptimeMillis))) {
            rejectInput()
        }
    }

    private fun rejectInput() {
        pauseForInputError("Input arrived after the scheduling watermark or queue capacity was exceeded")
    }

    internal fun rejectTouchSequence() {
        pauseForInputError("Touch pointer sequence was invalid or exceeded the pointer limit")
    }

    private fun pauseForInputError(message: String) {
        Log.w(
            "GameSession",
            message,
        )
        pause()
        if (phase == Phase.PAUSED) pauseRequiresRestart = true
    }

    private fun finish() {
        if (phase != Phase.PLAYING) return
        result = core.result().copy(playType = settings.playType.storageKey)
        phase = Phase.FINISHED
        release()
    }

    fun abort() {
        if (
            phase == Phase.PLAYING ||
                phase == Phase.PAUSED ||
                phase == Phase.LOADING ||
                phase == Phase.READY
        ) {
            phase = Phase.FAILED
        }
        release()
    }

    fun release() {
        if (released) return
        released = true
        audioFocus?.abandon()
        audio.release()
        hitSounds.release()
    }

    private companion object {
        const val MAX_HIT_ERROR_SAMPLES = 40
        const val AUDIO_ANCHOR_TIMEOUT_NANO = 3_000_000_000L
        val recoveryCache = object : LinkedHashMap<String, Double>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Double>?): Boolean =
                size > 32
        }

        @Volatile var learnedLatencyMs = 0.0
    }
}