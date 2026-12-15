package dev.forbesii.touchez.engine

enum class EngineState {
    IDLE,
    TOUCH_ACTIVE,
    SQUEEZE_ACTIVE,
    RECOVERING
}

enum class SensorDelayMode(val label: String) {
    FASTEST("Fastest"),
    GAME("Game"),
    UI("UI")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class TouchContact(
    val activePointers: Int = 0,
    val u: Float = 0.5f,
    val v: Float = 0.5f
)

data class EngineConfig(
    // Physics & Leak Compensation
    val tauSec: Double = 0.56,
    val sensitivityGain: Float = 1.0f,
    val deadzoneHpa: Double = 0.08,
    val outputSmoothingAlpha: Double = 0.45,
    val calibrationRefForce255: Int = 200,
    val spatialCompensationEnabled: Boolean = true,
    val spatialMap: SpatialMap = SpatialMap(),
    val transientCompensationEnabled: Boolean = true,
    val transientAlphaScale: Float = 1.0f,
    val transientAlphaMap: TransientAlphaMap = TransientAlphaMap(),
    val releaseLpTauSec: Double = 0.08,
    val isCalibrated: Boolean = false,

    // Idle Settling & Touch Quiet Bleed
    val idlePressureThresholdHpa: Double = 0.15,
    val idleSlopeThresholdHpaPerSec: Double = 0.45,
    val idleWindowRangeHpa: Double = 0.16,
    val idleSettleDurationSec: Double = 0.15,
    val idleBleedTauSec: Double = 0.35,
    val touchQuietPressureHpa: Double = 0.025,
    val lightRestPeakRefFraction: Double = 0.12,
    val postReleaseResidualRefFraction: Double = 0.20,
    val touchResidualBleedTauSec: Double = 0.25,

    // Baseline Auto-Adjustment
    val baselineMode: BaselineMode = BaselineMode.HYBRID,
    val baselineGateHpa: Double = 0.15,
    val baselineEmaTauSec: Double = 3.0,
    val baselineStillnessRelockSec: Double = 1.5,
    val baselineStillnessRangeHpa: Double = 0.16,
    val baselineStillnessSlopeHpaPerSec: Double = 0.15,
    val preTouchWindowMs: Int = 500,
    val preTouchGuardMs: Int = 50,
    val preTouchMaxRangeHpa: Double = 0.18,
    val preTouchMaxSlopeHpaPerSec: Double = 0.20,
    val preTouchQuietGapSec: Double = 1.5,

    // Bezel Squeeze Detection (negative pressure on squeeze, positive on release)
    val bezelSqueezeEnabled: Boolean = true,
    val squeezePressureThresholdHpa: Double = 0.35,
    val squeezeSlopeThresholdHpaPerSec: Double = 1.2,
    val squeezeReleaseThresholdHpa: Double = 0.15,
    val squeezeTimeoutSec: Double = 5.0,
    val squeezeRefHpa: Double = 3.5,
    val squeezeBlankingAfterTouchUpSec: Double = 0.20,

    // 3-Stage Calibration Check
    val calibrationCycles: Int = 2,
    val calBaselineCaptureSec: Double = 1.0,
    val calSettlePressureHpa: Double = 0.15,
    val calSettleFraction: Double = 0.10,
    val calSettleSlopeHpaPerSec: Double = 0.15,
    val calSettleSlopeDurationSec: Double = 0.30,
    val calHoldMinSec: Double = 1.0,
    val calHoldTimeoutSec: Double = 2.5,
    val calReleaseCaptureSec: Double = 2.0,
    val calMinPeakHpa: Double = 0.25,

    // Demo & UI
    val peekStartForce: Int = 45,
    val peekFullForce: Int = 100,
    val popThresholdForce: Int = 180,
    val forceButtonThreshold: Int = 120,
    val hapticsEnabled: Boolean = true,
    val sensorDelayMode: SensorDelayMode = SensorDelayMode.FASTEST,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true
)

data class ForceSnapshot(
    val timestampSec: Double = 0.0,
    val sampleRateHz: Double = 0.0,
    val rawPressureHpa: Double = 0.0,
    val baselineHpa: Double = 0.0,
    val baselineMode: BaselineMode = BaselineMode.HYBRID,
    val lastPreTouchSnapStatus: String = "",
    val deltaPressureHpa: Double = 0.0,
    val dpDtHpaPerSec: Double = 0.0,
    val idleWindowSlopeHpaPerSec: Double = 0.0,
    val integratorHpaSec: Double = 0.0,
    val rawUnleakedHpa: Double = 0.0,
    val reconstructedHpa: Double = 0.0,
    val transientAlpha: Double = 0.0,
    val spatialRefHpa: Double = 4.55,
    val spatialRelativeGain: Double = 1.0,
    val forceFloat: Float = 0f,
    val force255: Int = 0,
    val state: EngineState = EngineState.IDLE,
    val touch: TouchContact = TouchContact(),
    val baselineReady: Boolean = false
)
