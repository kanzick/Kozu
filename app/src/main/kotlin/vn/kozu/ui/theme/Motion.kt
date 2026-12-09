package vn.kozu.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

object KozuMotion {
    fun <T> spatial() = spring<T>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)

    fun <T> press() = spring<T>(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)

    fun <T> effects() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
}

object KozuTransitions {
    private val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    private val Accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    val pageEnter: EnterTransition =
        slideInHorizontally(tween(360, easing = Decelerate)) { it / 3 } +
            fadeIn(tween(240, delayMillis = 40)) +
            scaleIn(tween(360, easing = Decelerate), initialScale = 0.94f)

    val pageExit: ExitTransition =
        slideOutHorizontally(tween(260, easing = Accelerate)) { it / 3 } +
            fadeOut(tween(180)) +
            scaleOut(tween(260, easing = Accelerate), targetScale = 0.94f)

    fun axis(forward: Boolean): ContentTransform {
        val direction = if (forward) 1 else -1
        return (
            slideInHorizontally(tween(340, easing = Decelerate)) { direction * it / 10 } +
                fadeIn(tween(220, delayMillis = 70)) +
                scaleIn(tween(340, easing = Decelerate), initialScale = 0.96f)
        ) togetherWith (
            slideOutHorizontally(tween(220, easing = Accelerate)) { -direction * it / 10 } +
                fadeOut(tween(120)) +
                scaleOut(tween(220, easing = Accelerate), targetScale = 0.98f)
        )
    }
}
