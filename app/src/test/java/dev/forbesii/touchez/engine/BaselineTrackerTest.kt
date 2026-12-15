package dev.forbesii.touchez.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp

class BaselineTrackerTest {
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
    fun rawData3RestingDoesNotDriftAndStaysIdleInHybridAndMovingAvg() {
        val samples = loadCsv("RawData3_baseline.csv")
        val tailAmbientMean = samples.takeLast(80).map { it.second }.average()

        for (mode in listOf(BaselineMode.HYBRID, BaselineMode.GATED_MOVING_AVG)) {
            val engine = ForceEngine(EngineConfig(baselineMode = mode))
            var idleCount = 0
            var readyCount = 0
            var maxAbsRecon = 0.0
            var lastSnap = ForceSnapshot()

            for ((t, p) in samples) {
                lastSnap = engine.onPressureSample(t, p)
                if (lastSnap.baselineReady) {
                    readyCount++
                    if (lastSnap.state == EngineState.IDLE) {
                        idleCount++
                    }
                    maxAbsRecon = maxOf(maxAbsRecon, abs(lastSnap.reconstructedHpa))
                }
            }

            val idleFraction = idleCount.toDouble() / readyCount
            assertTrue(
                "Mode $mode should spend >=95% of RawData3 in IDLE, was ${idleFraction * 100}%",
                idleFraction >= 0.95
            )
            assertTrue(
                "Mode $mode reconstructed x should stay near 0 (max=$maxAbsRecon)",
                maxAbsRecon < 0.20
            )
            assertEquals(
                "Mode $mode final baseline should track weather drift",
                tailAmbientMean,
                lastSnap.baselineHpa,
                0.025
            )
            assertEquals(0, lastSnap.force255)
        }
    }

    @Test
    fun stillnessRelockRecoversAfterLargeStepShift() {
        val dt = 0.025
        var t = 0.0
        val startP = 1000.0
        val shiftedP = 1000.60 // +0.60 hPa > 0.15 hPa gate

        for (mode in listOf(BaselineMode.GATED_MOVING_AVG, BaselineMode.HYBRID)) {
            val engine = ForceEngine(EngineConfig(baselineMode = mode))
            t = 0.0
            repeat(30) {
                t += dt
                engine.onPressureSample(t, startP)
            }
            var snap = ForceSnapshot()
            // Sudden step shift, then stay flat for 2.0s (past 1.5s stillness relock)
            repeat(85) {
                t += dt
                snap = engine.onPressureSample(t, shiftedP)
            }

            assertEquals(EngineState.IDLE, snap.state)
            assertEquals(shiftedP, snap.baselineHpa, 0.02)
            assertEquals(0.0, snap.reconstructedHpa, 0.05)
        }
    }

    @Test
    fun preTouch500MsSnapsCleanlyAndIgnoresGuardBandSpike() {
        val engine = ForceEngine(EngineConfig(baselineMode = BaselineMode.PRE_TOUCH_500MS))
        val dt = 0.025
        var t = 0.0

        // Initial baseline at 1000.0
        repeat(20) {
            t += dt
            engine.onPressureSample(t, 1000.0)
        }

        // Ambient shifts to 1000.40 and stays flat for 1.6s (> preTouchQuietGapSec = 1.5s)
        val shifted = 1000.40
        repeat(64) {
            t += dt
            engine.onPressureSample(t, shifted)
        }
        // Inject a pre-contact bump inside the final 50ms guard band
        t += dt
        engine.onPressureSample(t, shifted + 0.35)

        // Touch down! Guard band excludes the final 50ms spike and snaps cleanly to 1000.40
        engine.updateTouch(TouchContact(1, 0.5f, 0.5f))
        t += dt
        val pressSnap = engine.onPressureSample(t, shifted + 3.0)

        assertTrue(
            "Expected pre-touch snap accepted, got '${pressSnap.lastPreTouchSnapStatus}'",
            pressSnap.lastPreTouchSnapStatus.startsWith("Snapped")
        )
        assertEquals(shifted, pressSnap.baselineHpa, 0.01)
        assertTrue(
            "Expected rawUnleakedHpa in 2.8..3.3, was ${pressSnap.rawUnleakedHpa}",
            pressSnap.rawUnleakedHpa in 2.8..3.3
        )
    }

