package dev.forbesii.touchez.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Dp

/**
 * Hardware-accelerated RenderEffect blur updated in the graphicsLayer phase so
 * animated radius transitions do not trigger recomposition or teardown flicker.
 */
fun Modifier.gpuBlur(radiusDpProvider: () -> Dp): Modifier = graphicsLayer {
    val radiusPx = radiusDpProvider().toPx()
    renderEffect = if (radiusPx > 0.5f) {
        BlurEffect(
            radiusX = radiusPx,
            radiusY = radiusPx,
            edgeTreatment = TileMode.Clamp
        )
    } else {
        null
    }
}

/**
 * Composites scaling content into an offscreen GPU layer during transform
 * animations so glyphs scale cleanly with bilinear texture filtering instead
 * of snapping across integer font-hinting steps.
 */
fun Modifier.gpuSmoothScaleLayer(active: () -> Boolean): Modifier = graphicsLayer {
    compositingStrategy = if (active()) {
        CompositingStrategy.Offscreen
    } else {
        CompositingStrategy.Auto
    }
}

fun TextStyle.smoothScaled(): TextStyle = copy(textMotion = TextMotion.Animated)
