package dev.forbesii.touchez.ui.screens.demo

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.ForceSnapshot
import dev.forbesii.touchez.platform.HapticsController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private enum class TrackpadMode {
    TYPING,
    CURSOR_TRACKPAD,
    TEXT_SELECTION
}

private data class KeyBounds(val label: String, val rect: Rect)

private const val DEFAULT_SAMPLE_TEXT =
    "ToucheZ estimates screen force from barometer pressure changes.\n" +
        "Press firmly on this keyboard to fade the keys into a trackpad.\n" +
        "Glide to move the cursor, then push harder to select text!"

@Composable
fun KeyboardTrackpadDemoScreen(
    snapshotFlow: StateFlow<ForceSnapshot>,
    config: EngineConfig,
    haptics: HapticsController,
    onBack: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var text by remember { mutableStateOf(DEFAULT_SAMPLE_TEXT) }
    var cursorIndex by remember { mutableIntStateOf(42) }
    var selectionAnchor by remember { mutableStateOf<Int?>(null) }

    var trackpadMode by remember { mutableStateOf(TrackpadMode.TYPING) }
    var isFingerDown by remember { mutableStateOf(false) }
    var gestureEnteredTrackpad by remember { mutableStateOf(false) }
    var repressSelectArmed by remember { mutableStateOf(false) }

    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val latestTextLayout by rememberUpdatedState(textLayoutResult)
    var preferredCursorX by remember { mutableStateOf<Float?>(null) }
    var caretVisible by remember { mutableStateOf(true) }

    val latestConfig by rememberUpdatedState(config)
    val latestMode by rememberUpdatedState(trackpadMode)
    val latestText by rememberUpdatedState(text)
    val latestCursor by rememberUpdatedState(cursorIndex)

    val charStepPx = with(LocalDensity.current) { 10.dp.toPx() }
    val lineStepPx = with(LocalDensity.current) { 26.dp.toPx() }
    val keyRects = remember { mutableListOf<KeyBounds>() }

    LaunchedEffect(cursorIndex, trackpadMode) {
        caretVisible = true
        if (trackpadMode == TrackpadMode.TYPING) {
            while (true) {
                delay(530L)
                caretVisible = !caretVisible
            }
        }
    }

    LaunchedEffect(Unit) {
        combine(
            snapshotFlow,
            snapshotFlow { isFingerDown }
        ) { snap, down ->
            snap.force255 to down
        }.collect { (force, down) ->
            if (!down) {
                if (trackpadMode != TrackpadMode.TYPING) {
                    trackpadMode = TrackpadMode.TYPING
                }
                repressSelectArmed = false
                preferredCursorX = null
                return@collect
            }
            when (trackpadMode) {
                TrackpadMode.TYPING -> {
                    if (force >= latestConfig.peekFullForce) {
                        gestureEnteredTrackpad = true
                        trackpadMode = TrackpadMode.CURSOR_TRACKPAD
                        repressSelectArmed = false
                        selectionAnchor = null
                        preferredCursorX = null
                        haptics.peek()
                    }
                }
                TrackpadMode.CURSOR_TRACKPAD -> {
                    val start = latestConfig.peekStartForce
                    val full = maxOf(start + 1, latestConfig.peekFullForce)
                    val shouldSelect = (repressSelectArmed && force >= full) ||
                        (!repressSelectArmed && force >= latestConfig.popThresholdForce)
                    if (shouldSelect) {
                        trackpadMode = TrackpadMode.TEXT_SELECTION
                        repressSelectArmed = false
                        val (wStart, wEnd) = wordBoundsAt(latestText, latestCursor)
                        selectionAnchor = wStart
                        cursorIndex = wEnd
                        haptics.pop()
                    } else if (force <= start) {
                        repressSelectArmed = true
                    }
                }
                TrackpadMode.TEXT_SELECTION -> Unit
            }
        }
    }

    fun moveCursor(deltaCols: Int, deltaLines: Int) {
        val str = latestText
        if (str.isEmpty()) return
        var idx = latestCursor.coerceIn(0, str.length)
        if (deltaCols != 0) {
            idx = (idx + deltaCols).coerceIn(0, str.length)
            preferredCursorX = null
        }
        if (deltaLines != 0) {
            val layout = latestTextLayout
            if (layout != null && layout.layoutInput.text.length == str.length && layout.lineCount > 0) {
                val currentLine = layout.getLineForOffset(idx)
                val targetLine = (currentLine + deltaLines).coerceIn(0, layout.lineCount - 1)
                if (targetLine != currentLine) {
                    val targetX = preferredCursorX ?: layout.getCursorRect(idx).left.also { preferredCursorX = it }
                    val targetY = (layout.getLineTop(targetLine) + layout.getLineBottom(targetLine)) / 2f
                    val lineStart = layout.getLineStart(targetLine)
                    val rawEnd = layout.getLineEnd(targetLine, visibleEnd = false)
                    val maxOffset = maxCursorOffsetForVisualLine(
                        textLength = str.length,
                        lineIndex = targetLine,
                        lineCount = layout.lineCount,
                        lineStart = lineStart,
                        rawLineEnd = rawEnd
                    )
                    idx = layout.getOffsetForPosition(Offset(targetX, targetY)).coerceIn(lineStart, maxOffset)
                }
            } else {
                val lines = str.split("\n")
                var lineIdx = 0
                var offset = 0
                var col = 0
                for (i in lines.indices) {
                    val end = offset + lines[i].length
                    if (idx <= end || i == lines.lastIndex) {
                        lineIdx = i
                        col = (idx - offset).coerceAtLeast(0)
                        break
                    }
                    offset = end + 1
                }
                val targetLine = (lineIdx + deltaLines).coerceIn(0, lines.lastIndex)
                var newOffset = 0
                for (i in 0 until targetLine) {
                    newOffset += lines[i].length + 1
                }
                idx = (newOffset + min(col, lines[targetLine].length)).coerceIn(0, str.length)
            }
        }
        if (idx != cursorIndex) {
            cursorIndex = idx
            haptics.selectionTick()
        }
    }

    fun applyKeyPress(key: String) {
        preferredCursorX = null
        val str = text
        val selStart = selectionAnchor?.let { min(it, cursorIndex) }
        val selEnd = selectionAnchor?.let { max(it, cursorIndex) }

        when (key) {
            "BACK" -> {
                if (selStart != null && selEnd != null && selStart != selEnd) {
                    text = str.removeRange(selStart, selEnd)
                    cursorIndex = selStart
                    selectionAnchor = null
                } else if (cursorIndex > 0) {
                    text = str.removeRange(cursorIndex - 1, cursorIndex)
                    cursorIndex -= 1
                }
            }
            "ENTER" -> {
                val base = if (selStart != null && selEnd != null) str.removeRange(selStart, selEnd) else str
                val pos = selStart ?: cursorIndex
                text = base.substring(0, pos) + "\n" + base.substring(pos)
                cursorIndex = pos + 1
                selectionAnchor = null
            }
            "SPACE" -> {
                val base = if (selStart != null && selEnd != null) str.removeRange(selStart, selEnd) else str
                val pos = selStart ?: cursorIndex
                text = base.substring(0, pos) + " " + base.substring(pos)
                cursorIndex = pos + 1
                selectionAnchor = null
            }
            else -> {
                val base = if (selStart != null && selEnd != null) str.removeRange(selStart, selEnd) else str
                val pos = selStart ?: cursorIndex
                val ch = key.lowercase()
                text = base.substring(0, pos) + ch + base.substring(pos)
                cursorIndex = pos + ch.length
                selectionAnchor = null
            }
        }
        haptics.tapLight()
    }

    DemoSubpageScaffold(
        title = DemoSubpage.KEYBOARD_TRACKPAD.title,
        snapshotFlow = snapshotFlow,
        onBack = onBack,
        snackbarHostState = snackbarHostState
    ) { rootModifier, bottomInset ->
        Column(
            modifier = rootModifier.padding(
                start = 14.dp,
                end = 14.dp,
                top = 10.dp,
                bottom = 10.dp + bottomInset
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ThreeStageForceStrip(snapshotFlow = snapshotFlow, config = config)

            // Editor Note Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = when (trackpadMode) {
                                TrackpadMode.TYPING -> MaterialTheme.colorScheme.surfaceContainerHigh
                                TrackpadMode.CURSOR_TRACKPAD -> MaterialTheme.colorScheme.primaryContainer
                                TrackpadMode.TEXT_SELECTION -> MaterialTheme.colorScheme.tertiaryContainer
                            },
                            shape = RoundedCornerShape(100.dp)
                        ) {
                            Text(
                                text = when (trackpadMode) {
                                    TrackpadMode.TYPING -> "Typing Mode"
                                    TrackpadMode.CURSOR_TRACKPAD -> "Trackpad Cursor"
                                    TrackpadMode.TEXT_SELECTION -> "Selection Mode"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(
                                onClick = {
                                    val s = selectionAnchor?.let { min(it, cursorIndex) } ?: 0
                                    val e = selectionAnchor?.let { max(it, cursorIndex) } ?: text.length
                                    val copied = text.substring(s, e)
                                    clipboard.setText(AnnotatedString(copied))
                                    scope.launch { snackbarHostState.showSnackbar("Copied ${copied.length} chars") }
                                },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp)) },
                                label = { Text(if (selectionAnchor != null) "Copy Sel" else "Copy") }
                            )
                            AssistChip(
                                onClick = {
                                    text = DEFAULT_SAMPLE_TEXT
                                    cursorIndex = 42
                                    selectionAnchor = null
                                    preferredCursorX = null
                                },
                                leadingIcon = { Icon(Icons.Rounded.RestartAlt, null, Modifier.size(16.dp)) },
                                label = { Text("Reset") }
                            )
                        }
                    }

                    val highlightBg = MaterialTheme.colorScheme.tertiaryContainer
                    val cursorColor = MaterialTheme.colorScheme.primary
                    val hasSelection = selectionAnchor != null && selectionAnchor != cursorIndex
                    val annotated = remember(text, cursorIndex, selectionAnchor, highlightBg) {
                        buildAnnotatedString {
                            val safeCursor = cursorIndex.coerceIn(0, text.length)
                            val selStart = selectionAnchor?.let { min(it, safeCursor) }
                            val selEnd = selectionAnchor?.let { max(it, safeCursor) }
                            if (selStart != null && selEnd != null && selStart != selEnd) {
                                append(text.substring(0, selStart))
                                withStyle(SpanStyle(background = highlightBg, fontWeight = FontWeight.SemiBold)) {
                                    append(text.substring(selStart, selEnd))
                                }
                                append(text.substring(selEnd))
                            } else {
                                append(text)
                            }
                        }
                    }

                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodyLarge,
                        onTextLayout = { textLayoutResult = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .drawWithContent {
                                drawContent()
                                if (!hasSelection && caretVisible) {
                                    val layout = textLayoutResult ?: return@drawWithContent
                                    val safeOffset = cursorIndex.coerceIn(0, layout.layoutInput.text.length)
                                    val rect = layout.getCursorRect(safeOffset)
                                    val caretWidthPx = 2.dp.toPx()
                                    val x = rect.left.coerceIn(
                                        caretWidthPx / 2f,
                                        (size.width - caretWidthPx / 2f).coerceAtLeast(caretWidthPx / 2f)
                                    )
                                    val insetY = 1.dp.toPx()
                                    drawLine(
                                        color = cursorColor,
                                        start = Offset(x, rect.top + insetY),
                                        end = Offset(x, (rect.bottom - insetY).coerceAtLeast(rect.top + insetY)),
                                        strokeWidth = caretWidthPx,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                    )

                    if (selectionAnchor != null && selectionAnchor != cursorIndex) {
                        AssistChip(
                            onClick = {
                                val s = min(selectionAnchor!!, cursorIndex)
                                val e = max(selectionAnchor!!, cursorIndex)
                                text = text.removeRange(s, e)
                                cursorIndex = s
                                selectionAnchor = null
                                haptics.tapLight()
                            },
                            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(16.dp)) },
                            label = { Text("Delete Selection") }
                        )
                    }
                }
            }

            // Mock Material You Keyboard -> Trackpad Surface
            val keyLabelAlpha by animateFloatAsState(
                targetValue = if (trackpadMode == TrackpadMode.TYPING) 1f else 0.08f,
                animationSpec = tween(140),
                label = "keyAlpha"
            )
            val kbBg by animateColorAsState(
                targetValue = when (trackpadMode) {
                    TrackpadMode.TYPING -> MaterialTheme.colorScheme.surfaceContainerHigh
                    TrackpadMode.CURSOR_TRACKPAD -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    TrackpadMode.TEXT_SELECTION -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f)
                },
                label = "kbBg"
            )

            var kbTopLeftX by remember { mutableStateOf(0f) }
            var kbTopLeftY by remember { mutableStateOf(0f) }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        kbTopLeftX = b.left
                        kbTopLeftY = b.top
                    }
                    .pointerInput(charStepPx, lineStepPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            gestureEnteredTrackpad = false
                            isFingerDown = true
                            var prevX = down.position.x
                            var prevY = down.position.y
                            var accumX = 0f
                            var accumY = 0f
                            var peakForce = snapshotFlow.value.force255
                            val startRootX = kbTopLeftX + down.position.x
                            val startRootY = kbTopLeftY + down.position.y

                            do {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull()
                                peakForce = maxOf(peakForce, snapshotFlow.value.force255)
                                if (change != null) {
                                    if (latestMode != TrackpadMode.TYPING) {
                                        change.consume()
                                        accumX += (change.position.x - prevX)
                                        accumY += (change.position.y - prevY)
                                        val dxSteps = (accumX / charStepPx).toInt()
                                        val dySteps = (accumY / lineStepPx).toInt()
                                        if (dxSteps != 0 || dySteps != 0) {
                                            moveCursor(dxSteps, dySteps)
                                            accumX -= dxSteps * charStepPx
                                            accumY -= dySteps * lineStepPx
                                        }
                                    }
                                    prevX = change.position.x
                                    prevY = change.position.y
                                }
                            } while (event.changes.any { it.pressed })

                            if (latestMode == TrackpadMode.TYPING &&
                                !gestureEnteredTrackpad &&
                                peakForce < latestConfig.peekFullForce
                            ) {
                                val totalDrag = abs(prevX - down.position.x) + abs(prevY - down.position.y)
                                if (totalDrag < 28f) {
                                    val hit = keyRects.firstOrNull {
                                        startRootX in it.rect.left..it.rect.right &&
                                            startRootY in it.rect.top..it.rect.bottom
                                    }
                                    if (hit != null) {
                                        applyKeyPress(hit.label)
                                    }
                                }
                            }
                            isFingerDown = false
                        }
                    },
                shape = RoundedCornerShape(24.dp),
                color = kbBg
            ) {
                Box(modifier = Modifier.padding(8.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(keyLabelAlpha),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val rows = listOf(
                            listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"),
                            listOf("A", "S", "D", "F", "G", "H", "J", "K", "L"),
                            listOf("Z", "X", "C", "V", "B", "N", "M", "BACK")
                        )
                        rows.forEachIndexed { rIdx, rowKeys ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (rIdx == 1) Spacer(Modifier.width(12.dp))
                                rowKeys.forEach { key ->
                                    val weight = if (key == "BACK") 1.5f else 1f
                                    Surface(
                                        modifier = Modifier
                                            .weight(weight)
                                            .height(44.dp)
                                            .onGloballyPositioned { coords ->
                                                val r = coords.boundsInRoot()
                                                keyRects.removeAll { it.label == key }
                                                keyRects.add(KeyBounds(key, r))
                                            },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (key == "BACK") {
                                                Icon(Icons.AutoMirrored.Rounded.Backspace, null, Modifier.size(18.dp))
                                            } else {
                                                Text(key, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                }
                                if (rIdx == 1) Spacer(Modifier.width(12.dp))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(3f)
                                    .height(44.dp)
                                    .onGloballyPositioned { coords ->
                                        keyRects.removeAll { it.label == "SPACE" }
                                        keyRects.add(KeyBounds("SPACE", coords.boundsInRoot()))
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.SpaceBar, null, Modifier.size(20.dp))
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(44.dp)
                                    .onGloballyPositioned { coords ->
                                        keyRects.removeAll { it.label == "ENTER" }
                                        keyRects.add(KeyBounds("ENTER", coords.boundsInRoot()))
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardReturn, null, Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    if (trackpadMode != TrackpadMode.TYPING) {
                        Text(
                            text = if (trackpadMode == TrackpadMode.TEXT_SELECTION) {
                                "Drag to expand selection"
                            } else {
                                "Glide finger to move cursor · Press past ${config.popThresholdForce} to select"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }
    }
}

private fun wordBoundsAt(text: String, index: Int): Pair<Int, Int> {
    if (text.isEmpty()) return 0 to 0
    val safe = index.coerceIn(0, text.lastIndex)
    var s = safe
    while (s > 0 && text[s - 1].isLetterOrDigit()) s--
    var e = safe
    while (e < text.length && text[e].isLetterOrDigit()) e++
    if (s == e) {
        e = (s + 1).coerceAtMost(text.length)
    }
    return s to e
}

internal fun maxCursorOffsetForVisualLine(
    textLength: Int,
    lineIndex: Int,
    lineCount: Int,
    lineStart: Int,
    rawLineEnd: Int
): Int {
    if (textLength <= 0 || lineCount <= 0) return 0
    return if (lineIndex >= lineCount - 1) {
        textLength
    } else if (rawLineEnd > lineStart) {
        (rawLineEnd - 1).coerceAtLeast(lineStart)
    } else {
        lineStart
    }
}
