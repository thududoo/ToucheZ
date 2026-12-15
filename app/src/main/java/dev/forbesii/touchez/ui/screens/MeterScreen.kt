package dev.forbesii.touchez.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SensorsOff
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.EngineState
import dev.forbesii.touchez.engine.ForceSnapshot
import dev.forbesii.touchez.ui.WaveformPoint
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.max

@Composable
fun MeterScreen(
    snapshotFlow: StateFlow<ForceSnapshot>,
    waveformFlow: StateFlow<List<WaveformPoint>>,
    config: EngineConfig,
    hasBarometer: Boolean,
    onRezeroBaseline: () -> Unit,
    onOpenCalibrate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snapshot by snapshotFlow.collectAsStateWithLifecycle()
    val waveform by waveformFlow.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    val animatedForce by animateFloatAsState(
        targetValue = snapshot.forceFloat,
        animationSpec = tween(durationMillis = 55),
        label = "forceGauge"
    )
    val fraction = (animatedForce / 255f).coerceIn(0f, 1f)

    val gaugeColor = when {
        fraction < 0.45f -> lerp(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.tertiary,
            fraction / 0.45f
        )
        else -> lerp(
            MaterialTheme.colorScheme.tertiary,
            MaterialTheme.colorScheme.error,
            (fraction - 0.45f) / 0.55f
        )
    }

    val stateContainerColor by animateColorAsState(
        targetValue = when (snapshot.state) {
            EngineState.IDLE -> MaterialTheme.colorScheme.surfaceContainerHigh
            EngineState.TOUCH_ACTIVE -> MaterialTheme.colorScheme.primaryContainer
            EngineState.SQUEEZE_ACTIVE -> MaterialTheme.colorScheme.tertiaryContainer
            EngineState.RECOVERING -> MaterialTheme.colorScheme.secondaryContainer
        },
        label = "stateColor"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!hasBarometer) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SensorsOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "No barometer (TYPE_PRESSURE) found on this device. Live force sensing requires a hardware pressure sensor.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        // Top status pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = stateContainerColor,
                shape = RoundedCornerShape(100.dp)
            ) {
                Text(
                    text = when (snapshot.state) {
                        EngineState.IDLE -> if (snapshot.baselineReady) "IDLE" else "WARMING UP"
                        EngineState.TOUCH_ACTIVE -> "TOUCH ACTIVE"
                        EngineState.SQUEEZE_ACTIVE -> "BEZEL SQUEEZE"
                        EngineState.RECOVERING -> "RECOVERING"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            AssistChip(
                onClick = {},
                label = {
                    Text(
                        text = if (snapshot.sampleRateHz > 0.5) {
                            String.format(Locale.US, "%.1f Hz", snapshot.sampleRateHz)
                        } else {
                            "-- Hz"
                        }
                    )
                }
            )

            Spacer(Modifier.weight(1f))

            AssistChip(
                onClick = onOpenCalibrate,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(if (config.isCalibrated) "Calibrated" else "Default Profile")
                }
            )
        }

        // Main Force Gauge Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                Box(
                    modifier = Modifier.size(230.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 22.dp.toPx()
                        val pad = strokeWidth / 2f + 6.dp.toPx()
                        val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                        val topLeft = Offset(pad, pad)

                        drawArc(
                            color = trackColor,
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        if (fraction > 0.002f) {
                            drawArc(
                                color = gaugeColor,
                                startAngle = 135f,
                                sweepAngle = 270f * fraction,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "ESTIMATED FORCE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${snapshot.force255}",
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "of 255",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    val modeText = when (snapshot.state) {
                        EngineState.TOUCH_ACTIVE -> String.format(
                            Locale.US,
                            "Touch (%.2f, %.2f) · Spatial %.2fx",
                            snapshot.touch.u,
                            snapshot.touch.v,
                            snapshot.spatialRelativeGain
                        )
                        EngineState.SQUEEZE_ACTIVE -> "Bezel Squeeze Detected (No Screen Touch)"
                        EngineState.RECOVERING -> "Cavity Leak Recovering"
                        EngineState.IDLE -> "Press anywhere on screen or squeeze bezel"
                    }
                    Text(
                        text = modeText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Dual-trace Oscilloscope Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live Signal Comparison",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LegendDot(
                            color = MaterialTheme.colorScheme.primary,
                            label = "Force (0–255)"
                        )
                        LegendDot(
                            color = MaterialTheme.colorScheme.outline,
                            label = "Raw ΔP"
                        )
                    }
                }

                WaveformChart(
                    points = waveform,
                    forceColor = MaterialTheme.colorScheme.primary,
                    rawColor = MaterialTheme.colorScheme.outline,
                    gridColor = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                )
            }
        }

        // Compact Telemetry + Rezero
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricMiniCard(
                label = "Raw ΔP",
                value = String.format(Locale.US, "%+.2f hPa", snapshot.deltaPressureHpa),
                modifier = Modifier.weight(1f)
            )
            MetricMiniCard(
                label = "Unleaked x",
                value = String.format(Locale.US, "%+.2f hPa", snapshot.reconstructedHpa),
                modifier = Modifier.weight(1f)
            )
            MetricMiniCard(
                label = "τ (Leak)",
                value = String.format(Locale.US, "%.3f s", config.tauSec),
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Baseline P₀ · ${config.baselineMode.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (snapshot.baselineReady) {
                        String.format(Locale.US, "%.3f hPa", snapshot.baselineHpa)
                    } else {
                        "Sampling initial baseline..."
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Medium
                )
            }

            FilledTonalButton(onClick = onRezeroBaseline) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Re-zero Baseline")
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Canvas(modifier = Modifier.size(8.dp)) {
            drawCircle(color = color)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetricMiniCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun WaveformChart(
    points: List<WaveformPoint>,
    forceColor: Color,
    rawColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Zero / mid reference lines
        val baselineY = h * 0.65f
        drawLine(
            color = gridColor.copy(alpha = 0.6f),
            start = Offset(0f, baselineY),
            end = Offset(w, baselineY),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = gridColor.copy(alpha = 0.35f),
            start = Offset(0f, h * 0.15f),
            end = Offset(w, h * 0.15f),
            strokeWidth = 1.dp.toPx()
        )

        if (points.size < 2) return@Canvas

        val maxAbsDp = max(
            2.5,
            points.maxOf { kotlin.math.abs(it.rawDpHpa) } * 1.15
        )
        val rawScale = (h * 0.32f) / maxAbsDp.toFloat()

        val forcePath = Path()
        val rawPath = Path()

        val denom = (points.size - 1).coerceAtLeast(1)
        points.forEachIndexed { idx, pt ->
            val x = (idx.toFloat() / denom) * w
            val yRaw = (baselineY - pt.rawDpHpa.toFloat() * rawScale).coerceIn(4f, h - 4f)
            val yForce = (h - 6f - (pt.force255 / 255f) * (h - 14f)).coerceIn(4f, h - 4f)
            if (idx == 0) {
                rawPath.moveTo(x, yRaw)
                forcePath.moveTo(x, yForce)
            } else {
                rawPath.lineTo(x, yRaw)
                forcePath.lineTo(x, yForce)
            }
        }

        drawPath(
            path = rawPath,
            color = rawColor.copy(alpha = 0.8f),
            style = Stroke(
                width = 1.8.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
        )
        drawPath(
            path = forcePath,
            color = forceColor,
            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