    @Test
    fun rapidDoubleTapSkipsPreTouchSnapAndPreservesLeakState() {
        val tau = 0.56
        val dt = 0.025
        val decay = exp(-dt / tau)
        val base = 1000.0

        val engine = ForceEngine(
            EngineConfig(
                tauSec = tau,
                baselineMode = BaselineMode.HYBRID,
                transientCompensationEnabled = false,
                spatialCompensationEnabled = false
            )
        )

        var t = 0.0
        repeat(30) {
            t += dt
            engine.onPressureSample(t, base)
        }

        var simDp = 0.0
        var prevX = 0.0

        // Press 1: 4.0 hPa for 1.0s
        engine.updateTouch(TouchContact(1, 0.5f, 0.5f))
        for (i in 1..40) {
            t += dt
            val x = 4.0
            simDp = simDp * decay + (x - prevX)
            prevX = x
            engine.onPressureSample(t, base + simDp)
        }

        // Release 1 for only 0.35s (14 samples): dp is still strongly negative (~ -1.8 hPa)
        engine.updateTouch(TouchContact(0, 0.5f, 0.5f))
        for (i in 1..14) {
            t += dt
            val x = 0.0
            simDp = simDp * decay + (x - prevX)
            prevX = x
            engine.onPressureSample(t, base + simDp)
        }

        // Rapid Press 2: light 1.0 hPa press while previous tail is recovering
        engine.updateTouch(TouchContact(1, 0.5f, 0.5f))
        var tap2Snap = ForceSnapshot()
        for (i in 1..20) {
            t += dt
            val x = 1.0
            simDp = simDp * decay + (x - prevX)
            prevX = x
            tap2Snap = engine.onPressureSample(t, base + simDp)
        }

        assertEquals("Skipped: rapid tap", tap2Snap.lastPreTouchSnapStatus)
        assertEquals(base, tap2Snap.baselineHpa, 0.02)
        // Reconstructed force on tap 2 must stay accurate (~1.0 hPa), NOT phantom-boosted by -1.8 hPa tail!
        assertEquals(1.0, tap2Snap.reconstructedHpa, 0.15)
    }

    @Test
    fun hybridModePreservesRawData1AccuracyAndDoesNotBiasBaselineOnHolds() {
        val samples = loadCsv("RawData1.csv")
        val engine = ForceEngine(
            EngineConfig(
                tauSec = 0.5625,
                baselineMode = BaselineMode.HYBRID,
                spatialCompensationEnabled = false,
                transientCompensationEnabled = false
            )
        )

        val normalRecon = ArrayList<Double>()
        val hardRecon = ArrayList<Double>()
        var falseSqueeze = false

        for ((t, p) in samples) {
            val touching = (t in 1.597..2.799) || (t in 4.052..5.230)
            engine.updateTouch(if (touching) TouchContact(1, 0.5f, 0.5f) else TouchContact(0, 0.5f, 0.5f))
            val snap = engine.onPressureSample(t, p)
            if (snap.state == EngineState.SQUEEZE_ACTIVE) falseSqueeze = true
            if (t in 1.72..2.68) normalRecon.add(snap.reconstructedHpa)
            if (t in 4.22..5.18) hardRecon.add(snap.reconstructedHpa)
        }

        assertTrue("No false squeeze allowed in RawData1", !falseSqueeze)
        assertTrue("Hard/Normal ratio > 4x", hardRecon.average() / normalRecon.average() > 4.0)
        assertTrue("Hard plateau > 3.8 hPa", hardRecon.average() > 3.8)
    }
}
