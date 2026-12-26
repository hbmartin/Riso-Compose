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
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

// Whether a drag or its fling may still move a scrolling pane. The pane's own scroll state can't tell: a scrollable
// inside the pane that can't scroll further moves the pane without starting a scroll, and only once its own fling ends
// does the pane settle on a page. Goes around the pane's scroll.
@Stable
@Suppress("AvoidVarsExceptWithDelegate")
internal class PaneGesture : NestedScrollConnection {
    private var isTouched by mutableStateOf(false)
    private var flings by mutableIntStateOf(0)
    private var hasDragged = false

    val isActive: Boolean get() = isTouched || flings > 0

    // Whether a drag tried to scroll since the last call.
    fun takeDrag(): Boolean = hasDragged.also { hasDragged = false }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (isTouched) hasDragged = true
        return Offset.Zero
    }

    // The coroutine that flings also settles the pane. Watching it, rather than waiting for onPostFling, also notices
    // when the scrollable leaves in the middle of its fling.
    override suspend fun onPreFling(available: Velocity): Velocity {
        flings++
        currentCoroutineContext().job.invokeOnCompletion { flings-- }
        return Velocity.Zero
    }

    suspend fun PointerInputScope.watchTouches() = coroutineScope {
        var release: Job? = null
        try {
            awaitPointerEventScope {
                while (true) {
                    val isPressed = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
                    if (isPressed) {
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
            isTouched = false
        }
    }
}

internal fun Modifier.paneGesture(gesture: PaneGesture): Modifier =
    nestedScroll(gesture).pointerInput(gesture) { with(gesture) { watchTouches() } }
