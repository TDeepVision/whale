package com.whale.app.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring

/**
 * The app's single motion language: everything that moves uses these springs so that presses,
 * selection, sheets and bars feel like one family. Springs keep gestures interruptible and smooth.
 */
object WhaleMotion {
    /** Things that move or resize: a little overshoot, settles quickly. */
    fun <T> spatial(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.78f, stiffness = 420f)

    /** Things that only change colour or fade: no overshoot. */
    fun <T> effects(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 900f)
}
