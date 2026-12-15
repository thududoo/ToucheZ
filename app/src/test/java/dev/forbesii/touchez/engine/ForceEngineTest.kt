package dev.forbesii.touchez.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

class ForceEngineTest {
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
    fun rawData1ReconstructsNormalAndHardTouchWithLeakCompensation() {
        val samples = loadCsv("RawData1.csv")
        val engine = ForceEngine(
            EngineConfig(
                tauSec = 0.5625,
                spatialCompensationEnabled = false,
                transientCompensationEnabled = false
            )
        )

        val normalRecon = ArrayList<Double>()
        val hardRecon = ArrayList<Double>()
        val hardForce255 = ArrayList<Int>()
        var forceAfterReleaseWhileNegative = -1

        for ((t, p) in samples) {
            val touchingNormal = t in 1.597..2.799
            val touchingHard = t in 4.052..5.230
            when {
                touchingNormal || touchingHard -> engine.updateTouch(TouchContact(1, 0.5f, 0.5f))
                else -> engine.updateTouch(TouchContact(0, 0.5f, 0.5f))
            }

            val snap = engine.onPressureSample(t, p)
            if (t in 1.72..2.68) {
                normalRecon.add(snap.reconstructedHpa)
            }
            if (t in 4.22..5.18) {
                hardRecon.add(snap.reconstructedHpa)
                hardForce255.add(snap.force255)
            }
            if (t in 5.45..5.60 && snap.deltaPressureHpa < -1.5) {
                forceAfterReleaseWhileNegative = snap.force255
            }
        }

        val normalMean = normalRecon.average()
        val hardMean = hardRecon.average()

        assertTrue("Normal plateau should be ~0.6-1.0 hPa, was $normalMean", normalMean in 0.55..1.05)
        assertTrue("Hard plateau should be ~4.0-5.1 hPa, was $hardMean", hardMean in 4.0..5.1)
        assertTrue("Hard/Normal ratio should exceed 4x, was ${hardMean / normalMean}", hardMean / normalMean > 4.0)
        assertTrue("Force255 must stay strongly positive near end of hard hold", hardForce255.last() > 120)
        assertEquals("Force must drop to 0 after release even while raw dP < -1.5 hPa", 0, forceAfterReleaseWhileNegative)
    }

    @Test
    fun detectsBezelSqueezeWithoutTouchAndKeepsStaticBaselineFixed() {
        val tracker = StaticBaselineTracker()
        val engine = ForceEngine(
            EngineConfig(tauSec = 0.56, baselineMode = BaselineMode.STATIC),
            initialTracker = tracker
        )

        val base = 1000.0
        var t = 0.0
        val dt = 0.025

        // Idle baseline capture + settle
        repeat(30) {
            t += dt
            engine.onPressureSample(t, base)
        }
        assertEquals(base, tracker.baselineHpa, 1e-6)

        // Simulate inverted bezel squeeze (frame bows out -> negative internal pressure):
        // x: 0 -> -3.0 hPa -> hold -> 0 hPa (positive release spike) -> recovery
        val tau = 0.56
        val decay = kotlin.math.exp(-dt / tau)
        var simDp = 0.0
        var prevX = 0.0
        var squeezeSnap = ForceSnapshot()
        var lastSnap = ForceSnapshot()

        for (step in 1..150) {
            t += dt
            val x = when {
                step <= 10 -> -0.30 * step       // rapid negative pressure drop (0 -> -3.0 hPa in 0.25s)
                step <= 30 -> -3.0               // hold squeeze
                step <= 35 -> -3.0 * (35 - step) / 5.0 // release (creates positive rebound)
                else -> 0.0                      // recovery tail
            }
            simDp = simDp * decay + (x - prevX)
            prevX = x
            lastSnap = engine.onPressureSample(t, base + simDp)
            if (step == 15) {
                squeezeSnap = lastSnap
            }
        }
        assertEquals(EngineState.SQUEEZE_ACTIVE, squeezeSnap.state)
        assertTrue(squeezeSnap.force255 > 40)

        assertEquals(EngineState.IDLE, lastSnap.state)
        assertEquals(0, lastSnap.force255)
        // Static baseline must remain untouched even after squeeze and recovery
        assertEquals(base, tracker.baselineHpa, 1e-6)
    }

