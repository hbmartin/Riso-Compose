package me.haroldmartin.riso

// All values are pixels. Offsets are relative to the top start of the whole scrollable body.
internal data class PickerLayout(
    val paneTop: Int,
    val paneHeight: Int,
    val actions: List<Position>,
    val height: Int,
) {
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
): PickerLayout {
    require(buttons.size <= 2)
    val pair = buttons.size == 2
    val lineWidth = buttons.sumOf { it.width } + if (pair) actionGap else 0
    val stacked = pair && lineWidth > contentWidth
    val footerHeight = if (stacked) {
        buttons.sumOf { it.height } + actionGap
    } else {
        buttons.maxOfOrNull { it.height } ?: 0
    }
    val paneTop = inset + titleHeight + inset
    val footerGap = if (buttons.isEmpty()) 0 else inset
    val remaining = viewportHeight - paneTop - footerGap - footerHeight - inset
    val paneHeight = maxOf(a = minimumPaneHeight, b = remaining)
    val footerTop = paneTop + paneHeight + footerGap
    val end = inset + contentWidth
    val actions = buttons.mapIndexed { index, button ->
        val start = if (index == 0 && !stacked) end - lineWidth else end - button.width
        val top = if (index == 1 && stacked) footerTop + buttons.first().height + actionGap else footerTop
        PickerLayout.Position(start = start, top = top)
    }
    return PickerLayout(
        paneTop = paneTop,
        paneHeight = paneHeight,
        actions = actions,
        height = footerTop + footerHeight + inset,
    )
}
