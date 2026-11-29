package ludo.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import ludo.app.R

enum class SoundEffect {
    DICE_RATTLE,
    DICE_SIX,
    TOKEN_HOP,
    CAPTURE,
    PAWN_HOME,
    VICTORY,
    UI_CLICK,
}

interface SoundPlayer {
    fun play(effect: SoundEffect)
    fun setMuted(muted: Boolean) = Unit
    fun release()
}

object NoOpSoundPlayer : SoundPlayer {
    override fun play(effect: SoundEffect) = Unit
    override fun release() = Unit
}

/**
 * [SoundPlayer] backed by Android's [SoundPool] (`maxStreams = 6` so overlapping rattle, hop,
 * and capture effects never clip). Loads `res/raw` WAV effects off the main thread in `init`,
 * respects [setMuted] immediately, and releases native resources cleanly in [release].
 */
class SoundPoolSoundPlayer(
    context: Context,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SoundPlayer {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(ioDispatcher + SupervisorJob())
    private val released = AtomicBoolean(false)
    private val muted = AtomicBoolean(false)
    private val soundIds = ConcurrentHashMap<SoundEffect, Int>()
    private val loadedSampleIds = ConcurrentHashMap.newKeySet<Int>()

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0 && !released.get()) {
                loadedSampleIds.add(sampleId)
            }
        }

        scope.launch {
            if (released.get()) return@launch
            val rawMap = mapOf(
                SoundEffect.DICE_RATTLE to R.raw.dice_rattle,
                SoundEffect.DICE_SIX to R.raw.dice_six,
                SoundEffect.TOKEN_HOP to R.raw.token_hop,
                SoundEffect.CAPTURE to R.raw.capture,
                SoundEffect.PAWN_HOME to R.raw.pawn_home,
                SoundEffect.VICTORY to R.raw.victory,
                SoundEffect.UI_CLICK to R.raw.ui_click,
            )
            for ((effect, resId) in rawMap) {
                if (released.get()) break
                runCatching {
                    val sampleId = soundPool.load(appContext, resId, 1)
                    if (sampleId != 0) {
                        soundIds[effect] = sampleId
                    }
                }
            }
        }
    }

    override fun play(effect: SoundEffect) {
        if (released.get() || muted.get()) return
        val sampleId = soundIds[effect] ?: return
        if (!loadedSampleIds.contains(sampleId)) return
        runCatching {
            soundPool.play(sampleId, 1f, 1f, 1, 0, 1f)
        }
    }

    override fun setMuted(muted: Boolean) {
        this.muted.set(muted)
        if (released.get()) return
        if (muted) {
            runCatching { soundPool.autoPause() }
        }
    }

    override fun release() {
        if (released.compareAndSet(false, true)) {
            scope.cancel()
            loadedSampleIds.clear()
            soundIds.clear()
            runCatching { soundPool.release() }
        }
    }
}
