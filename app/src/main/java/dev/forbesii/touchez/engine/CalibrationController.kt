package dev.forbesii.touchez.engine

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

enum class CalibrationTarget(val label: String, val u: Float, val v: Float) {
    UL("Top Left", 0.15f, 0.15f),
    UR("Top Right", 0.85f, 0.15f),
    LL("Bottom Left", 0.15f, 0.85f),
    LR("Bottom Right", 0.85f, 0.85f),
    CENTER("Center", 0.50f, 0.50f)
}

enum class CalibrationPhase {
    INTRO,
    CAPTURING_BASELINE,
    WAIT_FOR_PRESS,
    HOLDING,
    READY_TO_RELEASE,
    CAPTURING_RELEASE,
    COMPLETED
}

data class CalibrationResult(
    val baselineHpa: Double,
    val noiseStdHpa: Double = 0.03,
    val tauSec: Double,
    val spatialMap: SpatialMap,
    val transientAlphaMap: TransientAlphaMap,
    val perReleaseTaus: List<Double>,
    val perTargetHpa: Map<CalibrationTarget, List<Double>>,
    val perTargetHoldTaus: Map<CalibrationTarget, List<Double>>
) {
    /**
     * Derives device-specific engine thresholds from measured leak dynamics, spatial stiffness,
     * and resting barometer noise so hard-coded device constants are replaced after calibration.
     */
    fun applyTo(current: EngineConfig): EngineConfig {
        val noise = noiseStdHpa.coerceIn(0.015, 0.08)
        val squeezeRef = (spatialMap.sCenter * 0.78).coerceIn(1.5, 8.0)
        return current.copy(
            tauSec = tauSec,
            spatialMap = spatialMap,
            transientAlphaMap = transientAlphaMap,
            isCalibrated = true,
            deadzoneHpa = (noise * 2.5).coerceIn(0.04, 0.16),
            idlePressureThresholdHpa = (noise * 4.5).coerceIn(0.08, 0.25),
            idleSlopeThresholdHpaPerSec = (noise * 14.0).coerceIn(0.25, 0.85),
            idleWindowRangeHpa = (noise * 5.0).coerceIn(0.08, 0.30),
            touchQuietPressureHpa = (noise * 0.9).coerceIn(0.015, 0.045),
            touchResidualBleedTauSec = (tauSec * 0.45).coerceIn(0.12, 0.60),
            baselineGateHpa = (noise * 4.5).coerceIn(0.08, 0.28),
            baselineStillnessRangeHpa = (noise * 5.0).coerceIn(0.08, 0.30),
            baselineStillnessSlopeHpaPerSec = (noise * 5.0).coerceIn(0.10, 0.35),
            preTouchMaxRangeHpa = (noise * 5.5).coerceIn(0.09, 0.32),
            preTouchMaxSlopeHpaPerSec = (noise * 6.0).coerceIn(0.12, 0.40),
            squeezeRefHpa = squeezeRef,
            squeezePressureThresholdHpa = (squeezeRef * 0.10).coerceIn(0.18, 0.75),
            squeezeReleaseThresholdHpa = (squeezeRef * 0.045).coerceIn(0.08, 0.35),
            squeezeSlopeThresholdHpaPerSec = (squeezeRef * 0.35).coerceIn(0.60, 2.50)
        )
    }
}

data class CalibrationUiState(
    val phase: CalibrationPhase = CalibrationPhase.INTRO,
    val currentTarget: CalibrationTarget = CalibrationTarget.UL,
    val cycleIndex: Int = 0,
    val totalCycles: Int = 2,
    val stepIndex: Int = 0,
    val totalSteps: Int = 10,
    val progress01: Float = 0f,
    val liveDpHpa: Double = 0.0,
    val liveDpDtHpaPerSec: Double = 0.0,
    val peakDpHpa: Double = 0.0,
    val statusMessage: String = "Press start to calibrate your device",
    val result: CalibrationResult? = null,
    val justBecameReadyToRelease: Boolean = false
)

