package dev.forbesii.touchez.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import dev.forbesii.touchez.engine.CalibrationController
import dev.forbesii.touchez.engine.CalibrationUiState
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.ForceEngine
import dev.forbesii.touchez.engine.ForceSnapshot
import dev.forbesii.touchez.engine.TouchContact
import dev.forbesii.touchez.platform.BarometerDataSource
import dev.forbesii.touchez.platform.HapticsController
import dev.forbesii.touchez.platform.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WaveformPoint(
    val timestampSec: Double,
    val rawDpHpa: Double,
    val force255: Int
)

class ForceViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepository = SettingsRepository(application)
    private val barometerDataSource = BarometerDataSource(application)
    val haptics = HapticsController(application)

    private val initialConfig = settingsRepository.load()
    private val forceEngine = ForceEngine(initialConfig)
    private val calibrationController = CalibrationController()

    private val waveformBuffer = ArrayDeque<WaveformPoint>(MAX_WAVEFORM_POINTS)
    private var sensorsActive = false

    val hasBarometer: Boolean
        get() = barometerDataSource.hasBarometer

    private val _config = MutableStateFlow(initialConfig)
    val config: StateFlow<EngineConfig> = _config.asStateFlow()

    private val _snapshot = MutableStateFlow(ForceSnapshot())
    val snapshot: StateFlow<ForceSnapshot> = _snapshot.asStateFlow()

    private val _waveform = MutableStateFlow<List<WaveformPoint>>(emptyList())
    val waveform: StateFlow<List<WaveformPoint>> = _waveform.asStateFlow()

    private val _calibrationState = MutableStateFlow(calibrationController.currentState)
    val calibrationState: StateFlow<CalibrationUiState> = _calibrationState.asStateFlow()

    init {
        haptics.enabled = initialConfig.hapticsEnabled
    }

    fun startSensors() {
        sensorsActive = true
        barometerDataSource.register(_config.value.sensorDelayMode, ::onPressureSample)
    }

    fun stopSensors() {
        sensorsActive = false
        barometerDataSource.unregister()
    }

    fun onTouchEvent(contact: TouchContact) {
        forceEngine.updateTouch(contact)
        if (calibrationController.isActive()) {
            _calibrationState.value = calibrationController.onTouchEvent(contact)
        }
    }

    private fun onPressureSample(timestampSec: Double, pressureHpa: Double) {
        val snap = forceEngine.onPressureSample(timestampSec, pressureHpa)
        _snapshot.value = snap

        if (waveformBuffer.size >= MAX_WAVEFORM_POINTS) {
            waveformBuffer.removeFirst()
        }
        waveformBuffer.addLast(
            WaveformPoint(
                timestampSec = snap.timestampSec,
                rawDpHpa = snap.deltaPressureHpa,
                force255 = snap.force255
            )
        )
        if (_waveform.subscriptionCount.value > 0) {
            _waveform.value = waveformBuffer.toList()
        }

        if (calibrationController.isActive()) {
            val calState = calibrationController.onPressureSample(timestampSec, pressureHpa)
            _calibrationState.value = calState
            if (calState.justBecameReadyToRelease) {
                haptics.calibrationReady()
            }
        }
    }

    fun updateConfig(transform: (EngineConfig) -> EngineConfig) {
        val prevDelay = _config.value.sensorDelayMode
        val updated = transform(_config.value)
        _config.value = updated
        haptics.enabled = updated.hapticsEnabled
        forceEngine.updateConfig(updated)
        settingsRepository.save(updated)
        if (sensorsActive && updated.sensorDelayMode != prevDelay) {
            barometerDataSource.register(updated.sensorDelayMode, ::onPressureSample)
        }
    }

    fun resetSettingsToDefaults() {
        val prevDelay = _config.value.sensorDelayMode
        val defaults = settingsRepository.clearToDefaults()
        _config.value = defaults
        haptics.enabled = defaults.hapticsEnabled
        forceEngine.updateConfig(defaults)
        if (sensorsActive && defaults.sensorDelayMode != prevDelay) {
            barometerDataSource.register(defaults.sensorDelayMode, ::onPressureSample)
        }
    }

    fun rezeroBaseline() {
        waveformBuffer.clear()
        _waveform.value = emptyList()
        forceEngine.requestRezeroBaseline()
    }

    fun startCalibration() {
        calibrationController.start(_config.value)
        _calibrationState.value = calibrationController.currentState
    }

    fun cancelCalibration() {
        calibrationController.cancel()
        _calibrationState.value = calibrationController.currentState
    }

    fun applyCalibrationResult() {
        val result = _calibrationState.value.result ?: return
        updateConfig { current -> result.applyTo(current) }
        forceEngine.setBaselineImmediate(result.baselineHpa)
        calibrationController.cancel()
        _calibrationState.value = calibrationController.currentState
    }

    override fun onCleared() {
        super.onCleared()
        barometerDataSource.unregister()
    }

    companion object {
        private const val MAX_WAVEFORM_POINTS = 200
    }
}
