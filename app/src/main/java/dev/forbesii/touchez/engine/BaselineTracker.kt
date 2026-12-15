package dev.forbesii.touchez.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

enum class BaselineMode(val label: String, val shortLabel: String) {
    STATIC("Static", "Static"),
    GATED_MOVING_AVG("Moving Avg", "Avg"),
    PRE_TOUCH_500MS("Pre-Touch 500ms", "Pre-500"),
    HYBRID("Hybrid", "Hybrid")
}

data class PreTouchSnapResult(
    val accepted: Boolean,
    val deltaBaselineHpa: Double = 0.0,
    val status: String = ""
)

/**
 * Tracks ambient atmospheric pressure baseline P_atm.
 *
 * Implementations MUST only mutate the baseline during confirmed [EngineState.IDLE] windows,
 * stillness re-locks, or quiet-validated pre-touch snapshots so active holds and release tails
 * never bias P_atm.
 */
interface BaselineTracker {
    val mode: BaselineMode
    val baselineHpa: Double
    val isInitialized: Boolean

    fun reset(initialHpa: Double)

    fun clear()

    /**
     * Called exclusively while [ForceEngine] is in [EngineState.IDLE].
     * Returns deltaB = newBaseline - oldBaseline so the caller can keep the integrator continuous.
     */
    fun updateIdle(pressureHpa: Double, dtSec: Double, config: EngineConfig): Double

    /**
     * Recovers from large ambient step changes (e.g., stairs, doors) if pressure stays flat
     * long enough while untouched. Returns deltaB if re-locked, else 0.0.
     */
    fun tryStillnessRelock(
        history: PressureHistory,
        nowSec: Double,
        currentPressureHpa: Double,
        config: EngineConfig
    ): Double

    /**
     * Called on 0 -> >0 touch-down transition to optionally snap baseline from pre-touch history.
     */
    fun onTouchDown(
        history: PressureHistory,
        nowSec: Double,
        touchUpElapsedSec: Double,
        config: EngineConfig
    ): PreTouchSnapResult
}

fun createBaselineTracker(mode: BaselineMode): BaselineTracker = when (mode) {
    BaselineMode.STATIC -> StaticBaselineTracker()
    BaselineMode.GATED_MOVING_AVG -> GatedMovingAverageBaselineTracker()
    BaselineMode.PRE_TOUCH_500MS -> PreTouchBaselineTracker()
    BaselineMode.HYBRID -> HybridBaselineTracker()
}

abstract class BaseBaselineTracker : BaselineTracker {
    final override var baselineHpa: Double = 0.0
        protected set

    final override var isInitialized: Boolean = false
        protected set

    override fun reset(initialHpa: Double) {
        baselineHpa = initialHpa
        isInitialized = true
    }

    override fun clear() {
        baselineHpa = 0.0
        isInitialized = false
    }

    protected fun applyGatedEma(pressureHpa: Double, dtSec: Double, config: EngineConfig): Double {
        if (!isInitialized || abs(pressureHpa - baselineHpa) > config.baselineGateHpa) {
            return 0.0
        }
        val alpha = 1.0 - exp(-dtSec / max(config.baselineEmaTauSec, 0.25))
        val old = baselineHpa
        baselineHpa += alpha * (pressureHpa - baselineHpa)
        return baselineHpa - old
    }

    protected fun applyStillnessRelock(
        history: PressureHistory,
        nowSec: Double,
        currentPressureHpa: Double,
        config: EngineConfig
    ): Double {
        if (!isInitialized || abs(currentPressureHpa - baselineHpa) < config.baselineGateHpa) {
            return 0.0
        }
        val stats = history.statsOver(nowSec, config.baselineStillnessRelockSec, minSamples = 8)
            ?: return 0.0
        if (stats.range < config.baselineStillnessRangeHpa &&
            abs(stats.robustSlope) < config.baselineStillnessSlopeHpaPerSec
        ) {
            val old = baselineHpa
            baselineHpa = stats.mean
            return baselineHpa - old
        }
        return 0.0
    }

