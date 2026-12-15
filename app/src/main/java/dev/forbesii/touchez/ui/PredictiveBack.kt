package dev.forbesii.touchez.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Stable
class PredictiveBackState {
    val progress = Animatable(0f)
    var swipeEdge by mutableIntStateOf(BackEventCompat.EDGE_LEFT)
    val isGestureVisible: Boolean
        get() = progress.value > 0.001f
}

@Composable
fun rememberPredictiveBackState(): PredictiveBackState = remember { PredictiveBackState() }

@Composable
fun HandlePredictiveBack(
    enabled: Boolean,
    state: PredictiveBackState,
    onCommit: () -> Unit
) {
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = enabled) { events ->
        try {
            events.collect { event ->
                state.swipeEdge = event.swipeEdge
                state.progress.snapTo(event.progress.coerceIn(0f, 1f))
            }
            onCommit()
        } catch (e: CancellationException) {
            scope.launch {
                state.progress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                )
            }
            throw e
        }
    }
}

fun Modifier.predictiveBackContainer(
    progress: Float,
    swipeEdge: Int,
    maxScaleReduction: Float = 0.10f,
    maxShiftDp: Dp = 24.dp,
    maxCornerDp: Dp = 28.dp
): Modifier = graphicsLayer {
    val p = progress.coerceIn(0f, 1f)
    if (p > 0.001f) {
        val scale = 1f - maxScaleReduction * p
        val dir = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
        scaleX = scale
        scaleY = scale
        translationX = dir * maxShiftDp.toPx() * p
        shape = RoundedCornerShape((maxCornerDp.value * p).dp)
        clip = true
        shadowElevation = (12f * p).dp.toPx()
    }
}

fun Modifier.predictiveBackUnderlay(progress: Float): Modifier = graphicsLayer {
    val p = progress.coerceIn(0f, 1f)
    val scale = 0.95f + 0.05f * p
    scaleX = scale
    scaleY = scale
}
