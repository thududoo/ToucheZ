package dev.forbesii.touchez.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationControllerTest {
    private fun loadCsv(resourceName: String): List<Pair<Double, Double>> {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resourceName)) {
            "Missing test resource: $resourceName"
        }
        return stream.bufferedReader().useLines { lines ->
            lines.drop(1)
                .filter { it.isNotBlank() }
                .map { line ->
                    val parts = line.split(",")
                    parts[0].toDouble() to parts[1].toDouble()
                }
                .toList()
        }
    }

    @Test
    fun calibratesTauAndFivePointSpatialMapFromRawData2() {
        val samples = loadCsv("RawData2_4corner.csv")

        // Order recorded in RawData2_4corner.csv: UL, LR, UR, LL, CENTER
        val recordedOrder = listOf(
            CalibrationTarget.UL,
            CalibrationTarget.LR,
            CalibrationTarget.UR,
            CalibrationTarget.LL,
            CalibrationTarget.CENTER
        )
        val controller = CalibrationController(targetsOrder = recordedOrder)

        // Note: in RawData2_4corner.csv, gap between UR release (12.64s) and LL press (14.52s) is ~1.88s.
        val config = EngineConfig(
            calibrationCycles = 1,
            calReleaseCaptureSec = 1.75
        )
        controller.start(config)

        // Exact touch windows for the 5 events in RawData2_4corner.csv
        data class EventWindow(val target: CalibrationTarget, val tDown: Double, val tUp: Double)
        val windows = listOf(
            EventWindow(CalibrationTarget.UL, 0.945, 3.224),
            EventWindow(CalibrationTarget.LR, 5.503, 7.958),
            EventWindow(CalibrationTarget.UR, 10.312, 12.641),
            EventWindow(CalibrationTarget.LL, 14.520, 17.049),
            EventWindow(CalibrationTarget.CENTER, 19.028, 21.156)
        )

        // Shift timestamps by +0.35s for initial baseline capture (RawData2 starts touching at 0.945s)
        // Wait: 0.04s to 0.945s is 0.90s; let's prepend 0.3s of baseline samples at 1000.175 hPa
        val padded = ArrayList<Pair<Double, Double>>(samples.size + 12)
        val firstBase = samples.take(20).map { it.second }.average()
        for (i in 12 downTo 1) {
            padded.add((samples.first().first - i * 0.025) to firstBase)
        }
        padded.addAll(samples)

        var readyToReleaseTriggeredCount = 0
        for ((t, p) in padded) {
            val active = windows.firstOrNull { t in it.tDown..it.tUp }
            if (active != null) {
                controller.onTouchEvent(TouchContact(1, active.target.u, active.target.v))
            } else {
                controller.onTouchEvent(TouchContact(0, 0.5f, 0.5f))
            }
            val state = controller.onPressureSample(t, p)
            if (state.justBecameReadyToRelease) {
                readyToReleaseTriggeredCount++
            }
        }

        val finalState = controller.currentState
        assertEquals(CalibrationPhase.COMPLETED, finalState.phase)
        assertEquals(5, readyToReleaseTriggeredCount)

        val result = finalState.result
        assertNotNull(result)
        result!!

        assertEquals(1000.175, result.baselineHpa, 0.05)
        assertTrue("Fitted tau should be in [0.50, 0.62] s, was ${result.tauSec}", result.tauSec in 0.50..0.62)

        val map = result.spatialMap
        val maxCorner = maxOf(map.sUL, map.sUR, map.sLL, map.sLR)
        assertTrue(
            "Center sensitivity (${map.sCenter}) should exceed all corners (max=$maxCorner)",
            map.sCenter > maxCorner
        )
        // Verify UL is stiffer (smaller hPa) than LR as observed in RawData2_4corner.csv
        assertTrue("UL (${map.sUL}) should be lower than LR (${map.sLR})", map.sUL < map.sLR)

        val alphaMap = result.transientAlphaMap
        assertTrue(
            "Center transient alpha (${alphaMap.aCenter}) should exceed top corners (UL=${alphaMap.aUL}, UR=${alphaMap.aUR})",
            alphaMap.aCenter > maxOf(alphaMap.aUL, alphaMap.aUR)
        )

        assertTrue("Noise std (${result.noiseStdHpa}) should be positive", result.noiseStdHpa > 0.0)
        val applied = result.applyTo(EngineConfig())
        assertTrue("applyTo should mark isCalibrated true", applied.isCalibrated)
        assertTrue("Calibrated deadzone out of range: ${applied.deadzoneHpa}", applied.deadzoneHpa in 0.04..0.16)
        assertTrue("Calibrated idle range out of range: ${applied.idleWindowRangeHpa}", applied.idleWindowRangeHpa in 0.08..0.30)
        assertTrue(
            "Calibrated idle slope out of range: ${applied.idleSlopeThresholdHpaPerSec}",
            applied.idleSlopeThresholdHpaPerSec in 0.25..0.85
        )
        assertTrue("Calibrated squeezeRef out of range: ${applied.squeezeRefHpa}", applied.squeezeRefHpa in 1.5..8.0)

        // Replay RawData2 Center press through ForceEngine with calibrated profile and verify hold sustain
        val engine = ForceEngine(applied)
        engine.setBaselineImmediate(result.baselineHpa)

        val centerRecon = ArrayList<Double>()
        for ((t, p) in samples) {
            if (t < 18.5) continue
            val touching = t in 19.028..21.156
            engine.updateTouch(
                if (touching) TouchContact(1, 0.5f, 0.5f) else TouchContact(0, 0.5f, 0.5f)
            )
            val snap = engine.onPressureSample(t, p)
            if (t in 19.15..20.85) {
                centerRecon.add(snap.reconstructedHpa)
            }
        }
        val centerPeak = centerRecon.max()
        val centerSettled = centerRecon.takeLast(12).average()
        assertTrue(
            "Calibrated 2-pole center hold should sustain >= 85% of peak (settled=$centerSettled, peak=$centerPeak)",
            centerSettled / centerPeak >= 0.85
        )
    }
}