    @Test
    fun screenTouchReleaseDoesNotFalseTriggerBezelSqueeze() {
        val samples = loadCsv("RawData1.csv")
        val engine = ForceEngine(EngineConfig(tauSec = 0.5625, bezelSqueezeEnabled = true))

        val statesAfterRelease = ArrayList<EngineState>()
        for ((t, p) in samples) {
            val touchingNormal = t in 1.597..2.799
            val touchingHard = t in 4.052..5.230
            engine.updateTouch(
                if (touchingNormal || touchingHard) TouchContact(1, 0.5f, 0.5f)
                else TouchContact(0, 0.5f, 0.5f)
            )
            val snap = engine.onPressureSample(t, p)
            if (t >= 2.80 && t <= 4.00 || t >= 5.23) {
                statesAfterRelease.add(snap.state)
            }
        }

        assertTrue(
            "Screen touch release must never false-trigger SQUEEZE_ACTIVE",
            statesAfterRelease.none { it == EngineState.SQUEEZE_ACTIVE }
        )
    }

    @Test
    fun twoStepPeekHoldPopSustainsForceWithoutSag() {
        val tauLeak = 0.563
        val tauHold = 0.252
        val alpha = tauLeak / tauHold - 1.0 // ~1.234
        val dt = 0.025
        val base = 1000.0

        val engine = ForceEngine(
            EngineConfig(
                tauSec = tauLeak,
                deadzoneHpa = 0.0,
                outputSmoothingAlpha = 0.85,
                spatialCompensationEnabled = true,
                spatialMap = SpatialMap(sCenter = 5.0),
                transientCompensationEnabled = true,
                transientAlphaMap = TransientAlphaMap(aCenter = alpha)
            )
        )

        // Idle settle
        var t = 0.0
        repeat(20) {
            t += dt
            engine.onPressureSample(t, base)
        }

        // Simulate Peek (0 -> 2.5 hPa, held 2.0s) -> Pop (2.5 -> 5.0 hPa, held 2.0s) -> Release (0)
        val decayHold = kotlin.math.exp(-dt / tauHold)
        var simDp = 0.0
        var prevF = 0.0
        val peekForces = ArrayList<Double>()
        val popForces = ArrayList<Double>()
        var postReleaseForce = -1

        engine.updateTouch(TouchContact(1, 0.5f, 0.5f))
        for (step in 1..240) {
            t += dt
            val fTrue = when {
                step <= 4 -> 2.5 * step / 4.0                // 100ms ramp to Peek (2.5 hPa)
                step <= 80 -> 2.5                            // hold Peek 2.0s
                step <= 84 -> 2.5 + 2.5 * (step - 80) / 4.0  // push to Pop (5.0 hPa)
                step <= 160 -> 5.0                           // hold Pop 2.0s
                step <= 163 -> 5.0 * (163 - step) / 3.0      // release
                else -> 0.0
            }
            if (step == 161) {
                engine.updateTouch(TouchContact(0, 0.5f, 0.5f))
            }
            simDp = simDp * decayHold + (1.0 + alpha) * (fTrue - prevF)
            prevF = fTrue

            val snap = engine.onPressureSample(t, base + simDp)
            if (step in 6..78) peekForces.add(snap.reconstructedHpa)
            if (step in 86..158) popForces.add(snap.reconstructedHpa)
            if (step == 180) postReleaseForce = snap.force255
        }

        val peekMax = peekForces.max()
        val peekMin = peekForces.min()
        val popMax = popForces.max()
        val popMin = popForces.min()

        assertTrue(
            "Peek must stay flat within +-10% over 2s hold (min=$peekMin, max=$peekMax)",
            peekMin > 2.25 && peekMax < 2.75
        )
        assertTrue(
            "Pop must stay flat near 5.0 hPa over 2s hold (min=$popMin, max=$popMax)",
            popMin > 4.50 && popMax < 5.50
        )
        assertEquals("Force must return to 0 after release", 0, postReleaseForce)
    }

    private fun smoothRamp(t: Double, t0: Double, t1: Double, v0: Double, v1: Double): Double {
        if (t <= t0) return v0
        if (t >= t1) return v1
        val u = (t - t0) / (t1 - t0)
        return v0 + (v1 - v0) * (3.0 * u * u - 2.0 * u * u * u)
    }

