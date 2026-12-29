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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.input.key.isCtrlPressed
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
 * Page Up or Page Down still move one page. When false, volume keys always pass through, and Page Up and Page Down
 * keep Compose's default scrolling when continuous touch scrolling is enabled.
 * @property snap Whether swipes, flings, page keys and scaffold page buttons move by page boundaries instead of moving
 * by raw offsets or stopping anywhere. When `true`, vertical swipes follow [swipeMode] and settle without animating.
 * When `false`, touch drags follow the finger and stop anywhere (unless [swipeMode] is
 * [RisoPageSwipeMode.PassThrough]), and page keys and scaffold page buttons move one step without snapping.
 * @property overlap How much of the previous page stays visible after moving one page. [Dp.Unspecified] keeps one line
 * of [RisoTypography.body]. The overlap never exceeds half the visible height.
 * @property swipeMode How vertical swipes move the content when [snap] is `true`. [RisoPageSwipeMode.OnRelease] keeps
 * the page still and turns one page when the swipe ends, avoiding mid-drag redraws on e-ink displays. Nested scroll
 * parents then only get a pull that has no page to turn to, which is enough for pull to refresh, but a top bar that
 * collapses as the content scrolls needs [RisoPageSwipeMode.FollowFinger].
 * [RisoPageSwipeMode.FollowFinger] follows the finger and settles instantly on a page at release.
 * [RisoPageSwipeMode.PassThrough] leaves vertical swipes to the surrounding UI even when [snap] is `false`.
 * @throws IllegalArgumentException If [overlap] is negative or infinite.
 */
@Immutable
@Suppress("BooleanPropertyNaming")
public data class RisoPaging(
    val keys: Boolean = true,
    val snap: Boolean = true,
    val overlap: Dp = Dp.Unspecified,
    val swipeMode: RisoPageSwipeMode = RisoPageSwipeMode.OnRelease,
) {
    init {
        val isNonNegativeFinite = overlap.value.isFinite() && overlap >= 0.dp
        require(overlap == Dp.Unspecified || isNonNegativeFinite) {
            "overlap must be non-negative or Dp.Unspecified"
        }
    }

    /** Common paging configurations. */
    public companion object {
        /** No paging: keys keep their default behavior and scrolling stops anywhere. */
        public val Disabled: RisoPaging =
            RisoPaging(keys = false, snap = false, swipeMode = RisoPageSwipeMode.FollowFinger)
    }
}

// A fling slower than this settles on the nearest page instead of moving to the next one.
internal val PAGE_FLING_VELOCITY = 400.dp
private const val PAGE_KEYS_TRAVERSAL_KEY = "me.haroldmartin.riso.PageKeys"

// Scrolls vertically without overscroll (e-ink displays cannot animate a stretch) and applies paging. In OnRelease
// mode, vertical touch swipes keep the page still and turn one page on release; in FollowFinger or non-snapping mode,
// Compose's verticalScroll handles touch drags directly. The key handler sits inside the scroll so it runs before the
// scrollable's own Page Up and Page Down handling, but after any focused child, such as a text field moving its cursor.
@Composable
internal fun Modifier.pagedVerticalScroll(
    state: ScrollState,
    paging: RisoPaging,
    enabled: Boolean = true,
    keyHandler: PageKeyHandler? = null,
): Modifier {
    val overlap = paging.overlapPx()
    val step = { pageStep(viewport = state.viewportSize, overlap = overlap) }
    val isOnRelease = enabled && paging.snap && paging.swipeMode == RisoPageSwipeMode.OnRelease
    val isContinuous = enabled && paging.swipeMode != RisoPageSwipeMode.PassThrough && !isOnRelease
    val fling = if (isContinuous && paging.snap) rememberPageFling(state = state, step = step) else null
    val scope = rememberCoroutineScope()
    val isHandlerOwned = keyHandler == null
    val resolved = remember(state, scope, keyHandler) { keyHandler ?: PageKeyHandler(state = state, scope = scope) }
    val swipeModifier = if (enabled && !isContinuous) {
        Modifier.scrollPageSwipe(
            state = state,
            isOnRelease = isOnRelease,
            handler = resolved,
            overlap = overlap,
            isSnapping = paging.snap,
        )
    } else {
        Modifier
    }
    return verticalScroll(
        state = state,
        enabled = isContinuous,
        overscrollEffect = null,
        flingBehavior = fling,
    ) then swipeModifier then PageKeysElement(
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
    var config: PageKeysElement = initial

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

// Moves a scroll with the paging keys. An observed scroll moves through its observation, which reports the turn.
internal class PageKeyHandler(
    private val state: ScrollState,
    private val scope: CoroutineScope,
    private val observation: ScaffoldPageObservation? = null,
) {
    private val keys = PagingKeys()

    fun onKey(event: KeyEvent, overlap: Int, snap: Boolean): Boolean = keys.onKey(
        event = event,
        canTurn = { isForward -> if (isForward) state.canScrollForward else state.canScrollBackward },
        turn = { isForward -> turn(isForward = isForward, overlap = overlap, snap = snap) },
    )

    fun turn(isForward: Boolean, overlap: Int, snap: Boolean) {
        // Read the position when the move runs, so presses queued before it each move a page.
        scope.launch {
            if (observation != null) {
                observation.move(isForward = isForward, snap = snap)
            } else {
                state.scrollTo(state.pageTarget(overlap = overlap, snap = snap, isForward = isForward))
            }
        }
    }

    fun clearMovingKeys() {
        keys.clear()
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
