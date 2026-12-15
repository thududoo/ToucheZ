package dev.forbesii.touchez.engine

import kotlin.math.max

/**
 * Evaluates a smooth 5-point bilinear + rectangular plate-bubble surface at normalized
 * screen coordinates (u, v) in [0, 1]^2.
 */
internal fun evaluateFivePointSurface(
    u: Float,
    v: Float,
    vUL: Double,
    vUR: Double,
    vLL: Double,
    vLR: Double,
    vCenter: Double,
    margin: Double
): Double {
    val halfSpan = max(0.5 - margin, 1e-3)
    val xi = ((u.toDouble() - 0.5) / halfSpan).coerceIn(-1.0, 1.0)
    val eta = ((v.toDouble() - 0.5) / halfSpan).coerceIn(-1.0, 1.0)

    val bilinear = 0.25 * (
        (1.0 - xi) * (1.0 - eta) * vUL +
            (1.0 + xi) * (1.0 - eta) * vUR +
            (1.0 - xi) * (1.0 + eta) * vLL +
            (1.0 + xi) * (1.0 + eta) * vLR
        )
    val cornerMean = 0.25 * (vUL + vUR + vLL + vLR)
    val bubble = (vCenter - cornerMean) * (1.0 - xi * xi) * (1.0 - eta * eta)
    return bilinear + bubble
}

/**
 * Smooth 5-point 2D spatial sensitivity surface g(u, v) in hPa per reference-force unit.
 *
 * Symmetric fallback defaults are provided so the app works out-of-the-box; running
 * calibration overwrites these with your device's measured 5-point glass stiffness surface.
 */
data class SpatialMap(
    val sUL: Double = 3.00,
    val sUR: Double = 3.00,
    val sLL: Double = 3.00,
    val sLR: Double = 3.00,
    val sCenter: Double = 4.50,
    val margin: Double = 0.15,
    val minSensitivityHpa: Double = 0.25
) {
    /**
     * Evaluates the calibrated sensitivity g(u, v) at normalized screen coordinates (u, v) in [0, 1]^2.
     */
    fun sensitivityAt(u: Float, v: Float): Double {
        return max(
            evaluateFivePointSurface(u, v, sUL, sUR, sLL, sLR, sCenter, margin),
            minSensitivityHpa
        )
    }

    /**
     * Returns sensitivity relative to the screen center (1.0 at center).
     */
    fun relativeGainAt(u: Float, v: Float): Double {
        return sensitivityAt(u, v) / max(sCenter, minSensitivityHpa)
    }
}

/**
 * Smooth 5-point 2D transient overshoot factor alpha(u, v) = tau_leak / tau_hold - 1.
 *
 * Compensates for adiabatic heating and local chamber pocket equalization so constant holds
 * stay flat from the first sample without sagging.
 */
data class TransientAlphaMap(
    val aUL: Double = 0.20,
    val aUR: Double = 0.20,
    val aLL: Double = 0.20,
    val aLR: Double = 0.20,
    val aCenter: Double = 0.90,
    val margin: Double = 0.15
) {
    fun alphaAt(u: Float, v: Float): Double {
        return evaluateFivePointSurface(u, v, aUL, aUR, aLL, aLR, aCenter, margin)
            .coerceIn(0.0, 2.0)
    }
}
