@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeMeasureScope
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlin.math.roundToInt

@Suppress("AvoidVarsExceptWithDelegate")
internal class WholeRowPagerLayout {
    var anchor: RowPosition = RowPosition(0)
    var anchorKey: Any? = null
    var viewport: Int = 0
    var dragOffset by mutableFloatStateOf(0f)
    var request by mutableStateOf<RowPageRequest?>(null)
    val moves = Channel<Boolean>(Channel.UNLIMITED)

    private var pagination: WholeRowPages? = null
    private var input: PageLayoutInput? = null

    fun pages(newInput: PageLayoutInput): WholeRowPages {
        if (input != newInput) {
            input = newInput
            pagination = WholeRowPages(count = newInput.items.size, viewport = newInput.height)
        }
        return checkNotNull(pagination)
    }

    companion object {
        val saver = Saver<WholeRowPagerLayout, List<Any>>(
            save = { layout ->
                val key = layout.anchorKey
                val position = listOf(layout.anchor.index, layout.anchor.offset)
                if (key != null && canBeSaved(key)) position + key else position
            },
            restore = { saved ->
                WholeRowPagerLayout().apply {
                    anchor = RowPosition(
                        index = saved.getOrNull(0) as? Int ?: 0,
                        offset = saved.getOrNull(1) as? Int ?: 0,
                    )
                    anchorKey = saved.getOrNull(2)
                }
            },
        )
    }
}

internal data class PageLayoutInput(
    val items: List<*>,
    val width: Int,
    val height: Int,
    val density: Float,
    val font: Float,
)

internal data class RowPageRequest(
    val isForward: Boolean,
    val result: CompletableDeferred<RowPageResult> = CompletableDeferred(),
)

internal data class RowPageResult(val from: Int?, val page: RisoPageInfo?)

@Composable
@Suppress("LongParameterList", "LabeledExpression")
internal fun <T> WholeRowViewport(
    items: List<T>,
    itemKey: (T) -> Any,
    controller: WholeRowPagerLayout,
    state: RisoPageState,
    modifier: Modifier = Modifier,
    itemContent: @Composable (T) -> Unit,
) {
    SubcomposeLayout(modifier = modifier) { constraints ->
        require(constraints.hasBoundedWidth && constraints.hasBoundedHeight) { "RisoPagedColumn needs a bounded size." }
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val request = controller.request?.takeUnless { it.result.isCompleted }
        controller.viewport = height
        if (items.isEmpty() || height == 0 || width == 0) {
            return@SubcomposeLayout layout(width, height) {
                state.page = null
                if (items.isEmpty()) {
                    controller.anchor = RowPosition(0)
                    controller.anchorKey = null
                }
                request?.run { result.complete(RowPageResult(from = null, page = null)) }
            }
        }

        val input = PageLayoutInput(items = items, width = width, height = height, density = density, font = fontScale)
        val pages = controller.pages(input)
        val rows = MeasuredRows(
            scope = this,
            width = width,
            items = items,
            itemKey = itemKey,
            itemContent = itemContent,
        )
        val anchor = rows.resolveAnchor(controller = controller, pages = pages)
        val frame = measurePages(
            pages = pages,
            rows = rows,
            anchor = anchor,
            request = request,
            dragOffset = controller.dragOffset.roundToInt().coerceIn(minimumValue = -height, maximumValue = height),
        )
        val info = RisoPageInfo(
            number = frame.index + 1,
            total = pages.total,
            hasPrevious = frame.index > 0,
            hasNext = frame.page.next != null,
        )
        layout(width, height) {
            frame.placeRows(height, rows, this)
            controller.anchor = frame.page.start
            controller.anchorKey = itemKey(items[frame.page.start.index])
            state.page = info
            request?.run { result.complete(RowPageResult(from = frame.from + 1, page = info)) }
        }
    }
}