    private fun generateMockTwoPoleTrace(
        durationSec: Double,
        fsHz: Double = 40.0,
        tauLeak: Double = 0.56,
        alphaPress: Double = 0.90,
        alphaRel: Double = 0.0,
        asymRelScale: Double = 0.93,
        thermalRate: Double = 0.0,
        ambientDriftFn: (Double) -> Double = { 0.0 },
        noiseStd: Double = 0.02,
        seed: Long = 42L,
        forceFn: (Double) -> Double
    ): List<Pair<Double, Double>> {
        val rng = Random(seed)
        val dt = 1.0 / fsHz
        val n = (durationSec * fsHz).toInt()
        val tauHold = tauLeak / (1.0 + alphaPress)
        val tauRel = tauLeak / (1.0 + alphaRel)
        val decayHold = exp(-dt / tauHold)
        val decayRel = exp(-dt / tauRel)
        val decayLeak = exp(-dt / tauLeak)

        var pPos = 0.0
        var pNeg = 0.0
        var pTherm = 0.0
        var prevF = forceFn(0.0)
        val base = 1000.0
        val out = ArrayList<Pair<Double, Double>>(n)

        for (i in 0 until n) {
            val t = i * dt
            val f = forceFn(t)
            val df = f - prevF
            prevF = f
            if (df >= 0.0) {
                pPos = pPos * decayHold + (1.0 + alphaPress) * df
                pNeg *= decayRel
            } else {
                pPos *= decayHold
                pNeg = pNeg * decayRel + asymRelScale * (1.0 + alphaRel) * df
            }
            val tInput = if (f > 0.5) thermalRate else 0.0
            pTherm = pTherm * decayLeak + tInput * dt
            val p = base + ambientDriftFn(t) + pPos + pNeg + pTherm + rng.nextGaussian() * noiseStd
            out.add(t to p)
        }
        return out
    }

    @Test
    fun rawData4LightPressDoesNotDriftUpward() {
        val samples = loadCsv("RawData4_lightpress.csv")

        for ((u, v) in listOf(0.5f to 0.5f, 0.15f to 0.15f)) {
            val engine = ForceEngine(EngineConfig())
            var maxForceAfterSettle = -1
            var finalForce = -1

            for ((t, p) in samples) {
                engine.updateTouch(
                    if (t >= 1.80) TouchContact(1, u, v) else TouchContact(0, u, v)
                )
                val snap = engine.onPressureSample(t, p)
                if (t >= 6.0) {
                    maxForceAfterSettle = max(maxForceAfterSettle, snap.force255)
                }
                finalForce = snap.force255
            }

            assertTrue(
                "Force at ($u, $v) must stay <= 2 after t=6s (was $maxForceAfterSettle)",
                maxForceAfterSettle <= 2
            )
            assertEquals("Final force at ($u, $v) must be 0", 0, finalForce)
        }
    }

