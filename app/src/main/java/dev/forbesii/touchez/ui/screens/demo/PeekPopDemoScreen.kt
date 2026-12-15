package dev.forbesii.touchez.ui.screens.demo

import androidx.activity.BackEventCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.ForceSnapshot
import dev.forbesii.touchez.engine.PeekPopHaptic
import dev.forbesii.touchez.engine.PeekPopStage
import dev.forbesii.touchez.engine.PeekPopState
import dev.forbesii.touchez.engine.stepPeekPop
import dev.forbesii.touchez.platform.HapticsController
import dev.forbesii.touchez.ui.HandlePredictiveBack
import dev.forbesii.touchez.ui.gpuBlur
import dev.forbesii.touchez.ui.gpuSmoothScaleLayer
import dev.forbesii.touchez.ui.rememberPredictiveBackState
import dev.forbesii.touchez.ui.smoothScaled
import kotlin.math.abs
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private data class GalleryItem(
    val id: String,
    val title: String,
    val location: String,
    val summary: String,
    val fullBody: String,
    val icon: ImageVector,
    val tintIndex: Int,
    val saved: Boolean = false
)

@Composable
fun PeekPopDemoScreen(
    snapshotFlow: StateFlow<ForceSnapshot>,
    config: EngineConfig,
    haptics: HapticsController,
    onBack: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var items by remember {
        mutableStateOf(
            listOf(
                GalleryItem(
                    id = "alpine",
                    title = "Alpine Ridge",
                    location = "2,410 m · Clear Sunrise",
                    summary = "Granite ridge trail above the treeline with light morning wind.",
                    fullBody = "Captured at 06:18 along the upper ridge traverse. Visibility exceeded 45 km with steady barometric pressure and crisp morning light across the east face.",
                    icon = Icons.Rounded.Landscape,
                    tintIndex = 0
                ),
                GalleryItem(
                    id = "kyoto",
                    title = "Kyoto Lanterns",
                    location = "Higashiyama · Dusk",
                    summary = "Warm paper lanterns reflected across damp stone steps after rain.",
                    fullBody = "Evening walk through the quiet side alleys just after a brief spring shower. Wet flagstones doubled the glow of the timber storefronts.",
                    icon = Icons.Rounded.Nightlight,
                    tintIndex = 1,
                    saved = true
                ),
                GalleryItem(
                    id = "coastal",
                    title = "Coastal Fog",
                    location = "Big Sur · Pacific Mist",
                    summary = "Low marine layer drifting through coastal cypress groves.",
                    fullBody = "Salt air and cool ocean mist rolling over the headlands at noon, softening the cliffline into layered slate silhouettes.",
                    icon = Icons.Rounded.Waves,
                    tintIndex = 2
                ),
                GalleryItem(
                    id = "botanical",
                    title = "Fern Conservatory",
                    location = "Glasshouse · 22 °C",
                    summary = "Tree ferns and misted moss thriving under diffused skylight.",
                    fullBody = "Collected field study of frond geometry under high-humidity glasshouse lighting—sharp contrast between deep emerald canopy and warm stone.",
                    icon = Icons.Rounded.LocalFlorist,
                    tintIndex = 3
                )
            )
        )
    }

    var touchedItemId by remember { mutableStateOf<String?>(null) }
    var activeOverlayItemId by remember { mutableStateOf<String?>(null) }
    var sessionId by remember { mutableIntStateOf(0) }
    var isFingerDown by remember { mutableStateOf(false) }
    var swipeUpPx by remember { mutableFloatStateOf(0f) }
    var gesturePeakForce by remember { mutableIntStateOf(0) }
    var peekState by remember { mutableStateOf(PeekPopState()) }
    var latchedStage by remember { mutableStateOf(PeekPopStage.IDLE) }
    var displayAsPopped by remember { mutableStateOf(false) }

    val latestConfig by rememberUpdatedState(config)
    val latestPeekState by rememberUpdatedState(peekState)
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 72.dp.toPx() }
    val touchSlopPx = with(density) { 18.dp.toPx() }

    val overlayTransitionState = remember { MutableTransitionState(false) }
    overlayTransitionState.targetState = peekState.stage != PeekPopStage.IDLE

    val overlayBackState = rememberPredictiveBackState()

    LaunchedEffect(overlayTransitionState.isIdle, overlayTransitionState.currentState) {
        if (overlayTransitionState.isIdle && !overlayTransitionState.currentState && peekState.stage == PeekPopStage.IDLE) {
            overlayBackState.progress.snapTo(0f)
            displayAsPopped = false
            activeOverlayItemId = null
            latchedStage = PeekPopStage.IDLE
            if (!isFingerDown) {
                peekState = PeekPopState()
                swipeUpPx = 0f
            }
        }
    }

    LaunchedEffect(swipeThresholdPx) {
        combine(
            snapshotFlow,
            snapshotFlow { Triple(isFingerDown, swipeUpPx, touchedItemId) }
        ) { snap, (down, swipe, id) ->
            Triple(snap.force255, down, swipe) to id
        }.collect { (input, id) ->
            val (force, down, swipe) = input
            if (down && id != null && force > gesturePeakForce) {
                gesturePeakForce = force
            }
            if (!down) {
                if (peekState.stage == PeekPopStage.EMERGING || peekState.stage == PeekPopStage.PEEK_LOCKED) {
                    val next = stepPeekPop(
                        current = peekState,
                        isFingerDown = false,
                        force255 = force,
                        swipeUpPx = 0f,
                        swipeThresholdPx = swipeThresholdPx,
                        thresholds = latestConfig.toPeekPopThresholds()
                    )
                    if (next.hapticToFire != PeekPopHaptic.NONE) {
                        firePeekPopHaptic(next.hapticToFire, haptics)
                    }
                    peekState = next
                }
                return@collect
            }
            if (id == null) return@collect

            val prevStage = peekState.stage
            val next = stepPeekPop(
                current = peekState,
                isFingerDown = true,
                force255 = force,
                swipeUpPx = swipe,
                swipeThresholdPx = swipeThresholdPx,
                thresholds = latestConfig.toPeekPopThresholds()
            )
            if (next.hapticToFire != PeekPopHaptic.NONE) {
                firePeekPopHaptic(next.hapticToFire, haptics)
            }
            if (prevStage == PeekPopStage.IDLE && next.stage != PeekPopStage.IDLE) {
                sessionId += 1
                activeOverlayItemId = id
                displayAsPopped = next.stage == PeekPopStage.POPPED
                overlayBackState.progress.snapTo(0f)
            }
            if (next.stage != PeekPopStage.IDLE) {
                latchedStage = next.stage
            }
            if (next.stage == PeekPopStage.POPPED) {
                displayAsPopped = true
            }
            peekState = next
        }
    }

    val activeItem = items.firstOrNull { it.id == activeOverlayItemId }

    fun dismissOverlay() {
        isFingerDown = false
        touchedItemId = null
        swipeUpPx = 0f
        peekState = PeekPopState()
    }

    fun popActiveItem(itemId: String) {
        if (activeOverlayItemId != itemId || peekState.stage == PeekPopStage.IDLE) {
            sessionId += 1
        }
        activeOverlayItemId = itemId
        displayAsPopped = true
        latchedStage = PeekPopStage.POPPED
        isFingerDown = false
        touchedItemId = null
        swipeUpPx = 0f
        peekState = PeekPopState(
            stage = PeekPopStage.POPPED,
            emergeProgress = 1f,
            hasEnteredPeek = true
        )
        scope.launch { overlayBackState.progress.snapTo(0f) }
    }

    val canBackDismiss = peekState.stage == PeekPopStage.POPPED || peekState.stage == PeekPopStage.PEEK_ACTIONS
    HandlePredictiveBack(enabled = canBackDismiss, state = overlayBackState) {
        dismissOverlay()
    }

    DemoSubpageScaffold(
        title = DemoSubpage.PEEK_POP.title,
        snapshotFlow = snapshotFlow,
        onBack = {
            if (peekState.stage == PeekPopStage.POPPED || peekState.stage == PeekPopStage.PEEK_ACTIONS) {
                dismissOverlay()
            } else {
                onBack()
            }
        },
        snackbarHostState = snackbarHostState
    ) { rootModifier, bottomInset ->
        val blurDp by animateDpAsState(
            targetValue = if (activeItem == null) {
                0.dp
            } else {
                when (peekState.stage) {
                    PeekPopStage.IDLE -> 0.dp
                    PeekPopStage.EMERGING -> (10f * peekState.emergeProgress).dp
                    else -> 14.dp
                }
            },
            animationSpec = tween(120),
            label = "galleryBlur"
        )
        val scrimAlpha by animateFloatAsState(
            targetValue = if (activeItem == null) {
                0f
            } else {
                when (peekState.stage) {
                    PeekPopStage.IDLE -> 0f
                    PeekPopStage.EMERGING -> 0.10f + 0.20f * peekState.emergeProgress
                    PeekPopStage.PEEK_LOCKED -> 0.34f
                    PeekPopStage.PEEK_ACTIONS -> 0.42f
                    PeekPopStage.POPPED -> 0.50f
                }
            },
            animationSpec = tween(120),
            label = "galleryScrim"
        )

        Box(modifier = rootModifier) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .gpuBlur { blurDp }
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp + bottomInset),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ThreeStageForceStrip(snapshotFlow = snapshotFlow, config = config)

                Text(
                    text = "Stage 1 (${config.peekStartForce}–${config.peekFullForce}) scales preview · Stage 2 (${config.peekFullForce}–${config.popThresholdForce}) locks size so you can swipe up for actions · Stage 3 (${config.popThresholdForce}+) Pops.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                items.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { item ->
                            val bannerColors = cardGradientColors(item.tintIndex)
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .pointerInput(item.id) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            if (latestPeekState.stage != PeekPopStage.IDLE) return@awaitEachGesture
                                            scope.launch { overlayBackState.progress.snapTo(0f) }
                                            peekState = PeekPopState()
                                            latchedStage = PeekPopStage.IDLE
                                            displayAsPopped = false
                                            touchedItemId = item.id
                                            isFingerDown = true
                                            swipeUpPx = 0f
                                            gesturePeakForce = snapshotFlow.value.force255
                                            var peekLockY: Float? = null
                                            var maxMovePx = 0f

                                            do {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull()
                                                if (change != null) {
                                                    maxMovePx = maxOf(
                                                        maxMovePx,
                                                        (change.position - down.position).getDistance()
                                                    )
                                                    val st = latestPeekState.stage
                                                    if (st == PeekPopStage.PEEK_LOCKED || st == PeekPopStage.PEEK_ACTIONS) {
                                                        if (peekLockY == null) {
                                                            peekLockY = change.position.y
                                                        }
                                                        swipeUpPx = (peekLockY - change.position.y).coerceAtLeast(0f)
                                                        change.consume()
                                                    } else {
                                                        peekLockY = null
                                                        if (st == PeekPopStage.EMERGING) {
                                                            change.consume()
                                                        }
                                                    }
                                                }
                                            } while (event.changes.any { it.pressed })

                                            val stateAtLift = latestPeekState
                                            val wasNormalTap = stateAtLift.stage == PeekPopStage.IDLE &&
                                                !stateAtLift.hasEnteredPeek &&
                                                gesturePeakForce < latestConfig.peekStartForce &&
                                                maxMovePx < touchSlopPx
                                            if (wasNormalTap) {
                                                popActiveItem(item.id)
                                                haptics.tapLight()
                                            } else {
                                                isFingerDown = false
                                                touchedItemId = null
                                                swipeUpPx = 0f
                                            }
                                        }
                                    },
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(112.dp)
                                            .background(Brush.linearGradient(bannerColors))
                                            .padding(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .size(30.dp)
                                        )
                                        if (item.saved) {
                                            Icon(
                                                imageVector = Icons.Rounded.Bookmark,
                                                contentDescription = "Saved",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(20.dp)
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = item.location,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val bp = overlayBackState.progress.value
            val effectiveScrimAlpha = (scrimAlpha * (1f - 0.55f * bp)).coerceAtLeast(0f)
            if (effectiveScrimAlpha > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = effectiveScrimAlpha))
                        .then(
                            if (!isFingerDown && (peekState.stage == PeekPopStage.PEEK_ACTIONS || peekState.stage == PeekPopStage.POPPED)) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { dismissOverlay() }
                            } else {
                                Modifier
                            }
                        )
                )
            }

            AnimatedVisibility(
                visibleState = overlayTransitionState,
                enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.80f, animationSpec = tween(110)),
                exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.88f, animationSpec = tween(110)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = bottomInset)
            ) {
                if (activeItem != null) {
                    key(sessionId) {
                        val visualStage = if (peekState.stage != PeekPopStage.IDLE) {
                            peekState.stage
                        } else {
                            latchedStage
                        }
                        val cardScale by animateFloatAsState(
                            targetValue = when {
                                displayAsPopped -> 1.0f
                                visualStage == PeekPopStage.PEEK_ACTIONS -> 0.94f
                                visualStage == PeekPopStage.PEEK_LOCKED -> 0.96f
                                else -> 0.78f + 0.18f * peekState.emergeProgress
                            },
                            animationSpec = spring(
                                dampingRatio = if (displayAsPopped) Spring.DampingRatioLowBouncy else Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "peekCardScale"
                        )
                        val swipeOffsetDp by animateDpAsState(
                            targetValue = if (visualStage == PeekPopStage.PEEK_LOCKED) {
                                (-12f * peekState.swipeUpFraction).dp
                            } else {
                                0.dp
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "swipeOffset"
                        )
                        val bannerHeightDp by animateDpAsState(
                            targetValue = if (displayAsPopped) 156.dp else 118.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "peekBannerHeight"
                        )
                        val cardColor by animateColorAsState(
                            targetValue = if (displayAsPopped) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            label = "peekCardBg"
                        )

                        val dir = if (overlayBackState.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                        val backScale = 1f - 0.14f * bp
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .padding(horizontal = 4.dp)
                                .graphicsLayer {
                                    scaleX = cardScale * backScale
                                    scaleY = cardScale * backScale
                                    translationX = dir * 16.dp.toPx() * bp
                                    translationY = swipeOffsetDp.toPx()
                                    alpha = 1f - 0.45f * bp
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .height(28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = visualStage == PeekPopStage.PEEK_LOCKED,
                                    enter = fadeIn(tween(100)),
                                    exit = fadeOut(tween(90))
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                                        shape = RoundedCornerShape(100.dp),
                                        tonalElevation = 4.dp
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowUp,
                                            contentDescription = "Swipe up for Quick Actions",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                                .size(20.dp)
                                        )
                                    }
                                }
                            }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (!isFingerDown && peekState.stage == PeekPopStage.PEEK_ACTIONS) {
                                            Modifier.clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) {
                                                popActiveItem(activeItem.id)
                                                haptics.pop()
                                            }
                                        } else {
                                            Modifier
                                        }
                                    ),
                                shape = RoundedCornerShape(30.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = if (displayAsPopped) 20.dp else 12.dp),
                                colors = CardDefaults.cardColors(containerColor = cardColor)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .gpuSmoothScaleLayer {
                                            !displayAsPopped || abs(cardScale - 1f) > 0.002f || bp > 0.001f
                                        }
                                        .animateContentSize(spring(stiffness = Spring.StiffnessMedium))
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = when {
                                                displayAsPopped -> MaterialTheme.colorScheme.tertiaryContainer
                                                visualStage == PeekPopStage.PEEK_ACTIONS -> MaterialTheme.colorScheme.secondaryContainer
                                                visualStage == PeekPopStage.PEEK_LOCKED -> MaterialTheme.colorScheme.primaryContainer
                                                else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                            },
                                            shape = RoundedCornerShape(100.dp)
                                        ) {
                                            Text(
                                                text = when {
                                                    displayAsPopped -> "POPPED OPEN"
                                                    visualStage == PeekPopStage.PEEK_ACTIONS -> "PEEK · ACTIONS"
                                                    visualStage == PeekPopStage.PEEK_LOCKED -> "PEEK LOCKED"
                                                    else -> "SCALING PEEK"
                                                },
                                                style = MaterialTheme.typography.labelMedium.smoothScaled(),
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(bannerHeightDp)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(Brush.linearGradient(cardGradientColors(activeItem.tintIndex)))
                                            .padding(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = activeItem.icon,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(48.dp),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.4f)
                                        )
                                        Column(modifier = Modifier.align(Alignment.BottomStart)) {
                                            Text(
                                                text = activeItem.title,
                                                style = MaterialTheme.typography.headlineSmall.smoothScaled(),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = activeItem.location,
                                                style = MaterialTheme.typography.labelMedium.smoothScaled(),
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            )
                                        }
                                    }

                                    Text(
                                        text = if (displayAsPopped) activeItem.fullBody else activeItem.summary,
                                        style = MaterialTheme.typography.bodyMedium.smoothScaled(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    if (displayAsPopped) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            AssistChip(
                                                onClick = {
                                                    items = items.map {
                                                        if (it.id == activeItem.id) it.copy(saved = !it.saved) else it
                                                    }
                                                    haptics.tapLight()
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (activeItem.saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                        contentDescription = null
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = if (activeItem.saved) "Saved" else "Save",
                                                        style = MaterialTheme.typography.labelLarge.smoothScaled()
                                                    )
                                                }
                                            )
                                            AssistChip(
                                                onClick = {
                                                    haptics.tapLight()
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar("Shared ${activeItem.title}")
                                                    }
                                                },
                                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                                label = {
                                                    Text(
                                                        text = "Share",
                                                        style = MaterialTheme.typography.labelLarge.smoothScaled()
                                                    )
                                                }
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = { dismissOverlay() },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.filledTonalButtonColors()
                                        ) {
                                            Text(
                                                text = "Done",
                                                style = MaterialTheme.typography.labelLarge.smoothScaled()
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = visualStage == PeekPopStage.PEEK_ACTIONS,
                                enter = fadeIn(tween(130)) + expandVertically(
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                    expandFrom = Alignment.Top
                                ),
                                exit = fadeOut(tween(100)) + shrinkVertically(
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                    shrinkTowards = Alignment.Top
                                )
                            ) {
                                val quickActions = listOf(
                                    PeekQuickAction(
                                        id = "save",
                                        label = if (activeItem.saved) "Remove from Saved" else "Save to Favorites",
                                        icon = if (activeItem.saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder
                                    ),
                                    PeekQuickAction(id = "copy", label = "Copy Link", icon = Icons.Rounded.Link),
                                    PeekQuickAction(id = "share", label = "Share Card", icon = Icons.Rounded.Share),
                                    PeekQuickAction(
                                        id = "archive",
                                        label = "Archive Note",
                                        icon = Icons.Rounded.Archive,
                                        isDestructive = true
                                    )
                                )
                                PeekActionsMenuCard(
                                    actions = quickActions,
                                    onActionClick = { action ->
                                        haptics.tapLight()
                                        when (action.id) {
                                            "save" -> items = items.map {
                                                if (it.id == activeItem.id) it.copy(saved = !it.saved) else it
                                            }
                                        }
                                        dismissOverlay()
                                        scope.launch {
                                            snackbarHostState.showSnackbar("${action.label}: ${activeItem.title}")
                                        }
                                    },
                                    modifier = Modifier.padding(top = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun cardGradientColors(tintIndex: Int): List<Color> = when (tintIndex % 4) {
    0 -> listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer)
    1 -> listOf(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.primaryContainer)
    2 -> listOf(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.secondaryContainer)
    else -> listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceContainerHighest)
}
