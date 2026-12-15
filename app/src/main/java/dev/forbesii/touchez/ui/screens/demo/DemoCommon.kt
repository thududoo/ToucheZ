package dev.forbesii.touchez.ui.screens.demo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.forbesii.touchez.engine.EngineConfig
import dev.forbesii.touchez.engine.EngineState
import dev.forbesii.touchez.engine.ForceSnapshot
import dev.forbesii.touchez.engine.PeekPopHaptic
import dev.forbesii.touchez.engine.PeekPopThresholds
import dev.forbesii.touchez.platform.HapticsController
import dev.forbesii.touchez.ui.smoothScaled
import kotlinx.coroutines.flow.StateFlow

enum class DemoSubpage(
    val title: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector
) {
    PEEK_POP(
        title = "Peek & Pop Gallery",
        subtitle = "3-stage preview: scale in, hold & swipe up for actions, or push past threshold to Pop",
        badge = "3-Stage · Swipe Up",
        icon = Icons.Rounded.PhotoLibrary
    ),
    HOME_SCREEN(
        title = "Home Screen Quick Actions",
        subtitle = "Press app icons to raise shortcut menus; slide-to-select or release & tap; reject jiggle",
        badge = "App Menu · Slide",
        icon = Icons.Rounded.Apps
    ),
    MESSENGER(
        title = "Messenger Peek & Reply",
        subtitle = "Peek unread chats silently, swipe up for quick replies & thread actions, or Pop to chat",
        badge = "Inbox · Quick Reply",
        icon = Icons.Rounded.ChatBubble
    ),
    KEYBOARD_TRACKPAD(
        title = "Keyboard Trackpad",
        subtitle = "Press firmly on keys to turn the keyboard into a cursor trackpad & deep-press to select",
        badge = "Cursor · Selection",
        icon = Icons.Rounded.Keyboard
    ),
    LIVE_CREATIVE(
        title = "Motion Photo & Pressure Brush",
        subtitle = "Drive Motion Photo playback with pressure or sketch with force-sensitive stroke weight",
        badge = "Motion · Ink",
        icon = Icons.Rounded.AutoAwesome
    )
}

data class PeekQuickAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val isDestructive: Boolean = false
)

fun EngineConfig.toPeekPopThresholds(): PeekPopThresholds = PeekPopThresholds(
    peekStartForce = peekStartForce,
    peekFullForce = peekFullForce,
    popThresholdForce = popThresholdForce
)

fun firePeekPopHaptic(haptic: PeekPopHaptic, haptics: HapticsController) {
    when (haptic) {
        PeekPopHaptic.PEEK_LOCK -> haptics.peek()
        PeekPopHaptic.ACTIONS_OPEN -> haptics.selectionTick()
        PeekPopHaptic.POP -> haptics.pop()
        PeekPopHaptic.DISMISS -> haptics.tapLight()
        PeekPopHaptic.NONE -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoSubpageScaffold(
    title: String,
    snapshotFlow: StateFlow<ForceSnapshot>,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState? = null,
    content: @Composable (rootModifier: Modifier, bottomInset: Dp) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    LiveForcePill(
                        snapshotFlow = snapshotFlow,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        },
        snackbarHost = {
            if (snackbarHostState != null) {
                SnackbarHost(hostState = snackbarHostState)
            }
        }
    ) { innerPadding ->
        val topPadding = innerPadding.calculateTopPadding()
        val bottomInset = innerPadding.calculateBottomPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPadding)
        ) {
            content(Modifier.fillMaxSize(), bottomInset)
        }
    }
}

@Composable
private fun LiveForcePill(
    snapshotFlow: StateFlow<ForceSnapshot>,
    modifier: Modifier = Modifier
) {
    val snapshot by snapshotFlow.collectAsStateWithLifecycle()
    val container = when (snapshot.state) {
        EngineState.SQUEEZE_ACTIVE -> MaterialTheme.colorScheme.tertiaryContainer
        EngineState.TOUCH_ACTIVE -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Surface(
        modifier = modifier,
        color = container,
        shape = RoundedCornerShape(100.dp)
    ) {
        Text(
            text = "${snapshot.force255}",
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

/**
 * Displays live 0-255 force alongside the 3 ToucheZ zones:
 *  - Scale: [peekStartForce, peekFullForce)
 *  - Lock / Swipe: [peekFullForce, popThresholdForce)
 *  - Pop: >= popThresholdForce
 */
@Composable
fun ThreeStageForceStrip(
    snapshotFlow: StateFlow<ForceSnapshot>,
    config: EngineConfig,
    modifier: Modifier = Modifier
) {
    val snapshot by snapshotFlow.collectAsStateWithLifecycle()
    val force255 = snapshot.force255

    val zoneLabel = when {
        force255 >= config.popThresholdForce -> "Stage 3 · Pop"
        force255 >= config.peekFullForce -> "Stage 2 · Peek Locked (Swipe Up / Hold)"
        force255 >= config.peekStartForce -> "Stage 1 · Scaling Peek"
        snapshot.state == EngineState.SQUEEZE_ACTIVE -> "Bezel Squeeze"
        else -> "Resting"
    }

    val barColor = when {
        force255 >= config.popThresholdForce -> MaterialTheme.colorScheme.error
        force255 >= config.peekFullForce -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val markerColor = MaterialTheme.colorScheme.onSurfaceVariant

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = zoneLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = barColor
                )
                Text(
                    text = "$force255 / 255",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val h = size.height
                val w = size.width
                drawRoundRect(
                    color = trackColor,
                    size = size,
                    cornerRadius = CornerRadius(h / 2f, h / 2f)
                )
                val fillW = (force255 / 255f).coerceIn(0f, 1f) * w
                if (fillW > 2f) {
                    drawRoundRect(
                        color = barColor,
                        size = Size(fillW, h),
                        cornerRadius = CornerRadius(h / 2f, h / 2f)
                    )
                }
                listOf(
                    config.peekStartForce,
                    config.peekFullForce,
                    config.popThresholdForce
                ).forEach { threshold ->
                    val x = (threshold / 255f).coerceIn(0f, 1f) * w
                    drawLine(
                        color = markerColor,
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Scale ${config.peekStartForce}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Full Peek ${config.peekFullForce}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Pop ${config.popThresholdForce}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PeekActionsMenuCard(
    actions: List<PeekQuickAction>,
    onActionClick: (PeekQuickAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            actions.forEachIndexed { index, action ->
                val tint: Color = if (action.isDestructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onActionClick(action) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.titleSmall.smoothScaled(),
                        fontWeight = FontWeight.Medium,
                        color = tint
                    )
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        tint = if (action.isDestructive) tint else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (index < actions.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}
