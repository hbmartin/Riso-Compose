package me.haroldmartin.riso

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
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
// drawn over a dark or accent-colored fill stays visible. Over an unknown fill, such as a host's own background, it
// keeps the accent.
internal fun focusRingColorOn(accent: Color, fill: Color): Color = when {
    fill.isUnspecified -> accent
    contrastRatio(first = accent, second = fill) >= FOCUS_INDICATOR_CONTRAST -> accent
    else -> checkColorFor(fill)
}

// The color seen where this fill is painted over the backdrop: the fill itself when opaque, the two blended when it's
// translucent, and unknown when a translucent fill shows an unknown backdrop. No fill leaves the backdrop showing.
internal fun Color.paintedOver(backdrop: Color): Color = when {
    isUnspecified -> backdrop
    alpha >= 1f -> this
    backdrop.isUnspecified -> Color.Unspecified
    else -> compositeOver(backdrop)
}

// The WCAG contrast ratio between two opaque colors, from 1 to 21. Theme colors can be in any color space, and
// luminance() only accepts RGB ones. Linear extended sRGB holds every color without clipping a wide-gamut one, and its
// linear values weighted as luminance() does give the relative luminance WCAG uses.
internal fun contrastRatio(first: Color, second: Color): Float {
    val firstLuminance = first.convert(ColorSpaces.LinearExtendedSrgb).luminance()
    val secondLuminance = second.convert(ColorSpaces.LinearExtendedSrgb).luminance()
    val lighter = maxOf(a = firstLuminance, b = secondLuminance)
    val darker = minOf(a = firstLuminance, b = secondLuminance)
    return (lighter + LUMINANCE_OFFSET) / (darker + LUMINANCE_OFFSET)
}
