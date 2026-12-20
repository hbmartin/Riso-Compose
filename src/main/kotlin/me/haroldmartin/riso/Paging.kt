@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * How a scrolling Riso component moves by whole pages. E-ink displays redraw a whole page more cleanly than a
 * continuous scroll. A page is the visible height less [overlap]. Paging only acts when the content is taller than the
 * component.
 *
 * @property keys Whether Page Up and Page Down, and Volume Up and Volume Down, move one page while focus is inside the
 * component. A volume key that can't move the content any further passes through, so it still changes the volume. When
 * false, Page Up and Page Down keep Compose's default scrolling and volume keys always pass through.
 * @property snap Whether drags and flings settle on a page boundary instead of stopping anywhere. Settling is instant.
 * @property overlap How much of the previous page stays visible after moving one page. [Dp.Unspecified] keeps one line
 * of [RisoTypography.body]. The overlap never exceeds half the visible height.
 */
@Immutable
@Suppress("BooleanPropertyNaming")
public data class RisoPaging(val keys: Boolean = true, val snap: Boolean = true, val overlap: Dp = Dp.Unspecified) {
    /** Common paging configurations. */
    public companion object {
        /** No paging: keys keep their default behavior and scrolling stops anywhere. */
        public val Disabled: RisoPaging = RisoPaging(keys = false, snap = false)
    }
}

// A fling slower than this settles on the nearest page instead of moving to the next one.
private val PAGE_FLING_VELOCITY = 400.dp

// Scrolls vertically and applies paging. The key handler sits inside the scroll so it runs before the scrollable's own
// Page Up and Page Down handling, but after any focused child, such as a text field moving its cursor.
@Composable
internal fun Modifier.pagedVerticalScroll(
    state: ScrollState,
    paging: RisoPaging,
    hasOverscroll: Boolean = true,
): Modifier {
    val overlap = paging.overlapPx()
    val step = { pageStep(viewport = state.viewportSize, overlap = overlap) }
    val fling = if (paging.snap) rememberPageFling(state = state, step = step) else null
    val scroll = if (hasOverscroll) {
        verticalScroll(state = state, flingBehavior = fling)
    } else {
        verticalScroll(state = state, overscrollEffect = null, flingBehavior = fling)
    }
    return scroll.pageKeys(state = state, paging = paging)
}

@Composable
@ReadOnlyComposable
internal fun RisoPaging.overlapPx(): Int {
    val density = LocalDensity.current
    val body = RisoTheme.typography.body
    val line: TextUnit = if (body.lineHeight.isSpecified) body.lineHeight else body.fontSize
    return with(density) {
        when {
            overlap != Dp.Unspecified -> overlap.roundToPx()
            line.isSpecified -> line.toPx().roundToInt()
            else -> 0
        }
    }
}

@Composable
private fun rememberPageFling(state: ScrollState, step: () -> Int): FlingBehavior {
    val threshold = with(LocalDensity.current) { PAGE_FLING_VELOCITY.toPx() }
    val currentStep by rememberUpdatedState(step)
    return remember(state, threshold) {
        PageFlingBehavior(state = state, step = { currentStep() }, velocityThreshold = threshold)
    }
}

// Settles instantly, since an e-ink panel can't animate the movement.
internal class PageFlingBehavior(
    private val state: ScrollState,
    private val step: () -> Int,
    private val velocityThreshold: Float,
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val direction = when {
            initialVelocity > velocityThreshold -> 1
            initialVelocity < -velocityThreshold -> -1
            else -> 0
        }
        val target = settledPage(value = state.value, max = state.maxValue, step = step(), direction = direction)
        val consumed = scrollBy((target - state.value).toFloat())
        // A fling that can't move this content belongs to an enclosing scroll.
        return if (consumed == 0f) initialVelocity else 0f
    }
}