    protected fun applyPreTouchSnap(
        history: PressureHistory,
        nowSec: Double,
        touchUpElapsedSec: Double,
        config: EngineConfig
    ): PreTouchSnapResult {
        if (!isInitialized) {
            return PreTouchSnapResult(false, 0.0, "Not ready")
        }
        if (touchUpElapsedSec < config.preTouchQuietGapSec) {
            return PreTouchSnapResult(false, 0.0, "Skipped: rapid tap")
        }
        val guardSec = config.preTouchGuardMs / 1000.0
        val winSec = config.preTouchWindowMs / 1000.0
        val stats = history.statsOver(nowSec - guardSec, winSec, minSamples = 5)
            ?: return PreTouchSnapResult(false, 0.0, "Skipped: short history")

        if (stats.range < config.preTouchMaxRangeHpa &&
            abs(stats.robustSlope) < config.preTouchMaxSlopeHpaPerSec
        ) {
            val old = baselineHpa
            baselineHpa = stats.mean
            return PreTouchSnapResult(
                accepted = true,
                deltaBaselineHpa = baselineHpa - old,
                status = "Snapped (${config.preTouchWindowMs}ms)"
            )
        }
        return PreTouchSnapResult(false, 0.0, "Skipped: recovering")
    }
}

class StaticBaselineTracker : BaseBaselineTracker() {
    override val mode: BaselineMode = BaselineMode.STATIC

    override fun updateIdle(pressureHpa: Double, dtSec: Double, config: EngineConfig): Double = 0.0

    override fun tryStillnessRelock(
        history: PressureHistory,
        nowSec: Double,
        currentPressureHpa: Double,
        config: EngineConfig
    ): Double = 0.0

    override fun onTouchDown(
        history: PressureHistory,
        nowSec: Double,
        touchUpElapsedSec: Double,
        config: EngineConfig
    ): PreTouchSnapResult = PreTouchSnapResult(false, 0.0, "Static")
}

class GatedMovingAverageBaselineTracker : BaseBaselineTracker() {
    override val mode: BaselineMode = BaselineMode.GATED_MOVING_AVG

    override fun updateIdle(pressureHpa: Double, dtSec: Double, config: EngineConfig): Double =
        applyGatedEma(pressureHpa, dtSec, config)

    override fun tryStillnessRelock(
        history: PressureHistory,
        nowSec: Double,
        currentPressureHpa: Double,
        config: EngineConfig
    ): Double = applyStillnessRelock(history, nowSec, currentPressureHpa, config)

    override fun onTouchDown(
        history: PressureHistory,
        nowSec: Double,
        touchUpElapsedSec: Double,
        config: EngineConfig
    ): PreTouchSnapResult = PreTouchSnapResult(false, 0.0, "Moving Avg")
}

class PreTouchBaselineTracker : BaseBaselineTracker() {
    override val mode: BaselineMode = BaselineMode.PRE_TOUCH_500MS

    override fun updateIdle(pressureHpa: Double, dtSec: Double, config: EngineConfig): Double = 0.0

    override fun tryStillnessRelock(
        history: PressureHistory,
        nowSec: Double,
        currentPressureHpa: Double,
        config: EngineConfig
    ): Double = 0.0

    override fun onTouchDown(
        history: PressureHistory,
        nowSec: Double,
        touchUpElapsedSec: Double,
        config: EngineConfig
    ): PreTouchSnapResult = applyPreTouchSnap(history, nowSec, touchUpElapsedSec, config)
}

class HybridBaselineTracker : BaseBaselineTracker() {
    override val mode: BaselineMode = BaselineMode.HYBRID

    override fun updateIdle(pressureHpa: Double, dtSec: Double, config: EngineConfig): Double =
        applyGatedEma(pressureHpa, dtSec, config)

    override fun tryStillnessRelock(
        history: PressureHistory,
        nowSec: Double,
        currentPressureHpa: Double,
        config: EngineConfig
    ): Double = applyStillnessRelock(history, nowSec, currentPressureHpa, config)

    override fun onTouchDown(
        history: PressureHistory,
        nowSec: Double,
        touchUpElapsedSec: Double,
        config: EngineConfig
    ): PreTouchSnapResult = applyPreTouchSnap(history, nowSec, touchUpElapsedSec, config)
}