@Suppress("AvoidMutableCollections")
private class MeasuredRows<T>(
    private val scope: SubcomposeMeasureScope,
    private val width: Int,
    private val items: List<T>,
    private val itemKey: (T) -> Any,
    private val itemContent: @Composable (T) -> Unit,
) {
    private val placeables = mutableMapOf<Int, Placeable>()

    fun height(index: Int): Int = row(index).height

    fun row(index: Int): Placeable = placeables.getOrPut(index) {
        val item = items[index]
        val nodes = scope.subcompose(itemKey(item)) {
            Box(Modifier.fillMaxWidth()) { itemContent(item) }
        }
        checkNotNull(nodes.singleOrNull()).measure(Constraints.fixedWidth(width))
    }

    fun resolveAnchor(controller: WholeRowPagerLayout, pages: WholeRowPages): RowPosition {
        val old = controller.anchor
        val key = controller.anchorKey
        val fallback = old.index.coerceAtMost(items.lastIndex)
        val index = if (key == null || itemKey(items[fallback]) == key) {
            fallback
        } else {
            items.indexOfFirst { itemKey(it) == key }.takeIf { it >= 0 } ?: fallback
        }
        val offset = if (old.offset > 0 && key == itemKey(items[index])) {
            val height = height(index)
            pages.recordHeight(index, height)
            old.offset.coerceAtMost((height - 1).coerceAtLeast(0))
        } else {
            0
        }
        return RowPosition(index = index, offset = offset)
    }
}

private class PageFrame(
    val from: Int,
    val index: Int,
    val page: RowPage,
    private val neighbor: RowPage?,
    private val drag: Int,
) {
    @Suppress("AvoidVarsExceptWithDelegate")
    fun placeRows(height: Int, rows: MeasuredRows<*>, placement: Placeable.PlacementScope) {
        with(placement) {
            var y = drag - page.start.offset
            for (index in page.start.index until page.end) {
                val row = rows.row(index)
                row.placeRelative(x = 0, y = y)
                y += row.height
            }
            if (neighbor == null || neighbor.start.index == page.start.index) return
            y = drag + (if (drag < 0) height else -height) - neighbor.start.offset
            for (index in neighbor.start.index until neighbor.end) {
                val row = rows.row(index)
                row.placeRelative(x = 0, y = y)
                y += row.height
            }
        }
    }
}

private fun measurePages(
    pages: WholeRowPages,
    rows: MeasuredRows<*>,
    anchor: RowPosition,
    request: RowPageRequest?,
    dragOffset: Int,
): PageFrame {
    val measure = rows::height
    while (true) {
        val from = pages.containing(anchor, measure)
        val start = pages.page(from, measure)
        val index = pageAfterTurn(index = from, page = start, advance = request?.isForward)
        val page = pages.page(index, measure)
        val neighbor = when {
            dragOffset < 0 && page.next != null -> pages.page(index + 1, measure)
            dragOffset > 0 && index > 0 -> pages.page(index - 1, measure)
            else -> null
        }
        // A visible row can change height even while its key and item stay the same.
        val hasChanged = verifyPage(pages, rows, page)
        val hasNeighborChanged = neighbor != null && verifyPage(pages, rows, neighbor)
        if (!hasChanged && !hasNeighborChanged) {
            return PageFrame(from = from, index = index, page = page, neighbor = neighbor, drag = dragOffset)
        }
    }
}

private fun pageAfterTurn(index: Int, page: RowPage, advance: Boolean?): Int = when {
    advance == true && page.next != null -> index + 1
    advance == false && index > 0 -> index - 1
    else -> index
}

@Suppress("AvoidVarsExceptWithDelegate")
private fun verifyPage(pages: WholeRowPages, rows: MeasuredRows<*>, page: RowPage): Boolean {
    val end = maxOf(a = page.end, b = page.next?.let { it.index + 1 } ?: page.end)
    var hasChanged = false
    for (index in page.start.index until end) {
        if (pages.recordHeight(index, rows.height(index))) hasChanged = true
    }
    return hasChanged
}
