package dev.forbesii.touchez.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.ForceSnapshot
import dev.forbesii.touchez.platform.HapticsController
import dev.forbesii.touchez.ui.HandlePredictiveBack
import dev.forbesii.touchez.ui.predictiveBackContainer
import dev.forbesii.touchez.ui.predictiveBackUnderlay
import dev.forbesii.touchez.ui.rememberPredictiveBackState
import dev.forbesii.touchez.ui.screens.demo.CreativeTouchDemoScreen
import dev.forbesii.touchez.ui.screens.demo.DemoSubpage
import dev.forbesii.touchez.ui.screens.demo.HomeScreenDemoScreen
import dev.forbesii.touchez.ui.screens.demo.KeyboardTrackpadDemoScreen
import dev.forbesii.touchez.ui.screens.demo.MessengerDemoScreen
import dev.forbesii.touchez.ui.screens.demo.PeekPopDemoScreen
import dev.forbesii.touchez.ui.screens.demo.ThreeStageForceStrip
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.max

private enum class ButtonOutcome {
    NONE,
    NORMAL,
    FORCE
}

@Composable
fun DemoScreen(
    snapshotFlow: StateFlow<ForceSnapshot>,
    config: EngineConfig,
    haptics: HapticsController,
    activeSubpage: DemoSubpage?,
    onSelectSubpage: (DemoSubpage?) -> Unit,
    bottomBarPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val subpageBackState = rememberPredictiveBackState()
    var displayedSubpage by remember { mutableStateOf(activeSubpage) }

    LaunchedEffect(activeSubpage) {
        if (activeSubpage != null) {
            displayedSubpage = activeSubpage
            subpageBackState.progress.snapTo(0f)
        }
    }

    HandlePredictiveBack(enabled = activeSubpage != null, state = subpageBackState) {
        onSelectSubpage(null)
    }

    Box(modifier = modifier) {
        val isGesturingBack = activeSubpage != null && subpageBackState.isGestureVisible
        if (activeSubpage == null || isGesturingBack) {
            val hubContainerMod = if (activeSubpage != null) {
                Modifier
                    .fillMaxSize()
                    .predictiveBackUnderlay(subpageBackState.progress.value)
            } else {
                Modifier.fillMaxSize()
            }
            Box(modifier = hubContainerMod) {
                DemoHubView(
                    snapshotFlow = snapshotFlow,
                    config = config,
                    haptics = haptics,
                    bottomBarPadding = bottomBarPadding,
                    onOpenSubpage = { onSelectSubpage(it) }
                )
                if (activeSubpage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.14f * (1f - subpageBackState.progress.value)))
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = activeSubpage != null,
            enter = fadeIn(tween(150)) + slideInHorizontally(tween(180)) { it / 12 },
            exit = fadeOut(tween(130)),
            modifier = Modifier.fillMaxSize()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .predictiveBackContainer(
                        progress = subpageBackState.progress.value,
                        swipeEdge = subpageBackState.swipeEdge
                    ),
                color = MaterialTheme.colorScheme.background
            ) {
                when (displayedSubpage) {
                    DemoSubpage.PEEK_POP -> PeekPopDemoScreen(
                        snapshotFlow = snapshotFlow,
                        config = config,
                        haptics = haptics,
                        onBack = { onSelectSubpage(null) }
                    )
                    DemoSubpage.HOME_SCREEN -> HomeScreenDemoScreen(
                        snapshotFlow = snapshotFlow,
                        config = config,
                        haptics = haptics,
                        onBack = { onSelectSubpage(null) }
                    )
                    DemoSubpage.MESSENGER -> MessengerDemoScreen(
                        snapshotFlow = snapshotFlow,
                        config = config,
                        haptics = haptics,
                        onBack = { onSelectSubpage(null) }
                    )
                    DemoSubpage.KEYBOARD_TRACKPAD -> KeyboardTrackpadDemoScreen(
                        snapshotFlow = snapshotFlow,
                        config = config,
                        haptics = haptics,
                        onBack = { onSelectSubpage(null) }
                    )
                    DemoSubpage.LIVE_CREATIVE -> CreativeTouchDemoScreen(
                        snapshotFlow = snapshotFlow,
                        config = config,
                        haptics = haptics,
                        onBack = { onSelectSubpage(null) }
                    )
                    null -> Unit
                }
            }
        }
    }
}

