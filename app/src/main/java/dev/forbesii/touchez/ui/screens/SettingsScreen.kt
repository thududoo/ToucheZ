package dev.forbesii.touchez.ui.screens

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.forbesii.touchez.R
import dev.forbesii.touchez.engine.BaselineMode
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.ForceSnapshot
import dev.forbesii.touchez.engine.SensorDelayMode
import dev.forbesii.touchez.engine.ThemeMode
import dev.forbesii.touchez.ui.screens.demo.ThreeStageForceStrip
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    config: EngineConfig,
    snapshotFlow: StateFlow<ForceSnapshot>,
    onUpdateConfig: ((EngineConfig) -> EngineConfig) -> Unit,
    onRezeroBaseline: () -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Settings & Debug Tuning",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        // 1. ToucheZ Stage Thresholds & Haptics
        SettingsSectionCard("ToucheZ Stage Thresholds & Haptics") {
            ThreeStageForceStrip(snapshotFlow = snapshotFlow, config = config)

            SliderSetting(
                title = "Stage 1 · Peek Scale",
                valueText = "${config.peekStartForce} / 255",
                value = config.peekStartForce.toFloat(),
                range = 10f..200f,
                onValueChange = { v ->
                    val requestedStart = v.roundToInt()
                    onUpdateConfig {
                        val full = maxOf(it.peekFullForce, requestedStart + 10).coerceAtMost(240)
                        val pop = maxOf(it.popThresholdForce, full + 10).coerceAtMost(250)
                        val safeStart = requestedStart.coerceAtMost(full - 10)
                        it.copy(
                            peekStartForce = safeStart,
                            peekFullForce = full,
                            popThresholdForce = pop
                        )
                    }
                }
            )
            SliderSetting(
                title = "Stage 2 · Peek Lock",
                valueText = "${config.peekFullForce} / 255",
                value = config.peekFullForce.toFloat(),
                range = 20f..240f,
                onValueChange = { v ->
                    val requestedFull = v.roundToInt()
                    onUpdateConfig {
                        val safeFull = requestedFull.coerceIn(20, 240)
                        val start = minOf(it.peekStartForce, safeFull - 10).coerceAtLeast(10)
                        val pop = maxOf(it.popThresholdForce, safeFull + 10).coerceAtMost(250)
                        it.copy(
                            peekStartForce = start,
                            peekFullForce = safeFull,
                            popThresholdForce = pop
                        )
                    }
                }
            )
            SliderSetting(
                title = "Stage 3 · Pop",
                valueText = "${config.popThresholdForce} / 255",
                value = config.popThresholdForce.toFloat(),
                range = 30f..250f,
                onValueChange = { v ->
                    val requestedPop = v.roundToInt()
                    onUpdateConfig {
                        val safePop = requestedPop.coerceIn(30, 250)
                        val full = minOf(it.peekFullForce, safePop - 10).coerceAtLeast(20)
                        val start = minOf(it.peekStartForce, full - 10).coerceAtLeast(10)
                        it.copy(
                            peekStartForce = start,
                            peekFullForce = full,
                            popThresholdForce = safePop
                        )
                    }
                }
            )
            SliderSetting(
                title = "Force Press Button",
                valueText = "${config.forceButtonThreshold} / 255",
                value = config.forceButtonThreshold.toFloat(),
                range = 20f..250f,
                onValueChange = { v -> onUpdateConfig { it.copy(forceButtonThreshold = v.roundToInt()) } }
            )
            SwitchSetting(
                title = "Haptic Feedback",
                subtitle = "Tactile cues for Peek, Pop, Force Press & Calibration",
                checked = config.hapticsEnabled,
                onCheckedChange = { c -> onUpdateConfig { it.copy(hapticsEnabled = c) } }
            )
        }

        // 2. Appearance & Theme
        SettingsSectionCard("Appearance") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Theme", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "Sync with phone dark mode or force Light / Dark",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = ThemeMode.entries
                modes.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = config.themeMode == mode,
                        onClick = { onUpdateConfig { it.copy(themeMode = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
                    ) {
                        Text(mode.label)
                    }
                }
            }
            SwitchSetting(
                title = "Material You Dynamic Color",
                subtitle = "Use wallpaper palette on Android 12+",
                checked = config.dynamicColorEnabled,
                onCheckedChange = { c -> onUpdateConfig { it.copy(dynamicColorEnabled = c) } }
            )
        }

        // 3. Physics & Leak Compensation
        SettingsSectionCard("Physics & Leak Compensation") {
            SliderSetting(
                title = "Leak Time Constant (τ)",
                valueText = String.format(Locale.US, "%.3f s", config.tauSec),
                value = config.tauSec.toFloat(),
                range = 0.15f..1.50f,
                onValueChange = { v -> onUpdateConfig { it.copy(tauSec = v.toDouble()) } }
            )
            SliderSetting(
                title = "Sensitivity Gain",
                valueText = String.format(Locale.US, "%.2fx", config.sensitivityGain),
                value = config.sensitivityGain,
                range = 0.40f..2.50f,
                onValueChange = { v -> onUpdateConfig { it.copy(sensitivityGain = v) } }
            )
            SliderSetting(
                title = "Force Deadzone",
                valueText = String.format(Locale.US, "%.2f hPa", config.deadzoneHpa),
                value = config.deadzoneHpa.toFloat(),
                range = 0.00f..0.40f,
                onValueChange = { v -> onUpdateConfig { it.copy(deadzoneHpa = v.toDouble()) } }
            )
            SliderSetting(
                title = "Output Smoothing (α)",
                valueText = String.format(Locale.US, "%.2f", config.outputSmoothingAlpha),
                value = config.outputSmoothingAlpha.toFloat(),
                range = 0.10f..1.00f,
                onValueChange = { v -> onUpdateConfig { it.copy(outputSmoothingAlpha = v.toDouble()) } }
            )
            SwitchSetting(
                title = "5-Point Spatial Compensation",
                subtitle = "Normalize corners vs screen center",
                checked = config.spatialCompensationEnabled,
                onCheckedChange = { c -> onUpdateConfig { it.copy(spatialCompensationEnabled = c) } }
            )
            SwitchSetting(
                title = "2-Pole Hold Stabilization",
                subtitle = "Cancel adiabatic/pocket peak overshoot during sustained holds",
                checked = config.transientCompensationEnabled,
                onCheckedChange = { c -> onUpdateConfig { it.copy(transientCompensationEnabled = c) } }
            )
            SliderSetting(
                title = "Overshoot Cancel Scale (α)",
                valueText = String.format(Locale.US, "%.2fx", config.transientAlphaScale),
                value = config.transientAlphaScale,
                range = 0.00f..2.00f,
                onValueChange = { v -> onUpdateConfig { it.copy(transientAlphaScale = v) } }
            )
        }

        // 4. Baseline Auto-Adjustment & Idle Detector
        SettingsSectionCard("Baseline Auto-Adjustment") {
            Text("Baseline Tracking Mode", style = MaterialTheme.typography.bodyMedium)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = BaselineMode.entries
                modes.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = config.baselineMode == mode,
                        onClick = { onUpdateConfig { it.copy(baselineMode = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
                    ) {
                        Text(mode.shortLabel)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    LiveBaselineReadout(snapshotFlow = snapshotFlow)
                    Text(
                        text = when (config.baselineMode) {
                            BaselineMode.STATIC -> "Static until manual Re-zero"
                            BaselineMode.GATED_MOVING_AVG -> "Gated EMA in IDLE + stillness re-lock"
                            BaselineMode.PRE_TOUCH_500MS -> "Quiet-validated pre-touch window on down"
                            BaselineMode.HYBRID -> "Gated IDLE EMA + quiet pre-touch snap"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = onRezeroBaseline) {
                    Text("Re-zero")
                }
            }

            if (config.baselineMode == BaselineMode.GATED_MOVING_AVG ||
                config.baselineMode == BaselineMode.HYBRID
            ) {
                SliderSetting(
                    title = "Moving Avg Gate (± ΔP)",
                    valueText = String.format(Locale.US, "±%.2f hPa", config.baselineGateHpa),
                    value = config.baselineGateHpa.toFloat(),
                    range = 0.05f..0.40f,
                    onValueChange = { v -> onUpdateConfig { it.copy(baselineGateHpa = v.toDouble()) } }
                )
                SliderSetting(
                    title = "Baseline EMA Tau",
                    valueText = String.format(Locale.US, "%.1f s", config.baselineEmaTauSec),
                    value = config.baselineEmaTauSec.toFloat(),
                    range = 0.5f..10.0f,
                    onValueChange = { v -> onUpdateConfig { it.copy(baselineEmaTauSec = v.toDouble()) } }
                )
                SliderSetting(
                    title = "Stillness Re-lock Window",
                    valueText = String.format(Locale.US, "%.1f s", config.baselineStillnessRelockSec),
                    value = config.baselineStillnessRelockSec.toFloat(),
                    range = 0.8f..4.0f,
                    onValueChange = { v -> onUpdateConfig { it.copy(baselineStillnessRelockSec = v.toDouble()) } }
                )
            }

            if (config.baselineMode == BaselineMode.PRE_TOUCH_500MS ||
                config.baselineMode == BaselineMode.HYBRID
            ) {
                SliderSetting(
                    title = "Pre-Touch Window",
                    valueText = "${config.preTouchWindowMs} ms",
                    value = config.preTouchWindowMs.toFloat(),
                    range = 200f..1000f,
                    onValueChange = { v -> onUpdateConfig { it.copy(preTouchWindowMs = v.roundToInt()) } }
                )
                SliderSetting(
                    title = "Pre-Contact Guard Band",
                    valueText = "${config.preTouchGuardMs} ms",
                    value = config.preTouchGuardMs.toFloat(),
                    range = 0f..150f,
                    onValueChange = { v -> onUpdateConfig { it.copy(preTouchGuardMs = v.roundToInt()) } }
                )
                SliderSetting(
                    title = "Pre-Touch Max Quiet Range",
                    valueText = String.format(Locale.US, "%.2f hPa", config.preTouchMaxRangeHpa),
                    value = config.preTouchMaxRangeHpa.toFloat(),
                    range = 0.08f..0.35f,
                    onValueChange = { v -> onUpdateConfig { it.copy(preTouchMaxRangeHpa = v.toDouble()) } }
                )
                SliderSetting(
                    title = "Pre-Touch Max Quiet Slope",
                    valueText = String.format(Locale.US, "%.2f hPa/s", config.preTouchMaxSlopeHpaPerSec),
                    value = config.preTouchMaxSlopeHpaPerSec.toFloat(),
                    range = 0.10f..0.50f,
                    onValueChange = { v -> onUpdateConfig { it.copy(preTouchMaxSlopeHpaPerSec = v.toDouble()) } }
                )
            }

            SliderSetting(
                title = "IDLE Slope Threshold (300ms)",
                valueText = String.format(Locale.US, "%.2f hPa/s", config.idleSlopeThresholdHpaPerSec),
                value = config.idleSlopeThresholdHpaPerSec.toFloat(),
                range = 0.15f..0.90f,
                onValueChange = { v -> onUpdateConfig { it.copy(idleSlopeThresholdHpaPerSec = v.toDouble()) } }
            )
            SliderSetting(
                title = "IDLE Window Range (300ms)",
                valueText = String.format(Locale.US, "%.2f hPa", config.idleWindowRangeHpa),
                value = config.idleWindowRangeHpa.toFloat(),
                range = 0.08f..0.30f,
                onValueChange = { v -> onUpdateConfig { it.copy(idleWindowRangeHpa = v.toDouble()) } }
            )
        }

        // 5. Bezel Squeeze Detection
        SettingsSectionCard("Bezel Squeeze Detection") {
            SwitchSetting(
                title = "Detect Bezel Squeeze",
                subtitle = "Trigger on negative pressure drop without screen touch",
                checked = config.bezelSqueezeEnabled,
                onCheckedChange = { c -> onUpdateConfig { it.copy(bezelSqueezeEnabled = c) } }
            )
            SliderSetting(
                title = "Trigger Pressure ΔP",
                valueText = String.format(Locale.US, "%.2f hPa", config.squeezePressureThresholdHpa),
                value = config.squeezePressureThresholdHpa.toFloat(),
                range = 0.15f..1.50f,
                onValueChange = { v -> onUpdateConfig { it.copy(squeezePressureThresholdHpa = v.toDouble()) } }
            )
            SliderSetting(
                title = "Trigger Rise Slope dP/dt",
                valueText = String.format(Locale.US, "%.2f hPa/s", config.squeezeSlopeThresholdHpaPerSec),
                value = config.squeezeSlopeThresholdHpaPerSec.toFloat(),
                range = 0.30f..5.00f,
                onValueChange = { v -> onUpdateConfig { it.copy(squeezeSlopeThresholdHpaPerSec = v.toDouble()) } }
            )
            SliderSetting(
                title = "Squeeze Scale Reference",
                valueText = String.format(Locale.US, "%.2f hPa", config.squeezeRefHpa),
                value = config.squeezeRefHpa.toFloat(),
                range = 1.00f..8.00f,
                onValueChange = { v -> onUpdateConfig { it.copy(squeezeRefHpa = v.toDouble()) } }
            )
        }

        // 6. Calibration 3-Stage Tuning
        SettingsSectionCard("Calibration (3-Stage Settle Check)") {
            Text("Cycles per Target", style = MaterialTheme.typography.bodyMedium)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val counts = listOf(1, 2, 3)
                counts.forEachIndexed { idx, count ->
                    SegmentedButton(
                        selected = config.calibrationCycles == count,
                        onClick = { onUpdateConfig { it.copy(calibrationCycles = count) } },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = counts.size)
                    ) {
                        Text("$count×")
                    }
                }
            }

            SliderSetting(
                title = "Stage 1: Settle Pressure",
                valueText = String.format(Locale.US, "%.2f hPa", config.calSettlePressureHpa),
                value = config.calSettlePressureHpa.toFloat(),
                range = 0.05f..0.40f,
                onValueChange = { v -> onUpdateConfig { it.copy(calSettlePressureHpa = v.toDouble()) } }
            )
            SliderSetting(
                title = "Stage 2: Settle Slope |dP/dt|",
                valueText = String.format(Locale.US, "%.2f hPa/s", config.calSettleSlopeHpaPerSec),
                value = config.calSettleSlopeHpaPerSec.toFloat(),
                range = 0.05f..0.50f,
                onValueChange = { v -> onUpdateConfig { it.copy(calSettleSlopeHpaPerSec = v.toDouble()) } }
            )
            SliderSetting(
                title = "Stage 3: Hold Timeout",
                valueText = String.format(Locale.US, "%.1f s", config.calHoldTimeoutSec),
                value = config.calHoldTimeoutSec.toFloat(),
                range = 1.5f..5.0f,
                onValueChange = { v -> onUpdateConfig { it.copy(calHoldTimeoutSec = v.toDouble()) } }
            )
        }

        // 7. Sensor
        SettingsSectionCard("Sensor") {
            Text("Barometer Sampling Rate", style = MaterialTheme.typography.bodyMedium)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = SensorDelayMode.entries
                modes.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = config.sensorDelayMode == mode,
                        onClick = { onUpdateConfig { it.copy(sensorDelayMode = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
                    ) {
                        Text(mode.label)
                    }
                }
            }
        }

        // 8. Advanced Engine Parameters (collapsible; reads only config to avoid 40 Hz recomposition)
        AdvancedEngineParametersCard(
            config = config,
            onUpdateConfig = onUpdateConfig
        )

        // 9. Live Debug Telemetry (isolated collection so sliders never recompose at 40 Hz)
        LiveDebugTelemetryCard(snapshotFlow = snapshotFlow)

        // 10. About & License
        AboutLicenseCard()

        OutlinedButton(
            onClick = onResetDefaults,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            )
        ) {
            Text("Reset All Settings & Calibration to Defaults")
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AdvancedEngineParametersCard(
    config: EngineConfig,
    onUpdateConfig: ((EngineConfig) -> EngineConfig) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Advanced Engine Parameters",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Defaults & auto-calibrated constants — fine-tune if needed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    SliderSetting(
                        title = "Calibration Reference Level",
                        valueText = "${config.calibrationRefForce255} / 255",
                        value = config.calibrationRefForce255.toFloat(),
                        range = 100f..255f,
                        onValueChange = { v -> onUpdateConfig { it.copy(calibrationRefForce255 = v.roundToInt()) } }
                    )
                    SliderSetting(
                        title = "Release Low-Pass τ",
                        valueText = String.format(Locale.US, "%.3f s", config.releaseLpTauSec),
                        value = config.releaseLpTauSec.toFloat(),
                        range = 0.02f..0.30f,
                        onValueChange = { v -> onUpdateConfig { it.copy(releaseLpTauSec = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Idle Pressure Threshold",
                        valueText = String.format(Locale.US, "%.2f hPa", config.idlePressureThresholdHpa),
                        value = config.idlePressureThresholdHpa.toFloat(),
                        range = 0.05f..0.40f,
                        onValueChange = { v -> onUpdateConfig { it.copy(idlePressureThresholdHpa = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Idle Settle Hold Duration",
                        valueText = String.format(Locale.US, "%.2f s", config.idleSettleDurationSec),
                        value = config.idleSettleDurationSec.toFloat(),
                        range = 0.05f..0.60f,
                        onValueChange = { v -> onUpdateConfig { it.copy(idleSettleDurationSec = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Idle Integrator Bleed τ",
                        valueText = String.format(Locale.US, "%.2f s", config.idleBleedTauSec),
                        value = config.idleBleedTauSec.toFloat(),
                        range = 0.10f..1.50f,
                        onValueChange = { v -> onUpdateConfig { it.copy(idleBleedTauSec = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Touch Quiet Gate (± ΔP)",
                        valueText = String.format(Locale.US, "±%.3f hPa", config.touchQuietPressureHpa),
                        value = config.touchQuietPressureHpa.toFloat(),
                        range = 0.01f..0.15f,
                        onValueChange = { v -> onUpdateConfig { it.copy(touchQuietPressureHpa = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Light-Rest Peak Floor",
                        valueText = String.format(Locale.US, "%.2fx ref", config.lightRestPeakRefFraction),
                        value = config.lightRestPeakRefFraction.toFloat(),
                        range = 0.05f..0.35f,
                        onValueChange = { v -> onUpdateConfig { it.copy(lightRestPeakRefFraction = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Post-Release Residual Cap",
                        valueText = String.format(Locale.US, "%.2fx ref", config.postReleaseResidualRefFraction),
                        value = config.postReleaseResidualRefFraction.toFloat(),
                        range = 0.08f..0.45f,
                        onValueChange = { v -> onUpdateConfig { it.copy(postReleaseResidualRefFraction = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Touch Residual Bleed τ",
                        valueText = String.format(Locale.US, "%.2f s", config.touchResidualBleedTauSec),
                        value = config.touchResidualBleedTauSec.toFloat(),
                        range = 0.08f..0.80f,
                        onValueChange = { v -> onUpdateConfig { it.copy(touchResidualBleedTauSec = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Stillness Re-lock Max Range",
                        valueText = String.format(Locale.US, "%.2f hPa", config.baselineStillnessRangeHpa),
                        value = config.baselineStillnessRangeHpa.toFloat(),
                        range = 0.06f..0.40f,
                        onValueChange = { v -> onUpdateConfig { it.copy(baselineStillnessRangeHpa = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Stillness Re-lock Max Slope",
                        valueText = String.format(Locale.US, "%.2f hPa/s", config.baselineStillnessSlopeHpaPerSec),
                        value = config.baselineStillnessSlopeHpaPerSec.toFloat(),
                        range = 0.05f..0.40f,
                        onValueChange = { v -> onUpdateConfig { it.copy(baselineStillnessSlopeHpaPerSec = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Pre-Touch Quiet Gap",
                        valueText = String.format(Locale.US, "%.1f s", config.preTouchQuietGapSec),
                        value = config.preTouchQuietGapSec.toFloat(),
                        range = 0.5f..4.0f,
                        onValueChange = { v -> onUpdateConfig { it.copy(preTouchQuietGapSec = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Squeeze Release Threshold",
                        valueText = String.format(Locale.US, "%.2f hPa", config.squeezeReleaseThresholdHpa),
                        value = config.squeezeReleaseThresholdHpa.toFloat(),
                        range = 0.05f..0.60f,
                        onValueChange = { v -> onUpdateConfig { it.copy(squeezeReleaseThresholdHpa = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Squeeze Active Timeout",
                        valueText = String.format(Locale.US, "%.1f s", config.squeezeTimeoutSec),
                        value = config.squeezeTimeoutSec.toFloat(),
                        range = 1.5f..10.0f,
                        onValueChange = { v -> onUpdateConfig { it.copy(squeezeTimeoutSec = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Squeeze Post-Touch Blanking",
                        valueText = String.format(Locale.US, "%.2f s", config.squeezeBlankingAfterTouchUpSec),
                        value = config.squeezeBlankingAfterTouchUpSec.toFloat(),
                        range = 0.05f..0.80f,
                        onValueChange = { v -> onUpdateConfig { it.copy(squeezeBlankingAfterTouchUpSec = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Calibration Baseline Window",
                        valueText = String.format(Locale.US, "%.1f s", config.calBaselineCaptureSec),
                        value = config.calBaselineCaptureSec.toFloat(),
                        range = 0.5f..3.0f,
                        onValueChange = { v -> onUpdateConfig { it.copy(calBaselineCaptureSec = v.toDouble()) } }
                    )
                    SliderSetting(
                        title = "Calibration Min Valid Peak",
                        valueText = String.format(Locale.US, "%.2f hPa", config.calMinPeakHpa),
                        value = config.calMinPeakHpa.toFloat(),
                        range = 0.10f..1.00f,
                        onValueChange = { v -> onUpdateConfig { it.copy(calMinPeakHpa = v.toDouble()) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutLicenseCard() {
    var showFullLicense by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val versionName = remember(context) {
        runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName.orEmpty()
        }.getOrDefault("")
    }

    SettingsSectionCard("About & License") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (versionName.isNotBlank()) {
                    "ToucheZ v$versionName · Barometric Force Touch"
                } else {
                    "ToucheZ · Barometric Force Touch"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Copyright © 2026 Forbesii Du",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Licensed under the GNU General Public License v3.0 (GPLv3)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }

        Text(
            text = "Open-source barometric 3D Touch engine for water-resistant smartphones using internal pressure reconstruction, 2D spatial stiffness calibration, and adaptive baseline tracking.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = GPLV3_NOTICE,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        TextButton(
            onClick = { showFullLicense = !showFullLicense }
        ) {
            Text(if (showFullLicense) "Hide Full GPLv3 License" else "View Full GPLv3 License")
        }

        AnimatedVisibility(visible = showFullLicense) {
            val fullLicenseText = remember(context) {
                context.resources.openRawResource(R.raw.gplv3).bufferedReader().use { it.readText() }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = fullLicenseText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private const val GPLV3_NOTICE =
    "ToucheZ is free software: you can redistribute it and/or modify it under the terms of the " +
        "GNU General Public License as published by the Free Software Foundation, either version 3 " +
        "of the License, or (at your option) any later version. This program is distributed in the " +
        "hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty " +
        "of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE."

@Composable
private fun LiveBaselineReadout(snapshotFlow: StateFlow<ForceSnapshot>) {
    val snapshot by snapshotFlow.collectAsStateWithLifecycle()
    Text(
        text = String.format(Locale.US, "P₀ = %.3f hPa", snapshot.baselineHpa),
        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Medium
    )
}

@Composable
private fun LiveDebugTelemetryCard(snapshotFlow: StateFlow<ForceSnapshot>) {
    val snapshot by snapshotFlow.collectAsStateWithLifecycle()
    SettingsSectionCard("Live Debug Telemetry") {
        val telemetry = String.format(
            Locale.US,
            "State      : %s\n" +
                "Rate       : %.2f Hz\n" +
                "Base Mode  : %s (%s)\n" +
                "P_raw      : %.4f hPa\n" +
                "P_base     : %.4f hPa (ready=%s)\n" +
                "Delta P    : %+.4f hPa\n" +
                "dP/dt      : %+.3f hPa/s (idle=%+.3f)\n" +
                "I(t)       : %+.4f hPa*s\n" +
                "y_unleaked : %+.4f hPa\n" +
                "x_recon    : %+.4f hPa (α=%.2f)\n" +
                "Spatial g  : %.3f hPa (%.2fx)\n" +
                "Force      : %d (%.1f)\n" +
                "Touch      : ptrs=%d (u=%.2f, v=%.2f)",
            snapshot.state.name,
            snapshot.sampleRateHz,
            snapshot.baselineMode.shortLabel,
            snapshot.lastPreTouchSnapStatus,
            snapshot.rawPressureHpa,
            snapshot.baselineHpa,
            snapshot.baselineReady,
            snapshot.deltaPressureHpa,
            snapshot.dpDtHpaPerSec,
            snapshot.idleWindowSlopeHpaPerSec,
            snapshot.integratorHpaSec,
            snapshot.rawUnleakedHpa,
            snapshot.reconstructedHpa,
            snapshot.transientAlpha,
            snapshot.spatialRefHpa,
            snapshot.spatialRelativeGain,
            snapshot.force255,
            snapshot.forceFloat,
            snapshot.touch.activePointers,
            snapshot.touch.u,
            snapshot.touch.v
        )
        Text(
            text = telemetry,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SliderSetting(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@Composable
private fun SwitchSetting(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
