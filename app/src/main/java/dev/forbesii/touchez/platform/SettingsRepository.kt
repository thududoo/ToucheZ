package dev.forbesii.touchez.platform

import android.content.Context
import android.content.SharedPreferences
import dev.forbesii.touchez.engine.BaselineMode
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.SensorDelayMode
import dev.forbesii.touchez.engine.SpatialMap
import dev.forbesii.touchez.engine.ThemeMode
import dev.forbesii.touchez.engine.TransientAlphaMap

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): EngineConfig {
        val defaults = EngineConfig()
        val defaultMap = defaults.spatialMap
        val defaultAlphaMap = defaults.transientAlphaMap
        val spatialMap = SpatialMap(
            sUL = getDouble(KEY_S_UL, defaultMap.sUL),
            sUR = getDouble(KEY_S_UR, defaultMap.sUR),
            sLL = getDouble(KEY_S_LL, defaultMap.sLL),
            sLR = getDouble(KEY_S_LR, defaultMap.sLR),
            sCenter = getDouble(KEY_S_CENTER, defaultMap.sCenter),
            margin = defaultMap.margin,
            minSensitivityHpa = defaultMap.minSensitivityHpa
        )
        val transientAlphaMap = TransientAlphaMap(
            aUL = getDouble(KEY_A_UL, defaultAlphaMap.aUL),
            aUR = getDouble(KEY_A_UR, defaultAlphaMap.aUR),
            aLL = getDouble(KEY_A_LL, defaultAlphaMap.aLL),
            aLR = getDouble(KEY_A_LR, defaultAlphaMap.aLR),
            aCenter = getDouble(KEY_A_CENTER, defaultAlphaMap.aCenter),
            margin = defaultAlphaMap.margin
        )
        val delayOrdinal = prefs.getInt(KEY_SENSOR_DELAY, defaults.sensorDelayMode.ordinal)
        val delayMode = SensorDelayMode.entries.getOrElse(delayOrdinal) { defaults.sensorDelayMode }
        val baseOrdinal = prefs.getInt(KEY_BASELINE_MODE, defaults.baselineMode.ordinal)
        val baselineMode = BaselineMode.entries.getOrElse(baseOrdinal) { defaults.baselineMode }
        val themeOrdinal = prefs.getInt(KEY_THEME_MODE, defaults.themeMode.ordinal)
        val themeMode = ThemeMode.entries.getOrElse(themeOrdinal) { defaults.themeMode }

        val peekStart = prefs.getInt(KEY_PEEK_START, defaults.peekStartForce).coerceIn(10, 200)
        val popThreshold = prefs.getInt(KEY_POP_THRESHOLD, defaults.popThresholdForce)
            .coerceIn(peekStart + 20, 250)
        val peekFull = prefs.getInt(KEY_PEEK_FULL, defaults.peekFullForce)
            .coerceIn(peekStart + 10, popThreshold - 10)

        return EngineConfig(
            tauSec = getDouble(KEY_TAU_SEC, defaults.tauSec),
            sensitivityGain = prefs.getFloat(KEY_GAIN, defaults.sensitivityGain),
            deadzoneHpa = getDouble(KEY_DEADZONE, defaults.deadzoneHpa),
            outputSmoothingAlpha = getDouble(KEY_SMOOTHING, defaults.outputSmoothingAlpha),
            calibrationRefForce255 = prefs.getInt(KEY_REF_FORCE_255, defaults.calibrationRefForce255)
                .coerceIn(100, 255),
            spatialCompensationEnabled = prefs.getBoolean(
                KEY_SPATIAL_ENABLED,
                defaults.spatialCompensationEnabled
            ),
            spatialMap = spatialMap,
            transientCompensationEnabled = prefs.getBoolean(
                KEY_TRANSIENT_ENABLED,
                defaults.transientCompensationEnabled
            ),
            transientAlphaScale = prefs.getFloat(
                KEY_TRANSIENT_SCALE,
                defaults.transientAlphaScale
            ),
            transientAlphaMap = transientAlphaMap,
            releaseLpTauSec = getDouble(KEY_RELEASE_LP_TAU, defaults.releaseLpTauSec),
            isCalibrated = prefs.getBoolean(KEY_IS_CALIBRATED, defaults.isCalibrated),
            idlePressureThresholdHpa = getDouble(
                KEY_IDLE_PRESSURE,
                defaults.idlePressureThresholdHpa
            ),
            idleSlopeThresholdHpaPerSec = getDouble(
                KEY_IDLE_SLOPE,
                defaults.idleSlopeThresholdHpaPerSec
            ),
            idleWindowRangeHpa = getDouble(KEY_IDLE_RANGE, defaults.idleWindowRangeHpa),
            idleSettleDurationSec = getDouble(KEY_IDLE_SETTLE, defaults.idleSettleDurationSec),
            idleBleedTauSec = getDouble(KEY_IDLE_BLEED_TAU, defaults.idleBleedTauSec),
            touchQuietPressureHpa = getDouble(
                KEY_TOUCH_QUIET_DP,
                defaults.touchQuietPressureHpa
            ),
            lightRestPeakRefFraction = getDouble(
                KEY_LIGHT_REST_FRAC,
                defaults.lightRestPeakRefFraction
            ),
            postReleaseResidualRefFraction = getDouble(
                KEY_POST_RELEASE_FRAC,
                defaults.postReleaseResidualRefFraction
            ),
            touchResidualBleedTauSec = getDouble(
                KEY_TOUCH_RESIDUAL_TAU,
                defaults.touchResidualBleedTauSec
            ),
            baselineMode = baselineMode,
            baselineGateHpa = getDouble(KEY_BASELINE_GATE, defaults.baselineGateHpa),
            baselineEmaTauSec = getDouble(KEY_BASELINE_EMA_TAU, defaults.baselineEmaTauSec),
            baselineStillnessRelockSec = getDouble(
                KEY_BASELINE_RELOCK,
                defaults.baselineStillnessRelockSec
            ),
            baselineStillnessRangeHpa = getDouble(
                KEY_STILLNESS_RANGE,
                defaults.baselineStillnessRangeHpa
            ),
            baselineStillnessSlopeHpaPerSec = getDouble(
                KEY_STILLNESS_SLOPE,
                defaults.baselineStillnessSlopeHpaPerSec
            ),
            preTouchWindowMs = prefs.getInt(KEY_PRETOUCH_WINDOW_MS, defaults.preTouchWindowMs),
            preTouchGuardMs = prefs.getInt(KEY_PRETOUCH_GUARD_MS, defaults.preTouchGuardMs),
            preTouchMaxRangeHpa = getDouble(
                KEY_PRETOUCH_MAX_RANGE,
                defaults.preTouchMaxRangeHpa
            ),
            preTouchMaxSlopeHpaPerSec = getDouble(
                KEY_PRETOUCH_MAX_SLOPE,
                defaults.preTouchMaxSlopeHpaPerSec
            ),
            preTouchQuietGapSec = getDouble(
                KEY_PRETOUCH_QUIET_GAP,
                defaults.preTouchQuietGapSec
            ),
            bezelSqueezeEnabled = prefs.getBoolean(
                KEY_SQUEEZE_ENABLED,
                defaults.bezelSqueezeEnabled
            ),
            squeezePressureThresholdHpa = getDouble(
                KEY_SQUEEZE_PRESSURE,
                defaults.squeezePressureThresholdHpa
            ),
            squeezeSlopeThresholdHpaPerSec = getDouble(
                KEY_SQUEEZE_SLOPE,
                defaults.squeezeSlopeThresholdHpaPerSec
            ),
            squeezeReleaseThresholdHpa = getDouble(
                KEY_SQUEEZE_RELEASE,
                defaults.squeezeReleaseThresholdHpa
            ),
            squeezeTimeoutSec = getDouble(KEY_SQUEEZE_TIMEOUT, defaults.squeezeTimeoutSec),
            squeezeRefHpa = getDouble(KEY_SQUEEZE_REF, defaults.squeezeRefHpa),
            squeezeBlankingAfterTouchUpSec = getDouble(
                KEY_SQUEEZE_BLANKING,
                defaults.squeezeBlankingAfterTouchUpSec
            ),
            calibrationCycles = prefs.getInt(KEY_CAL_CYCLES, defaults.calibrationCycles),
            calBaselineCaptureSec = getDouble(
                KEY_CAL_BASELINE_SEC,
                defaults.calBaselineCaptureSec
            ),
            calSettlePressureHpa = getDouble(
                KEY_CAL_SETTLE_PRESSURE,
                defaults.calSettlePressureHpa
            ),
            calSettleSlopeHpaPerSec = getDouble(
                KEY_CAL_SETTLE_SLOPE,
                defaults.calSettleSlopeHpaPerSec
            ),
            calHoldTimeoutSec = getDouble(KEY_CAL_TIMEOUT, defaults.calHoldTimeoutSec),
            calMinPeakHpa = getDouble(KEY_CAL_MIN_PEAK, defaults.calMinPeakHpa),
            peekStartForce = peekStart,
            peekFullForce = peekFull,
            popThresholdForce = popThreshold,
            forceButtonThreshold = prefs.getInt(
                KEY_BUTTON_THRESHOLD,
                defaults.forceButtonThreshold
            ),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, defaults.hapticsEnabled),
            sensorDelayMode = delayMode,
            themeMode = themeMode,
            dynamicColorEnabled = prefs.getBoolean(
                KEY_DYNAMIC_COLOR,
                defaults.dynamicColorEnabled
            )
        )
    }

    fun save(config: EngineConfig) {
        prefs.edit()
            .putString(KEY_TAU_SEC, config.tauSec.toString())
            .putFloat(KEY_GAIN, config.sensitivityGain)
            .putString(KEY_DEADZONE, config.deadzoneHpa.toString())
            .putString(KEY_SMOOTHING, config.outputSmoothingAlpha.toString())
            .putInt(KEY_REF_FORCE_255, config.calibrationRefForce255)
            .putBoolean(KEY_SPATIAL_ENABLED, config.spatialCompensationEnabled)
            .putBoolean(KEY_TRANSIENT_ENABLED, config.transientCompensationEnabled)
            .putFloat(KEY_TRANSIENT_SCALE, config.transientAlphaScale)
            .putString(KEY_RELEASE_LP_TAU, config.releaseLpTauSec.toString())
            .putString(KEY_A_UL, config.transientAlphaMap.aUL.toString())
            .putString(KEY_A_UR, config.transientAlphaMap.aUR.toString())
            .putString(KEY_A_LL, config.transientAlphaMap.aLL.toString())
            .putString(KEY_A_LR, config.transientAlphaMap.aLR.toString())
            .putString(KEY_A_CENTER, config.transientAlphaMap.aCenter.toString())
            .putBoolean(KEY_IS_CALIBRATED, config.isCalibrated)
            .putString(KEY_IDLE_PRESSURE, config.idlePressureThresholdHpa.toString())
            .putString(KEY_IDLE_SLOPE, config.idleSlopeThresholdHpaPerSec.toString())
            .putString(KEY_IDLE_RANGE, config.idleWindowRangeHpa.toString())
            .putString(KEY_IDLE_SETTLE, config.idleSettleDurationSec.toString())
            .putString(KEY_IDLE_BLEED_TAU, config.idleBleedTauSec.toString())
            .putString(KEY_TOUCH_QUIET_DP, config.touchQuietPressureHpa.toString())
            .putString(KEY_LIGHT_REST_FRAC, config.lightRestPeakRefFraction.toString())
            .putString(KEY_POST_RELEASE_FRAC, config.postReleaseResidualRefFraction.toString())
            .putString(KEY_TOUCH_RESIDUAL_TAU, config.touchResidualBleedTauSec.toString())
            .putInt(KEY_BASELINE_MODE, config.baselineMode.ordinal)
            .putString(KEY_BASELINE_GATE, config.baselineGateHpa.toString())
            .putString(KEY_BASELINE_EMA_TAU, config.baselineEmaTauSec.toString())
            .putString(KEY_BASELINE_RELOCK, config.baselineStillnessRelockSec.toString())
            .putString(KEY_STILLNESS_RANGE, config.baselineStillnessRangeHpa.toString())
            .putString(KEY_STILLNESS_SLOPE, config.baselineStillnessSlopeHpaPerSec.toString())
            .putInt(KEY_PRETOUCH_WINDOW_MS, config.preTouchWindowMs)
            .putInt(KEY_PRETOUCH_GUARD_MS, config.preTouchGuardMs)
            .putString(KEY_PRETOUCH_MAX_RANGE, config.preTouchMaxRangeHpa.toString())
            .putString(KEY_PRETOUCH_MAX_SLOPE, config.preTouchMaxSlopeHpaPerSec.toString())
            .putString(KEY_PRETOUCH_QUIET_GAP, config.preTouchQuietGapSec.toString())
            .putString(KEY_S_UL, config.spatialMap.sUL.toString())
            .putString(KEY_S_UR, config.spatialMap.sUR.toString())
            .putString(KEY_S_LL, config.spatialMap.sLL.toString())
            .putString(KEY_S_LR, config.spatialMap.sLR.toString())
            .putString(KEY_S_CENTER, config.spatialMap.sCenter.toString())
            .putBoolean(KEY_SQUEEZE_ENABLED, config.bezelSqueezeEnabled)
            .putString(KEY_SQUEEZE_PRESSURE, config.squeezePressureThresholdHpa.toString())
            .putString(KEY_SQUEEZE_SLOPE, config.squeezeSlopeThresholdHpaPerSec.toString())
            .putString(KEY_SQUEEZE_RELEASE, config.squeezeReleaseThresholdHpa.toString())
            .putString(KEY_SQUEEZE_TIMEOUT, config.squeezeTimeoutSec.toString())
            .putString(KEY_SQUEEZE_REF, config.squeezeRefHpa.toString())
            .putString(KEY_SQUEEZE_BLANKING, config.squeezeBlankingAfterTouchUpSec.toString())
            .putInt(KEY_CAL_CYCLES, config.calibrationCycles)
            .putString(KEY_CAL_BASELINE_SEC, config.calBaselineCaptureSec.toString())
            .putString(KEY_CAL_SETTLE_PRESSURE, config.calSettlePressureHpa.toString())
            .putString(KEY_CAL_SETTLE_SLOPE, config.calSettleSlopeHpaPerSec.toString())
            .putString(KEY_CAL_TIMEOUT, config.calHoldTimeoutSec.toString())
            .putString(KEY_CAL_MIN_PEAK, config.calMinPeakHpa.toString())
            .putInt(KEY_PEEK_START, config.peekStartForce)
            .putInt(KEY_PEEK_FULL, config.peekFullForce)
            .putInt(KEY_POP_THRESHOLD, config.popThresholdForce)
            .putInt(KEY_BUTTON_THRESHOLD, config.forceButtonThreshold)
            .putBoolean(KEY_HAPTICS_ENABLED, config.hapticsEnabled)
            .putInt(KEY_SENSOR_DELAY, config.sensorDelayMode.ordinal)
            .putInt(KEY_THEME_MODE, config.themeMode.ordinal)
            .putBoolean(KEY_DYNAMIC_COLOR, config.dynamicColorEnabled)
            .apply()
    }

    fun clearToDefaults(): EngineConfig {
        prefs.edit().clear().apply()
        return EngineConfig()
    }

    private fun getDouble(key: String, defaultValue: Double): Double {
        return prefs.getString(key, null)?.toDoubleOrNull() ?: defaultValue
    }

    companion object {
        private const val PREFS_NAME = "touchez_prefs"
        private const val KEY_TAU_SEC = "tau_sec"
        private const val KEY_GAIN = "gain"
        private const val KEY_DEADZONE = "deadzone"
        private const val KEY_SMOOTHING = "smoothing"
        private const val KEY_REF_FORCE_255 = "ref_force_255"
        private const val KEY_SPATIAL_ENABLED = "spatial_enabled"
        private const val KEY_TRANSIENT_ENABLED = "transient_enabled"
        private const val KEY_TRANSIENT_SCALE = "transient_scale"
        private const val KEY_RELEASE_LP_TAU = "release_lp_tau"
        private const val KEY_A_UL = "a_ul"
        private const val KEY_A_UR = "a_ur"
        private const val KEY_A_LL = "a_ll"
        private const val KEY_A_LR = "a_lr"
        private const val KEY_A_CENTER = "a_center"
        private const val KEY_IS_CALIBRATED = "is_calibrated"
        private const val KEY_IDLE_PRESSURE = "idle_pressure"
        private const val KEY_IDLE_SLOPE = "idle_slope"
        private const val KEY_IDLE_RANGE = "idle_range"
        private const val KEY_IDLE_SETTLE = "idle_settle"
        private const val KEY_IDLE_BLEED_TAU = "idle_bleed_tau"
        private const val KEY_TOUCH_QUIET_DP = "touch_quiet_dp_v2"
        private const val KEY_LIGHT_REST_FRAC = "light_rest_frac"
        private const val KEY_POST_RELEASE_FRAC = "post_release_frac"
        private const val KEY_TOUCH_RESIDUAL_TAU = "touch_residual_tau"
        private const val KEY_BASELINE_MODE = "baseline_mode"
        private const val KEY_BASELINE_GATE = "baseline_gate"
        private const val KEY_BASELINE_EMA_TAU = "baseline_ema_tau"
        private const val KEY_BASELINE_RELOCK = "baseline_relock"
        private const val KEY_STILLNESS_RANGE = "stillness_range"
        private const val KEY_STILLNESS_SLOPE = "stillness_slope"
        private const val KEY_PRETOUCH_WINDOW_MS = "pretouch_window_ms"
        private const val KEY_PRETOUCH_GUARD_MS = "pretouch_guard_ms"
        private const val KEY_PRETOUCH_MAX_RANGE = "pretouch_max_range"
        private const val KEY_PRETOUCH_MAX_SLOPE = "pretouch_max_slope"
        private const val KEY_PRETOUCH_QUIET_GAP = "pretouch_quiet_gap"
        private const val KEY_S_UL = "s_ul"
        private const val KEY_S_UR = "s_ur"
        private const val KEY_S_LL = "s_ll"
        private const val KEY_S_LR = "s_lr"
        private const val KEY_S_CENTER = "s_center"
        private const val KEY_SQUEEZE_ENABLED = "squeeze_enabled"
        private const val KEY_SQUEEZE_PRESSURE = "squeeze_pressure"
        private const val KEY_SQUEEZE_SLOPE = "squeeze_slope"
        private const val KEY_SQUEEZE_RELEASE = "squeeze_release"
        private const val KEY_SQUEEZE_TIMEOUT = "squeeze_timeout"
        private const val KEY_SQUEEZE_REF = "squeeze_ref"
        private const val KEY_SQUEEZE_BLANKING = "squeeze_blanking"
        private const val KEY_CAL_CYCLES = "cal_cycles"
        private const val KEY_CAL_BASELINE_SEC = "cal_baseline_sec"
        private const val KEY_CAL_SETTLE_PRESSURE = "cal_settle_pressure"
        private const val KEY_CAL_SETTLE_SLOPE = "cal_settle_slope"
        private const val KEY_CAL_TIMEOUT = "cal_timeout"
        private const val KEY_CAL_MIN_PEAK = "cal_min_peak"
        private const val KEY_PEEK_START = "peek_start"
        private const val KEY_PEEK_FULL = "peek_full"
        private const val KEY_POP_THRESHOLD = "pop_threshold"
        private const val KEY_BUTTON_THRESHOLD = "button_threshold"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_SENSOR_DELAY = "sensor_delay"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
    }
}
