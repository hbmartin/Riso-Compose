@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutIdParentData
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp

// Fractions of the body font size for the text in a narrow field: room for two digits, for which the field gives up
// corner clearance, and one digit plus the cursor, without which it hides the error glyph.
private val DEFAULT_BODY_FONT_SIZE = 16.sp
private const val WANTED_TEXT_WIDTH_FACTOR = 1.5f
private const val MINIMUM_TEXT_WIDTH_FACTOR = 0.75f
private val SAMPLE_LINE = AnnotatedString("0")
private val EMPTY_SAMPLE_LINE = AnnotatedString("")
private val TWO_SAMPLE_LINES = AnnotatedString("0\n0")
private val TWO_SAMPLE_LINES_EMPTY_LAST = AnnotatedString("0\n")
private val THREE_SAMPLE_LINES = AnnotatedString("0\n0\n0")
private val THREE_SAMPLE_LINES_EMPTY_LAST = AnnotatedString("0\n0\n")

// One, two and three lines, each with and without an empty last line.
private const val SAMPLE_COUNT = 6

// The outlined box around the editor. A slot comes before or after the text, and the error glyph comes last, when
// glyphColor isn't null and there's room. The corners are cleared as if a slot were as large as a glyph: its real size
// isn't known until it's measured, inside the padding that clears them.
@Composable
@Suppress("LongParameterList")
internal fun InputBox(
    border: BorderStroke,
    shape: CornerBasedShape,
    glyphColor: Color?,
    maxLines: Int,
    isFocused: () -> Boolean,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    editor: @Composable () -> Unit,
) {
    val body = RisoTheme.typography.body
    val bodyFontSize = body.fontSize
        .takeIf { it.isSp && it.value.isFinite() && it.value > 0f }
        ?: DEFAULT_BODY_FONT_SIZE
    val glyphSize = RisoTheme.layout.glyphSize.nonNegativeFinite()
    val gap = RisoTheme.spacing.small.nonNegativeFinite()
    val glyphSpace = if (glyphColor != null) glyphSize + gap else 0.dp
    val slotCount = listOfNotNull(leading, trailing).size
    val slotSpace = (glyphSize + gap) * slotCount
    // Scale the font size before taking fractions of it: Android's non-linear font scaling isn't proportional.
    val emWidth = with(LocalDensity.current) { bodyFontSize.toDp().nonNegativeFinite() }
    val minimumText = emWidth * MINIMUM_TEXT_WIDTH_FACTOR
    val wantedText = emWidth * WANTED_TEXT_WIDTH_FACTOR
    val measurePolicy = remember(glyphSize, glyphSpace, gap, minimumText) {
        InputBoxMeasurePolicy(glyphSize = glyphSize, glyphSpace = glyphSpace, gap = gap, minimumText = minimumText)
    }
    Layout(
        content = {
            // The editor comes first, so adding or removing what's beside it never recreates it. Filling the bounded
            // width while propagating minWidth keeps BiDi/TextAlign intact, while remaining a no-op in unbounded rows.
            Box(modifier = Modifier.fillMaxWidth().layoutId(InputPart.Editor), propagateMinConstraints = true) {
                editor()
            }
            if (leading != null) Box(modifier = Modifier.layoutId(InputPart.Leading)) { leading() }
            if (trailing != null) Box(modifier = Modifier.layoutId(InputPart.Trailing)) { trailing() }
            if (glyphColor != null) {
                RisoGlyph(
                    glyph = RisoGlyphKind.Error,
                    modifier = Modifier.layoutId(InputPart.ErrorGlyph),
                    color = glyphColor,
                )
            }
        },
        modifier = Modifier.inputBoxFrame(
            border = border,
            shape = shape,
            isFocused = isFocused,
            percentageSides = percentageSideClearance(
                style = body,
                glyphSize = if (glyphColor != null || slotCount > 0) glyphSize else 0.dp,
                hasStartGlyph = leading != null,
                hasEndGlyph = glyphColor != null || trailing != null,
                maxLines = maxLines,
            ),
            contentWidths = ContentWidths(
                required = glyphSpace + slotSpace + minimumText,
                wanted = glyphSpace + slotSpace + wantedText,
                reduced = slotSpace + wantedText,
            ),
        ),
        measurePolicy = measurePolicy,
    )
}

