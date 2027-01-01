package me.haroldmartin.riso

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import java.text.BreakIterator
import java.util.Locale

/**
 * Fits numerals or headings in a standard Compose Text. The largest size that fits at natural line breaks
 * wins. If none fits, Text applies its own wrapping and overflow at [minFontSize]. Use a relative line height
 * or [TextUnit.Unspecified] so the line height can shrink too.
 *
 * @property minFontSize Smallest permitted size in sp.
 * @property maxFontSize First size to try, in sp.
 * @property stepSize Decrement in sp between candidates. At most 256 sizes are tried, each one a layout of the text:
 * a finer step is widened to spread that many over the range.
 */
public data class RisoTextAutoSize(
    val minFontSize: TextUnit,
    val maxFontSize: TextUnit,
    val stepSize: TextUnit = 1.sp,
) : TextAutoSize {
    init {
        require(listOf(minFontSize, maxFontSize, stepSize).all { it.isSp && it.value.isFinite() && it.value > 0 }) {
            "Font sizes and step must be positive finite sp values"
        }
        require(minFontSize <= maxFontSize) { "Minimum font size exceeds maximum" }
    }

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        @Suppress("AvoidVarsExceptWithDelegate")
        var breaks: BreakIterator? = null

        val step = maxOf(a = stepSize.value, b = (maxFontSize.value - minFontSize.value) / MAX_SIZES)

        // A slightly smaller size may split a different word. A binary search could skip valid layouts.
        @Suppress("AvoidVarsExceptWithDelegate")
        var size = maxFontSize.value
        while (size > minFontSize.value) {
            val result = performLayout(constraints = constraints, text = text, fontSize = size.sp)
            val isUnclipped = !result.hasVisualOverflow && result.getLineEnd(result.lineCount - 1) == text.length
            if (isUnclipped && (0 until result.lineCount).none { result.isLineEllipsized(it) }) {
                val isComplete = (1 until result.lineCount).all { line ->
                    val iterator = breaks ?: result.lineBreaks(text).also { breaks = it }
                    iterator.isBoundary(result.getLineStart(line))
                }
                if (isComplete) return size.sp
            }
            val next = size - step
            if (next >= size) break
            size = next
        }
        performLayout(constraints = constraints, text = text, fontSize = minFontSize)
        return minFontSize
    }
}

// Every size tried is a layout of the whole text, during measurement.
private const val MAX_SIZES = 256

private fun TextLayoutResult.lineBreaks(text: AnnotatedString): BreakIterator {
    val language = layoutInput.style.localeList?.firstOrNull()?.toLanguageTag()
    val locale = language?.let(Locale::forLanguageTag) ?: Locale.getDefault()
    return BreakIterator.getLineInstance(locale).apply { setText(text.text) }
}
