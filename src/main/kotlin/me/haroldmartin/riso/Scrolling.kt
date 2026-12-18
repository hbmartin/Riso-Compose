package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

// FlowRow leaves out the rows that don't fit a bounded height, so scroll within that height instead. A scroll container
// can't take an unbounded height, as inside a scrolling pane, so there it gets a finite one it never fills: it is then
// exactly as tall as its content and has nothing to scroll. No overscroll, since e-ink can't animate a stretch.
internal fun Modifier.scrollWithinBoundedHeight(state: ScrollState): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.withFiniteHeight())
        layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
    }
    .verticalScroll(state = state, overscrollEffect = null)

// An unbounded height made finite: the largest height these constraints can hold. Content measured with it is as tall
// as it needs, like with an unbounded height, but a scroll container inside it can still measure.
internal fun Constraints.withFiniteHeight(): Constraints = if (hasBoundedHeight) {
    this
} else {
    Constraints.fitPrioritizingWidth(
        minWidth = minWidth,
        maxWidth = maxWidth,
        minHeight = minHeight,
        maxHeight = Constraints.Infinity - 1,
    )
}
