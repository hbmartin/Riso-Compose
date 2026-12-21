package me.haroldmartin.riso

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance

private const val LUMINANCE_OFFSET = 0.05f

// Black or white, whichever contrasts more with the swatch. One of them always reaches at least 4.5:1.
internal fun checkColorFor(swatch: Color): Color =
    if (contrastRatio(first = Color.Black, second = swatch) >= contrastRatio(first = Color.White, second = swatch)) {
        Color.Black
    } else {
        Color.White
    }

// The WCAG contrast ratio between two opaque colors, from 1 to 21. luminance() only accepts RGB colors, so both are
// converted to linear extended sRGB, which holds any color without clipping it.
internal fun contrastRatio(first: Color, second: Color): Float {
    val firstLuminance = first.relativeLuminance()
    val secondLuminance = second.relativeLuminance()
    val lighter = maxOf(a = firstLuminance, b = secondLuminance)
    val darker = minOf(a = firstLuminance, b = secondLuminance)
    return (lighter + LUMINANCE_OFFSET) / (darker + LUMINANCE_OFFSET)
}

internal fun Color.relativeLuminance(): Float = convert(ColorSpaces.LinearExtendedSrgb).luminance()
