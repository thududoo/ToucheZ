package dev.forbesii.touchez.engine

import kotlin.math.max
import kotlin.math.min

data class TimedPressure(val t: Double, val p: Double)

data class WindowStats(
    val count: Int,
    val spanSec: Double,
    val mean: Double,
    val range: Double,
    val robustSlope: Double
)

/**
 * Fixed-horizon rolling buffer of timestamped pressure readings used for robust windowed
 * derivatives, stillness detection, and pre-touch baseline snapshots.
 */
class PressureHistory(
    private val maxDurationSec: Double = 4.5
) {
    private val buffer = ArrayDeque<TimedPressure>()

    fun add(t: Double, p: Double) {
        if (buffer.isNotEmpty() && t < buffer.last().t) {
            buffer.clear()
        }
        buffer.addLast(TimedPressure(t, p))
        val cutoff = t - maxDurationSec
        while (buffer.isNotEmpty() && buffer.first().t < cutoff) {
            buffer.removeFirst()
        }
    }

    fun clear() {
        buffer.clear()
    }

    fun previousPressureOr(fallback: Double): Double {
        return if (buffer.size >= 2) buffer[buffer.size - 2].p else fallback
    }

    fun statsOver(endSec: Double, durationSec: Double, minSamples: Int = 4): WindowStats? {
        if (buffer.isEmpty() || durationSec <= 0.0) return null
        val startSec = endSec - durationSec

        var startIdx = -1
        var endIdx = -1
        for (i in 0 until buffer.size) {
            val ti = buffer[i].t
            if (ti > endSec) break
            if (ti >= startSec) {
                if (startIdx == -1) startIdx = i
                endIdx = i
            }
        }
        if (startIdx == -1) return null

        val count = endIdx - startIdx + 1
        if (count < minSamples) return null

        val span = buffer[endIdx].t - buffer[startIdx].t
        if (span < durationSec * 0.75) return null

        var sum = 0.0
        var minP = Double.POSITIVE_INFINITY
        var maxP = Double.NEGATIVE_INFINITY
        for (i in startIdx..endIdx) {
            val p = buffer[i].p
            sum += p
            minP = min(minP, p)
            maxP = max(maxP, p)
        }

        val k = min(4, count / 2)
        var tStart = 0.0
        var pStart = 0.0
        var tEnd = 0.0
        var pEnd = 0.0
        for (i in 0 until k) {
            val head = buffer[startIdx + i]
            tStart += head.t
            pStart += head.p
            val tail = buffer[endIdx - k + 1 + i]
            tEnd += tail.t
            pEnd += tail.p
        }
        tStart /= k
        pStart /= k
        tEnd /= k
        pEnd /= k
        val dtMid = tEnd - tStart
        val slope = if (dtMid > 0.02) (pEnd - pStart) / dtMid else 0.0

        return WindowStats(
            count = count,
            spanSec = span,
            mean = sum / count,
            range = maxP - minP,
            robustSlope = slope
        )
    }
}
