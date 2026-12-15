package dev.forbesii.touchez.ui.screens.demo

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.ForceSnapshot
import dev.forbesii.touchez.platform.HapticsController
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class CreativeMode(val label: String) {
    MOTION_PHOTO("Motion Photo"),
    PRESSURE_BRUSH("Pressure Brush")
}

private data class InkSegment(
    val start: Offset,
    val end: Offset,
    val strokePx: Float,
    val color: Color,
    val alpha: Float
)

@Composable
fun CreativeTouchDemoScreen(
    snapshotFlow: StateFlow<ForceSnapshot>,
    config: EngineConfig,
    haptics: HapticsController,
    onBack: () -> Unit
) {
    var mode by remember { mutableStateOf(CreativeMode.MOTION_PHOTO) }

    DemoSubpageScaffold(
        title = DemoSubpage.LIVE_CREATIVE.title,
        snapshotFlow = snapshotFlow,
        onBack = onBack
    ) { rootModifier, bottomInset ->
        Column(
            modifier = rootModifier.padding(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 12.dp + bottomInset
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ThreeStageForceStrip(snapshotFlow = snapshotFlow, config = config)

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                CreativeMode.entries.forEachIndexed { idx, entry ->
                    SegmentedButton(
                        selected = mode == entry,
                        onClick = { mode = entry },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = CreativeMode.entries.size)
                    ) {
                        Text(entry.label)
                    }
                }
            }

            when (mode) {
                CreativeMode.MOTION_PHOTO -> MotionPhotoCard(
                    snapshotFlow = snapshotFlow,
                    config = config,
                    haptics = haptics,
                    modifier = Modifier.weight(1f)
                )
                CreativeMode.PRESSURE_BRUSH -> PressureBrushCard(
                    snapshotFlow = snapshotFlow,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MotionPhotoCard(
    snapshotFlow: StateFlow<ForceSnapshot>,
    config: EngineConfig,
    haptics: HapticsController,
    modifier: Modifier = Modifier
) {
    val snapshot by snapshotFlow.collectAsStateWithLifecycle()
    var isHeld by remember { mutableStateOf(false) }
    var hapticFired by remember { mutableStateOf(false) }
    var phase by remember { mutableFloatStateOf(0f) }

    val motionDrive = if (isHeld && snapshot.force255 >= config.peekStartForce) {
        ((snapshot.force255 - config.peekStartForce).toFloat() /
            (config.popThresholdForce - config.peekStartForce).coerceAtLeast(1)).coerceIn(0.15f, 1.35f)
    } else {
        0f
    }

    LaunchedEffect(isHeld, snapshot.force255) {
        if (isHeld && snapshot.force255 >= config.peekFullForce && !hapticFired) {
            hapticFired = true
            haptics.peek()
        } else if (!isHeld) {
            hapticFired = false
        }
    }

    LaunchedEffect(isHeld, motionDrive) {
        var lastNs = 0L
        while (motionDrive > 0.01f) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    val dt = (now - lastNs) / 1_000_000_000f
                    phase += dt * (1.2f + 2.4f * motionDrive)
                }
                lastNs = now
            }
        }
    }

    val zoomScale by animateFloatAsState(
        targetValue = if (motionDrive > 0f) 1.0f + 0.06f * motionDrive.coerceAtMost(1f) else 1.0f,
        animationSpec = tween(140),
        label = "motionPhotoZoom"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        isHeld = true
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                        isHeld = false
                    }
                }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                    }
            ) {
                val w = size.width
                val h = size.height
                val horizonY = h * 0.56f

                // Sky gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0F2046),
                            Color(0xFF284B7E),
                            Color(0xFFE58C72)
                        ),
                        startY = 0f,
                        endY = horizonY
                    ),
                    size = androidx.compose.ui.geometry.Size(w, horizonY)
                )

                // Twinkling stars & drifting clouds driven by live pressure phase
                for (i in 0..14) {
                    val sx = ((i * 73 + 29) % 100) / 100f * w
                    val sy = ((i * 41 + 11) % 38) / 100f * h
                    val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(phase * 1.8f + i))
                    drawCircle(
                        color = Color.White.copy(alpha = twinkle),
                        radius = (1.5f + (i % 3)).dp.toPx(),
                        center = Offset(sx, sy)
                    )
                }

                // Sun / Moon glow
                val sunX = w * 0.50f + sin(phase * 0.35f) * 18.dp.toPx()
                val sunY = horizonY - 28.dp.toPx() - motionDrive * 10.dp.toPx()
                drawCircle(
                    color = Color(0xFFFFD699).copy(alpha = 0.9f),
                    radius = 34.dp.toPx(),
                    center = Offset(sunX, sunY)
                )

                // Mountain silhouette
                val mountainPath = Path().apply {
                    moveTo(0f, horizonY)
                    lineTo(w * 0.22f, horizonY - 95.dp.toPx())
                    lineTo(w * 0.48f, horizonY - 35.dp.toPx())
                    lineTo(w * 0.74f, horizonY - 115.dp.toPx())
                    lineTo(w, horizonY - 25.dp.toPx())
                    lineTo(w, horizonY)
                    close()
                }
                drawPath(mountainPath, color = Color(0xFF19243C))

                // Lake water + animated ripples
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF1D3557), Color(0xFF0A1426)),
                        startY = horizonY,
                        endY = h
                    ),
                    topLeft = Offset(0f, horizonY),
                    size = androidx.compose.ui.geometry.Size(w, h - horizonY)
                )

                for (r in 0..9) {
                    val y = horizonY + (r + 1) * ((h - horizonY) / 11f)
                    val shift = cos(phase * 2.2f + r * 0.7f) * (10f + 16f * motionDrive).dp.toPx()
                    val halfLen = (24f + r * 10f).dp.toPx()
                    drawLine(
                        color = Color(0xFFFFC896).copy(alpha = 0.25f + 0.25f * (motionDrive.coerceAtMost(1f))),
                        start = Offset(sunX + shift - halfLen, y),
                        end = Offset(sunX + shift + halfLen, y),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // MOTION badge
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp),
                color = if (motionDrive > 0f) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    Color.Black.copy(alpha = 0.45f)
                },
                shape = RoundedCornerShape(100.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MotionPhotosOn,
                        contentDescription = null,
                        tint = if (motionDrive > 0f) MaterialTheme.colorScheme.onTertiaryContainer else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (motionDrive > 0f) "MOTION · PLAYING" else "MOTION PHOTO",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (motionDrive > 0f) MaterialTheme.colorScheme.onTertiaryContainer else Color.White
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                color = Color.Black.copy(alpha = 0.45f),
                shape = RoundedCornerShape(100.dp)
            ) {
                Text(
                    text = if (motionDrive > 0f) {
                        "Playing at ${(motionDrive * 100).toInt()}% motion drive"
                    } else {
                        "Press & hold photo to animate Motion Photo"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun PressureBrushCard(
    snapshotFlow: StateFlow<ForceSnapshot>,
    modifier: Modifier = Modifier
) {
    val swatches = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.error,
        Color(0xFF2E7D32),
        MaterialTheme.colorScheme.onSurface
    )
    var selectedColorIndex by remember { mutableIntStateOf(0) }
    val strokes = remember { mutableStateListOf<List<InkSegment>>() }
    var activeStroke by remember { mutableStateOf<List<InkSegment>>(emptyList()) }

    val activeColor by rememberUpdatedState(swatches[selectedColorIndex])

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    swatches.forEachIndexed { idx, color ->
                        val selected = idx == selectedColorIndex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (selected) {
                                        Modifier.border(2.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { selectedColorIndex = idx }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(
                        onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Undo, null, Modifier.size(16.dp)) },
                        label = { Text("Undo") }
                    )
                    AssistChip(
                        onClick = { strokes.clear() },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(16.dp)) },
                        label = { Text("Clear") }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var prevPos = down.position
                            val currentList = ArrayList<InkSegment>()

                            do {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull()
                                if (change != null) {
                                    change.consume()
                                    val force01 = (snapshotFlow.value.force255 / 255f).coerceIn(0f, 1f)
                                    val widthPx = (2.5f + 22f * force01).dp.toPx()
                                    val alpha = 0.45f + 0.55f * force01
                                    val seg = InkSegment(
                                        start = prevPos,
                                        end = change.position,
                                        strokePx = widthPx,
                                        color = activeColor,
                                        alpha = alpha
                                    )
                                    currentList.add(seg)
                                    activeStroke = currentList.toList()
                                    prevPos = change.position
                                }
                            } while (event.changes.any { it.pressed })

                            if (currentList.isNotEmpty()) {
                                strokes.add(currentList.toList())
                            }
                            activeStroke = emptyList()
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    strokes.forEach { stroke ->
                        stroke.forEach { seg ->
                            drawLine(
                                color = seg.color.copy(alpha = seg.alpha),
                                start = seg.start,
                                end = seg.end,
                                strokeWidth = seg.strokePx,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    activeStroke.forEach { seg ->
                        drawLine(
                            color = seg.color.copy(alpha = seg.alpha),
                            start = seg.start,
                            end = seg.end,
                            strokeWidth = seg.strokePx,
                            cap = StrokeCap.Round
                        )
                    }
                }

                if (strokes.isEmpty() && activeStroke.isEmpty()) {
                    Text(
                        text = "Draw here — press lightly for fine lines, firmly for bold ink",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
