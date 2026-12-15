package dev.forbesii.touchez.ui.screens.demo

import androidx.activity.BackEventCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.ForceSnapshot
import dev.forbesii.touchez.platform.HapticsController
import dev.forbesii.touchez.ui.HandlePredictiveBack
import dev.forbesii.touchez.ui.gpuBlur
import dev.forbesii.touchez.ui.gpuSmoothScaleLayer
import dev.forbesii.touchez.ui.rememberPredictiveBackState
import dev.forbesii.touchez.ui.smoothScaled
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private data class HomeShortcut(
    val title: String,
    val subtitle: String? = null,
    val icon: ImageVector
)

private data class MockAppIcon(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val row: Int,
    val col: Int,
    val accentIndex: Int,
    val shortcuts: List<HomeShortcut>
)

@Composable
fun HomeScreenDemoScreen(
    snapshotFlow: StateFlow<ForceSnapshot>,
    config: EngineConfig,
    haptics: HapticsController,
    onBack: () -> Unit
) {
    val apps = remember {
        listOf(
            MockAppIcon(
                id = "camera",
                name = "Camera",
                icon = Icons.Rounded.CameraAlt,
                row = 0,
                col = 0,
                accentIndex = 0,
                shortcuts = listOf(
                    HomeShortcut("Take Selfie", icon = Icons.Rounded.PhotoCamera),
                    HomeShortcut("Record Video", icon = Icons.Rounded.Videocam),
                    HomeShortcut("Take Portrait", icon = Icons.Rounded.CameraAlt),
                    HomeShortcut("Scan QR Code", icon = Icons.Rounded.QrCodeScanner)
                )
            ),
            MockAppIcon(
                id = "messages",
                name = "Messages",
                icon = Icons.Rounded.ChatBubble,
                row = 0,
                col = 1,
                accentIndex = 1,
                shortcuts = listOf(
                    HomeShortcut("New Message", icon = Icons.Rounded.EditNote),
                    HomeShortcut("Maya Lin", "2 unread", Icons.Rounded.ChatBubble),
                    HomeShortcut("Liam Chen", "Recent thread", Icons.Rounded.ChatBubble)
                )
            ),
            MockAppIcon(
                id = "maps",
                name = "Maps",
                icon = Icons.Rounded.Map,
                row = 0,
                col = 2,
                accentIndex = 2,
                shortcuts = listOf(
                    HomeShortcut("Directions Home", "18 min via Ridge", Icons.Rounded.Directions),
                    HomeShortcut("Search Nearby", icon = Icons.Rounded.Search),
                    HomeShortcut("Mark My Location", icon = Icons.Rounded.LocationOn),
                    HomeShortcut("Send My Location", icon = Icons.AutoMirrored.Rounded.Send)
                )
            ),
            MockAppIcon(
                id = "phone",
                name = "Phone",
                icon = Icons.Rounded.Phone,
                row = 1,
                col = 0,
                accentIndex = 1,
                shortcuts = listOf(
                    HomeShortcut("Create New Contact", icon = Icons.Rounded.PersonAdd),
                    HomeShortcut("Search Contacts", icon = Icons.Rounded.Contacts),
                    HomeShortcut("View Most Recent Call", icon = Icons.Rounded.History),
                    HomeShortcut("Voicemail", icon = Icons.Rounded.Voicemail)
                )
            ),
            MockAppIcon(
                id = "music",
                name = "Music",
                icon = Icons.Rounded.MusicNote,
                row = 1,
                col = 1,
                accentIndex = 3,
                shortcuts = listOf(
                    HomeShortcut("Play Favorites", "Shuffle mix", Icons.Rounded.PlayArrow),
                    HomeShortcut("Search Music", icon = Icons.Rounded.Search),
                    HomeShortcut("Recently Added", icon = Icons.Rounded.LibraryMusic)
                )
            ),
            MockAppIcon(
                id = "notes",
                name = "Notes",
                icon = Icons.Rounded.EditNote,
                row = 1,
                col = 2,
                accentIndex = 0,
                shortcuts = listOf(
                    HomeShortcut("New Note", icon = Icons.Rounded.EditNote),
                    HomeShortcut("Scan Document", icon = Icons.Rounded.DocumentScanner),
                    HomeShortcut("Search Notes", icon = Icons.Rounded.Search)
                )
            ),
            MockAppIcon(
                id = "clock",
                name = "Clock",
                icon = Icons.Rounded.Alarm,
                row = 2,
                col = 0,
                accentIndex = 2,
                shortcuts = listOf(
                    HomeShortcut("Create Alarm", icon = Icons.Rounded.Alarm),
                    HomeShortcut("Start Stopwatch", icon = Icons.Rounded.Timer),
                    HomeShortcut("Start Timer", "10:00", Icons.Rounded.Timer)
                )
            ),
            MockAppIcon(
                id = "calendar",
                name = "Calendar",
                icon = Icons.Rounded.CalendarMonth,
                row = 2,
                col = 1,
                accentIndex = 3,
                shortcuts = listOf(
                    HomeShortcut("Add Event", icon = Icons.Rounded.Event),
                    HomeShortcut("Jump to Today", icon = Icons.Rounded.CalendarMonth)
                )
            ),
            MockAppIcon(
                id = "calc",
                name = "Calculator",
                icon = Icons.Rounded.Calculate,
                row = 2,
                col = 2,
                accentIndex = 0,
                shortcuts = emptyList() // Triggers ToucheZ "no actions" shake jiggle!
            )
        )
    }

    var pressedApp by remember { mutableStateOf<MockAppIcon?>(null) }
    var isFingerDown by remember { mutableStateOf(false) }
    var menuOpenApp by remember { mutableStateOf<MockAppIcon?>(null) }
    var pressProgress by remember { mutableFloatStateOf(0f) }
    var pointerRootOffset by remember { mutableStateOf(Offset.Zero) }
    var menuOpenPointerOrigin by remember { mutableStateOf<Offset?>(null) }
    var hasDraggedToSelect by remember { mutableStateOf(false) }
    var hoveredActionIndex by remember { mutableIntStateOf(-1) }
    var lastActionTitle by remember { mutableStateOf<String?>(null) }
    var lastActionSubtitle by remember { mutableStateOf<String?>(null) }
    var gestureEnteredPeek by remember { mutableStateOf(false) }
    var gesturePeakForce by remember { mutableIntStateOf(0) }
    var jigglingAppId by remember { mutableStateOf<String?>(null) }

    val menuBackState = rememberPredictiveBackState()
    var containerBounds by remember { mutableStateOf<Rect?>(null) }
    val iconBoundsMap = remember { mutableStateMapOf<String, Rect>() }
    var menuSize by remember { mutableStateOf(IntSize.Zero) }
    var latchedFocusedApp by remember { mutableStateOf<MockAppIcon?>(null) }
    val morphAnim = remember { Animatable(0f) }
    val menuRevealAnim = remember { Animatable(0f) }
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val shortcutBounds = remember { mutableStateMapOf<Int, Rect>() }
    val jiggleX = remember { Animatable(0f) }
    val latestConfig by rememberUpdatedState(config)
    val latestMenuOpenApp by rememberUpdatedState(menuOpenApp)
    val latestGestureEnteredPeek by rememberUpdatedState(gestureEnteredPeek)
    val dragSelectSlopPx = with(density) { 14.dp.toPx() }
    val touchSlopPx = with(density) { 18.dp.toPx() }
    val overlayGapPx = with(density) { 12.dp.toPx() }
    val overlayEdgePx = with(density) { 16.dp.toPx() }

    val activeFocusedApp: MockAppIcon? = menuOpenApp
        ?: pressedApp?.takeIf { pressProgress > 0.01f }
        ?: jigglingAppId?.let { jId -> apps.firstOrNull { it.id == jId } }

    LaunchedEffect(activeFocusedApp) {
        if (activeFocusedApp != null) {
            if (latchedFocusedApp != null && latchedFocusedApp?.id != activeFocusedApp.id && menuOpenApp == null) {
                morphAnim.snapTo(0f)
                menuRevealAnim.snapTo(0f)
            }
            latchedFocusedApp = activeFocusedApp
        }
    }

    LaunchedEffect(jigglingAppId) {
        if (jigglingAppId != null) {
            for (delta in listOf(-14f, 14f, -10f, 10f, -5f, 5f, 0f)) {
                jiggleX.animateTo(delta, animationSpec = tween(42))
            }
            jigglingAppId = null
        }
    }

    LaunchedEffect(Unit) {
        combine(
            snapshotFlow,
            snapshotFlow { Triple(isFingerDown, pressedApp, menuOpenApp) }
        ) { snap, (down, app, openApp) ->
            Triple(snap.force255, down, app to openApp)
        }.collect { (force, down, pair) ->
            val (app, openApp) = pair
            if (!down || app == null || openApp != null) {
                if (!down) pressProgress = 0f
                return@collect
            }
            if (force > gesturePeakForce) {
                gesturePeakForce = force
            }
            val start = latestConfig.peekStartForce
            val full = latestConfig.peekFullForce
            if (force >= full) {
                gestureEnteredPeek = true
                pressProgress = 1f
                if (app.shortcuts.isEmpty()) {
                    if (jigglingAppId != app.id) {
                        jigglingAppId = app.id
                        haptics.unsupportedReject()
                        pressProgress = 0f
                        isFingerDown = false
                        pressedApp = null
                        lastActionTitle = "${app.name} · No Quick Actions"
                        lastActionSubtitle = "Refusal jiggle"
                    }
                } else {
                    menuOpenApp = app
                    menuOpenPointerOrigin = pointerRootOffset
                    hasDraggedToSelect = false
                    shortcutBounds.clear()
                    hoveredActionIndex = -1
                    haptics.peek()
                }
            } else if (force >= start) {
                gestureEnteredPeek = true
                pressProgress = ((force - start).toFloat() / (full - start).coerceAtLeast(1)).coerceIn(0f, 1f)
            } else {
                pressProgress = 0f
            }
        }
    }

    fun dismissMenu() {
        menuOpenApp = null
        menuOpenPointerOrigin = null
        hasDraggedToSelect = false
        pressedApp = null
        isFingerDown = false
        hoveredActionIndex = -1
    }

    fun executeShortcut(app: MockAppIcon, shortcut: HomeShortcut) {
        haptics.forcePress()
        dismissMenu()
        lastActionTitle = "${app.name} → ${shortcut.title}"
        lastActionSubtitle = "Quick Action"
    }

    fun openAppNormally(app: MockAppIcon) {
        haptics.tapLight()
        dismissMenu()
        lastActionTitle = "Opened ${app.name}"
        lastActionSubtitle = "Normal tap"
    }

    HandlePredictiveBack(enabled = menuOpenApp != null, state = menuBackState) {
        dismissMenu()
    }

    LaunchedEffect(menuOpenApp) {
        if (menuOpenApp != null) {
            menuBackState.progress.snapTo(0f)
            launch {
                morphAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            launch {
                menuRevealAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.80f,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
        } else {
            launch {
                morphAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            launch {
                menuRevealAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 120)
                )
            }
        }
    }

    DemoSubpageScaffold(
        title = DemoSubpage.HOME_SCREEN.title,
        snapshotFlow = snapshotFlow,
        onBack = {
            if (menuOpenApp != null) dismissMenu() else onBack()
        }
    ) { rootModifier, bottomInset ->
        val bottomInsetPx = with(density) { bottomInset.toPx() }
        val bp = menuBackState.progress.value
        val blurDp by animateDpAsState(
            targetValue = when {
                menuOpenApp != null -> (14f * (1f - 0.35f * bp)).dp
                pressedApp != null && pressProgress > 0.01f -> (10f * pressProgress).dp
                else -> 0.dp
            },
            animationSpec = tween(100),
            label = "homeBlur"
        )

        LaunchedEffect(activeFocusedApp, morphAnim.value, menuRevealAnim.value, blurDp) {
            if (activeFocusedApp == null &&
                morphAnim.value <= 0.01f &&
                menuRevealAnim.value <= 0.01f &&
                blurDp <= 0.5.dp
            ) {
                latchedFocusedApp = null
            }
        }

        val scrimAlpha by animateFloatAsState(
            targetValue = when {
                menuOpenApp != null -> 0.30f * (1f - 0.65f * bp)
                pressedApp != null && pressProgress > 0.01f -> 0.16f * pressProgress
                else -> 0f
            },
            animationSpec = tween(100),
            label = "homeScrim"
        )

        Box(
            modifier = rootModifier
                .onGloballyPositioned { coords ->
                    containerBounds = coords.boundsInRoot()
                }
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainerLowest,
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        )
                    )
                )
        ) {
            // Home Screen Grid
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .gpuBlur { blurDp }
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp + bottomInset),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ThreeStageForceStrip(snapshotFlow = snapshotFlow, config = config)

                Text(
                    text = "Press firmly (>= ${config.peekFullForce}) for Quick Actions, tap the lifted badge to open normally, or try Calculator for no-actions jiggle.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(4.dp))

                apps.chunked(3).forEach { rowApps ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        rowApps.forEach { app ->
                            val isElevated = latchedFocusedApp?.id == app.id
                            var iconRootTopLeft by remember { mutableStateOf(Offset.Zero) }

                            Column(
                                modifier = Modifier
                                    .width(96.dp)
                                    .graphicsLayer {
                                        alpha = if (isElevated) 0f else 1f
                                        translationX = if (!isElevated && jigglingAppId == app.id) jiggleX.value else 0f
                                    }
                                    .onGloballyPositioned { coords ->
                                        iconRootTopLeft = coords.boundsInRoot().topLeft
                                    }
                                    .pointerInput(app.id) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            if (latestMenuOpenApp != null) return@awaitEachGesture
                                            gestureEnteredPeek = false
                                            gesturePeakForce = snapshotFlow.value.force255
                                            pressedApp = app
                                            isFingerDown = true
                                            var maxMovePx = 0f
                                            pointerRootOffset = iconRootTopLeft + down.position

                                            do {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull()
                                                if (change != null) {
                                                    maxMovePx = maxOf(
                                                        maxMovePx,
                                                        (change.position - down.position).getDistance()
                                                    )
                                                    pointerRootOffset = iconRootTopLeft + change.position
                                                    val open = latestMenuOpenApp
                                                    if (open != null) {
                                                        change.consume()
                                                        val origin = menuOpenPointerOrigin ?: pointerRootOffset
                                                        if (!hasDraggedToSelect && (pointerRootOffset - origin).getDistance() >= dragSelectSlopPx) {
                                                            hasDraggedToSelect = true
                                                        }
                                                        val hit = if (hasDraggedToSelect) {
                                                            shortcutBounds.entries.firstOrNull { (_, rect) ->
                                                                rect.contains(pointerRootOffset)
                                                            }?.key ?: -1
                                                        } else {
                                                            -1
                                                        }
                                                        if (hit != hoveredActionIndex) {
                                                            hoveredActionIndex = hit
                                                            if (hit >= 0) haptics.selectionTick()
                                                        }
                                                    } else if (pressProgress > 0.05f) {
                                                        change.consume()
                                                    }
                                                }
                                            } while (event.changes.any { it.pressed })

                                            val open = latestMenuOpenApp
                                            if (open != null) {
                                                if (hoveredActionIndex in open.shortcuts.indices) {
                                                    executeShortcut(open, open.shortcuts[hoveredActionIndex])
                                                }
                                                // If lifted while NOT over an action, menu stays pinned open for tapping!
                                            } else if (!latestGestureEnteredPeek &&
                                                gesturePeakForce < latestConfig.peekStartForce &&
                                                maxMovePx < touchSlopPx
                                            ) {
                                                openAppNormally(app)
                                            }
                                            isFingerDown = false
                                            if (latestMenuOpenApp == null) {
                                                pressedApp = null
                                            }
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val (bg, fg) = appIconColors(app.accentIndex)
                                Box(
                                    modifier = Modifier
                                        .size(66.dp)
                                        .onGloballyPositioned { coords ->
                                            iconBoundsMap[app.id] = coords.boundsInRoot()
                                        }
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(bg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = app.icon,
                                        contentDescription = app.name,
                                        tint = fg,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Text(
                                    text = app.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                Surface(
                    color = if (lastActionTitle != null) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = lastActionTitle ?: "Tap an app or use Quick Actions",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (lastActionTitle != null) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Surface(
                            color = if (lastActionTitle != null) {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            shape = RoundedCornerShape(100.dp)
                        ) {
                            Text(
                                text = lastActionSubtitle ?: "Last Action",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (lastActionTitle != null) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Progressive Scrim (below unblurred focused icon & Quick Actions menu)
            if (scrimAlpha > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = scrimAlpha))
                        .then(
                            if (menuOpenApp != null) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { dismissMenu() }
                            } else {
                                Modifier
                            }
                        )
                )
            }

            // Unblurred Focused App Icon -> Morphing Pill Badge & Pop-Out Quick Actions Menu
            val displayApp = latchedFocusedApp
            val cBounds = containerBounds
            val iRect = displayApp?.let { iconBoundsMap[it.id] }
            if (displayApp != null && cBounds != null && iRect != null && cBounds.width > 0f && cBounds.height > 0f) {
                val pillTextStyle = MaterialTheme.typography.titleMedium
                    .copy(fontWeight = FontWeight.Bold)
                    .smoothScaled()
                val measuredLabelWidthPx = remember(displayApp.name, pillTextStyle) {
                    textMeasurer.measure(text = displayApp.name, style = pillTextStyle).size.width
                }
                val pillWidthDp = with(density) {
                    (16.dp.toPx() + 26.dp.toPx() + 10.dp.toPx() + measuredLabelWidthPx + 16.dp.toPx())
                        .toDp()
                        .coerceAtLeast(66.dp)
                }
                val pillHeightDp = 52.dp

                val m = morphAnim.value.coerceIn(0f, 1f)
                val menuReveal = menuRevealAnim.value.coerceIn(0f, 1f)
                val isScalingPeek = menuOpenApp == null && pressedApp?.id == displayApp.id && pressProgress > 0.01f
                val peekScale by animateFloatAsState(
                    targetValue = if (isScalingPeek) 1f + 0.12f * pressProgress else 1f,
                    animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
                    label = "elevatedPeekScale"
                )
                val peekElevationDp by animateDpAsState(
                    targetValue = when {
                        menuOpenApp != null -> 10.dp
                        isScalingPeek -> (10f * pressProgress).dp
                        else -> 0.dp
                    },
                    animationSpec = tween(100),
                    label = "elevatedPeekElevation"
                )

                val cWidth = cBounds.width
                val cHeight = cBounds.height
                val iconCenterX = iRect.center.x - cBounds.left
                val iconCenterY = iRect.center.y - cBounds.top
                val startX = iRect.left - cBounds.left
                val startY = iRect.top - cBounds.top

                val pillWidthPx = with(density) { pillWidthDp.toPx() }
                val pillHeightPx = with(density) { pillHeightDp.toPx() }
                val safeBottom = cHeight - bottomInsetPx - overlayEdgePx
                val maxPillX = (cWidth - overlayEdgePx - pillWidthPx).coerceAtLeast(overlayEdgePx)
                val maxPillY = (safeBottom - pillHeightPx).coerceAtLeast(overlayEdgePx)

                val desiredPillX = when (displayApp.col) {
                    0 -> startX
                    2 -> (iRect.right - cBounds.left) - pillWidthPx
                    else -> iconCenterX - pillWidthPx / 2f
                }
                val pillX = desiredPillX.coerceIn(overlayEdgePx, maxPillX)
                val pillY = (iconCenterY - pillHeightPx / 2f).coerceIn(overlayEdgePx, maxPillY)

                val currentWidth = lerp(66.dp, pillWidthDp, m)
                val currentHeight = lerp(66.dp, pillHeightDp, m)
                val currentCorner = lerp(20.dp, 22.dp, m)
                val currentIconSize = lerp(32.dp, 26.dp, m)
                val iconOffsetX = lerp(17.dp, 16.dp, m)
                val currentX = startX + (pillX - startX) * m
                val currentY = startY + (pillY - startY) * m

                val pillTop = pillY
                val pillBottom = pillY + pillHeightPx
                val spaceBelow = safeBottom - (pillBottom + overlayGapPx)
                val spaceAbove = (pillTop - overlayGapPx) - overlayEdgePx
                val placeBelow = if (displayApp.row >= 2) {
                    false
                } else if (menuSize.height > 0) {
                    spaceBelow >= menuSize.height || spaceBelow >= spaceAbove
                } else {
                    true
                }

                val maxMenuX = (cWidth - overlayEdgePx - menuSize.width).coerceAtLeast(overlayEdgePx)
                val desiredMenuX = when (displayApp.col) {
                    0 -> startX
                    2 -> (iRect.right - cBounds.left) - menuSize.width
                    else -> iconCenterX - menuSize.width / 2f
                }
                val menuX = desiredMenuX.coerceIn(overlayEdgePx, maxMenuX)
                val menuY = if (placeBelow) {
                    val maxBelowY = (safeBottom - menuSize.height).coerceAtLeast(pillBottom + overlayGapPx)
                    (pillBottom + overlayGapPx).coerceAtMost(maxBelowY)
                } else {
                    (pillTop - overlayGapPx - menuSize.height).coerceAtLeast(overlayEdgePx)
                }

                val dir = if (menuBackState.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                val menuBackAlpha = 1f - 0.45f * bp

                Box(modifier = Modifier.fillMaxSize()) {
                    val (bg, fg) = appIconColors(displayApp.accentIndex)
                    val labelAlpha = ((m - 0.28f) / 0.72f).coerceIn(0f, 1f)
                    val captionAlpha = (1f - m / 0.40f).coerceIn(0f, 1f)

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
                            .graphicsLayer {
                                val combinedScale = peekScale * (1f - 0.12f * bp)
                                scaleX = combinedScale
                                scaleY = combinedScale
                                translationX = (if (jigglingAppId == displayApp.id) jiggleX.value else 0f) +
                                    dir * 14.dp.toPx() * bp
                            }
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(width = currentWidth, height = currentHeight)
                                .then(
                                    if (menuOpenApp != null && !isFingerDown) {
                                        Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { openAppNormally(displayApp) }
                                    } else {
                                        Modifier
                                    }
                                ),
                            shape = RoundedCornerShape(currentCorner),
                            shadowElevation = peekElevationDp,
                            color = bg
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .gpuSmoothScaleLayer {
                                        isScalingPeek || (m > 0.01f && m < 0.99f) || bp > 0.001f
                                    }
                                    .clip(RoundedCornerShape(currentCorner))
                            ) {
                                Icon(
                                    imageVector = displayApp.icon,
                                    contentDescription = displayApp.name,
                                    tint = fg,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .offset(x = iconOffsetX)
                                        .size(currentIconSize)
                                )
                                if (labelAlpha > 0.01f) {
                                    Text(
                                        text = displayApp.name,
                                        style = pillTextStyle,
                                        color = fg,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .offset(x = 52.dp - 8.dp * (1f - labelAlpha))
                                            .graphicsLayer { alpha = labelAlpha }
                                    )
                                }
                            }
                        }

                        if (captionAlpha > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .offset(x = (-15).dp, y = 72.dp)
                                    .width(96.dp)
                                    .graphicsLayer { alpha = captionAlpha },
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Text(
                                    text = displayApp.name,
                                    style = MaterialTheme.typography.labelMedium.smoothScaled(),
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (displayApp.shortcuts.isNotEmpty() && (menuOpenApp != null || menuReveal > 0.01f)) {
                        Card(
                            modifier = Modifier
                                .offset { IntOffset(menuX.roundToInt(), menuY.roundToInt()) }
                                .widthIn(max = 292.dp)
                                .fillMaxWidth(0.76f)
                                .onSizeChanged { menuSize = it }
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(
                                        pivotFractionX = when (displayApp.col) {
                                            0 -> 0.15f
                                            2 -> 0.85f
                                            else -> 0.5f
                                        },
                                        pivotFractionY = if (placeBelow) 0f else 1f
                                    )
                                    val revealScale = 0.78f + 0.22f * menuReveal
                                    val menuScale = revealScale * (1f - 0.12f * bp)
                                    scaleX = menuScale
                                    scaleY = menuScale
                                    translationX = dir * 14.dp.toPx() * bp
                                    translationY = (if (placeBelow) -10.dp.toPx() else 10.dp.toPx()) * (1f - menuReveal)
                                    alpha = if (menuSize != IntSize.Zero) menuReveal * menuBackAlpha else 0f
                                },
                            shape = RoundedCornerShape(24.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            Column(
                                modifier = Modifier.gpuSmoothScaleLayer {
                                    menuReveal < 0.99f || bp > 0.001f
                                }
                            ) {
                                displayApp.shortcuts.forEachIndexed { idx, shortcut ->
                                    val isHovered = hoveredActionIndex == idx
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (isHovered) MaterialTheme.colorScheme.primaryContainer
                                                else Color.Transparent
                                            )
                                            .onGloballyPositioned { coords ->
                                                if (menuOpenApp != null) {
                                                    shortcutBounds[idx] = coords.boundsInRoot()
                                                }
                                            }
                                            .clickable(enabled = menuOpenApp != null) {
                                                executeShortcut(displayApp, shortcut)
                                            }
                                            .padding(horizontal = 18.dp, vertical = 14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                            Text(
                                                text = shortcut.title,
                                                style = MaterialTheme.typography.titleSmall.smoothScaled(),
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isHovered) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (shortcut.subtitle != null) {
                                                Text(
                                                    text = shortcut.subtitle,
                                                    style = MaterialTheme.typography.bodySmall.smoothScaled(),
                                                    color = if (isHovered) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = shortcut.icon,
                                            contentDescription = null,
                                            tint = if (isHovered) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    if (idx < displayApp.shortcuts.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun appIconColors(index: Int): Pair<Color, Color> = when (index % 4) {
    0 -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    1 -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    2 -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    else -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
}
