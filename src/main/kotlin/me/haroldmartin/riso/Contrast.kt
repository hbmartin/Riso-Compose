package me.haroldmartin.riso

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// WCAG's minimum contrast for a focus indicator against the colors next to it.
private const val FOCUS_INDICATOR_CONTRAST = 3f

private const val LUMINANCE_OFFSET = 0.05f

// Black or white, whichever contrasts more with the swatch. One of them always reaches at least 4.5:1.
internal fun checkColorFor(swatch: Color): Color =
    if (contrastRatio(first = Color.Black, second = swatch) >= contrastRatio(first = Color.White, second = swatch)) {
        Color.Black
    } else {
        Color.White
    }

// The focus ring's color over a fill: the accent where it stands out from the fill, or else black or white, so a ring
// drawn over a dark or accent-colored fill stays visible.
internal fun focusRingColorOn(accent: Color, fill: Color): Color =
    if (contrastRatio(first = accent, second = fill) >= FOCUS_INDICATOR_CONTRAST) accent else checkColorFor(fill)

// The WCAG contrast ratio between two opaque colors, from 1 to 21.
internal fun contrastRatio(first: Color, second: Color): Float {
    val lighter = maxOf(a = first.luminance(), b = second.luminance())
    val darker = minOf(a = first.luminance(), b = second.luminance())
    return (lighter + LUMINANCE_OFFSET) / (darker + LUMINANCE_OFFSET)
}