    @Test
    fun hardPressThenNonLiftingReleaseReturnsToSingleDigitsWithoutRatcheting() {
        val samples = generateMockTwoPoleTrace(
            durationSec = 10.5,
            asymRelScale = 0.93,
            thermalRate = 0.03,
            ambientDriftFn = { t -> 0.005 * max(0.0, t - 1.5) },
            seed = 42L
        ) { t ->
            when {
                t < 1.5 -> 0.0
                t < 1.8 -> smoothRamp(t, 1.5, 1.8, 0.0, 5.0)
                t < 3.0 -> 5.0
                t < 3.25 -> smoothRamp(t, 3.0, 3.25, 5.0, 0.0)
                t < 5.5 -> 0.0
                t < 5.8 -> smoothRamp(t, 5.5, 5.8, 0.0, 5.0)
                t < 7.0 -> 5.0
                t < 7.25 -> smoothRamp(t, 7.0, 7.25, 5.0, 0.0)
                else -> 0.0
            }
        }

        val engine = ForceEngine(EngineConfig())
        var peak1 = 0
        var peak2 = 0
        var postRel1At085s = -1
        var settled1 = -1
        var postRel2At085s = -1
        var settled2 = -1

        for ((t, p) in samples) {
            engine.updateTouch(
                if (t >= 1.45) TouchContact(1, 0.5f, 0.5f) else TouchContact(0, 0.5f, 0.5f)
            )
            val snap = engine.onPressureSample(t, p)
            if (t in 1.8..3.0) peak1 = max(peak1, snap.force255)
            if (t in 5.8..7.0) peak2 = max(peak2, snap.force255)
            if (t in 4.05..4.15) postRel1At085s = snap.force255
            if (t in 5.10..5.25) settled1 = snap.force255
            if (t in 8.05..8.15) postRel2At085s = snap.force255
            if (t in 9.40..9.60) settled2 = snap.force255
        }

        assertTrue("Cycle 1 peak must exceed 200 (was $peak1)", peak1 > 200)
        assertTrue("Cycle 2 peak must exceed 200 (was $peak2)", peak2 > 200)
        assertTrue("Cycle 1 force 0.85s after release must be < 10 (was $postRel1At085s)", postRel1At085s < 10)
        assertTrue("Cycle 2 force 0.85s after release must be < 10 (was $postRel2At085s)", postRel2At085s < 10)
        assertEquals("Cycle 1 must settle to 0 without lifting", 0, settled1)
        assertEquals("Cycle 2 must settle to 0 without ratcheting", 0, settled2)
    }

    @Test
    fun rapidPressLiftCyclesHaveNoPreSpikeRisingShelf() {
        val cycles = listOf(1.0 to 1.9, 2.6 to 3.5, 4.2 to 5.1, 5.8 to 6.7)
        val samples = generateMockTwoPoleTrace(
            durationSec = 7.2,
            asymRelScale = 0.92,
            noiseStd = 0.0,
            seed = 7L
        ) { t ->
            var valHpa = 0.0
            for ((a, b) in cycles) {
                if (t >= a + 0.075 && t < a + 0.225) {
                    valHpa = smoothRamp(t, a + 0.075, a + 0.225, 0.0, 5.0)
                } else if (t >= a + 0.225 && t < b) {
                    valHpa = 5.0
                } else if (t >= b && t < b + 0.12) {
                    valHpa = smoothRamp(t, b, b + 0.12, 5.0, 0.0)
                }
            }
            valHpa
        }

        val engine = ForceEngine(EngineConfig())
        var maxPreSpikeShelfCycle2To4 = 0
        val peaks = mutableListOf(0, 0, 0, 0)

        for ((t, p) in samples) {
            val touchDown = cycles.any { (a, b) -> t >= a && t < b }
            engine.updateTouch(
                if (touchDown) TouchContact(1, 0.5f, 0.5f) else TouchContact(0, 0.5f, 0.5f)
            )
            val snap = engine.onPressureSample(t, p)
            cycles.forEachIndexed { idx, (a, b) ->
                if (idx >= 1 && t >= a && t < a + 0.075) {
                    maxPreSpikeShelfCycle2To4 = max(maxPreSpikeShelfCycle2To4, snap.force255)
                }
                if (t in a..b) {
                    peaks[idx] = max(peaks[idx], snap.force255)
                }
            }
        }

        assertTrue(
            "Pre-spike touch window on cycles 2..4 must have no bump (was $maxPreSpikeShelfCycle2To4)",
            maxPreSpikeShelfCycle2To4 <= 2
        )
        for (idx in peaks.indices) {
            assertTrue("Cycle ${idx + 1} peak must reach >200 (was ${peaks[idx]})", peaks[idx] > 200)
        }
    }

