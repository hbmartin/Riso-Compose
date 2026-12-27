package me.haroldmartin.riso

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

// Whether a drag or its fling may still move a scrolling pane. The pane's own scroll state can't tell: a scrollable
// inside the pane that can't scroll further moves the pane without starting a scroll, and only once its own fling ends
// does the pane settle on a page. Goes around the pane's scroll.
@Stable
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
internal class PaneGesture(private val place: () -> PanePlace) : NestedScrollConnection {
    private var isTouched by mutableStateOf(false)
    private var flings by mutableIntStateOf(0)
    private var isPressed = false
    private var hasDragged = false
    private var flungTo: PanePlace? = null
    private val activeFlings = mutableListOf<ActiveFling>()

    val isActive: Boolean get() = isTouched || flings > 0
    val isDragging: Boolean get() = isPressed && hasDragged
    val hasCompletedDrag: Boolean get() = hasDragged && !isPressed && flings == 0

    // The vertical drag that ran since the last call, if one did.
    fun consume(): Drag? {
        val drag = if (hasDragged) Drag(flungTo = flungTo) else null
        hasDragged = false
        flungTo = null
        return drag
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (isTouched && source == NestedScrollSource.UserInput && available.y != 0f) hasDragged = true
        return Offset.Zero
    }

    // Finishes normally in onPostFling (even if the caller uses a long-lived coroutine), and falls back to job
    // completion when a scrollable leaves composition mid-fling before onPostFling can run.
    override suspend fun onPreFling(available: Velocity): Velocity {
        val fling = ActiveFling(job = currentCoroutineContext().job)
        flings++
        synchronized(activeFlings) { activeFlings += fling }
        fling.completionHandle = fling.job.invokeOnCompletion { finishFling(fling) }
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        // The pane has snapped by now, at the size it has now. It can change size again before it settles.
        flungTo = place()
        val job = currentCoroutineContext().job
        val fling = synchronized(activeFlings) { activeFlings.lastOrNull { it.job === job } }
        if (fling != null) finishFling(fling)
        return Velocity.Zero
    }

    suspend fun PointerInputScope.watchTouches() = coroutineScope {
        var release: Job? = null
        try {
            awaitPointerEventScope {
                while (true) {
                    val isDown = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
                    isPressed = isDown
                    if (isDown) {
                        release?.cancel()
                        isTouched = true
                    } else if (isTouched && release?.isActive != true) {
                        // The fling starts only after the finger is up.
                        release = launch {
                            withFrameNanos { }
                            isTouched = false
                        }
                    }
                }
            }
        } finally {
            isPressed = false
            isTouched = false
        }
    }

    private fun finishFling(fling: ActiveFling) {
        if (!fling.finish()) return
        synchronized(activeFlings) { activeFlings.remove(fling) }
        flings--
    }

    // Where the pane was when the last fling ended. A drag whose scrollable left the composition never flings.
    data class Drag(val flungTo: PanePlace?)

    private class ActiveFling(val job: Job) {
        private val finished = AtomicBoolean(false)

        var completionHandle: DisposableHandle? = null

        fun finish(): Boolean {
            if (!finished.compareAndSet(false, true)) return false
            completionHandle?.dispose()
            return true
        }
    }
}

internal fun Modifier.paneGesture(gesture: PaneGesture): Modifier =
    nestedScroll(gesture).pointerInput(gesture) { with(gesture) { watchTouches() } }
