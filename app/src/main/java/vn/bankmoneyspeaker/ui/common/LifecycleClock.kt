package vn.bankmoneyspeaker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/**
 * Current time that only ticks while it matters: until [deadline] (e.g. a QR expiry) and only while the screen
 * is visible (STARTED). No deadline = no ticking at all. Replaces "while (true) delay(15s)" loops that kept waking
 * the CPU while the app sat in the background.
 */
@Composable
fun rememberClockUntil(deadline: Long?, stepMs: Long = 15_000L): State<Long> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(System.currentTimeMillis(), deadline, lifecycle) {
        val end = deadline ?: return@produceState
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            value = System.currentTimeMillis()
            while (value < end) {
                delay(ClockSteps.next(value, end, stepMs))
                value = System.currentTimeMillis()
            }
        }
    }
}

/** Pure timing rule (tested). */
object ClockSteps {
    /** Wait at most [stepMs], never past the deadline by more than a second, never less than a second. */
    fun next(now: Long, deadline: Long, stepMs: Long): Long = (deadline - now).coerceIn(1_000L, stepMs)
}
