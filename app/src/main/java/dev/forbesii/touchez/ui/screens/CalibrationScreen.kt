package dev.forbesii.touchez.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.forbesii.touchez.engine.CalibrationPhase
import dev.forbesii.touchez.engine.CalibrationResult
import dev.forbesii.touchez.engine.CalibrationTarget
import dev.forbesii.touchez.engine.CalibrationUiState
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.SpatialMap
import dev.forbesii.touchez.engine.TransientAlphaMap
import dev.forbesii.touchez.ui.HandlePredictiveBack
import dev.forbesii.touchez.ui.predictiveBackContainer
import dev.forbesii.touchez.ui.predictiveBackUnderlay
import dev.forbesii.touchez.ui.rememberPredictiveBackState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CalibrationScreen(
    calState: CalibrationUiState,
    config: EngineConfig,
    hasBarometer: Boolean,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onApplyResult: () -> Unit,
    onResetProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val calBackState = rememberPredictiveBackState()
    val isNonIntro = calState.phase != CalibrationPhase.INTRO

    HandlePredictiveBack(enabled = isNonIntro, state = calBackState) {
        onCancel()
    }

    LaunchedEffect(calState.phase) {
        if (calState.phase == CalibrationPhase.INTRO) {
            calBackState.progress.snapTo(0f)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!isNonIntro || calBackState.isGestureVisible) {
            val underlayModifier = if (isNonIntro) {
                modifier.predictiveBackUnderlay(calBackState.progress.value)
            } else {
                modifier
            }
            CalibrationIntroView(
                config = config,
                hasBarometer = hasBarometer,
                onStart = onStart,
                onResetProfile = onResetProfile,
                modifier = underlayModifier
            )
        }

        if (isNonIntro) {
            val fgModifier = modifier.predictiveBackContainer(
                progress = calBackState.progress.value,
                swipeEdge = calBackState.swipeEdge
            )
            when (calState.phase) {
                CalibrationPhase.COMPLETED -> CalibrationCompletedView(
                    result = calState.result,
                    onApply = onApplyResult,
                    onRecalibrate = onStart,
                    modifier = fgModifier.background(MaterialTheme.colorScheme.surface)
                )

                else -> CalibrationActiveOverlay(
                    calState = calState,
                    onCancel = onCancel,
                    modifier = fgModifier
                )
            }
        }
    }
}

@Composable
private fun CalibrationIntroView(
    config: EngineConfig,
    hasBarometer: Boolean,
    onStart: () -> Unit,
    onResetProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "5-Point Auto Calibration",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Measures your phone's airtight leak constant (τ) and screen glass stiffness across all 4 corners and center.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "How It Works",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    String.format(Locale.US, "1. Keep hands off for %.1f s to capture baseline P₀ and sensor noise.", config.calBaselineCaptureSec),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text("2. Press & hold each highlighted circle with firm, consistent pressure.", style = MaterialTheme.typography.bodyMedium)
                Text("3. When pressure settles (3-stage check) the screen turns green — lift your finger immediately.", style = MaterialTheme.typography.bodyMedium)
                Text(
                    String.format(Locale.US, "4. Wait %.1f s hands-off while the app measures the clean leak curve.", config.calReleaseCaptureSec),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        SpatialProfileCard(
            title = if (config.isCalibrated) "Current Calibrated Profile" else "Current Default Profile",
            tauSec = config.tauSec,
            spatialMap = config.spatialMap,
            alphaMap = config.transientAlphaMap
        )

        Button(
            onClick = onStart,
            enabled = hasBarometer,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Start Calibration (${config.calibrationCycles} × 5 Points)")
        }

        if (config.isCalibrated) {
            OutlinedButton(
                onClick = onResetProfile,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Restore Default Phone Profile")
            }
        }
    }
}

