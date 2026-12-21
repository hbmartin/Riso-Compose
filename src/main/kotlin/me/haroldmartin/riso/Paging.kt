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
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * How a scrolling Riso component, or content scrolled with [Modifier.risoVerticalScroll][risoVerticalScroll], moves by
 * whole pages. E-ink displays redraw a whole page more cleanly than a continuous scroll. A page is the visible height
 * less [overlap]. Paging only acts when the content is taller than the component.
 *
 * @property keys Whether Page Up and Page Down, and Volume Up and Volume Down, move one page while focus is inside the
 * component. A volume key that can't move the content any further passes through, so it still changes the volume. Ctrl
 * with any of these keys, and Shift, Alt or Meta with a volume key, pass through as shortcuts; Shift, Alt or Meta with
 * Page Up or Page Down still move one page. When false, Page Up and Page Down keep Compose's default scrolling and
 * volume keys always pass through.
 * @property snap Whether drags, flings, page keys and scaffold page buttons settle on page boundaries instead of moving
 * by raw offsets or stopping anywhere. Settling is instant, and a fling that cannot move the content any further passes
 * its velocity to an enclosing scroll.
 * @property overlap How much of the previous page stays visible after moving one page. [Dp.Unspecified] keeps one line
 * of [RisoTypography.body]. The overlap never exceeds half the visible height.
 * @throws IllegalArgumentException If [overlap] is negative or infinite.
 */
@Immutable
@Suppress("BooleanPropertyNaming")
public data class RisoPaging(val keys: Boolean = true, val snap: Boolean = true, val overlap: Dp = Dp.Unspecified) {
    init {
        val isNonNegativeFinite = overlap.value.isFinite() && overlap >= 0.dp
        require(overlap == Dp.Unspecified || isNonNegativeFinite) {
            "overlap must be non-negative or Dp.Unspecified"
        }
    }

    /** Common paging configurations. */
    public companion object {
        /** No paging: keys keep their default behavior and scrolling stops anywhere. */
        public val Disabled: RisoPaging = RisoPaging(keys = false, snap = false)
    }
}

// A fling slower than this settles on the nearest page instead of moving to the next one.
private val PAGE_FLING_VELOCITY = 400.dp
private const val PAGE_KEYS_TRAVERSAL_KEY = "me.haroldmartin.riso.PageKeys"

// Scrolls vertically without overscroll (e-ink displays cannot animate a stretch) and applies paging. The key handler
// sits inside the scroll so it runs before the scrollable's own Page Up and Page Down handling, but after any focused
// child, such as a text field moving its cursor.
@Composable
internal fun Modifier.pagedVerticalScroll(
    state: ScrollState,
    paging: RisoPaging,
    enabled: Boolean = true,
    keyHandler: PageKeyHandler? = null,
): Modifier {
    val overlap = paging.overlapPx()
    val step = { pageStep(viewport = state.viewportSize, overlap = overlap) }
    val fling = if (paging.snap) rememberPageFling(state = state, step = step) else null
    val scope = rememberCoroutineScope()
    val isHandlerOwned = keyHandler == null
    val resolved = remember(state, scope, keyHandler) { keyHandler ?: PageKeyHandler(state = state, scope = scope) }
    return verticalScroll(
        state = state,
        enabled = enabled,
        overscrollEffect = null,
        flingBehavior = fling,
    ) then PageKeysElement(
        state = state,
        handler = resolved,
        overlap = overlap,
        isScrollEnabled = enabled,
        isKeysEnabled = enabled && paging.keys,
        isSnapping = paging.snap,
        isHandlerOwned = isHandlerOwned,
    )
}

@Composable
@ReadOnlyComposable
internal fun RisoPaging.overlapPx(): Int {
    val density = LocalDensity.current
    if (overlap != Dp.Unspecified) return with(density) { overlap.roundToPx() }
    val body = RisoTheme.typography.body
    val rawPx = with(density) {
        when {
            body.lineHeight.isSp -> body.lineHeight.toPx()
            body.lineHeight.isEm && body.fontSize.isSp -> body.fontSize.toPx() * body.lineHeight.value
            body.fontSize.isSp -> body.fontSize.toPx()
            else -> 0f
        }
    }
    return if (rawPx.isFinite()) rawPx.roundToInt() else 0
}

