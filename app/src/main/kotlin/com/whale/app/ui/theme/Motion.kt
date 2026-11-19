package com.whale.app.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * The app's single motion language: everything that moves uses these springs so that presses,
 * selection, sheets and bars feel like one family. Springs keep gestures interruptible and smooth.
 */
object WhaleMotion {
    /** Things that move or resize: a little overshoot, settles quickly. */
    fun <T> spatial(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.78f, stiffness = 420f)

    /** Things that only change colour or fade: no overshoot. */
    fun <T> effects(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 900f)

    const val PRESSED_SCALE = 0.97f
}

/** Shrinks slightly while pressed, then springs back. Pair with the same [source] on the clickable. */
@Composable
fun Modifier.pressScale(source: InteractionSource, pressedScale: Float = WhaleMotion.PRESSED_SCALE): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, WhaleMotion.spatial(), label = "pressScale")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