// Inside a scroll, this has to come after verticalScroll, whose own key handling would otherwise take Page Up and Page
// Down first. A container can add it again around controls outside the scroll, such as page buttons.
@Composable
internal fun Modifier.pageKeys(state: ScrollState, paging: RisoPaging): Modifier {
    if (!paging.keys) return this
    val scope = rememberCoroutineScope()
    val overlap = paging.overlapPx()
    val handler = remember(state, scope) { PageKeyHandler(state = state, scope = scope) }
    return onKeyEvent { event -> handler.onKey(event = event, overlap = overlap, snap = paging.snap) }
}

// Remembers the key whose press moved the content, so its release is consumed too.
private class PageKeyHandler(private val state: ScrollState, private val scope: CoroutineScope) {
    private var movingKey by mutableStateOf<Key?>(null)

    fun onKey(event: KeyEvent, overlap: Int, snap: Boolean): Boolean {
        val isForward = when (event.key) {
            Key.PageDown, Key.VolumeDown -> true
            Key.PageUp, Key.VolumeUp -> false
            else -> return false
        }
        return when (event.type) {
            KeyEventType.KeyDown -> press(key = event.key, isForward = isForward, overlap = overlap, snap = snap)
            KeyEventType.KeyUp -> release(event.key)
            else -> false
        }
    }

    // A key that can't move the content goes on to the system, so the volume keys still change the volume.
    private fun press(key: Key, isForward: Boolean, overlap: Int, snap: Boolean): Boolean {
        val isMovable = if (isForward) state.canScrollForward else state.canScrollBackward
        if (isMovable) {
            movingKey = key
            // Read the position when the move runs, so presses queued before it each move a page.
            scope.launch { state.scrollTo(state.pageTarget(overlap = overlap, snap = snap, isForward = isForward)) }
        }
        return isMovable
    }

    private fun release(key: Key): Boolean {
        val isMoving = movingKey == key
        if (isMoving) movingKey = null
        return isMoving
    }
}

// Where moving one page forward or back lands.
internal fun ScrollState.pageTarget(overlap: Int, snap: Boolean, isForward: Boolean): Int = keyTarget(
    value = value,
    max = maxValue,
    step = pageStep(viewport = viewportSize, overlap = overlap),
    isForward = isForward,
    snap = snap,
)

// Page geometry, in pixels. Pages start at whole steps from the top, and the last page ends with the content.
internal fun pageStep(viewport: Int, overlap: Int): Int =
    (viewport - overlap.coerceIn(minimumValue = 0, maximumValue = viewport / 2)).coerceAtLeast(minimumValue = 1)

internal fun nextPage(value: Int, max: Int, step: Int): Int =
    if (value >= max) max else minOf(a = (value / step + 1) * step, b = max)

internal fun previousPage(value: Int, step: Int): Int {
    if (value <= 0) return 0
    val floor = value / step * step
    return if (floor < value) floor else floor - step
}

internal fun nearestPage(value: Int, max: Int, step: Int): Int {
    if (value >= max) return max
    val floor = value / step * step
    val ceiling = minOf(a = floor + step, b = max)
    return if (value - floor <= ceiling - value) floor else ceiling
}

internal fun settledPage(value: Int, max: Int, step: Int, direction: Int): Int = when {
    direction > 0 -> nextPage(value = value, max = max, step = step)
    direction < 0 -> previousPage(value = value, step = step)
    else -> nearestPage(value = value, max = max, step = step)
}

// Without snapping, a key moves exactly one step. With it, a key moves to the next page boundary.
internal fun keyTarget(value: Int, max: Int, step: Int, isForward: Boolean, snap: Boolean): Int = when {
    snap && isForward -> nextPage(value = value, max = max, step = step)
    snap -> previousPage(value = value, step = step)
    isForward -> (value.toLong() + step).coerceAtMost(maximumValue = max.toLong()).toInt()
    else -> (value - step).coerceAtLeast(minimumValue = 0)
}
