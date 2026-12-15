package dev.forbesii.touchez.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Real-time 2-pole leaky pneumatic cavity force estimator.
 *
 * Stage 1 (external leak compensation):
 *   y(t) = p(t) + (1 / tau_L) * integral(p(u) du)
 *
 * Stage 2 (lead-lag transient de-overshoot for internal chamber equalization / adiabatic cooling):
 *   x(t) = (y(t) + alpha(u, v) * y_lp(t)) / (1 + alpha(u, v))
 *   where tau_L * dy_lp/dt + y_lp = y(t)
 *
 * Uses windowed robust slopes (via [PressureHistory]) for IDLE detection, bezel squeeze triggers,
 * and self-adjusting baseline modes ([BaselineMode]).
 */
class ForceEngine(
    initialConfig: EngineConfig = EngineConfig(),
    initialTracker: BaselineTracker? = null
) {
    var config: EngineConfig = initialConfig
        private set

    private var baselineTracker: BaselineTracker =
        initialTracker ?: createBaselineTracker(initialConfig.baselineMode)

    private val history = PressureHistory(maxDurationSec = HISTORY_HORIZON_SEC)

    private var state: EngineState = EngineState.IDLE
    private var touchContact: TouchContact = TouchContact()

    private var lastTimestampSec: Double = Double.NaN
    private var prevDp: Double = 0.0
    private var integrator: Double = 0.0
    private var prevYRaw: Double = 0.0
    private var yLowPass: Double = 0.0
    private var syncYLowPassOnNextSample: Boolean = false
    private var touchUpElapsedSec: Double = INITIAL_TOUCH_UP_ELAPSED_SEC

    private var pendingPreTouchSnap: Boolean = false
    private var preTouchGapSec: Double = INITIAL_TOUCH_UP_ELAPSED_SEC
    private var lastPreTouchSnapStatus: String = initialConfig.baselineMode.label

    private var idleElapsed: Double = 0.0
    private var squeezeElapsed: Double = 0.0
    private var smoothedForce: Double = 0.0
    private var smoothedSampleRateHz: Double = 0.0
    private var touchQuietElapsed: Double = 0.0
    private var touchPeakX: Double = 0.0
    private var sawReleasePulse: Boolean = false
    private var releaseSettledElapsed: Double = 0.0

    private val startupSamples = ArrayList<Double>(STARTUP_SAMPLE_COUNT)
    private var startupStartSec: Double = Double.NaN

    fun updateConfig(newConfig: EngineConfig) {
        config = newConfig
        if (newConfig.baselineMode != baselineTracker.mode) {
            val wasInit = baselineTracker.isInitialized
            val prevBase = baselineTracker.baselineHpa
            baselineTracker = createBaselineTracker(newConfig.baselineMode)
            if (wasInit) {
                baselineTracker.reset(prevBase)
            }
            lastPreTouchSnapStatus = newConfig.baselineMode.label
        }
    }

    fun updateTouch(contact: TouchContact) {
        val wasTouching = touchContact.activePointers > 0
        val isTouching = contact.activePointers > 0
        touchContact = contact

        if (!wasTouching && isTouching) {
            syncYLowPassOnNextSample = true
            pendingPreTouchSnap = true
            preTouchGapSec = touchUpElapsedSec
            touchQuietElapsed = 0.0
            touchPeakX = 0.0
            sawReleasePulse = false
            releaseSettledElapsed = 0.0
        } else if (wasTouching && !isTouching) {
            touchUpElapsedSec = 0.0
            pendingPreTouchSnap = false
            touchQuietElapsed = 0.0
            touchPeakX = 0.0
            sawReleasePulse = false
            releaseSettledElapsed = 0.0
        }

        if (isTouching) {
            state = EngineState.TOUCH_ACTIVE
            idleElapsed = 0.0
            squeezeElapsed = 0.0
            touchUpElapsedSec = 0.0
        } else if (state == EngineState.TOUCH_ACTIVE) {
            state = EngineState.RECOVERING
            idleElapsed = 0.0
        }
    }

    fun requestRezeroBaseline() {
        baselineTracker.clear()
        startupSamples.clear()
        startupStartSec = Double.NaN
        history.clear()
        resetDynamicState()
    }

    fun setBaselineImmediate(hpa: Double) {
        baselineTracker.reset(hpa)
        startupSamples.clear()
        startupStartSec = Double.NaN
        resetDynamicState()
    }

    private fun resetDynamicState() {
        integrator = 0.0
        prevDp = 0.0
        prevYRaw = 0.0
        yLowPass = 0.0
        syncYLowPassOnNextSample = false
        pendingPreTouchSnap = false
        touchUpElapsedSec = INITIAL_TOUCH_UP_ELAPSED_SEC
        idleElapsed = 0.0
        squeezeElapsed = 0.0
        smoothedForce = 0.0
        touchQuietElapsed = 0.0
        touchPeakX = 0.0
        sawReleasePulse = false
        releaseSettledElapsed = 0.0
        lastPreTouchSnapStatus = config.baselineMode.label
        state = if (touchContact.activePointers > 0) EngineState.TOUCH_ACTIVE else EngineState.IDLE
    }

    fun onPressureSample(timestampSec: Double, pressureHpa: Double): ForceSnapshot {
        if (!baselineTracker.isInitialized) {
            history.add(timestampSec, pressureHpa)
            return collectStartupBaseline(timestampSec, pressureHpa)
        }

        val dt = if (lastTimestampSec.isNaN()) 0.0 else timestampSec - lastTimestampSec
        if (!lastTimestampSec.isNaN() && dt <= 0.0) {
            return buildSnapshot(
                timestampSec = timestampSec,
                pressureHpa = pressureHpa,
                dp = prevDp,
                dpDt = 0.0,
                idleSlope = 0.0,
                yRaw = prevYRaw,
                xComp = prevYRaw,
                alphaEff = 0.0
            )
        }

        val tau = safeTau()

        // Guard first sample or long pause/background resume to avoid huge integral spikes
        if (lastTimestampSec.isNaN() || dt > MAX_CONTINUOUS_DT_SEC) {
            history.clear()
            history.add(timestampSec, pressureHpa)
            val dp = pressureHpa - baselineTracker.baselineHpa
            lastTimestampSec = timestampSec
            prevDp = dp
            integrator = -tau * dp
            prevYRaw = 0.0
            yLowPass = 0.0
            syncYLowPassOnNextSample = false
            pendingPreTouchSnap = false
            touchUpElapsedSec = if (touchContact.activePointers > 0) 0.0 else INITIAL_TOUCH_UP_ELAPSED_SEC
            smoothedForce = 0.0
            idleElapsed = 0.0
            squeezeElapsed = 0.0
            touchQuietElapsed = 0.0
            touchPeakX = 0.0
            sawReleasePulse = false
            releaseSettledElapsed = 0.0
            state = if (touchContact.activePointers > 0) EngineState.TOUCH_ACTIVE else EngineState.IDLE
            return buildSnapshot(
                timestampSec = timestampSec,
                pressureHpa = pressureHpa,
                dp = dp,
                dpDt = 0.0,
                idleSlope = 0.0,
                yRaw = 0.0,
                xComp = 0.0,
                alphaEff = 0.0
            )
        }

        history.add(timestampSec, pressureHpa)
        lastTimestampSec = timestampSec

        val instantHz = 1.0 / dt
        smoothedSampleRateHz = if (smoothedSampleRateHz == 0.0) {
            instantHz
        } else {
            smoothedSampleRateHz + 0.15 * (instantHz - smoothedSampleRateHz)
        }

        // Optional pre-touch 500ms baseline snap (validated for quietness inside BaselineTracker)
        if (pendingPreTouchSnap) {
            pendingPreTouchSnap = false
            val snapRes = baselineTracker.onTouchDown(
                history = history,
                nowSec = timestampSec,
                touchUpElapsedSec = preTouchGapSec,
                config = config
            )
            lastPreTouchSnapStatus = snapRes.status
            val preContactDp = history.previousPressureOr(pressureHpa) - baselineTracker.baselineHpa
            if (snapRes.accepted) {
                prevDp = preContactDp
                integrator = 0.0
                prevYRaw = 0.0
                yLowPass = 0.0
                syncYLowPassOnNextSample = false
            } else {
                prevDp = preContactDp
                integrator = -tau * min(preContactDp, 0.0)
                prevYRaw = 0.0
                yLowPass = 0.0
                syncYLowPassOnNextSample = false
            }
        }

        var dp = pressureHpa - baselineTracker.baselineHpa
        val rawDpDt = (dp - prevDp) / dt

        // Windowed robust slopes eliminate 25 ms single-sample derivative noise
        val fastStats = history.statsOver(timestampSec, FAST_SLOPE_WINDOW_SEC, minSamples = 3)
        val fastSlope = fastStats?.robustSlope ?: rawDpDt
        val fastMeanDp = if (fastStats != null) fastStats.mean - baselineTracker.baselineHpa else dp
        val yRawSlope = fastSlope + fastMeanDp / tau

        val idleStats = history.statsOver(timestampSec, IDLE_WINDOW_SEC, minSamples = 6)
        val idleRange = idleStats?.range ?: Double.POSITIVE_INFINITY
        val idleSlope = idleStats?.robustSlope ?: rawDpDt
        val idleSlopeAbs = abs(idleSlope)
        val idleMeanDp = if (idleStats != null) idleStats.mean - baselineTracker.baselineHpa else dp
        val ySlope300 = idleSlope + idleMeanDp / tau

        val touchQuietStats = history.statsOver(timestampSec, TOUCH_QUIET_WINDOW_SEC, minSamples = 6)
        val touchQuietMeanDp = if (touchQuietStats != null) {
            touchQuietStats.mean - baselineTracker.baselineHpa
        } else {
            dp
        }
        val touchQuietRange = touchQuietStats?.range ?: Double.POSITIVE_INFINITY
        val touchQuietSlopeAbs = abs(touchQuietStats?.robustSlope ?: rawDpDt)

        var touchIsQuiet = false
        val touchQuietRangeCap = max(0.06, min(0.12, config.idleWindowRangeHpa * 0.75))
        val touchQuietSlopeCap = max(0.08, min(0.18, config.idleSlopeThresholdHpaPerSec * 0.40))
        val releasePulseThresholdHpa = max(0.12, config.deadzoneHpa * 2.5)
        if (touchContact.activePointers > 0) {
            if (abs(touchQuietMeanDp) < config.touchQuietPressureHpa &&
                touchQuietRange < touchQuietRangeCap &&
                touchQuietSlopeAbs < touchQuietSlopeCap
            ) {
                touchQuietElapsed += dt
                if (touchQuietElapsed >= TOUCH_QUIET_DURATION_SEC) {
                    touchIsQuiet = true
                }
            } else {
                touchQuietElapsed = 0.0
            }
            if (dp < -releasePulseThresholdHpa) {
                sawReleasePulse = true
            }
        } else {
            touchQuietElapsed = 0.0
        }

        integrator += 0.5 * (dp + prevDp) * dt
        prevDp = dp

        var yRaw = dp + integrator / tau
        var isPostReleaseResidual = false

        if (touchContact.activePointers > 0) {
            state = EngineState.TOUCH_ACTIVE
            idleElapsed = 0.0
            squeezeElapsed = 0.0
            touchUpElapsedSec = 0.0

            if (yRaw < 0.0 && dp <= 0.0) {
                integrator = -tau * dp
                yRaw = 0.0
            }

            val refHpaForTouch = currentRefHpa()
            val lightRestPeakCapHpa = max(LIGHT_REST_MIN_PEAK_HPA, config.lightRestPeakRefFraction * refHpaForTouch)
            val lightRestLevelCapHpa = max(LIGHT_REST_MIN_LEVEL_HPA, LIGHT_REST_LEVEL_REF_FRACTION * refHpaForTouch)
            val residualCapHpa = min(POST_RELEASE_MAX_HPA, config.postReleaseResidualRefFraction * refHpaForTouch)

            val isLightRest = touchIsQuiet &&
                touchPeakX < lightRestPeakCapHpa &&
                yRaw < lightRestLevelCapHpa
            val releaseStopped = touchIsQuiet || (
                dp <= POST_RELEASE_MAX_DP_HPA &&
                    ySlope300 > POST_RELEASE_MIN_Y_SLOPE_HPA_PER_SEC &&
                    ySlope300 < POST_RELEASE_MAX_SETTLED_Y_SLOPE_HPA_PER_SEC &&
                    (dp > POST_RELEASE_ACTIVE_DP_HPA || idleSlope > POST_RELEASE_RECOVERING_SLOPE_HPA_PER_SEC)
                )
            val inResidualBand = sawReleasePulse &&
                touchPeakX >= lightRestPeakCapHpa &&
                yRaw < POST_RELEASE_PEAK_FRACTION * touchPeakX &&
                yRaw < residualCapHpa &&
                releaseStopped

            if (inResidualBand) {
                releaseSettledElapsed += dt
            } else {
                releaseSettledElapsed = 0.0
            }
            isPostReleaseResidual = releaseSettledElapsed >= POST_RELEASE_SETTLE_SEC

            if (isLightRest || isPostReleaseResidual) {
                val targetI = -tau * dp
                val bleed = 1.0 - exp(-dt / max(config.touchResidualBleedTauSec, 1e-3))
                integrator += (targetI - integrator) * bleed
                yRaw = dp + integrator / tau
                if (yRaw < 0.05 && abs(dp) < 0.12) {
                    touchPeakX = 0.0
                    sawReleasePulse = false
                    releaseSettledElapsed = 0.0
                }
            }
        } else {
            touchUpElapsedSec += dt
            if (state == EngineState.TOUCH_ACTIVE) {
                state = EngineState.RECOVERING
                idleElapsed = 0.0
            }

            if (state == EngineState.SQUEEZE_ACTIVE) {
                squeezeElapsed += dt
                if (-yRaw < config.squeezeReleaseThresholdHpa || squeezeElapsed > config.squeezeTimeoutSec) {
                    state = EngineState.RECOVERING
                    idleElapsed = 0.0
                }
            }

            if (state == EngineState.IDLE || state == EngineState.RECOVERING) {
                val squeezeTriggered = config.bezelSqueezeEnabled &&
                    touchUpElapsedSec >= config.squeezeBlankingAfterTouchUpSec &&
                    yRaw < -config.squeezePressureThresholdHpa &&
                    dp < -config.squeezePressureThresholdHpa &&
                    fastSlope < -config.squeezeSlopeThresholdHpaPerSec

                if (squeezeTriggered) {
                    state = EngineState.SQUEEZE_ACTIVE
                    squeezeElapsed = 0.0
                    idleElapsed = 0.0
                } else if (
                    abs(dp) < config.idlePressureThresholdHpa &&
                    idleRange < config.idleWindowRangeHpa &&
                    idleSlopeAbs < config.idleSlopeThresholdHpaPerSec
                ) {
                    idleElapsed += dt
                    if (idleElapsed >= config.idleSettleDurationSec) {
                        state = EngineState.IDLE
                        val deltaB = baselineTracker.updateIdle(pressureHpa, dt, config)
                        if (deltaB != 0.0) {
                            dp = pressureHpa - baselineTracker.baselineHpa
                            prevDp = dp
                            integrator += tau * deltaB
                        }
                        val targetI = -tau * dp
                        val bleed = 1.0 - exp(-dt / max(config.idleBleedTauSec, 1e-3))
                        integrator += (targetI - integrator) * bleed
                        yRaw = dp + integrator / tau
                    }
                } else {
                    idleElapsed = 0.0
                    if (state == EngineState.IDLE) {
                        state = EngineState.RECOVERING
                    }
                    // Recover from sudden room/stairs pressure step shifts once flat for stillnessRelockSec
                    val relockDelta = baselineTracker.tryStillnessRelock(
                        history = history,
                        nowSec = timestampSec,
                        currentPressureHpa = pressureHpa,
                        config = config
                    )
                    if (relockDelta != 0.0) {
                        dp = pressureHpa - baselineTracker.baselineHpa
                        prevDp = dp
                        integrator = -tau * dp
                        yRaw = 0.0
                        prevYRaw = 0.0
                        yLowPass = 0.0
                        state = EngineState.IDLE
                    } else if (state == EngineState.RECOVERING &&
                        yRaw > 0.0 &&
                        dp <= POST_RELEASE_MAX_DP_HPA &&
                        yRawSlope < POST_RELEASE_MAX_Y_SLOPE_HPA_PER_SEC
                    ) {
                        val targetI = -tau * dp
                        val bleed = 1.0 - exp(-dt / max(config.idleBleedTauSec, 1e-3))
                        integrator += (targetI - integrator) * bleed
                        yRaw = dp + integrator / tau
                    }
                }
            }
        }

        // Stage 2: 2-pole lead-lag transient compensation
        if (syncYLowPassOnNextSample) {
            yLowPass = prevYRaw
            syncYLowPassOnNextSample = false
        }
        if (state == EngineState.IDLE) {
            yLowPass = yRaw
        } else {
            val fastReleaseRecovering =
                (dp < -FAST_RELEASE_DP_HPA && idleSlope > FAST_RELEASE_RECOVERY_SLOPE_HPA_PER_SEC) ||
                    (dp < -DEEP_RELEASE_DP_HPA && yRaw < DEEP_RELEASE_Y_CAP_HPA)
            val lpTau = if (yRaw < yLowPass && (fastReleaseRecovering || isPostReleaseResidual)) {
                max(config.releaseLpTauSec, 1e-3)
            } else {
                tau
            }
            val decay = exp(-dt / lpTau)
            yLowPass = yLowPass * decay + 0.5 * (yRaw + prevYRaw) * (1.0 - decay)
        }

        val alphaEff = if (state == EngineState.TOUCH_ACTIVE && config.transientCompensationEnabled) {
            (config.transientAlphaMap.alphaAt(touchContact.u, touchContact.v) * config.transientAlphaScale)
                .coerceIn(0.0, 2.5)
        } else {
            0.0
        }

        val xComp = if (alphaEff > 1e-6) {
            (yRaw + alphaEff * yLowPass) / (1.0 + alphaEff)
        } else {
            yRaw
        }
        prevYRaw = yRaw

        if (state == EngineState.TOUCH_ACTIVE) {
            if (xComp > touchPeakX) {
                touchPeakX = xComp
            }
            val lightRestCapHpa = max(LIGHT_REST_MIN_PEAK_HPA, config.lightRestPeakRefFraction * currentRefHpa())
            if (yRawSlope > REPRESS_Y_SLOPE_HPA_PER_SEC && xComp > lightRestCapHpa) {
                sawReleasePulse = false
                releaseSettledElapsed = 0.0
            }
        }

        val refHpa = currentRefHpa()
        val xEff = when (state) {
            EngineState.TOUCH_ACTIVE -> max(0.0, xComp - config.deadzoneHpa)
            EngineState.SQUEEZE_ACTIVE -> max(0.0, -yRaw - config.deadzoneHpa)
            EngineState.IDLE, EngineState.RECOVERING -> 0.0
        }

        val raw255 = ((xEff / refHpa) * config.calibrationRefForce255 * config.sensitivityGain)
            .coerceIn(0.0, 255.0)

        val smoothingAlpha = config.outputSmoothingAlpha.coerceIn(0.05, 1.0)
        smoothedForce = if (state == EngineState.IDLE || state == EngineState.RECOVERING) {
            smoothedForce * (1.0 - smoothingAlpha)
        } else {
            smoothedForce + smoothingAlpha * (raw255 - smoothedForce)
        }
        if (smoothedForce < 0.5 && xEff == 0.0) {
            smoothedForce = 0.0
        }

        return buildSnapshot(
            timestampSec = timestampSec,
            pressureHpa = pressureHpa,
            dp = dp,
            dpDt = fastSlope,
            idleSlope = idleSlope,
            yRaw = yRaw,
            xComp = if (state == EngineState.SQUEEZE_ACTIVE) -yRaw else xComp,
            alphaEff = alphaEff
        )
    }

    private fun collectStartupBaseline(timestampSec: Double, pressureHpa: Double): ForceSnapshot {
        lastTimestampSec = timestampSec
        if (touchContact.activePointers == 0) {
            if (startupStartSec.isNaN()) {
                startupStartSec = timestampSec
            }
            startupSamples.add(pressureHpa)
            val elapsed = timestampSec - startupStartSec
            if (startupSamples.size >= STARTUP_SAMPLE_COUNT ||
                (startupSamples.size >= MIN_STARTUP_SAMPLES && elapsed >= STARTUP_WINDOW_SEC)
            ) {
                baselineTracker.reset(startupSamples.average())
                startupSamples.clear()
                prevDp = pressureHpa - baselineTracker.baselineHpa
                integrator = -safeTau() * prevDp
                prevYRaw = 0.0
                yLowPass = 0.0
            }
        }

        val currentBase = if (baselineTracker.isInitialized) {
            baselineTracker.baselineHpa
        } else if (startupSamples.isNotEmpty()) {
            startupSamples.average()
        } else {
            pressureHpa
        }

        return ForceSnapshot(
            timestampSec = timestampSec,
            sampleRateHz = smoothedSampleRateHz,
            rawPressureHpa = pressureHpa,
            baselineHpa = currentBase,
            baselineMode = baselineTracker.mode,
            lastPreTouchSnapStatus = lastPreTouchSnapStatus,
            deltaPressureHpa = pressureHpa - currentBase,
            dpDtHpaPerSec = 0.0,
            idleWindowSlopeHpaPerSec = 0.0,
            integratorHpaSec = 0.0,
            rawUnleakedHpa = 0.0,
            reconstructedHpa = 0.0,
            transientAlpha = 0.0,
            spatialRefHpa = currentRefHpa(),
            spatialRelativeGain = config.spatialMap.relativeGainAt(touchContact.u, touchContact.v),
            forceFloat = 0f,
            force255 = 0,
            state = state,
            touch = touchContact,
            baselineReady = baselineTracker.isInitialized
        )
    }

    private fun currentRefHpa(): Double = when (state) {
        EngineState.TOUCH_ACTIVE -> if (config.spatialCompensationEnabled) {
            config.spatialMap.sensitivityAt(touchContact.u, touchContact.v)
        } else {
            max(config.spatialMap.sCenter, config.spatialMap.minSensitivityHpa)
        }
        EngineState.SQUEEZE_ACTIVE -> max(config.squeezeRefHpa, config.spatialMap.minSensitivityHpa)
        EngineState.IDLE, EngineState.RECOVERING -> max(
            config.spatialMap.sCenter,
            config.spatialMap.minSensitivityHpa
        )
    }

    private fun safeTau(): Double = max(config.tauSec, 0.05)

    private fun buildSnapshot(
        timestampSec: Double,
        pressureHpa: Double,
        dp: Double,
        dpDt: Double,
        idleSlope: Double,
        yRaw: Double,
        xComp: Double,
        alphaEff: Double
    ): ForceSnapshot {
        val forceF = smoothedForce.toFloat().coerceIn(0f, 255f)
        return ForceSnapshot(
            timestampSec = timestampSec,
            sampleRateHz = smoothedSampleRateHz,
            rawPressureHpa = pressureHpa,
            baselineHpa = baselineTracker.baselineHpa,
            baselineMode = baselineTracker.mode,
            lastPreTouchSnapStatus = lastPreTouchSnapStatus,
            deltaPressureHpa = dp,
            dpDtHpaPerSec = dpDt,
            idleWindowSlopeHpaPerSec = idleSlope,
            integratorHpaSec = integrator,
            rawUnleakedHpa = yRaw,
            reconstructedHpa = xComp,
            transientAlpha = alphaEff,
            spatialRefHpa = currentRefHpa(),
            spatialRelativeGain = config.spatialMap.relativeGainAt(touchContact.u, touchContact.v),
            forceFloat = forceF,
            force255 = forceF.roundToInt().coerceIn(0, 255),
            state = state,
            touch = touchContact,
            baselineReady = baselineTracker.isInitialized
        )
    }

    companion object {
        private const val STARTUP_SAMPLE_COUNT = 12
        private const val MIN_STARTUP_SAMPLES = 6
        private const val STARTUP_WINDOW_SEC = 0.35
        private const val MAX_CONTINUOUS_DT_SEC = 0.5
        private const val HISTORY_HORIZON_SEC = 4.5
        private const val FAST_SLOPE_WINDOW_SEC = 0.125
        private const val IDLE_WINDOW_SEC = 0.30
        private const val INITIAL_TOUCH_UP_ELAPSED_SEC = 10.0
        private const val TOUCH_QUIET_WINDOW_SEC = 0.45
        private const val TOUCH_QUIET_DURATION_SEC = 0.35
        private const val LIGHT_REST_MIN_PEAK_HPA = 0.42
        private const val LIGHT_REST_MIN_LEVEL_HPA = 0.28
        private const val LIGHT_REST_LEVEL_REF_FRACTION = 0.10
        private const val POST_RELEASE_MAX_HPA = 0.90
        private const val POST_RELEASE_PEAK_FRACTION = 0.18
        private const val POST_RELEASE_MAX_Y_SLOPE_HPA_PER_SEC = 0.85
        private const val POST_RELEASE_SETTLE_SEC = 0.12
        private const val POST_RELEASE_MAX_DP_HPA = 0.06
        private const val POST_RELEASE_MIN_Y_SLOPE_HPA_PER_SEC = -0.28
        private const val POST_RELEASE_MAX_SETTLED_Y_SLOPE_HPA_PER_SEC = 0.65
        private const val POST_RELEASE_ACTIVE_DP_HPA = -0.12
        private const val POST_RELEASE_RECOVERING_SLOPE_HPA_PER_SEC = 0.15
        private const val FAST_RELEASE_DP_HPA = 0.15
        private const val FAST_RELEASE_RECOVERY_SLOPE_HPA_PER_SEC = 0.20
        private const val DEEP_RELEASE_DP_HPA = 0.60
        private const val DEEP_RELEASE_Y_CAP_HPA = 0.35
        private const val REPRESS_Y_SLOPE_HPA_PER_SEC = 1.2
    }
}
