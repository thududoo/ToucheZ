package dev.forbesii.touchez.engine

import kotlin.math.max

enum class PeekPopStage {
    IDLE,
    EMERGING,
    PEEK_LOCKED,
    PEEK_ACTIONS,
    POPPED
}

enum class PeekPopHaptic {
    NONE,
    PEEK_LOCK,
    ACTIONS_OPEN,
    POP,
    DISMISS
}

data class PeekPopThresholds(
    val peekStartForce: Int = 45,
    val peekFullForce: Int = 100,
    val popThresholdForce: Int = 180
)

data class PeekPopState(
    val stage: PeekPopStage = PeekPopStage.IDLE,
    val emergeProgress: Float = 0f,
    val popTension: Float = 0f,
    val swipeUpFraction: Float = 0f,
    val hapticToFire: PeekPopHaptic = PeekPopHaptic.NONE,
    val hasEnteredPeek: Boolean = false,
    val repressPopArmed: Boolean = false
)

/**
 * Pure 3-stage ToucheZ Peek & Pop state transition step:
 *  - Stage 1 (EMERGING): [peekStartForce, peekFullForce) — preview scales continuously with force.
 *  - Stage 2 (PEEK_LOCKED): [peekFullForce, popThresholdForce) — preview locks at full Peek size,
 *    allowing the user to hold steady and swipe up to reveal Quick Actions (PEEK_ACTIONS),
 *    or ease down to peekStartForce and press back past peekFullForce to Pop.
 *  - Stage 3 (POPPED): >= popThresholdForce — commits to the full view (unless already swiping up).
 */