@Composable
private fun Modifier.inputBoxFrame(
    border: BorderStroke,
    shape: CornerBasedShape,
    isFocused: () -> Boolean,
    percentageSides: PercentageSideClearance,
    contentWidths: ContentWidths,
): Modifier = this
    .fillMaxWidth()
    .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
    .risoFocusRing(outline = shape, isFocused = isFocused)
    .clip(shape)
    .background(RisoTheme.colors.surface)
    .border(border = border, shape = shape)
    .ringClearancePadding(
        minimumPadding = RisoTheme.spacing.small,
        shape = shape,
        outlineWidth = RisoTheme.borders.strong,
        percentageSides = percentageSides,
        contentWidths = contentWidths,
    )

// The heights the input box clears its percentage corners at. The heights of one line of text and of two, and what each
// further line adds to them, are measured because they depend on the font, on how the style trims its line height, on
// Android's non-linear font scaling and on the layout direction: in a right-to-left layout, a second line can add more
// than the lines after it. Each is the taller of the lines with and without an empty last line, which Compose trims
// differently. Multi-line heights are only measured when a multi-line field shows a glyph.
@Composable
@Suppress("LongParameterList")
private fun percentageSideClearance(
    style: TextStyle,
    glyphSize: Dp,
    hasStartGlyph: Boolean,
    hasEndGlyph: Boolean,
    maxLines: Int,
): PercentageSideClearance {
    // The heights aren't remembered: a font that loads later recomposes this with the same measurer and style. The
    // measurer's cache keeps them until then, and measures again once the font has loaded.
    val measurer = rememberTextMeasurer(cacheSize = SAMPLE_COUNT)
    val oneLine = maxOf(
        a = measurer.measure(text = SAMPLE_LINE, style = style).size.height,
        b = measurer.measure(text = EMPTY_SAMPLE_LINE, style = style).size.height,
    )
    val multiline = if (maxLines > 1 && glyphSize > 0.dp) {
        val twoFilled = measurer.measure(text = TWO_SAMPLE_LINES, style = style).size.height
        val twoEmptyLast = measurer.measure(text = TWO_SAMPLE_LINES_EMPTY_LAST, style = style).size.height
        val threeFilled = measurer.measure(text = THREE_SAMPLE_LINES, style = style).size.height
        val threeEmptyLast = measurer.measure(text = THREE_SAMPLE_LINES_EMPTY_LAST, style = style).size.height
        val addedLine = maxOf(a = threeFilled - twoFilled, b = threeEmptyLast - twoEmptyLast)
        maxOf(a = twoFilled, b = twoEmptyLast) to addedLine
    } else {
        0 to 0
    }
    val minimumHeight = RisoTheme.layout.minimumTouchTarget
    return with(LocalDensity.current) {
        PercentageSideClearance(
            minimumHeight = minimumHeight,
            lineHeight = oneLine.toDp(),
            twoLineHeight = multiline.first.toDp(),
            addedLineHeight = multiline.second.toDp(),
            glyphDiameter = glyphSize,
            hasStartGlyph = hasStartGlyph,
            hasEndGlyph = hasEndGlyph,
            maxLines = maxLines,
        )
    }
}

private enum class InputPart {
    Editor,
    Leading,
    Trailing,
    ErrorGlyph,
}

private fun <T : IntrinsicMeasurable> List<T>.part(part: InputPart): T? =
    firstOrNull { child -> (child.parentData as? LayoutIdParentData)?.layoutId == part }

private fun List<IntrinsicMeasurable>.slots(): List<IntrinsicMeasurable> =
    listOfNotNull(part(InputPart.Leading), part(InputPart.Trailing))

// The slots around the text, and the width each takes with the gap between it and the text.
private data class InputSlots(val leading: Placeable?, val trailing: Placeable?, val gap: Int) {
    val leadingSpace: Int get() = if (leading == null) 0 else leading.width + gap
    val trailingSpace: Int get() = if (trailing == null) 0 else trailing.width + gap
}

