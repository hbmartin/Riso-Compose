package me.haroldmartin.riso

private const val MAX_PICKER_ACTIONS = 3

// All values are pixels. Offsets are relative to the top start of the whole scrollable body.
internal data class PickerLayout(val paneTop: Int, val paneHeight: Int, val actions: List<Position>, val height: Int) {
    data class Position(val start: Int, val top: Int)

    data class Button(val width: Int, val height: Int)

    // The picker's first line: an optional Back button, then the title. Its height is the title height that
    // pickerLayout and pickerMinimumHeight take.
    data class Header(val back: Position?, val title: Position, val height: Int)
}

// How far the title starts after the start of the first line: past the Back button and a gap, when there is one.
internal fun pickerTitleInset(backWidth: Int?, gap: Int): Int =
    if (backWidth == null) 0 else layoutSize(total = backWidth.toLong() + gap)

// The taller of the Back button and the title sets the height of the first line, and the other is centered on it.
internal fun pickerHeader(back: PickerLayout.Button?, titleHeight: Int, inset: Int, gap: Int): PickerLayout.Header {
    val backHeight = back?.height ?: 0
    val height = maxOf(a = backHeight, b = titleHeight)
    return PickerLayout.Header(
        back = back?.let { PickerLayout.Position(start = inset, top = inset + (height - backHeight) / 2) },
        title = PickerLayout.Position(
            start = layoutSize(total = inset.toLong() + pickerTitleInset(backWidth = back?.width, gap = gap)),
            top = inset + (height - titleHeight) / 2,
        ),
        height = height,
    )
}

// Buttons are in reading order, starting with the auxiliary action when supplied.
@Suppress("LongParameterList")
internal fun pickerLayout(
    contentWidth: Int,
    viewportHeight: Int,
    titleHeight: Int,
    buttons: List<PickerLayout.Button>,
    inset: Int,
    actionGap: Int,
    minimumPaneHeight: Int,
    isWidthBounded: Boolean = true,
): PickerLayout {
    require(buttons.size <= MAX_PICKER_ACTIONS)
    val lineWidth = actionLineWidth(buttons = buttons, actionGap = actionGap)
    val stackingWidth = if (isWidthBounded) contentWidth else Int.MAX_VALUE
    val isStacked = areActionsStacked(contentWidth = stackingWidth, buttons = buttons, lineWidth = lineWidth)
    val footerHeight = pickerFooterHeight(buttons = buttons, actionGap = actionGap, isStacked = isStacked)
    val paneTop = inset.toLong() + titleHeight + inset
    val footerGap = if (buttons.isEmpty()) 0L else inset.toLong()
    val remaining = viewportHeight.toLong() - paneTop - footerGap - footerHeight - inset
    val paneHeight = maxOf(a = minimumPaneHeight.toLong(), b = remaining)
    val footerTop = paneTop + paneHeight + footerGap
    val end = inset.toLong() + contentWidth
    val actions = buttons.mapIndexed { index, button ->
        val earlier = buttons.take(index)
        val gaps = index.toLong() * actionGap
        if (isStacked) {
            val top = footerTop + earlier.sumOf { it.height.toLong() } + gaps
            PickerLayout.Position(start = (end - button.width).toInt(), top = top.toInt())
        } else {
            val start = end - lineWidth + earlier.sumOf { it.width.toLong() } + gaps
            PickerLayout.Position(start = start.toInt(), top = footerTop.toInt())
        }
    }
    return PickerLayout(
        paneTop = layoutSize(total = paneTop),
        paneHeight = layoutSize(total = paneHeight),
        actions = actions,
        height = layoutSize(total = footerTop + footerHeight + inset),
    )
}

// Minimum scrollable body height for intrinsic queries; an unbounded width (Int.MAX_VALUE) never stacks actions.
@Suppress("LongParameterList")
internal fun pickerMinimumHeight(
    contentWidth: Int,
    titleHeight: Int,
    buttons: List<PickerLayout.Button>,
    inset: Int,
    actionGap: Int,
    minimumPaneHeight: Int,
): Long {
    require(buttons.size <= MAX_PICKER_ACTIONS)
    val lineWidth = actionLineWidth(buttons = buttons, actionGap = actionGap)
    val isStacked = areActionsStacked(contentWidth = contentWidth, buttons = buttons, lineWidth = lineWidth)
    val footerHeight = pickerFooterHeight(buttons = buttons, actionGap = actionGap, isStacked = isStacked)
    val paneTop = inset.toLong() + titleHeight + inset
    val footerGap = if (buttons.isEmpty()) 0L else inset.toLong()
    return paneTop + minimumPaneHeight + footerGap + footerHeight + inset
}

private fun actionLineWidth(buttons: List<PickerLayout.Button>, actionGap: Int): Long =
    buttons.sumOf { it.width.toLong() } + footerGaps(count = buttons.size, gap = actionGap)

private fun areActionsStacked(contentWidth: Int, buttons: List<PickerLayout.Button>, lineWidth: Long): Boolean =
    buttons.size > 1 && contentWidth != Int.MAX_VALUE && lineWidth > contentWidth.toLong()

private fun pickerFooterHeight(buttons: List<PickerLayout.Button>, actionGap: Int, isStacked: Boolean): Long =
    if (isStacked) {
        buttons.sumOf { it.height.toLong() } + footerGaps(count = buttons.size, gap = actionGap)
    } else {
        buttons.maxOfOrNull { it.height.toLong() } ?: 0L
    }

private fun footerGaps(count: Int, gap: Int): Long = (count - 1).coerceAtLeast(0).toLong() * gap
