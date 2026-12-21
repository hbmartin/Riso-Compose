package me.haroldmartin.riso

// All values are pixels. Offsets are relative to the top start of the whole scrollable body.
internal data class PickerLayout(val paneTop: Int, val paneHeight: Int, val actions: List<Position>, val height: Int) {
    data class Position(val start: Int, val top: Int)

    data class Button(val width: Int, val height: Int)
}

// Buttons are in reading order. Only a dismiss and a confirm button can appear.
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
    require(buttons.size <= 2)
    val lineWidth = actionLineWidth(buttons = buttons, actionGap = actionGap)
    val stackingWidth = if (isWidthBounded) contentWidth else Int.MAX_VALUE
    val isStacked = isActionPairStacked(contentWidth = stackingWidth, buttons = buttons, lineWidth = lineWidth)
    val footerHeight = pickerFooterHeight(buttons = buttons, actionGap = actionGap, isStacked = isStacked)
    val paneTop = inset.toLong() + titleHeight + inset
    val footerGap = if (buttons.isEmpty()) 0L else inset.toLong()
    val remaining = viewportHeight.toLong() - paneTop - footerGap - footerHeight - inset
    val paneHeight = maxOf(a = minimumPaneHeight.toLong(), b = remaining)
    val footerTop = paneTop + paneHeight + footerGap
    val end = inset.toLong() + contentWidth
    val actions = buttons.mapIndexed { index, button ->
        val start = if (index == 0 && !isStacked) end - lineWidth else end - button.width
        val top = if (index == 1 && isStacked) footerTop + footerHeight - button.height else footerTop
        PickerLayout.Position(start = start.toInt(), top = top.toInt())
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
    require(buttons.size <= 2)
    val lineWidth = actionLineWidth(buttons = buttons, actionGap = actionGap)
    val isStacked = isActionPairStacked(contentWidth = contentWidth, buttons = buttons, lineWidth = lineWidth)
    val footerHeight = pickerFooterHeight(buttons = buttons, actionGap = actionGap, isStacked = isStacked)
    val paneTop = inset.toLong() + titleHeight + inset
    val footerGap = if (buttons.isEmpty()) 0L else inset.toLong()
    return paneTop + minimumPaneHeight + footerGap + footerHeight + inset
}

private fun actionLineWidth(buttons: List<PickerLayout.Button>, actionGap: Int): Long =
    buttons.sumOf { it.width.toLong() } + if (buttons.size == 2) actionGap.toLong() else 0L

private fun isActionPairStacked(contentWidth: Int, buttons: List<PickerLayout.Button>, lineWidth: Long): Boolean =
    buttons.size == 2 && contentWidth != Int.MAX_VALUE && lineWidth > contentWidth.toLong()

private fun pickerFooterHeight(buttons: List<PickerLayout.Button>, actionGap: Int, isStacked: Boolean): Long =
    if (isStacked) {
        buttons.sumOf { it.height.toLong() } + actionGap
    } else {
        buttons.maxOfOrNull { it.height.toLong() } ?: 0L
    }