@Composable
private fun CalibrationActiveOverlay(
    calState: CalibrationUiState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = when (calState.phase) {
            CalibrationPhase.READY_TO_RELEASE -> Color(0xFF1E7E45)
            CalibrationPhase.HOLDING -> MaterialTheme.colorScheme.tertiaryContainer
            CalibrationPhase.CAPTURING_RELEASE -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(160),
        label = "calBg"
    )
    val contentColor = when (calState.phase) {
        CalibrationPhase.READY_TO_RELEASE -> Color.White
        CalibrationPhase.HOLDING -> MaterialTheme.colorScheme.onTertiaryContainer
        CalibrationPhase.CAPTURING_RELEASE -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "targetPulse"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()

        // Top cancel pill placed safely away from corners
        FilledTonalButton(
            onClick = onCancel,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp)
        ) {
            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Cancel")
        }

        // Render all 5 targets at their physical normalized coordinates
        if (calState.phase != CalibrationPhase.CAPTURING_BASELINE) {
            val targetSize = 92.dp
            val targetSizePx = with(androidx.compose.ui.platform.LocalDensity.current) { targetSize.toPx() }
            CalibrationTarget.entries.forEach { target ->
                val isCurrent = target == calState.currentTarget
                val centerX = (target.u * widthPx - targetSizePx / 2f).roundToInt()
                val centerY = (target.v * heightPx - targetSizePx / 2f).roundToInt()

                val scale = if (isCurrent && calState.phase == CalibrationPhase.WAIT_FOR_PRESS) {
                    pulseScale
                } else {
                    1f
                }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(centerX, centerY) }
                        .size(targetSize)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(CircleShape)
                        .background(
                            when {
                                isCurrent && calState.phase == CalibrationPhase.READY_TO_RELEASE ->
                                    Color.White.copy(alpha = 0.28f)
                                isCurrent && calState.phase == CalibrationPhase.HOLDING ->
                                    MaterialTheme.colorScheme.primary
                                isCurrent ->
                                    MaterialTheme.colorScheme.primaryContainer
                                else ->
                                    contentColor.copy(alpha = 0.08f)
                            }
                        )
                        .border(
                            width = if (isCurrent) 3.dp else 1.dp,
                            color = if (isCurrent) {
                                if (calState.phase == CalibrationPhase.READY_TO_RELEASE) Color.White
                                else MaterialTheme.colorScheme.primary
                            } else {
                                contentColor.copy(alpha = 0.22f)
                            },
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCurrent && (calState.phase == CalibrationPhase.HOLDING || calState.phase == CalibrationPhase.CAPTURING_RELEASE)) {
                        CircularProgressIndicator(
                            progress = { calState.progress01 },
                            modifier = Modifier.size(80.dp),
                            strokeWidth = 5.dp,
                            color = if (calState.phase == CalibrationPhase.HOLDING) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = if (isCurrent) target.label else null,
                        modifier = Modifier.size(28.dp),
                        tint = if (isCurrent && calState.phase == CalibrationPhase.HOLDING) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            contentColor.copy(alpha = if (isCurrent) 1f else 0.45f)
                        }
                    )
                }
            }
        }

        // Floating instruction card (shifted slightly above or below center so CENTER target stays clear)
        val cardAlignment = if (
            calState.currentTarget == CalibrationTarget.CENTER &&
            calState.phase != CalibrationPhase.CAPTURING_BASELINE
        ) {
            Alignment.TopCenter
        } else {
            Alignment.Center
        }

        Surface(
            modifier = Modifier
                .align(cardAlignment)
                .padding(
                    top = if (cardAlignment == Alignment.TopCenter) 96.dp else 0.dp,
                    start = 24.dp,
                    end = 24.dp
                )
                .fillMaxWidth(0.86f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (calState.phase == CalibrationPhase.CAPTURING_BASELINE) {
                        "Preparing Baseline"
                    } else {
                        "Step ${calState.stepIndex + 1} of ${calState.totalSteps} · Cycle ${calState.cycleIndex + 1}/${calState.totalCycles}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (calState.phase == CalibrationPhase.READY_TO_RELEASE) {
                        "RELEASE NOW!"
                    } else {
                        calState.statusMessage
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                LinearProgressIndicator(
                    progress = { calState.progress01 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(100.dp))
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "ΔP: %+.2f hPa · Peak: %.2f hPa · dP/dt: %+.2f",
                        calState.liveDpHpa,
                        calState.peakDpHpa,
                        calState.liveDpDtHpaPerSec
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CalibrationCompletedView(
    result: CalibrationResult?,
    onApply: () -> Unit,
    onRecalibrate: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Column {
                Text(
                    text = "Calibration Complete",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                if (result != null) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "P₀ = %.3f hPa · Noise σ = %.3f hPa · %d release fits",
                            result.baselineHpa,
                            result.noiseStdHpa,
                            result.perReleaseTaus.size
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (result != null) {
            SpatialProfileCard(
                title = "Measured Phone Profile",
                tauSec = result.tauSec,
                spatialMap = result.spatialMap,
                alphaMap = result.transientAlphaMap
            )
        }

        Button(
            onClick = onApply,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Save & Apply Calibration")
        }

        OutlinedButton(
            onClick = onRecalibrate,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Recalibrate")
        }
    }
}

@Composable
private fun SpatialProfileCard(
    title: String,
    tauSec: Double,
    spatialMap: SpatialMap,
    alphaMap: TransientAlphaMap
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(100.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "τ = %.3f s", tauSec),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PointBadge("Top Left", spatialMap.sUL, spatialMap.sCenter, alphaMap.aUL, Modifier.weight(1f))
                PointBadge("Top Right", spatialMap.sUR, spatialMap.sCenter, alphaMap.aUR, Modifier.weight(1f))
            }
            PointBadge("Screen Center", spatialMap.sCenter, spatialMap.sCenter, alphaMap.aCenter, Modifier.fillMaxWidth())
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PointBadge("Bottom Left", spatialMap.sLL, spatialMap.sCenter, alphaMap.aLL, Modifier.weight(1f))
                PointBadge("Bottom Right", spatialMap.sLR, spatialMap.sCenter, alphaMap.aLR, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PointBadge(
    label: String,
    valueHpa: Double,
    centerHpa: Double,
    alphaValue: Double,
    modifier: Modifier = Modifier
) {
    val ratio = if (centerHpa > 0.0) valueHpa / centerHpa else 1.0
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = String.format(Locale.US, "%.2f hPa (%.0f%%) · α %.2f", valueHpa, ratio * 100.0, alphaValue),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
