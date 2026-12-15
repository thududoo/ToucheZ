package dev.forbesii.touchez.ui.screens.demo

import androidx.activity.BackEventCompat
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import dev.forbesii.touchez.ui.predictiveBackContainer
import dev.forbesii.touchez.ui.predictiveBackUnderlay
import dev.forbesii.touchez.ui.rememberPredictiveBackState
import dev.forbesii.touchez.ui.smoothScaled
import kotlin.math.abs
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private data class ChatMessage(
    val text: String,
    val fromMe: Boolean,
    val time: String
)

private data class ChatThread(
    val id: String,
    val name: String,
    val initials: String,
    val timestamp: String,
    val unreadCount: Int,
    val muted: Boolean = false,
    val messages: List<ChatMessage>
)

@Composable
fun MessengerDemoScreen(
    snapshotFlow: StateFlow<ForceSnapshot>,
    config: EngineConfig,
    haptics: HapticsController,
    onBack: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var threads by remember {
        mutableStateOf(
            listOf(
                ChatThread(
                    id = "maya",
                    name = "Maya Lin",
                    initials = "ML",
                    timestamp = "12:41",
                    unreadCount = 2,
                    messages = listOf(
                        ChatMessage("Did the barometer test build finish?", false, "12:36"),
                        ChatMessage("Almost—just tuning the 3-stage Peek lock.", true, "12:38"),
                        ChatMessage("Nice! Can you bring the Pixel over at 2?", false, "12:40"),
                        ChatMessage("Also grabbing coffee downstairs if you want one ☕", false, "12:41")
                    )
                ),
                ChatThread(
                    id = "liam",
                    name = "Liam Chen",
                    initials = "LC",
                    timestamp = "11:52",
                    unreadCount = 1,
                    messages = listOf(
                        ChatMessage("That 300ms slope window fixed the resting drift completely.", false, "11:50"),
                        ChatMessage("Ready to test the new Messenger Peek flow!", false, "11:52")
                    )
                ),
                ChatThread(
                    id = "design",
                    name = "Design Sync",
                    initials = "DS",
                    timestamp = "10:15",
                    unreadCount = 4,
                    muted = true,
                    messages = listOf(
                        ChatMessage("Updated the Material You card corners to 28dp.", false, "10:10"),
                        ChatMessage("Looks super clean with dynamic wallpaper tones.", true, "10:12"),
                        ChatMessage("Swipe-up quick actions now stay pinned once revealed.", false, "10:15")
                    )
                ),
                ChatThread(
                    id = "alex",
                    name = "Alex Rivera",
                    initials = "AR",
                    timestamp = "Yesterday",
                    unreadCount = 0,
                    messages = listOf(
                        ChatMessage("Lunch at the noodle place tomorrow?", false, "Yesterday"),
                        ChatMessage("Count me in.", true, "Yesterday")
                    )
                ),
                ChatThread(
                    id = "mom",
                    name = "Mom",
                    initials = "M",
                    timestamp = "Yesterday",
                    unreadCount = 0,
                    messages = listOf(
                        ChatMessage("Call me when you're free tonight!", false, "Yesterday")
                    )
                )
            )
        )
    }

    var touchedThreadId by remember { mutableStateOf<String?>(null) }
    var activeOverlayThreadId by remember { mutableStateOf<String?>(null) }
    var openThreadId by remember { mutableStateOf<String?>(null) }
    var lastOpenThreadId by remember { mutableStateOf<String?>(null) }
    var sessionId by remember { mutableIntStateOf(0) }
    var isFingerDown by remember { mutableStateOf(false) }
    var swipeUpPx by remember { mutableFloatStateOf(0f) }
    var gesturePeakForce by remember { mutableIntStateOf(0) }
    var peekState by remember { mutableStateOf(PeekPopState()) }
    var latchedStage by remember { mutableStateOf(PeekPopStage.IDLE) }

    val latestConfig by rememberUpdatedState(config)
    val latestPeekState by rememberUpdatedState(peekState)
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 70.dp.toPx() }
    val touchSlopPx = with(density) { 18.dp.toPx() }

    val overlayTransitionState = remember { MutableTransitionState(false) }
    overlayTransitionState.targetState =
        openThreadId == null && peekState.stage != PeekPopStage.IDLE && peekState.stage != PeekPopStage.POPPED

    val conversationBackState = rememberPredictiveBackState()
    val peekBackState = rememberPredictiveBackState()

    LaunchedEffect(openThreadId) {
        if (openThreadId != null) {
            lastOpenThreadId = openThreadId
            conversationBackState.progress.snapTo(0f)
        }
    }

    LaunchedEffect(overlayTransitionState.isIdle, overlayTransitionState.currentState) {
        if (overlayTransitionState.isIdle &&
            !overlayTransitionState.currentState &&
            openThreadId == null &&
            peekState.stage == PeekPopStage.IDLE
        ) {
            peekBackState.progress.snapTo(0f)
            activeOverlayThreadId = null
            latchedStage = PeekPopStage.IDLE
            if (!isFingerDown) {
                peekState = PeekPopState()
                swipeUpPx = 0f
            }
        }
    }

    fun markThreadRead(threadId: String) {
        threads = threads.map { if (it.id == threadId) it.copy(unreadCount = 0) else it }
    }

    fun appendReply(threadId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        threads = threads.map { thread ->
            if (thread.id == threadId) {
                thread.copy(
                    unreadCount = 0,
                    timestamp = "Now",
                    messages = thread.messages + ChatMessage(trimmed, fromMe = true, time = "Now")
                )
            } else {
                thread
            }
        }
    }

    fun dismissPeek() {
        isFingerDown = false
        touchedThreadId = null
        swipeUpPx = 0f
        peekState = PeekPopState()
    }

    fun popOpenThread(threadId: String) {
        markThreadRead(threadId)
        openThreadId = threadId
        activeOverlayThreadId = null
        touchedThreadId = null
        latchedStage = PeekPopStage.IDLE
        isFingerDown = false
        swipeUpPx = 0f
        peekState = PeekPopState()
    }

    HandlePredictiveBack(enabled = openThreadId != null, state = conversationBackState) {
        openThreadId = null
    }
    HandlePredictiveBack(
        enabled = openThreadId == null && peekState.stage == PeekPopStage.PEEK_ACTIONS,
        state = peekBackState
    ) {
        dismissPeek()
    }

    LaunchedEffect(swipeThresholdPx) {
        combine(
            snapshotFlow,
            snapshotFlow { Triple(isFingerDown, swipeUpPx, touchedThreadId) }
        ) { snap, (down, swipe, id) ->
            Triple(snap.force255, down, swipe) to id
        }.collect { (input, id) ->
            if (openThreadId != null) return@collect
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
            if (next.stage == PeekPopStage.POPPED) {
                // Pop straight into the full interactive conversation and mark read!
                popOpenThread(id)
            } else {
                if (prevStage == PeekPopStage.IDLE && next.stage != PeekPopStage.IDLE) {
                    sessionId += 1
                    activeOverlayThreadId = id
                    peekBackState.progress.snapTo(0f)
                }
                if (next.stage != PeekPopStage.IDLE) {
                    latchedStage = next.stage
                }
                peekState = next
            }
        }
    }

    val displayedOpenThread = threads.firstOrNull { it.id == (openThreadId ?: lastOpenThreadId) }
    val peekThread = threads.firstOrNull { it.id == activeOverlayThreadId }

    Box(modifier = Modifier.fillMaxSize()) {
        if (openThreadId == null || conversationBackState.isGestureVisible) {
            val inboxModifier = if (openThreadId != null) {
                Modifier
                    .fillMaxSize()
                    .predictiveBackUnderlay(conversationBackState.progress.value)
            } else {
                Modifier.fillMaxSize()
            }
            Box(modifier = inboxModifier) {
                DemoSubpageScaffold(
                    title = DemoSubpage.MESSENGER.title,
                    snapshotFlow = snapshotFlow,
                    onBack = {
                        if (peekState.stage == PeekPopStage.PEEK_ACTIONS) dismissPeek() else onBack()
                    },
                    snackbarHostState = snackbarHostState
                ) { rootModifier, bottomInset ->
        val blurDp by animateDpAsState(
            targetValue = if (peekThread == null) {
                0.dp
            } else {
                when (peekState.stage) {
                    PeekPopStage.IDLE, PeekPopStage.POPPED -> 0.dp
                    PeekPopStage.EMERGING -> (10f * peekState.emergeProgress).dp
                    else -> 14.dp
                }
            },
            animationSpec = tween(120),
            label = "inboxBlur"
        )
        val scrimAlpha by animateFloatAsState(
            targetValue = if (peekThread == null) {
                0f
            } else {
                when (peekState.stage) {
                    PeekPopStage.IDLE, PeekPopStage.POPPED -> 0f
                    PeekPopStage.EMERGING -> 0.12f + 0.18f * peekState.emergeProgress
                    PeekPopStage.PEEK_LOCKED -> 0.34f
                    PeekPopStage.PEEK_ACTIONS -> 0.44f
                }
            },
            animationSpec = tween(120),
            label = "inboxScrim"
        )

        Box(modifier = rootModifier) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .gpuBlur { blurDp },
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp + bottomInset),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    ThreeStageForceStrip(snapshotFlow = snapshotFlow, config = config)
                }
                item {
                    Text(
                        text = "Press a thread to Peek silently (unread count stays intact). Swipe up in Peek for quick replies, or press past ${config.popThresholdForce} to Pop into the chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
                items(threads, key = { it.id }) { thread ->
                    val lastMsg = thread.messages.lastOrNull()?.text ?: ""
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(thread.id) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    if (latestPeekState.stage != PeekPopStage.IDLE) return@awaitEachGesture
                                    scope.launch { peekBackState.progress.snapTo(0f) }
                                    peekState = PeekPopState()
                                    latchedStage = PeekPopStage.IDLE
                                    touchedThreadId = thread.id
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
                                                if (peekLockY == null) peekLockY = change.position.y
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
                                        popOpenThread(thread.id)
                                        haptics.tapLight()
                                    } else {
                                        isFingerDown = false
                                        touchedThreadId = null
                                        swipeUpPx = 0f
                                    }
                                }
                            },
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (thread.unreadCount > 0) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = thread.initials,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (thread.unreadCount > 0) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = thread.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (thread.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold
                                        )
                                        if (thread.muted) {
                                            Icon(
                                                imageVector = Icons.Rounded.NotificationsOff,
                                                contentDescription = "Muted",
                                                modifier = Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = thread.timestamp,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = lastMsg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    if (thread.unreadCount > 0) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = "${thread.unreadCount}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val bp = peekBackState.progress.value
            val effectiveScrimAlpha = (scrimAlpha * (1f - 0.55f * bp)).coerceAtLeast(0f)
            if (effectiveScrimAlpha > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = effectiveScrimAlpha))
                        .then(
                            if (!isFingerDown && peekState.stage == PeekPopStage.PEEK_ACTIONS) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { dismissPeek() }
                            } else {
                                Modifier
                            }
                        )
                )
            }

            // Peek Preview + Swipe-Up Quick Replies & Thread Actions
            AnimatedVisibility(
                visibleState = overlayTransitionState,
                enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.80f, animationSpec = tween(110)),
                exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.88f, animationSpec = tween(100)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = bottomInset)
            ) {
                if (peekThread != null) {
                    key(sessionId) {
                        val visualStage = if (peekState.stage != PeekPopStage.IDLE && peekState.stage != PeekPopStage.POPPED) {
                            peekState.stage
                        } else {
                            latchedStage
                        }
                        val cardScale by animateFloatAsState(
                            targetValue = when (visualStage) {
                                PeekPopStage.PEEK_ACTIONS -> 0.94f
                                PeekPopStage.PEEK_LOCKED -> 0.96f
                                else -> 0.78f + 0.18f * peekState.emergeProgress
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "chatPeekScale"
                        )
                        val swipeOffsetDp by animateDpAsState(
                            targetValue = if (visualStage == PeekPopStage.PEEK_LOCKED) {
                                (-10f * peekState.swipeUpFraction).dp
                            } else {
                                0.dp
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "chatSwipeOffset"
                        )

                        val dir = if (peekBackState.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                        val backScale = 1f - 0.14f * bp
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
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
                                            contentDescription = "Swipe up for quick replies",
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
                                                popOpenThread(peekThread.id)
                                                haptics.pop()
                                            }
                                        } else {
                                            Modifier
                                        }
                                    ),
                                shape = RoundedCornerShape(28.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .gpuSmoothScaleLayer {
                                            abs(cardScale - 1f) > 0.002f || bp > 0.001f
                                        }
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = peekThread.name,
                                                style = MaterialTheme.typography.titleMedium.smoothScaled(),
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (peekThread.unreadCount > 0) {
                                                    "Peeking silently · Unread kept (${peekThread.unreadCount})"
                                                } else {
                                                    "Chat preview"
                                                },
                                                style = MaterialTheme.typography.labelSmall.smoothScaled(),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                    peekThread.messages.takeLast(3).forEach { msg ->
                                        ChatBubbleRow(message = msg)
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
                            Column(
                                modifier = Modifier.padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Quick Replies bar
                                Card(
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "QUICK REPLIES",
                                            style = MaterialTheme.typography.labelSmall.smoothScaled(),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf("On my way!", "Sounds good 👍", "In 5 min").forEach { reply ->
                                                AssistChip(
                                                    onClick = {
                                                        appendReply(peekThread.id, reply)
                                                        haptics.forcePress()
                                                        dismissPeek()
                                                        scope.launch {
                                                            snackbarHostState.showSnackbar("Sent \"$reply\" to ${peekThread.name}")
                                                        }
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Rounded.Reply,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = reply,
                                                            style = MaterialTheme.typography.labelLarge.smoothScaled(),
                                                            maxLines = 1
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                val threadActions = listOf(
                                    PeekQuickAction(
                                        id = "read",
                                        label = if (peekThread.unreadCount > 0) "Mark as Read" else "Mark as Unread",
                                        icon = if (peekThread.unreadCount > 0) Icons.Rounded.MarkChatRead else Icons.Rounded.MarkChatUnread
                                    ),
                                    PeekQuickAction(
                                        id = "mute",
                                        label = if (peekThread.muted) "Unmute Alerts" else "Mute Alerts",
                                        icon = if (peekThread.muted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff
                                    ),
                                    PeekQuickAction(
                                        id = "delete",
                                        label = "Delete Conversation",
                                        icon = Icons.Rounded.DeleteOutline,
                                        isDestructive = true
                                    )
                                )
                                PeekActionsMenuCard(
                                    actions = threadActions,
                                    onActionClick = { action ->
                                        haptics.tapLight()
                                        when (action.id) {
                                            "read" -> {
                                                threads = threads.map {
                                                    if (it.id == peekThread.id) {
                                                        it.copy(unreadCount = if (it.unreadCount > 0) 0 else 1)
                                                    } else it
                                                }
                                            }
                                            "mute" -> {
                                                threads = threads.map {
                                                    if (it.id == peekThread.id) it.copy(muted = !it.muted) else it
                                                }
                                            }
                                            "delete" -> {
                                                val removed = peekThread
                                                threads = threads.filterNot { it.id == removed.id }
                                                scope.launch {
                                                    val res = snackbarHostState.showSnackbar(
                                                        message = "Deleted chat with ${removed.name}",
                                                        actionLabel = "Undo"
                                                    )
                                                    if (res == SnackbarResult.ActionPerformed) {
                                                        threads = listOf(removed) + threads
                                                    }
                                                }
                                            }
                                        }
                                        dismissPeek()
                                    }
                                )
                            }
                        }
                    }
                    }
                }
            }
        }
    }
                if (openThreadId != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.14f * (1f - conversationBackState.progress.value)))
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = openThreadId != null && displayedOpenThread != null,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.94f, animationSpec = tween(160)),
            exit = fadeOut(tween(130)),
            modifier = Modifier.fillMaxSize()
        ) {
            if (displayedOpenThread != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .predictiveBackContainer(
                            progress = conversationBackState.progress.value,
                            swipeEdge = conversationBackState.swipeEdge
                        ),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ConversationView(
                        thread = displayedOpenThread,
                        snapshotFlow = snapshotFlow,
                        haptics = haptics,
                        onSendMessage = { msg ->
                            appendReply(displayedOpenThread.id, msg)
                            haptics.tapLight()
                        },
                        onBack = { openThreadId = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleRow(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromMe) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (message.fromMe) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.fromMe) 18.dp else 6.dp,
                bottomEnd = if (message.fromMe) 6.dp else 18.dp
            ),
            modifier = Modifier.widthIn(max = 260.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium.smoothScaled(),
                    color = if (message.fromMe) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = message.time,
                    style = MaterialTheme.typography.labelSmall.smoothScaled(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun ConversationView(
    thread: ChatThread,
    snapshotFlow: StateFlow<ForceSnapshot>,
    haptics: HapticsController,
    onSendMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(thread.messages.size) {
        if (thread.messages.isNotEmpty()) {
            listState.animateScrollToItem(thread.messages.lastIndex)
        }
    }

    DemoSubpageScaffold(
        title = thread.name,
        snapshotFlow = snapshotFlow,
        onBack = onBack
    ) { rootModifier, bottomInset ->
        Column(modifier = rootModifier) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(thread.messages) { msg ->
                    ChatBubbleRow(message = msg)
                }
            }

            Surface(
                tonalElevation = 3.dp,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp + bottomInset),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Message ${thread.name}...") },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    )
                    FilledIconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSendMessage(draft)
                                draft = ""
                            } else {
                                haptics.tapLight()
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }
}