fun stepPeekPop(
    current: PeekPopState,
    isFingerDown: Boolean,
    force255: Int,
    swipeUpPx: Float,
    swipeThresholdPx: Float,
    thresholds: PeekPopThresholds
): PeekPopState {
    if (current.stage == PeekPopStage.POPPED) {
        return current.copy(hapticToFire = PeekPopHaptic.NONE)
    }

    if (current.stage == PeekPopStage.PEEK_ACTIONS) {
        if (!isFingerDown) {
            return current.copy(hapticToFire = PeekPopHaptic.NONE)
        }
        val safeSwipeThreshold = max(1f, swipeThresholdPx)
        val reverseThreshold = safeSwipeThreshold * ACTIONS_REVERSE_FRACTION
        return if (swipeUpPx <= reverseThreshold) {
            val start = thresholds.peekStartForce
            val full = max(start + 1, thresholds.peekFullForce)
            val pop = max(full + 1, thresholds.popThresholdForce)
            PeekPopState(
                stage = PeekPopStage.PEEK_LOCKED,
                emergeProgress = 1f,
                popTension = ((force255 - full).toFloat() / (pop - full)).coerceIn(0f, 1f),
                swipeUpFraction = (swipeUpPx / safeSwipeThreshold).coerceIn(0f, 1f),
                hapticToFire = PeekPopHaptic.DISMISS,
                hasEnteredPeek = true,
                repressPopArmed = false
            )
        } else {
            current.copy(
                swipeUpFraction = 1f,
                hapticToFire = PeekPopHaptic.NONE,
                repressPopArmed = false
            )
        }
    }

    if (!isFingerDown) {
        return PeekPopState(
            stage = PeekPopStage.IDLE,
            emergeProgress = 0f,
            popTension = 0f,
            swipeUpFraction = 0f,
            hapticToFire = if (current.stage == PeekPopStage.PEEK_LOCKED) {
                PeekPopHaptic.DISMISS
            } else {
                PeekPopHaptic.NONE
            },
            hasEnteredPeek = current.hasEnteredPeek,
            repressPopArmed = false
        )
    }

    val start = thresholds.peekStartForce
    val full = max(start + 1, thresholds.peekFullForce)
    val pop = max(full + 1, thresholds.popThresholdForce)

    return when (current.stage) {
        PeekPopStage.IDLE -> {
            when {
                force255 >= full -> PeekPopState(
                    stage = PeekPopStage.PEEK_LOCKED,
                    emergeProgress = 1f,
                    popTension = ((force255 - full).toFloat() / (pop - full)).coerceIn(0f, 1f),
                    swipeUpFraction = 0f,
                    hapticToFire = PeekPopHaptic.PEEK_LOCK,
                    hasEnteredPeek = true
                )
                force255 >= start -> PeekPopState(
                    stage = PeekPopStage.EMERGING,
                    emergeProgress = ((force255 - start).toFloat() / (full - start)).coerceIn(0f, 1f),
                    popTension = 0f,
                    swipeUpFraction = 0f,
                    hapticToFire = PeekPopHaptic.NONE,
                    hasEnteredPeek = true
                )
                else -> current.copy(hapticToFire = PeekPopHaptic.NONE)
            }
        }

        PeekPopStage.EMERGING -> {
            when {
                force255 >= full -> PeekPopState(
                    stage = PeekPopStage.PEEK_LOCKED,
                    emergeProgress = 1f,
                    popTension = ((force255 - full).toFloat() / (pop - full)).coerceIn(0f, 1f),
                    swipeUpFraction = 0f,
                    hapticToFire = PeekPopHaptic.PEEK_LOCK,
                    hasEnteredPeek = true
                )
                force255 < start - HYSTERESIS_FORCE -> PeekPopState(
                    stage = PeekPopStage.IDLE,
                    emergeProgress = 0f,
                    popTension = 0f,
                    swipeUpFraction = 0f,
                    hapticToFire = PeekPopHaptic.NONE,
                    hasEnteredPeek = true
                )
                else -> PeekPopState(
                    stage = PeekPopStage.EMERGING,
                    emergeProgress = ((force255 - start).toFloat() / (full - start)).coerceIn(0f, 1f),
                    popTension = 0f,
                    swipeUpFraction = 0f,
                    hapticToFire = PeekPopHaptic.NONE,
                    hasEnteredPeek = true
                )
            }
        }

        PeekPopStage.PEEK_LOCKED -> {
            val safeSwipeThreshold = max(1f, swipeThresholdPx)
            val swipeFrac = (swipeUpPx / safeSwipeThreshold).coerceIn(0f, 1f)
            val canPop = swipeFrac < POP_BLOCK_SWIPE_FRACTION
            val shouldPop = canPop && (
                (current.repressPopArmed && force255 >= full) ||
                    (!current.repressPopArmed && force255 >= pop)
                )
            when {
                swipeUpPx >= safeSwipeThreshold -> PeekPopState(
                    stage = PeekPopStage.PEEK_ACTIONS,
                    emergeProgress = 1f,
                    popTension = 0f,
                    swipeUpFraction = 1f,
                    hapticToFire = PeekPopHaptic.ACTIONS_OPEN,
                    hasEnteredPeek = true,
                    repressPopArmed = false
                )
                shouldPop -> PeekPopState(
                    stage = PeekPopStage.POPPED,
                    emergeProgress = 1f,
                    popTension = 1f,
                    swipeUpFraction = 0f,
                    hapticToFire = PeekPopHaptic.POP,
                    hasEnteredPeek = true,
                    repressPopArmed = false
                )
                else -> {
                    val nextArmed = current.repressPopArmed || (canPop && force255 <= start)
                    val tension = if (nextArmed) {
                        ((force255 - start).toFloat() / (full - start)).coerceIn(0f, 1f)
                    } else {
                        ((force255 - full).toFloat() / (pop - full)).coerceIn(0f, 1f)
                    }
                    PeekPopState(
                        stage = PeekPopStage.PEEK_LOCKED,
                        emergeProgress = 1f,
                        popTension = tension,
                        swipeUpFraction = swipeFrac,
                        hapticToFire = PeekPopHaptic.NONE,
                        hasEnteredPeek = true,
                        repressPopArmed = nextArmed
                    )
                }
            }
        }

        PeekPopStage.PEEK_ACTIONS, PeekPopStage.POPPED ->
            current.copy(hapticToFire = PeekPopHaptic.NONE)
    }
}

private const val HYSTERESIS_FORCE = 8
private const val POP_BLOCK_SWIPE_FRACTION = 0.35f
private const val ACTIONS_REVERSE_FRACTION = 0.55f