@Composable
private fun DemoHubView(
    snapshotFlow: StateFlow<ForceSnapshot>,
    config: EngineConfig,
    haptics: HapticsController,
    bottomBarPadding: Dp,
    onOpenSubpage: (DemoSubpage) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 12.dp + bottomBarPadding
            ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "ToucheZ Demos",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        ThreeStageForceStrip(snapshotFlow = snapshotFlow, config = config)

        Text(
            text = "Interactive Subpages",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        DemoSubpage.entries.forEach { page ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable {
                        haptics.tapLight()
                        onOpenSubpage(page)
                    },
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.size(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = page.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = page.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = page.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(100.dp)
                        ) {
                            Text(
                                text = page.badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open ${page.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        Text(
            text = "Quick Force Button Test",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        ForcePressButtonSection(
            snapshotFlow = snapshotFlow,
            config = config,
            haptics = haptics
        )

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ForcePressButtonSection(
    snapshotFlow: StateFlow<ForceSnapshot>,
    config: EngineConfig,
    haptics: HapticsController
) {
    val snapshot by snapshotFlow.collectAsStateWithLifecycle()

    var isButtonHeld by remember { mutableStateOf(false) }
    var buttonPeakForce by remember { mutableIntStateOf(0) }
    var buttonForceTriggered by remember { mutableStateOf(false) }
    var lastOutcome by remember { mutableStateOf(ButtonOutcome.NONE) }
    var lastRecordedPeak by remember { mutableIntStateOf(0) }
    var normalCount by remember { mutableIntStateOf(0) }
    var forceCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(isButtonHeld, snapshot.force255, config.forceButtonThreshold) {
        if (!isButtonHeld) return@LaunchedEffect
        buttonPeakForce = max(buttonPeakForce, snapshot.force255)
        if (!buttonForceTriggered && snapshot.force255 >= config.forceButtonThreshold) {
            buttonForceTriggered = true
            lastOutcome = ButtonOutcome.FORCE
            lastRecordedPeak = buttonPeakForce
            forceCount++
            haptics.forcePress()
        }
    }

    val buttonContainerColor by animateColorAsState(
        targetValue = when {
            isButtonHeld && buttonForceTriggered -> MaterialTheme.colorScheme.tertiaryContainer
            isButtonHeld -> MaterialTheme.colorScheme.primaryContainer
            lastOutcome == ButtonOutcome.FORCE -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "btnColor"
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (isButtonHeld) 0.97f else 1f,
        animationSpec = tween(durationMillis = 70),
        label = "btnScale"
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .graphicsLayer {
                    scaleX = buttonScale
                    scaleY = buttonScale
                }
                .clip(RoundedCornerShape(24.dp))
                .pointerInput(config.forceButtonThreshold) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        isButtonHeld = true
                        buttonPeakForce = snapshotFlow.value.force255
                        buttonForceTriggered = false

                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })

                        if (isButtonHeld) {
                            if (!buttonForceTriggered) {
                                lastOutcome = ButtonOutcome.NORMAL
                                lastRecordedPeak = buttonPeakForce
                                normalCount++
                                haptics.tapLight()
                            } else {
                                lastRecordedPeak = buttonPeakForce
                            }
                        }
                        isButtonHeld = false
                    }
                },
            color = buttonContainerColor,
            tonalElevation = 4.dp,
            shape = RoundedCornerShape(24.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val fillFraction = if (isButtonHeld) {
                    (snapshot.force255 / 255f).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fillFraction)
                        .fillMaxSize()
                        .background(
                            MaterialTheme.colorScheme.primary.copy(
                                alpha = if (buttonForceTriggered) 0.24f else 0.14f
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = if (isButtonHeld && buttonForceTriggered) {
                                Icons.Rounded.Bolt
                            } else {
                                Icons.Rounded.TouchApp
                            },
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = if (isButtonHeld && buttonForceTriggered) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Column {
                            Text(
                                text = when {
                                    isButtonHeld && buttonForceTriggered -> "Force Pressed!"
                                    isButtonHeld -> "Holding... push past ${config.forceButtonThreshold}"
                                    else -> "Tap or Force Press Here"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    textMotion = TextMotion.Animated
                                ),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Normal tap vs Force press (>= ${config.forceButtonThreshold})",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    textMotion = TextMotion.Animated
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isButtonHeld) {
                        Text(
                            text = "${snapshot.force255}",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                                textMotion = TextMotion.Animated
                            )
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "LAST PRESS RESULT",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = when (lastOutcome) {
                            ButtonOutcome.NONE -> "Waiting for press"
                            ButtonOutcome.NORMAL -> "Normal Pressed (peak $lastRecordedPeak)"
                            ButtonOutcome.FORCE -> "Force Pressed (peak $lastRecordedPeak)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when (lastOutcome) {
                            ButtonOutcome.FORCE -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
                Text(
                    text = "Normal: $normalCount · Force: $forceCount",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
