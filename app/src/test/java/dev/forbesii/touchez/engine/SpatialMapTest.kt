package dev.forbesii.touchez.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialMapTest {
    @Test
    fun evaluatesExactValuesAtAllFiveCalibrationPoints() {
        val map = SpatialMap(
            sUL = 2.46,
            sUR = 2.95,
            sLL = 3.27,
            sLR = 3.47,
            sCenter = 4.55,
            margin = 0.15
        )

        assertEquals(2.46, map.sensitivityAt(0.15f, 0.15f), 1e-6)
        assertEquals(2.95, map.sensitivityAt(0.85f, 0.15f), 1e-6)
        assertEquals(3.27, map.sensitivityAt(0.15f, 0.85f), 1e-6)
        assertEquals(3.47, map.sensitivityAt(0.85f, 0.85f), 1e-6)
        assertEquals(4.55, map.sensitivityAt(0.50f, 0.50f), 1e-6)
        assertEquals(1.0, map.relativeGainAt(0.50f, 0.50f), 1e-6)
    }

    @Test
    fun clampsOutsideTargetsAndEnforcesMinimumFloor() {
        val map = SpatialMap(
            sUL = 0.05,
            sUR = 2.0,
            sLL = 2.0,
            sLR = 2.0,
            sCenter = 4.0,
            margin = 0.15,
            minSensitivityHpa = 0.25
        )

        // Extreme corner (0, 0) clamps to UL target (0.15, 0.15) and enforces min floor 0.25
        assertEquals(0.25, map.sensitivityAt(0.0f, 0.0f), 1e-6)
        assertEquals(map.sensitivityAt(0.85f, 0.85f), map.sensitivityAt(1.0f, 1.0f), 1e-6)
        // Center must exceed corners
        assertTrue(map.sensitivityAt(0.5f, 0.5f) > map.sensitivityAt(0.85f, 0.85f))
    }

    @Test
    fun transientAlphaMapEvaluatesExactPointsAndClamps() {
        val alphaMap = TransientAlphaMap(
            aUL = 0.11,
            aUR = 0.13,
            aLL = 0.42,
            aLR = 0.22,
            aCenter = 2.40,
            margin = 0.15
        )
        assertEquals(0.11, alphaMap.alphaAt(0.15f, 0.15f), 1e-6)
        assertEquals(0.13, alphaMap.alphaAt(0.85f, 0.15f), 1e-6)
        assertEquals(0.42, alphaMap.alphaAt(0.15f, 0.85f), 1e-6)
        assertEquals(0.22, alphaMap.alphaAt(0.85f, 0.85f), 1e-6)
        assertEquals(2.0, alphaMap.alphaAt(0.50f, 0.50f), 1e-6)
    }
}
