package vn.bankmoneyspeaker.ui.common

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry

/**
 * Screen transitions ("chuyển menu / back"):
 * - switching bottom tabs: "fade through": the old tab fades out quickly, the new one fades in, grows from 94 % and
 *   drifts in from the side of its tab (left/right by tab order);
 * - opening a sub-screen: it slides in fully from the right over the old screen, which drifts left, shrinks to 94 % and dims;
 * - back: the exact reverse.
 */
object NavMotion {
    /**
     * Material "emphasized" curve (0.2, 0, 0, 1): picks up speed, then a long soft landing, so the whole slide is seen
     * (a curve that does 90 % of the move in the first frames looked like a jump on the phone).
     */
    private val EmphasizedDecelerate = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    const val TAB_MS = 300
    private const val TAB_OUT_MS = 110
    const val PUSH_MS = 450
    private const val EXIT_MS = 220

    /** Kind of move between two routes, from the tab each route belongs to ([tabOf] = index in the bottom bar). */
    enum class Kind { TAB_FORWARD, TAB_BACKWARD, PUSH }

    fun kind(fromTab: Int?, toTab: Int?): Kind = when {
        fromTab == null || toTab == null || fromTab == toTab -> Kind.PUSH
        toTab > fromTab -> Kind.TAB_FORWARD
        else -> Kind.TAB_BACKWARD
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.kindOf(tabOf: (String?) -> Int?) =
        kind(tabOf(initialState.destination.route), tabOf(targetState.destination.route))

    /*
     * Tabs use "fade through" (Material, bottom navigation): the old tab fades out fast, then the new one fades in while
     * growing from 94 % and drifting a little from the side of its tab. The two screens barely overlap, so rapid tab
     * hopping stays smooth (the earlier long slide + scale drew both full screens at once and stuttered when tapped fast).
     */
    private fun tabIn(dir: Int): EnterTransition =
        fadeIn(tween(TAB_MS - TAB_OUT_MS, delayMillis = TAB_OUT_MS / 2)) +
            scaleIn(tween(TAB_MS, easing = EmphasizedDecelerate), initialScale = 0.94f) +
            slideInHorizontally(tween(TAB_MS, easing = EmphasizedDecelerate)) { w -> dir * w / 12 }

    private fun tabOut(dir: Int): ExitTransition =
        fadeOut(tween(TAB_OUT_MS, easing = EmphasizedAccelerate)) +
            slideOutHorizontally(tween(TAB_OUT_MS, easing = EmphasizedAccelerate)) { w -> -dir * w / 16 }

    fun enter(tabOf: (String?) -> Int?): AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kindOf(tabOf)) {
            Kind.TAB_FORWARD -> tabIn(1)
            Kind.TAB_BACKWARD -> tabIn(-1)
            Kind.PUSH -> slideInHorizontally(tween(PUSH_MS, easing = EmphasizedDecelerate)) { w -> w } + fadeIn(tween(PUSH_MS / 3))
        }
    }

    fun exit(tabOf: (String?) -> Int?): AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kindOf(tabOf)) {
            Kind.TAB_FORWARD -> tabOut(1)
            Kind.TAB_BACKWARD -> tabOut(-1)
            Kind.PUSH -> slideOutHorizontally(tween(PUSH_MS, easing = EmphasizedDecelerate)) { w -> -w / 4 } +
                fadeOut(tween(PUSH_MS), targetAlpha = 0.35f) + scaleOut(tween(PUSH_MS, easing = EmphasizedDecelerate), targetScale = 0.94f)
        }
    }

    fun popEnter(tabOf: (String?) -> Int?): AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kindOf(tabOf)) {
            Kind.TAB_FORWARD -> tabIn(1)
            Kind.TAB_BACKWARD -> tabIn(-1)
            Kind.PUSH -> slideInHorizontally(tween(PUSH_MS, easing = EmphasizedDecelerate)) { w -> -w / 4 } +
                fadeIn(tween(PUSH_MS), initialAlpha = 0.35f) + scaleIn(tween(PUSH_MS, easing = EmphasizedDecelerate), initialScale = 0.94f)
        }
    }

    fun popExit(tabOf: (String?) -> Int?): AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kindOf(tabOf)) {
            Kind.TAB_FORWARD -> tabOut(1)
            Kind.TAB_BACKWARD -> tabOut(-1)
            Kind.PUSH -> slideOutHorizontally(tween(PUSH_MS - 60, easing = EmphasizedAccelerate)) { w -> w } + fadeOut(tween(PUSH_MS - 60))
        }
    }
}
