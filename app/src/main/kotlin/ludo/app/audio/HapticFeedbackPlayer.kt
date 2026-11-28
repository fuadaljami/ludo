package ludo.app.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

interface HapticFeedbackPlayer {
    fun onDiceResult()
    fun onCapture()
}

object NoOpHapticFeedbackPlayer : HapticFeedbackPlayer {
    override fun onDiceResult() = Unit
    override fun onCapture() = Unit
}

/**
 * [HapticFeedbackPlayer] backed by Android's [Vibrator] / [VibratorManager] with safe
 * API 24-36 compatibility and silent no-op when hardware vibration is unavailable.
 */
class AndroidHapticFeedbackPlayer(
    context: Context,
) : HapticFeedbackPlayer {

    private val vibrator: Vibrator? = run {
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    override fun onDiceResult() {
        vibratePulse(durationMs = 18L, amplitude = 95, effectId = VibrationEffect.EFFECT_TICK)
    }

    override fun onCapture() {
        vibratePulse(durationMs = 38L, amplitude = 180, effectId = VibrationEffect.EFFECT_HEAVY_CLICK)
    }

    private fun vibratePulse(durationMs: Long, amplitude: Int, effectId: Int) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                    vib.vibrate(VibrationEffect.createPredefined(effectId))
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
                }
                else -> {
                    @Suppress("DEPRECATION")
                    vib.vibrate(durationMs)
                }
            }
        }
    }
}
