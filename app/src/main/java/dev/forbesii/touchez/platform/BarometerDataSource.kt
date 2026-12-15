package dev.forbesii.touchez.platform

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dev.forbesii.touchez.engine.SensorDelayMode

class BarometerDataSource(context: Context) {
    private val sensorManager: SensorManager? = context.getSystemService(SensorManager::class.java)
    private val pressureSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PRESSURE)

    val hasBarometer: Boolean
        get() = pressureSensor != null

    private var activeListener: SensorEventListener? = null

    fun register(
        delayMode: SensorDelayMode,
        onSample: (timestampSec: Double, pressureHpa: Double) -> Unit
    ) {
        unregister()
        val manager = sensorManager ?: return
        val sensor = pressureSensor ?: return

        val samplingPeriodUs = when (delayMode) {
            SensorDelayMode.FASTEST -> SensorManager.SENSOR_DELAY_FASTEST
            SensorDelayMode.GAME -> SensorManager.SENSOR_DELAY_GAME
            SensorDelayMode.UI -> SensorManager.SENSOR_DELAY_UI
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_PRESSURE && event.values.isNotEmpty()) {
                    val timestampSec = event.timestamp / 1_000_000_000.0
                    val pressureHpa = event.values[0].toDouble()
                    onSample(timestampSec, pressureHpa)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        activeListener = listener
        manager.registerListener(listener, sensor, samplingPeriodUs)
    }

    fun unregister() {
        val listener = activeListener ?: return
        sensorManager?.unregisterListener(listener)
        activeListener = null
    }
}