private fun IntrinsicMeasurable?.slotIntrinsicWidth(limit: Int): Int = when {
    this == null -> 0
    limit == Constraints.Infinity -> limit
    else -> maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(limit)
}

private fun slotSpace(slot: IntrinsicMeasurable?, width: Int, gapPx: Int): Int =
    if (slot == null || width == Constraints.Infinity) 0 else width + gapPx

// Lays out the editor between its slots, with an optional error glyph at the end that hides when the text would get
// less than minimumText beside it. The slots never hide: they take what they need, up to what leaves minimumText.
// Width intrinsics reserve at least minimumText when there's a glyph, so a parent sizing to intrinsic width keeps the
// glyph visible.
private class InputBoxMeasurePolicy(
    private val glyphSize: Dp,
    private val glyphSpace: Dp,
    private val gap: Dp,
    private val minimumText: Dp,
) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val slots = measureSlots(measurables = measurables, loose = loose)
        val besideSlots = slots.leadingSpace + slots.trailingSpace
        val glyph = measurables.part(InputPart.ErrorGlyph)
            ?.takeIf { hasGlyphRoom(width = constraints.maxWidth, besideSlots = besideSlots) }
            ?.measure(loose)
        val endSpace = slots.trailingSpace + if (glyph != null) glyphSpace.roundToPx() else 0
        val editor = checkNotNull(measurables.part(InputPart.Editor))
            .measure(loose.offset(horizontal = -(slots.leadingSpace + endSpace)))
        val total = slots.leadingSpace.toLong() + editor.width + endSpace
        val parts = listOfNotNull(slots.leading, editor, slots.trailing, glyph)
        val width = constraints.constrainWidth(layoutSize(maxOf(a = total, b = (glyph?.width ?: 0).toLong())))
        val height = constraints.constrainHeight(parts.maxOf { part -> part.height })
        return layout(width = width, height = height) {
            fun Placeable.placeAt(x: Int) = placeRelative(
                x = x,
                y = Alignment.CenterVertically.align(size = this.height, space = height),
            )

            slots.leading?.placeAt(x = 0)
            editor.placeAt(x = slots.leadingSpace)
            slots.trailing?.placeAt(x = width - endSpace + slots.gap)
            glyph?.placeAt(x = width - glyph.width)
        }
    }

    private fun MeasureScope.measureSlots(measurables: List<Measurable>, loose: Constraints): InputSlots {
        val gapPx = gap.roundToPx()
        val reserved = minimumText.roundToPx() + gapPx
        val leadingNode = measurables.part(InputPart.Leading)
        val trailingNode = measurables.part(InputPart.Trailing)
        val leading = leadingNode?.measure(
            loose.copy(
                maxWidth = leadingLimit(
                    maxWidth = loose.maxWidth,
                    hasTrailing = trailingNode != null,
                    gapPx = gapPx,
                    reserved = reserved,
                ),
            ),
        )
        val leadingSpace = if (leading == null) 0 else leading.width + gapPx
        val trailing = trailingNode?.measure(loose.offset(horizontal = -(reserved + leadingSpace)))
        return InputSlots(leading = leading, trailing = trailing, gap = gapPx)
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        intrinsicWidth(measurables = measurables, height = height) { child, safeHeight ->
            child.minIntrinsicWidth(safeHeight)
        }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        intrinsicWidth(measurables = measurables, height = height) { child, safeHeight ->
            child.maxIntrinsicWidth(safeHeight)
        }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        intrinsicHeight(measurables = measurables, width = width) { child, safeWidth ->
            child.minIntrinsicHeight(safeWidth)
        }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        intrinsicHeight(measurables = measurables, width = width) { child, safeWidth ->
            child.maxIntrinsicHeight(safeWidth)
        }

    private fun IntrinsicMeasureScope.intrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
        measure: (IntrinsicMeasurable, Int) -> Int,
    ): Int {
        val safeHeight = intrinsicCrossAxis(height)
        val editorWidth = measure(checkNotNull(measurables.part(InputPart.Editor)), safeHeight)
        if (editorWidth == Constraints.Infinity) return editorWidth
        val glyph = measurables.part(InputPart.ErrorGlyph)
        val besideSlots = measurables.slots().sumOf { slot -> measure(slot, safeHeight).toLong() + gap.roundToPx() }
        val total = if (glyph == null) {
            editorWidth.toLong()
        } else {
            maxOf(
                a = editorWidth.toLong() + glyphSpace.roundToPx(),
                b = maxOf(a = (glyphSpace + minimumText).roundToPx(), b = measure(glyph, safeHeight)).toLong(),
            )
        }
        return (total + besideSlots).coerceAtMost(maximumValue = (Constraints.Infinity - 1).toLong()).toInt()
    }

    // A slot asks for its widest size, capped like measureSlots, so a taller editor beside it is counted.
    private fun IntrinsicMeasureScope.intrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
        measure: (IntrinsicMeasurable, Int) -> Int,
    ): Int {
        val safeWidth = intrinsicCrossAxis(width)
        val (besideSlots, slotHeight) = slotHeights(
            measurables = measurables,
            safeWidth = safeWidth,
            measure = measure,
        )
        val glyph = measurables.part(InputPart.ErrorGlyph)
            ?.takeIf { hasGlyphRoom(width = safeWidth, besideSlots = besideSlots) }
        val glyphSide = if (glyph != null) glyphSpace.roundToPx() else 0
        val editorWidth = if (safeWidth == Constraints.Infinity) {
            safeWidth
        } else {
            (safeWidth - besideSlots - glyphSide).coerceAtLeast(minimumValue = 0)
        }
        val editorHeight = measure(checkNotNull(measurables.part(InputPart.Editor)), editorWidth)
        val glyphHeight = if (glyph != null) measure(glyph, safeWidth) else 0
        return maxOf(a = editorHeight, b = slotHeight, c = glyphHeight)
    }

    private fun IntrinsicMeasureScope.slotHeights(
        measurables: List<IntrinsicMeasurable>,
        safeWidth: Int,
        measure: (IntrinsicMeasurable, Int) -> Int,
    ): Pair<Int, Int> {
        val gapPx = gap.roundToPx()
        val reserved = minimumText.roundToPx() + gapPx
        val leading = measurables.part(InputPart.Leading)
        val trailing = measurables.part(InputPart.Trailing)
        val leadingWidth = leading.slotIntrinsicWidth(
            limit = leadingLimit(
                maxWidth = safeWidth,
                hasTrailing = trailing != null,
                gapPx = gapPx,
                reserved = reserved,
            ),
        )
        val leadingSpace = slotSpace(slot = leading, width = leadingWidth, gapPx = gapPx)
        val trailingLimit = if (safeWidth == Constraints.Infinity) {
            safeWidth
        } else {
            (safeWidth - reserved - leadingSpace).coerceAtLeast(minimumValue = 0)
        }
        val trailingWidth = trailing.slotIntrinsicWidth(limit = trailingLimit)
        val besideSlots = leadingSpace + slotSpace(slot = trailing, width = trailingWidth, gapPx = gapPx)
        val height = maxOf(
            a = leading?.let { slot -> measure(slot, leadingWidth) } ?: 0,
            b = trailing?.let { slot -> measure(slot, trailingWidth) } ?: 0,
        )
        return besideSlots to height
    }

    // Reserves room for at least a glyph-sized trailing slot when both slots exist, so a wide leading slot doesn't
    // collapse it to zero width.
    private fun Density.leadingLimit(maxWidth: Int, hasTrailing: Boolean, gapPx: Int, reserved: Int): Int {
        val available = (maxWidth - reserved - gapPx).coerceAtLeast(minimumValue = 0)
        return when {
            maxWidth == Constraints.Infinity -> Constraints.Infinity
            !hasTrailing -> (maxWidth - reserved).coerceAtLeast(minimumValue = 0)
            else -> (available - minOf(a = glyphSize.roundToPx(), b = available / 2)).coerceAtLeast(minimumValue = 0)
        }
    }

    private fun Density.hasGlyphRoom(width: Int, besideSlots: Int): Boolean =
        width == Constraints.Infinity || width - besideSlots >= (glyphSpace + minimumText).roundToPx()
}
