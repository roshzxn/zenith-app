package com.zenith.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * iOS-inspired spring physics tuned for crisp, buttery, zero-jank financial UI motion.
 * Automatically degrades to instant snap when ZenithMotionSpec.REDUCED is active.
 */
object ZenithMotion {
    val iosSnappySpring: SpringSpec<Float> = spring(
        dampingRatio = 0.80f,
        stiffness = Spring.StiffnessMedium
    )

    val iosSmoothSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.88f,
        stiffness = Spring.StiffnessMediumLow
    )

    val iosBouncySpring: SpringSpec<Float> = spring(
        dampingRatio = 0.66f,
        stiffness = Spring.StiffnessMediumLow
    )

    val iosRingSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.82f,
        stiffness = Spring.StiffnessLow
    )

    fun <T> adaptiveSpring(
        motionSpec: ZenithMotionSpec,
        dampingRatio: Float = 0.82f,
        stiffness: Float = Spring.StiffnessMediumLow
    ): SpringSpec<T> {
        return when (motionSpec) {
            ZenithMotionSpec.FLUID -> spring(dampingRatio = dampingRatio, stiffness = stiffness)
            ZenithMotionSpec.CRISP -> spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessMedium)
            ZenithMotionSpec.REDUCED -> spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)
        }
    }
}

/**
 * Adds a tactile iOS-like scale bounce on press while sharing the caller's interactionSource.
 */
fun Modifier.iosPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f
): Modifier = composed {
    val motionSpec = ZenithTheme.motionSpec
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !motionSpec.isReduced) pressedScale else 1f,
        animationSpec = if (motionSpec.isReduced) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            ZenithMotion.iosBouncySpring
        },
        label = "iosPressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
