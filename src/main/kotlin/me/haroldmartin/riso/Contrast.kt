package me.haroldmartin.riso

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.isUnspecified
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
// drawn over a dark or accent-colored fill stays visible. A control that paints no fill of its own sits on a backdrop
// it can't know, so its fill is unspecified and it keeps the accent.
internal fun focusRingColorOn(accent: Color, fill: Color): Color = when {
    fill.isUnspecified -> accent
    contrastRatio(first = accent, second = fill) >= FOCUS_INDICATOR_CONTRAST -> accent
    else -> checkColorFor(fill)
}

// The WCAG contrast ratio between two opaque colors, from 1 to 21. Theme colors can be in any color space, and
// luminance() only accepts RGB ones, so both are compared in sRGB.
internal fun contrastRatio(first: Color, second: Color): Float {
    val firstLuminance = first.convert(ColorSpaces.Srgb).luminance()
    val secondLuminance = second.convert(ColorSpaces.Srgb).luminance()
    val lighter = maxOf(a = firstLuminance, b = secondLuminance)
    val darker = minOf(a = firstLuminance, b = secondLuminance)
    return (lighter + LUMINANCE_OFFSET) / (darker + LUMINANCE_OFFSET)
}