/**
 * State machine driving the 5-point (4 corners + center) auto-calibration routine.
 *
 * Per target:
 *  1. User presses and holds steady.
 *  2. 3-stage settle check transitions to READY_TO_RELEASE (screen turns green + haptic cue):
 *     - |dp| < max(calSettlePressureHpa, calSettleFraction * peakDp)
 *     - |dp/dt| < calSettleSlopeHpaPerSec sustained for calSettleSlopeDurationSec
 *     - holdElapsed >= calHoldTimeoutSec
 *  3. User lifts finger; CAPTURING_RELEASE records the clean exponential tail (F = 0) for
 *     calReleaseCaptureSec and extracts tau via the closed-form integral estimator:
 *     tau = integral_{t1}^{t2} y(u) du / (y(t1) - y(t2))
 *  4. Across all 5 * cycles recordings, median tau is used with the exact finite-window release
 *     formula to solve each target's spatial sensitivity S_i:
 *     x_held = (dp_up - dp_end) - (1 / tau) * integral_{t_up}^{t_end} dp(u) du
 */
class CalibrationController(
    private val targetsOrder: List<CalibrationTarget> = DEFAULT_TARGET_ORDER
) {
    private data class Sample(val t: Double, val dp: Double)
    private data class ReleaseMeasurement(
        val target: CalibrationTarget,
        val dpUp: Double,
        val dpEnd: Double,
        val totalArea: Double,
        val fittedTau: Double?,
        val fittedHoldTau: Double?
    )

    private var config: EngineConfig = EngineConfig()
    private var uiState: CalibrationUiState = CalibrationUiState()
    private var touchContact: TouchContact = TouchContact()

    private var baselineHpa: Double = 0.0
    private var baselineNoiseStdHpa: Double = 0.03
    private val baselineSamples = ArrayList<Double>()
    private var baselineStartSec: Double = Double.NaN

    private var lastSampleSec: Double = Double.NaN
    private var prevDp: Double = 0.0

    private var holdStartSec: Double = Double.NaN
    private var holdPeakDp: Double = 0.0
    private var lowSlopeElapsed: Double = 0.0
    private var lastHoldDp: Double = 0.0
    private val holdSamples = ArrayList<Sample>()
    private var currentHoldTau: Double? = null

    private var releaseStartSec: Double = Double.NaN
    private var dpAtRelease: Double = 0.0
    private val releaseSamples = ArrayList<Sample>()
    private val measurements = ArrayList<ReleaseMeasurement>()
    private val calHistory = PressureHistory(maxDurationSec = 1.0)

    val currentState: CalibrationUiState
        get() = uiState

    fun isActive(): Boolean =
        uiState.phase != CalibrationPhase.INTRO && uiState.phase != CalibrationPhase.COMPLETED

    fun start(engineConfig: EngineConfig) {
        config = engineConfig
        baselineHpa = 0.0
        baselineNoiseStdHpa = 0.03
        baselineSamples.clear()
        baselineStartSec = Double.NaN
        lastSampleSec = Double.NaN
        prevDp = 0.0
        holdStartSec = Double.NaN
        holdPeakDp = 0.0
        lowSlopeElapsed = 0.0
        lastHoldDp = 0.0
        holdSamples.clear()
        currentHoldTau = null
        releaseStartSec = Double.NaN
        dpAtRelease = 0.0
        releaseSamples.clear()
        measurements.clear()
        calHistory.clear()

        val cycles = engineConfig.calibrationCycles.coerceIn(1, 5)
        uiState = CalibrationUiState(
            phase = CalibrationPhase.CAPTURING_BASELINE,
            currentTarget = targetsOrder.first(),
            cycleIndex = 0,
            totalCycles = cycles,
            stepIndex = 0,
            totalSteps = targetsOrder.size * cycles,
            progress01 = 0f,
            statusMessage = "Keep hands off screen — measuring baseline..."
        )
    }

    fun cancel() {
        baselineSamples.clear()
        holdSamples.clear()
        releaseSamples.clear()
        measurements.clear()
        calHistory.clear()
        uiState = CalibrationUiState(phase = CalibrationPhase.INTRO)
    }

    fun onTouchEvent(contact: TouchContact): CalibrationUiState {
        touchContact = contact
        uiState = uiState.copy(justBecameReadyToRelease = false)

        when (uiState.phase) {
            CalibrationPhase.WAIT_FOR_PRESS -> {
                if (contact.activePointers > 0) {
                    if (isNearTarget(contact, uiState.currentTarget)) {
                        enterHolding(dp = prevDp, timestampSec = lastSampleSec)
                    } else {
                        uiState = uiState.copy(
                            statusMessage = "Press inside the ${uiState.currentTarget.label} circle"
                        )
                    }
                }
            }
            CalibrationPhase.HOLDING -> {
                if (contact.activePointers == 0) {
                    handlePrematureRelease()
                }
            }
            CalibrationPhase.READY_TO_RELEASE -> {
                if (contact.activePointers == 0) {
                    beginReleaseCapture(lastSampleSec, lastHoldDp)
                }
            }
            CalibrationPhase.CAPTURING_RELEASE -> {
                if (contact.activePointers > 0) {
                    // User touched during release tail measurement; redo this target cleanly
                    releaseSamples.clear()
                    uiState = uiState.copy(
                        phase = CalibrationPhase.WAIT_FOR_PRESS,
                        progress01 = 0f,
                        peakDpHpa = 0.0,
                        statusMessage = "Touched too early — press ${uiState.currentTarget.label} again"
                    )
                }
            }
            else -> Unit
        }
        return uiState
    }

    fun onPressureSample(timestampSec: Double, pressureHpa: Double): CalibrationUiState {
        uiState = uiState.copy(justBecameReadyToRelease = false)

        val phase = uiState.phase
        if (phase == CalibrationPhase.INTRO || phase == CalibrationPhase.COMPLETED) {
            return uiState
        }

        if (phase == CalibrationPhase.CAPTURING_BASELINE) {
            lastSampleSec = timestampSec
            if (touchContact.activePointers > 0) {
                baselineSamples.clear()
                baselineStartSec = Double.NaN
                uiState = uiState.copy(
                    progress01 = 0f,
                    statusMessage = "Release screen — measuring baseline..."
                )
                return uiState
            }
            if (baselineStartSec.isNaN()) {
                baselineStartSec = timestampSec
            }
            baselineSamples.add(pressureHpa)
            val elapsed = timestampSec - baselineStartSec
            val baselineCaptureSec = config.calBaselineCaptureSec.coerceIn(0.4, 3.0)
            val progress = (elapsed / baselineCaptureSec).toFloat().coerceIn(0f, 1f)
            if (elapsed >= baselineCaptureSec && baselineSamples.size >= 8) {
                baselineHpa = baselineSamples.average()
                val variance = baselineSamples.sumOf { (it - baselineHpa) * (it - baselineHpa) } / baselineSamples.size
                baselineNoiseStdHpa = sqrt(variance)
                baselineSamples.clear()
                prevDp = pressureHpa - baselineHpa
                uiState = uiState.copy(
                    phase = CalibrationPhase.WAIT_FOR_PRESS,
                    progress01 = 0f,
                    liveDpHpa = prevDp,
                    liveDpDtHpaPerSec = 0.0,
                    statusMessage = "Press and hold ${uiState.currentTarget.label}"
                )
            } else {
                uiState = uiState.copy(
                    progress01 = progress,
                    statusMessage = "Keep hands off screen — measuring baseline..."
                )
            }
            return uiState
        }

        val dt = if (lastSampleSec.isNaN()) 0.0 else timestampSec - lastSampleSec
        if (!lastSampleSec.isNaN() && dt <= 0.0) {
            return uiState
        }
        lastSampleSec = timestampSec

        val dp = pressureHpa - baselineHpa
        val rawDpDt = if (dt > 0.0 && dt <= 0.5) (dp - prevDp) / dt else 0.0
        prevDp = dp
        calHistory.add(timestampSec, dp)
        val dpDt = calHistory.statsOver(timestampSec, 0.50, minSamples = 6)?.robustSlope ?: rawDpDt

        when (uiState.phase) {
            CalibrationPhase.WAIT_FOR_PRESS -> {
                if (touchContact.activePointers > 0 && isNearTarget(touchContact, uiState.currentTarget)) {
                    enterHolding(dp, timestampSec)
                } else {
                    uiState = uiState.copy(liveDpHpa = dp, liveDpDtHpaPerSec = dpDt)
                }
            }

            CalibrationPhase.HOLDING -> {
                if (touchContact.activePointers == 0) {
                    handlePrematureRelease()
                    return uiState
                }
                if (holdStartSec.isNaN()) {
                    holdStartSec = timestampSec
                }
                val holdElapsed = timestampSec - holdStartSec
                holdPeakDp = max(holdPeakDp, dp)
                lastHoldDp = dp
                holdSamples.add(Sample(timestampSec, dp))

                val pastInitialRise = holdElapsed >= 0.20 || dp < holdPeakDp - 0.05
                if (pastInitialRise && abs(dpDt) < config.calSettleSlopeHpaPerSec) {
                    lowSlopeElapsed += dt
                } else {
                    lowSlopeElapsed = 0.0
                }

                val hasValidPeak = holdPeakDp >= config.calMinPeakHpa
                val minHoldMet = holdElapsed >= config.calHoldMinSec
                val levelSettled = abs(dp) < max(
                    config.calSettlePressureHpa,
                    config.calSettleFraction * holdPeakDp
                )
                val slopeSettled = lowSlopeElapsed >= config.calSettleSlopeDurationSec
                val timedOut = holdElapsed >= config.calHoldTimeoutSec

                if (minHoldMet && hasValidPeak && (levelSettled || slopeSettled || timedOut)) {
                    uiState = uiState.copy(
                        phase = CalibrationPhase.READY_TO_RELEASE,
                        progress01 = 1f,
                        liveDpHpa = dp,
                        liveDpDtHpaPerSec = dpDt,
                        peakDpHpa = holdPeakDp,
                        statusMessage = "Release finger now!",
                        justBecameReadyToRelease = true
                    )
                } else {
                    val progress = (holdElapsed / max(config.calHoldTimeoutSec, 0.5))
                        .toFloat()
                        .coerceIn(0f, 0.98f)
                    val msg = if (!hasValidPeak) {
                        "Press firmly on ${uiState.currentTarget.label} and hold..."
                    } else {
                        "Hold steady until screen turns green..."
                    }
                    uiState = uiState.copy(
                        progress01 = progress,
                        liveDpHpa = dp,
                        liveDpDtHpaPerSec = dpDt,
                        peakDpHpa = holdPeakDp,
                        statusMessage = msg
                    )
                }
            }

            CalibrationPhase.READY_TO_RELEASE -> {
                lastHoldDp = dp
                holdSamples.add(Sample(timestampSec, dp))
                if (touchContact.activePointers == 0) {
                    beginReleaseCapture(timestampSec, dp)
                } else {
                    uiState = uiState.copy(liveDpHpa = dp, liveDpDtHpaPerSec = dpDt)
                }
            }

            CalibrationPhase.CAPTURING_RELEASE -> {
                if (touchContact.activePointers > 0) {
                    releaseSamples.clear()
                    uiState = uiState.copy(
                        phase = CalibrationPhase.WAIT_FOR_PRESS,
                        progress01 = 0f,
                        peakDpHpa = 0.0,
                        liveDpHpa = dp,
                        liveDpDtHpaPerSec = dpDt,
                        statusMessage = "Touched too early — press ${uiState.currentTarget.label} again"
                    )
                    return uiState
                }
                if (releaseStartSec.isNaN()) {
                    releaseStartSec = timestampSec
                }
                releaseSamples.add(Sample(timestampSec, dp))
                val elapsed = timestampSec - releaseStartSec
                val progress = (elapsed / config.calReleaseCaptureSec).toFloat().coerceIn(0f, 1f)
                if (elapsed >= config.calReleaseCaptureSec) {
                    finalizeCurrentRelease()
                } else {
                    uiState = uiState.copy(
                        progress01 = progress,
                        liveDpHpa = dp,
                        liveDpDtHpaPerSec = dpDt,
                        statusMessage = "Hands off — measuring leak recovery..."
                    )
                }
            }

            CalibrationPhase.INTRO,
            CalibrationPhase.CAPTURING_BASELINE,
            CalibrationPhase.COMPLETED -> Unit
        }

        return uiState
    }

    private fun enterHolding(dp: Double, timestampSec: Double) {
        holdStartSec = timestampSec
        holdPeakDp = max(dp, 0.0)
        lowSlopeElapsed = 0.0
        lastHoldDp = dp
        holdSamples.clear()
        currentHoldTau = null
        if (!timestampSec.isNaN()) {
            holdSamples.add(Sample(timestampSec, dp))
        }
        uiState = uiState.copy(
            phase = CalibrationPhase.HOLDING,
            progress01 = 0f,
            liveDpHpa = dp,
            peakDpHpa = holdPeakDp,
            statusMessage = "Keep holding steady..."
        )
    }

    private fun handlePrematureRelease() {
        holdStartSec = Double.NaN
        holdPeakDp = 0.0
        lowSlopeElapsed = 0.0
        holdSamples.clear()
        currentHoldTau = null
        uiState = uiState.copy(
            phase = CalibrationPhase.WAIT_FOR_PRESS,
            progress01 = 0f,
            peakDpHpa = 0.0,
            statusMessage = "Released too soon — hold ${uiState.currentTarget.label} until green"
        )
    }

    private fun beginReleaseCapture(timestampSec: Double, dp: Double) {
        currentHoldTau = estimateHoldTau(holdSamples)
        holdSamples.clear()
        releaseStartSec = timestampSec
        dpAtRelease = dp
        releaseSamples.clear()
        if (!timestampSec.isNaN()) {
            releaseSamples.add(Sample(timestampSec, dp))
        }
        uiState = uiState.copy(
            phase = CalibrationPhase.CAPTURING_RELEASE,
            progress01 = 0f,
            statusMessage = "Hands off — measuring leak recovery..."
        )
    }

    private fun finalizeCurrentRelease() {
        val totalArea = trapezoidalArea(releaseSamples)
        val dpEnd = releaseSamples.lastOrNull()?.dp ?: 0.0
        val fittedTau = estimateReleaseTau(releaseSamples)

        measurements.add(
            ReleaseMeasurement(
                target = uiState.currentTarget,
                dpUp = dpAtRelease,
                dpEnd = dpEnd,
                totalArea = totalArea,
                fittedTau = fittedTau,
                fittedHoldTau = currentHoldTau
            )
        )
        currentHoldTau = null
        releaseSamples.clear()

        val nextStep = uiState.stepIndex + 1
        if (nextStep >= uiState.totalSteps) {
            val result = computeCalibrationResult()
            uiState = uiState.copy(
                phase = CalibrationPhase.COMPLETED,
                stepIndex = nextStep,
                progress01 = 1f,
                statusMessage = "Calibration complete!",
                result = result
            )
        } else {
            val nextCycle = nextStep / targetsOrder.size
            val nextTarget = targetsOrder[nextStep % targetsOrder.size]
            uiState = uiState.copy(
                phase = CalibrationPhase.WAIT_FOR_PRESS,
                currentTarget = nextTarget,
                cycleIndex = nextCycle,
                stepIndex = nextStep,
                progress01 = 0f,
                peakDpHpa = 0.0,
                statusMessage = "Press and hold ${nextTarget.label}"
            )
        }
    }

    private fun computeCalibrationResult(): CalibrationResult {
        val validTaus = measurements.mapNotNull { it.fittedTau }
        val tauSec = if (validTaus.isNotEmpty()) median(validTaus) else config.tauSec

        val perTarget = LinkedHashMap<CalibrationTarget, MutableList<Double>>()
        val perTargetHoldTaus = LinkedHashMap<CalibrationTarget, MutableList<Double>>()
        for (target in CalibrationTarget.entries) {
            perTarget[target] = ArrayList()
            perTargetHoldTaus[target] = ArrayList()
        }

        for (m in measurements) {
            val xHeld = (m.dpUp - m.dpEnd) - m.totalArea / tauSec
            if (xHeld > MIN_VALID_TARGET_HPA) {
                perTarget[m.target]?.add(xHeld)
            }
            m.fittedHoldTau?.let { perTargetHoldTaus[m.target]?.add(it) }
        }

        fun aggregateTarget(target: CalibrationTarget, fallback: Double): Double {
            val list = perTarget[target].orEmpty()
            return if (list.isEmpty()) fallback else list.average()
        }

        fun aggregateAlpha(target: CalibrationTarget, fallback: Double): Double {
            val holdList = perTargetHoldTaus[target].orEmpty()
            if (holdList.isEmpty()) return fallback
            val holdTau = holdList.average()
            return ((tauSec / holdTau) - 1.0).coerceIn(0.0, 2.0)
        }

        val fallback = config.spatialMap
        val spatialMap = SpatialMap(
            sUL = aggregateTarget(CalibrationTarget.UL, fallback.sUL),
            sUR = aggregateTarget(CalibrationTarget.UR, fallback.sUR),
            sLL = aggregateTarget(CalibrationTarget.LL, fallback.sLL),
            sLR = aggregateTarget(CalibrationTarget.LR, fallback.sLR),
            sCenter = aggregateTarget(CalibrationTarget.CENTER, fallback.sCenter),
            margin = fallback.margin,
            minSensitivityHpa = fallback.minSensitivityHpa
        )

        val fallbackAlpha = config.transientAlphaMap
        val transientAlphaMap = TransientAlphaMap(
            aUL = aggregateAlpha(CalibrationTarget.UL, fallbackAlpha.aUL),
            aUR = aggregateAlpha(CalibrationTarget.UR, fallbackAlpha.aUR),
            aLL = aggregateAlpha(CalibrationTarget.LL, fallbackAlpha.aLL),
            aLR = aggregateAlpha(CalibrationTarget.LR, fallbackAlpha.aLR),
            aCenter = aggregateAlpha(CalibrationTarget.CENTER, fallbackAlpha.aCenter),
            margin = fallbackAlpha.margin
        )

        return CalibrationResult(
            baselineHpa = baselineHpa,
            noiseStdHpa = baselineNoiseStdHpa,
            tauSec = tauSec,
            spatialMap = spatialMap,
            transientAlphaMap = transientAlphaMap,
            perReleaseTaus = validTaus,
            perTargetHpa = perTarget.mapValues { it.value.toList() },
            perTargetHoldTaus = perTargetHoldTaus.mapValues { it.value.toList() }
        )
    }

    private fun isNearTarget(contact: TouchContact, target: CalibrationTarget): Boolean {
        val dist = hypot((contact.u - target.u).toDouble(), (contact.v - target.v).toDouble())
        return dist <= TARGET_HIT_RADIUS_NORM
    }

    private fun estimateReleaseTau(samples: List<Sample>): Double? {
        if (samples.size < 8) return null
        val minIndex = samples.indices.minByOrNull { samples[it].dp } ?: return null
        val tPeakNeg = samples[minIndex].t
        val tailStart = samples.indexOfFirst { it.t >= tPeakNeg + TAIL_OFFSET_AFTER_TROUGH_SEC }
        if (tailStart < 0 || samples.size - tailStart < 6) return null

        val tail = samples.subList(tailStart, samples.size).map { Sample(it.t, -it.dp) }
        return estimatePositiveDecayTau(tail)
    }

    private fun estimateHoldTau(samples: List<Sample>): Double? {
        if (samples.size < 8) return null
        val maxIndex = samples.indices.maxByOrNull { samples[it].dp } ?: return null
        val tPeak = samples[maxIndex].t
        val tailStart = samples.indexOfFirst { it.t >= tPeak + TAIL_OFFSET_AFTER_TROUGH_SEC }
        if (tailStart < 0 || samples.size - tailStart < 6) return null

        val tEndTrimmed = samples.last().t - HOLD_END_TRIM_SEC
        val endIdx = samples.indexOfLast { it.t <= tEndTrimmed }
        val tailEnd = if (endIdx >= tailStart + 5) endIdx + 1 else samples.size
        val tail = samples.subList(tailStart, tailEnd)
        return estimatePositiveDecayTau(tail)
    }

    private fun estimatePositiveDecayTau(tail: List<Sample>): Double? {
        if (tail.size < 6) return null
        val y1 = tail.take(3).map { it.dp }.average()
        val y2 = tail.takeLast(3).map { it.dp }.average()
        val denom = y1 - y2
        if (denom <= MIN_TAIL_DROP_HPA) return null

        val midArea = trapezoidalArea(tail.subList(1, tail.size - 1))
        if (midArea <= 0.0) return null

        val tauHat = midArea / denom
        return if (tauHat in MIN_VALID_TAU_SEC..MAX_VALID_TAU_SEC) tauHat else null
    }

    private fun trapezoidalArea(samples: List<Sample>): Double {
        if (samples.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until samples.size) {
            val dt = samples[i].t - samples[i - 1].t
            if (dt > 0.0) {
                sum += 0.5 * (samples[i].dp + samples[i - 1].dp) * dt
            }
        }
        return sum
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            0.5 * (sorted[mid - 1] + sorted[mid])
        }
    }

    companion object {
        val DEFAULT_TARGET_ORDER = listOf(
            CalibrationTarget.UL,
            CalibrationTarget.UR,
            CalibrationTarget.LR,
            CalibrationTarget.LL,
            CalibrationTarget.CENTER
        )

        private const val TARGET_HIT_RADIUS_NORM = 0.28
        private const val TAIL_OFFSET_AFTER_TROUGH_SEC = 0.05
        private const val HOLD_END_TRIM_SEC = 0.10
        private const val MIN_TAIL_DROP_HPA = 0.20
        private const val MIN_VALID_TAU_SEC = 0.08
        private const val MAX_VALID_TAU_SEC = 4.0
        private const val MIN_VALID_TARGET_HPA = 0.20
    }
}
