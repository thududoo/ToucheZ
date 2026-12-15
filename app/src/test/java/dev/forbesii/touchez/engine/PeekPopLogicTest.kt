package dev.forbesii.touchez.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeekPopLogicTest {
    private val thresholds = PeekPopThresholds(
        peekStartForce = 45,
        peekFullForce = 100,
        popThresholdForce = 180
    )

    @Test
    fun lowerBandScalesContinuouslyUntilPeekFullForce() {
        var state = PeekPopState()

        // Below peekStartForce stays IDLE
        state = stepPeekPop(state, isFingerDown = true, force255 = 30, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.IDLE, state.stage)
        assertEquals(0f, state.emergeProgress, 1e-6f)

        // At 45 -> EMERGING 0.0
        state = stepPeekPop(state, isFingerDown = true, force255 = 45, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.EMERGING, state.stage)
        assertEquals(0f, state.emergeProgress, 1e-6f)
        assertEquals(PeekPopHaptic.NONE, state.hapticToFire)

        // Halfway between 45 and 100 (~72) -> EMERGING ~0.5
        state = stepPeekPop(state, isFingerDown = true, force255 = 72, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.EMERGING, state.stage)
        assertTrue(state.emergeProgress in 0.45f..0.55f)
    }

    @Test
    fun middleBandLocksAtFullSizeEvenIfForceDipsSlightly() {
        var state = PeekPopState()
        state = stepPeekPop(state, isFingerDown = true, force255 = 70, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.EMERGING, state.stage)

        // Cross peekFullForce (100) -> PEEK_LOCKED + PEEK_LOCK haptic
        state = stepPeekPop(state, isFingerDown = true, force255 = 105, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)
        assertEquals(1f, state.emergeProgress, 1e-6f)
        assertEquals(PeekPopHaptic.PEEK_LOCK, state.hapticToFire)

        // Force fluctuates slightly lower (85) or higher (160) while locked -> stays rock-steady at full size 1.0
        state = stepPeekPop(state, isFingerDown = true, force255 = 85, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)
        assertEquals(1f, state.emergeProgress, 1e-6f)
        assertEquals(PeekPopHaptic.NONE, state.hapticToFire)

        state = stepPeekPop(state, isFingerDown = true, force255 = 160, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)
        assertEquals(1f, state.emergeProgress, 1e-6f)
        assertTrue(state.popTension > 0.7f)
    }

    @Test
    fun swipeUpInMiddleBandOpensActionsAndBlocksAccidentalPop() {
        var state = PeekPopState()
        state = stepPeekPop(state, isFingerDown = true, force255 = 120, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)

        // Actively swiping up (swipeFrac >= 0.35) protects against accidental Pop even if force spikes
        state = stepPeekPop(state, isFingerDown = true, force255 = 190, swipeUpPx = 55f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)

        // Crossing swipeThresholdPx opens PEEK_ACTIONS with ACTIONS_OPEN haptic
        state = stepPeekPop(state, isFingerDown = true, force255 = 115, swipeUpPx = 110f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_ACTIONS, state.stage)
        assertEquals(PeekPopHaptic.ACTIONS_OPEN, state.hapticToFire)

        // Lifting finger keeps PEEK_ACTIONS open for tapping
        state = stepPeekPop(state, isFingerDown = false, force255 = 0, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_ACTIONS, state.stage)
        assertEquals(PeekPopHaptic.NONE, state.hapticToFire)
    }

    @Test
    fun liftDuringPeekDismissesAndDeepPressPopsAndStaysOpen() {
        // Lift during PEEK_LOCKED -> IDLE + DISMISS
        var state = stepPeekPop(PeekPopState(), isFingerDown = true, force255 = 120, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)
        state = stepPeekPop(state, isFingerDown = false, force255 = 0, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.IDLE, state.stage)
        assertEquals(PeekPopHaptic.DISMISS, state.hapticToFire)

        // Deep press past popThresholdForce -> POPPED + POP haptic, stays open after lift
        state = stepPeekPop(PeekPopState(), isFingerDown = true, force255 = 125, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        state = stepPeekPop(state, isFingerDown = true, force255 = 185, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.POPPED, state.stage)
        assertEquals(PeekPopHaptic.POP, state.hapticToFire)

        state = stepPeekPop(state, isFingerDown = false, force255 = 0, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.POPPED, state.stage)
        assertEquals(PeekPopHaptic.NONE, state.hapticToFire)
    }

    @Test
    fun emergingRelaxToIdleWhileHeldPreservesFlagAndAllowsRePeek() {
        var state = stepPeekPop(
            PeekPopState(),
            isFingerDown = true,
            force255 = 60,
            swipeUpPx = 0f,
            swipeThresholdPx = 100f,
            thresholds = thresholds
        )
        assertEquals(PeekPopStage.EMERGING, state.stage)
        assertTrue(state.hasEnteredPeek)

        // Ease force back to resting without lifting finger -> returns to IDLE, retains hasEnteredPeek
        state = stepPeekPop(
            state,
            isFingerDown = true,
            force255 = 20,
            swipeUpPx = 0f,
            swipeThresholdPx = 100f,
            thresholds = thresholds
        )
        assertEquals(PeekPopStage.IDLE, state.stage)
        assertTrue(state.hasEnteredPeek)

        // Pressing firmly again without lifting re-enters EMERGING and then PEEK_LOCKED
        state = stepPeekPop(
            state,
            isFingerDown = true,
            force255 = 70,
            swipeUpPx = 0f,
            swipeThresholdPx = 100f,
            thresholds = thresholds
        )
        assertEquals(PeekPopStage.EMERGING, state.stage)
        assertTrue(state.hasEnteredPeek)

        state = stepPeekPop(
            state,
            isFingerDown = true,
            force255 = 110,
            swipeUpPx = 0f,
            swipeThresholdPx = 100f,
            thresholds = thresholds
        )
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)
        assertEquals(PeekPopHaptic.PEEK_LOCK, state.hapticToFire)
        assertTrue(state.hasEnteredPeek)
    }

    @Test
    fun liftFromIdleAfterEmergingNeverResetsFlagMidGesture() {
        var state = stepPeekPop(
            PeekPopState(),
            isFingerDown = true,
            force255 = 65,
            swipeUpPx = 0f,
            swipeThresholdPx = 100f,
            thresholds = thresholds
        )
        state = stepPeekPop(
            state,
            isFingerDown = true,
            force255 = 15,
            swipeUpPx = 0f,
            swipeThresholdPx = 100f,
            thresholds = thresholds
        )
        assertEquals(PeekPopStage.IDLE, state.stage)
        assertTrue(state.hasEnteredPeek)

        state = stepPeekPop(
            state,
            isFingerDown = false,
            force255 = 0,
            swipeUpPx = 0f,
            swipeThresholdPx = 100f,
            thresholds = thresholds
        )
        assertEquals(PeekPopStage.IDLE, state.stage)
        assertTrue(state.hasEnteredPeek)
    }

    @Test
    fun peekLockedRelaxBelowScaleArmsMidForceRepressPop() {
        var state = stepPeekPop(
            PeekPopState(),
            isFingerDown = true,
            force255 = 110,
            swipeUpPx = 0f,
            swipeThresholdPx = 100f,
            thresholds = thresholds
        )
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)
        assertFalse(state.repressPopArmed)

        // Dip to 85 (still above peekStartForce=45) -> does not arm mid-force repress
        state = stepPeekPop(state, isFingerDown = true, force255 = 85, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertFalse(state.repressPopArmed)

        // Rise to 150 (below popThresholdForce=180) -> stays PEEK_LOCKED
        state = stepPeekPop(state, isFingerDown = true, force255 = 150, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)

        // Drop to <= peekStartForce (45) -> stays PEEK_LOCKED and arms repressPopArmed
        state = stepPeekPop(state, isFingerDown = true, force255 = 45, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)
        assertTrue(state.repressPopArmed)

        // Rise into dead zone (75, between peekStart=45 and peekFull=100) -> does NOT pop yet
        state = stepPeekPop(state, isFingerDown = true, force255 = 75, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)
        assertTrue(state.repressPopArmed)

        // Cross peekFullForce (100) -> commits to POPPED
        state = stepPeekPop(state, isFingerDown = true, force255 = 100, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.POPPED, state.stage)
        assertEquals(PeekPopHaptic.POP, state.hapticToFire)
    }

    @Test
    fun activeSwipeUpDoesNotArmRepressPop() {
        var state = stepPeekPop(
            PeekPopState(),
            isFingerDown = true,
            force255 = 115,
            swipeUpPx = 0f,
            swipeThresholdPx = 100f,
            thresholds = thresholds
        )
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)

        state = stepPeekPop(state, isFingerDown = true, force255 = 20, swipeUpPx = 50f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)
        assertFalse(state.repressPopArmed)
    }

    @Test
    fun swipeUpToActionsIsReversibleWhenSwipingBackDownWithoutLifting() {
        var state = stepPeekPop(
            PeekPopState(),
            isFingerDown = true,
            force255 = 120,
            swipeUpPx = 0f,
            swipeThresholdPx = 100f,
            thresholds = thresholds
        )
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)

        state = stepPeekPop(state, isFingerDown = true, force255 = 115, swipeUpPx = 110f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_ACTIONS, state.stage)
        assertEquals(PeekPopHaptic.ACTIONS_OPEN, state.hapticToFire)

        // Slight downward wiggle above 55% stays in PEEK_ACTIONS
        state = stepPeekPop(state, isFingerDown = true, force255 = 110, swipeUpPx = 70f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_ACTIONS, state.stage)

        // Swiping back down to <= 55% reverses into PEEK_LOCKED without arming mid-force pop
        state = stepPeekPop(state, isFingerDown = true, force255 = 110, swipeUpPx = 30f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_LOCKED, state.stage)
        assertEquals(PeekPopHaptic.DISMISS, state.hapticToFire)
        assertFalse(state.repressPopArmed)

        // Can swipe back up again and lift to pin
        state = stepPeekPop(state, isFingerDown = true, force255 = 115, swipeUpPx = 110f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_ACTIONS, state.stage)

        state = stepPeekPop(state, isFingerDown = false, force255 = 0, swipeUpPx = 0f, swipeThresholdPx = 100f, thresholds = thresholds)
        assertEquals(PeekPopStage.PEEK_ACTIONS, state.stage)
    }
}
