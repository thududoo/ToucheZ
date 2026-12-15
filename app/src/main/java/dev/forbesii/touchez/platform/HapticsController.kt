package dev.forbesii.touchez.platform

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class HapticsController(context: Context) {
    private val vibrator: Vibrator? = context
        .getSystemService(VibratorManager::class.java)
        ?.defaultVibrator
        ?.takeIf { it.hasVibrator() }

    var enabled: Boolean = true

    fun tapLight() {
        playPrimitiveOrFallback(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
            scale = 0.65f,
            fallbackEffectId = VibrationEffect.EFFECT_TICK
        )
    }

    fun peek() {
        playPrimitiveOrFallback(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
            scale = 0.85f,
            fallbackEffectId = VibrationEffect.EFFECT_CLICK
        )
    }

    fun pop() {
        if (!enabled) return
        val vib = vibrator ?: return
        if (vib.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_THUD,
                VibrationEffect.Composition.PRIMITIVE_CLICK
            )
        ) {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f, 18)
                .compose()
            vib.vibrate(effect)
        } else {
            vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
        }
    }

    fun forcePress() {
        playPrimitiveOrFallback(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_CLICK,
            scale = 1.0f,
            fallbackEffectId = VibrationEffect.EFFECT_HEAVY_CLICK
        )
    }

    fun calibrationReady() {
        playPrimitiveOrFallback(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
            scale = 0.9f,
            fallbackEffectId = VibrationEffect.EFFECT_DOUBLE_CLICK
        )
    }

    fun selectionTick() {
        playPrimitiveOrFallback(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
            scale = 0.45f,
            fallbackEffectId = VibrationEffect.EFFECT_TICK
        )
    }

    fun unsupportedReject() {
        if (!enabled) return
        val vib = vibrator ?: return
        if (vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)) {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.7f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f, 55)
                .compose()
            vib.vibrate(effect)
        } else {
            vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
        }
    }

    private fun playPrimitiveOrFallback(
        primitiveId: Int,
        scale: Float,
        fallbackEffectId: Int
    ) {
        if (!enabled) return
        val vib = vibrator ?: return
        if (vib.areAllPrimitivesSupported(primitiveId)) {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(primitiveId, scale)
                .compose()
            vib.vibrate(effect)
        } else {
            vib.vibrate(VibrationEffect.createPredefined(fallbackEffectId))
        }
    }
}
