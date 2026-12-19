package me.haroldmartin.riso

import androidx.compose.ui.layout.IntrinsicMeasurable

// A layout's intrinsic size, or null when it can't report one. Asking is only advice taken before the real
// measurement, and the content may not support it: Compose's lazy lists and subcomposing layouts, such as
// BoxWithConstraints, throw when asked, a caller's layout may reject the query with check or require, and Compose
// asks an AndroidView by measuring the view with an unspecified width, which a view may refuse with any exception. So
// any failure means no answer, and the caller falls back to a size that doesn't need one. The real measurement
// follows and replaces anything the query measured, so a real error in the content still surfaces there.

@Suppress("TooGenericExceptionCaught")
internal fun IntrinsicMeasurable.maxIntrinsicWidthOrNull(height: Int): Int? = try {
    maxIntrinsicWidth(height = height)
} catch (expected: RuntimeException) {
    null
}

@Suppress("TooGenericExceptionCaught")
internal fun IntrinsicMeasurable.maxIntrinsicHeightOrNull(width: Int): Int? = try {
    maxIntrinsicHeight(width = width)
} catch (expected: RuntimeException) {
    null
}

@Suppress("TooGenericExceptionCaught")
internal fun IntrinsicMeasurable.minIntrinsicHeightOrNull(width: Int): Int? = try {
    minIntrinsicHeight(width = width)
} catch (expected: RuntimeException) {
    null
}