    @Test
    fun peekLockEaseAndRepressAndHalfEaseHoldStayAccurate() {
        // Case A: Peek Lock (~115) -> ease to ~30 (<= 45) -> re-press back > 100
        val midPopSamples = generateMockTwoPoleTrace(
            durationSec = 5.5,
            asymRelScale = 0.95,
            noiseStd = 0.0,
            seed = 11L
        ) { t ->
            when {
                t < 1.5 -> 0.0
                t < 1.75 -> smoothRamp(t, 1.5, 1.75, 0.0, 2.7)
                t < 2.8 -> 2.7
                t < 3.05 -> smoothRamp(t, 2.8, 3.05, 2.7, 0.65)
                t < 3.6 -> 0.65
                t < 3.85 -> smoothRamp(t, 3.6, 3.85, 0.65, 2.8)
                else -> 2.8
            }
        }
        val engineA = ForceEngine(EngineConfig())
        var peekHold = 0
        var easeMin = 255
        var repressHold = 0
        for ((t, p) in midPopSamples) {
            engineA.updateTouch(if (t >= 1.45) TouchContact(1, 0.5f, 0.5f) else TouchContact(0, 0.5f, 0.5f))
            val snap = engineA.onPressureSample(t, p)
            if (t in 2.3..2.7) peekHold = snap.force255
            if (t in 3.2..3.58) easeMin = minOf(easeMin, snap.force255)
            if (t in 4.3..5.0) repressHold = snap.force255
        }
        assertTrue("Initial Peek Lock should hold >100 (was $peekHold)", peekHold > 100)
        assertTrue("Ease must drop below 45 dead-zone arm threshold (was $easeMin)", easeMin <= 45)
        assertTrue("Re-press must return past 100 to Pop (was $repressHold)", repressHold > 100)

        // Case B: Hard press (~215) -> ease halfway to Peek Lock (~115) & hold flat 3s
        val halfEaseSamples = generateMockTwoPoleTrace(
            durationSec = 6.5,
            asymRelScale = 0.95,
            noiseStd = 0.0,
            seed = 12L
        ) { t ->
            when {
                t < 1.5 -> 0.0
                t < 1.8 -> smoothRamp(t, 1.5, 1.8, 0.0, 5.0)
                t < 3.0 -> 5.0
                t < 3.25 -> smoothRamp(t, 3.0, 3.25, 5.0, 2.6)
                else -> 2.6
            }
        }
        val engineB = ForceEngine(EngineConfig())
        val halfHoldForces = ArrayList<Int>()
        for ((t, p) in halfEaseSamples) {
            engineB.updateTouch(if (t >= 1.45) TouchContact(1, 0.5f, 0.5f) else TouchContact(0, 0.5f, 0.5f))
            val snap = engineB.onPressureSample(t, p)
            if (t >= 3.8) halfHoldForces.add(snap.force255)
        }
        val minHalf = halfHoldForces.min()
        val maxHalf = halfHoldForces.max()
        assertTrue(
            "Half-eased hold must stay flat in 105..140 without bleeding down (min=$minHalf, max=$maxHalf)",
            minHalf >= 105 && maxHalf <= 140
        )
    }

    @Test
    fun slowReleaseFromHardPressDoesNotDropToZeroEarly() {
        val samples = generateMockTwoPoleTrace(
            durationSec = 9.0,
            alphaPress = 0.90,
            alphaRel = 0.90,
            asymRelScale = 1.0,
            noiseStd = 0.0
        ) { t ->
            when {
                t < 1.5 -> 0.0
                t < 1.8 -> smoothRamp(t, 1.5, 1.8, 0.0, 4.0)
                t < 3.3 -> 4.0
                t < 7.3 -> 4.0 * (1.0 - (t - 3.3) / 4.0)
                else -> 0.0
            }
        }

        val engine = ForceEngine(EngineConfig())
        var f65 = -1
        var f67 = -1
        var f69 = -1
        var f82 = -1

        for ((t, p) in samples) {
            engine.updateTouch(
                if (t >= 1.45) TouchContact(1, 0.5f, 0.5f) else TouchContact(0, 0.5f, 0.5f)
            )
            val snap = engine.onPressureSample(t, p)
            if (t in 6.48..6.52) f65 = snap.force255
            if (t in 6.68..6.72) f67 = snap.force255
            if (t in 6.88..6.92) f69 = snap.force255
            if (t in 8.18..8.22) f82 = snap.force255
        }

        assertTrue("Force at t=6.5s (true ~32/255) must stay in 24..44 (was $f65)", f65 in 24..44)
        assertTrue("Force at t=6.7s (true ~23/255) must stay in 15..35 (was $f67)", f67 in 15..35)
        assertTrue("Force at t=6.9s (true ~14/255) must stay in 7..25 (was $f69)", f69 in 7..25)
        assertEquals("Force after full release at t=8.2s must settle to 0", 0, f82)
    }