@Composable
private fun rememberPageFling(state: ScrollState, step: () -> Int): FlingBehavior {
    val threshold = with(LocalDensity.current) { PAGE_FLING_VELOCITY.toPx() }
    val currentStep by rememberUpdatedState(step)
    return remember(state, threshold) {
        PageFlingBehavior(state = state, step = { currentStep() }, velocityThreshold = threshold)
    }
}

// Settles instantly, since an e-ink display can't animate the movement.
internal class PageFlingBehavior(
    private val state: ScrollState,
    private val step: () -> Int,
    private val velocityThreshold: Float,
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        // Only hand velocity to an enclosing scroll when this scroll cannot move in the fling's direction.
        val isBlockedForward = initialVelocity > 0f && !state.canScrollForward
        val isBlockedBackward = initialVelocity < 0f && !state.canScrollBackward
        if (isBlockedForward || isBlockedBackward) return initialVelocity
        val direction = when {
            initialVelocity > velocityThreshold -> 1
            initialVelocity < -velocityThreshold -> -1
            else -> 0
        }
        val target = settledPage(value = state.value, max = state.maxValue, step = step(), direction = direction)
        scrollBy((target - state.value).toFloat())
        return 0f
    }
}

// Inside a scroll, this has to come after verticalScroll, whose own key handling would otherwise take Page Up and Page
// Down first. Controls outside the scroll, such as page buttons, can attach it with a shared handler.
@Composable
internal fun Modifier.pageKeys(state: ScrollState, paging: RisoPaging, handler: PageKeyHandler? = null): Modifier {
    if (!paging.keys) return this
    val scope = rememberCoroutineScope()
    val overlap = paging.overlapPx()
    val isHandlerOwned = handler == null
    val resolved = remember(state, scope, handler) { handler ?: PageKeyHandler(state = state, scope = scope) }
    return this then PageKeysElement(
        state = state,
        handler = resolved,
        overlap = overlap,
        isScrollEnabled = true,
        isKeysEnabled = true,
        isSnapping = paging.snap,
        isHandlerOwned = isHandlerOwned,
    )
}

private data class PageKeysElement(
    val state: ScrollState,
    val handler: PageKeyHandler,
    val overlap: Int,
    val isScrollEnabled: Boolean,
    val isKeysEnabled: Boolean,
    val isSnapping: Boolean,
    val isHandlerOwned: Boolean,
) : ModifierNodeElement<PageKeysNode>() {
    override fun create(): PageKeysNode = PageKeysNode(this)

    override fun update(node: PageKeysNode) {
        val previous = node.config
        val isReplacedOwnedHandler = previous.isHandlerOwned && previous.handler !== handler
        val isKeysDisabled = previous.isKeysEnabled && !isKeysEnabled
        if (isReplacedOwnedHandler || isKeysDisabled) previous.handler.clearMovingKeys()
        node.config = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pageKeys"
        properties["overlap"] = overlap
        properties["enabled"] = isScrollEnabled
        properties["keys"] = isKeysEnabled
        properties["snap"] = isSnapping
    }
}

