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
    TOKEN_HOP,
    CAPTURE,
    BONUS_ROLL,
    VICTORY,
}

interface SoundPlayer {
    fun play(effect: SoundEffect)
    fun release()
}

object NoOpSoundPlayer : SoundPlayer {
    override fun play(effect: SoundEffect) = Unit
    override fun release() = Unit
}

/**
 * [SoundPlayer] backed by Android's [SoundPool]. Loads `res/raw` WAV effects off the main thread
 * in `init`, silently skips playback if an effect has not finished loading yet, and releases
 * native resources cleanly in [release].
 */
class SoundPoolSoundPlayer(
    context: Context,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SoundPlayer {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(ioDispatcher + SupervisorJob())
    private val released = AtomicBoolean(false)
    private val soundIds = ConcurrentHashMap<SoundEffect, Int>()
    private val loadedSampleIds = ConcurrentHashMap.newKeySet<Int>()

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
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
                SoundEffect.TOKEN_HOP to R.raw.token_hop,
                SoundEffect.CAPTURE to R.raw.capture,
                SoundEffect.BONUS_ROLL to R.raw.bonus_roll,
                SoundEffect.VICTORY to R.raw.victory,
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
        if (released.get()) return
        val sampleId = soundIds[effect] ?: return
        if (!loadedSampleIds.contains(sampleId)) return
        runCatching {
            soundPool.play(sampleId, 1f, 1f, 1, 0, 1f)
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