    @Test
    fun verySlowPressAndReleaseTracksWithoutBeingWipedByTouchQuiet() {
        val samples = generateMockTwoPoleTrace(
            durationSec = 16.0,
            alphaPress = 0.90,
            alphaRel = 0.90,
            asymRelScale = 1.0,
            noiseStd = 0.0
        ) { t ->
            when {
                t < 1.5 -> 0.0
                t < 7.5 -> 0.8 * (t - 1.5) / 6.0
                t < 8.5 -> 0.8
                t < 14.5 -> 0.8 * (1.0 - (t - 8.5) / 6.0)
                else -> 0.0
            }
        }

        val engine = ForceEngine(EngineConfig())
        var touchStartBaseline = Double.NaN
        var maxBaselineDriftWhileTouching = 0.0
        var holdPeak = 0
        var f120 = -1
        var f155 = -1

        for ((t, p) in samples) {
            val touching = t >= 1.45
            engine.updateTouch(
                if (touching) TouchContact(1, 0.5f, 0.5f) else TouchContact(0, 0.5f, 0.5f)
            )
            val snap = engine.onPressureSample(t, p)
            if (touching && t >= 1.50) {
                if (touchStartBaseline.isNaN()) {
                    touchStartBaseline = snap.baselineHpa
                } else {
                    maxBaselineDriftWhileTouching = max(
                        maxBaselineDriftWhileTouching,
                        abs(snap.baselineHpa - touchStartBaseline)
                    )
                }
            }
            if (t in 7.5..8.5) holdPeak = max(holdPeak, snap.force255)
            if (t in 11.98..12.02) f120 = snap.force255
            if (t in 15.48..15.52) f155 = snap.force255
        }

        assertTrue(
            "Baseline must remain frozen while touching (drift=$maxBaselineDriftWhileTouching)",
            maxBaselineDriftWhileTouching <= 1e-9
        )
        assertTrue("Very slow press peak during hold must be in 27..39 (was $holdPeak)", holdPeak in 27..39)
        assertTrue("Mid-release at t=12.0s (true ~11/255) must stay in 6..18 (was $f120)", f120 in 6..18)
        assertEquals("Force after full release at t=15.5s must settle to 0", 0, f155)
    }

    @Test
    fun rawData5SlowPressBuildsForceWithoutBaselineDrag() {
        val samples = loadCsv("RawData5_slowpressrelease.csv")
        val engine = ForceEngine(EngineConfig())

        var ev1BaseStart = Double.NaN
        var ev2BaseStart = Double.NaN
        var maxBaselineDriftWhileTouching = 0.0
        var ev1Peak = 0
        var ev2Peak = 0

        for ((t, p) in samples) {
            val inEvent1 = t in 3.5..18.5
            val inEvent2 = t in 27.0..50.0
            engine.updateTouch(
                if (inEvent1 || inEvent2) TouchContact(1, 0.5f, 0.5f) else TouchContact(0, 0.5f, 0.5f)
            )
            val snap = engine.onPressureSample(t, p)
            if (inEvent1) {
                if (ev1BaseStart.isNaN()) {
                    ev1BaseStart = snap.baselineHpa
                } else {
                    maxBaselineDriftWhileTouching = max(
                        maxBaselineDriftWhileTouching,
                        abs(snap.baselineHpa - ev1BaseStart)
                    )
                }
            } else if (inEvent2) {
                if (ev2BaseStart.isNaN()) {
                    ev2BaseStart = snap.baselineHpa
                } else {
                    maxBaselineDriftWhileTouching = max(
                        maxBaselineDriftWhileTouching,
                        abs(snap.baselineHpa - ev2BaseStart)
                    )
                }
            }
            if (t in 3.5..11.0) ev1Peak = max(ev1Peak, snap.force255)
            if (t in 27.0..36.0) ev2Peak = max(ev2Peak, snap.force255)
        }

        assertTrue(
            "Baseline must remain frozen during both RawData5 events (drift=$maxBaselineDriftWhileTouching)",
            maxBaselineDriftWhileTouching <= 1e-9
        )
        assertTrue("Event 1 slow press peak must reach >= 25 (was $ev1Peak)", ev1Peak >= 25)
        assertTrue("Event 2 slow press peak must reach >= 25 (was $ev2Peak)", ev2Peak >= 25)
    }
}