// Delegates unconsumed paging keys to an enclosing paged container before this container's verticalScroll can swallow
// Page Up or Page Down on a boundary or non-overflowing nested scroll.
private class PageKeysNode(initial: PageKeysElement) :
    Modifier.Node(),
    KeyInputModifierNode,
    FocusEventModifierNode,
    TraversableNode {
    var config by mutableStateOf(initial)

    override val traverseKey: Any = PAGE_KEYS_TRAVERSAL_KEY

    override fun onPreKeyEvent(event: KeyEvent): Boolean = false

    override fun onKeyEvent(event: KeyEvent): Boolean = handleOrDelegate(event)

    override fun onFocusEvent(focusState: FocusState) {
        if (config.isHandlerOwned && !focusState.hasFocus) config.handler.clearMovingKeys()
    }

    override fun onDetach() {
        if (config.isHandlerOwned) config.handler.clearMovingKeys()
    }

    private fun handleOrDelegate(event: KeyEvent): Boolean = when {
        config.isKeysEnabled &&
            config.handler.onKey(event = event, overlap = config.overlap, snap = config.isSnapping) -> true

        config.isScrollEnabled && !config.isKeysEnabled && config.state.maxValue > 0 -> false

        // Only Page Up and Page Down (without Ctrl) are swallowed by verticalScroll; volume keys and all other keys
        // bubble naturally through Compose's key input chain without skipping intermediate handlers.
        isDelegatedPageKey(event) -> findNearestAncestor()?.handleOrDelegate(event) == true

        else -> false
    }

    private fun isDelegatedPageKey(event: KeyEvent): Boolean {
        val isPageKey = event.key == Key.PageDown || event.key == Key.PageUp
        return isPageKey && (event.type == KeyEventType.KeyUp || !event.isCtrlPressed)
    }
}

// Remembers the keys whose press moved the content, so their releases are consumed too.
internal class PageKeyHandler(
    private val state: ScrollState,
    private val scope: CoroutineScope,
    private val observation: ScaffoldPageObservation? = null,
) {
    private var movingKeys by mutableStateOf(emptySet<Key>())

    fun onKey(event: KeyEvent, overlap: Int, snap: Boolean): Boolean {
        val isForward = when (event.key) {
            Key.PageDown, Key.VolumeDown -> true
            Key.PageUp, Key.VolumeUp -> false
            else -> return false
        }
        return when (event.type) {
            KeyEventType.KeyDown -> press(event = event, isForward = isForward, overlap = overlap, snap = snap)
            KeyEventType.KeyUp -> release(event.key)
            else -> false
        }
    }

    fun clearMovingKeys() {
        movingKeys = emptySet()
    }

    // A key that can't move the content goes on to the system, so the volume keys still change the volume.
    private fun press(event: KeyEvent, isForward: Boolean, overlap: Int, snap: Boolean): Boolean {
        val isMovable = !isShortcut(event) && if (isForward) state.canScrollForward else state.canScrollBackward
        if (isMovable) {
            movingKeys = movingKeys + event.key
            // Read the position when the move runs, so presses queued before it each move a page.
            scope.launch {
                state.movePage(isForward = isForward, overlap = overlap, snap = snap, observation = observation)
            }
        } else {
            // Clear any earlier repeat of this key so its release isn't swallowed after passing KeyDown through.
            movingKeys = movingKeys - event.key
        }
        return isMovable
    }

    private fun release(key: Key): Boolean {
        val isMoving = key in movingKeys
        if (isMoving) movingKeys = movingKeys - key
        return isMoving
    }

    // Shortcuts pass on: Ctrl with any paging key, and Shift, Alt or Meta with a volume key. verticalScroll only leaves
    // Page Up and Page Down alone with Ctrl, so passing them on with another modifier would scroll a raw viewport.
    private fun isShortcut(event: KeyEvent): Boolean {
        if (event.isCtrlPressed) return true
        val isPageKey = event.key == Key.PageDown || event.key == Key.PageUp
        return !isPageKey && (event.isAltPressed || event.isMetaPressed || event.isShiftPressed)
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

internal fun nextPage(value: Int, max: Int, step: Int): Int {
    if (value >= max) return max
    val next = (value / step + 1L) * step
    return minOf(a = next, b = max.toLong()).toInt()
}

internal fun previousPage(value: Int, step: Int): Int {
    if (value <= 0) return 0
    val floor = value / step * step
    return if (floor < value) floor else floor - step
}

internal fun nearestPage(value: Int, max: Int, step: Int): Int {
    if (value >= max) return max
    val floor = value / step * step
    val ceiling = minOf(a = floor.toLong() + step, b = max.toLong()).toInt()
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
