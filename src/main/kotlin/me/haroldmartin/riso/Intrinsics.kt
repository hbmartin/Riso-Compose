package me.haroldmartin.riso

import androidx.compose.ui.layout.IntrinsicMeasurable

// A layout's intrinsic size, or null when asking throws a RuntimeException. Asking is only advice taken before the
// real measurement, and the content may not support it: Compose's lazy lists and subcomposing layouts, such as
// BoxWithConstraints, throw when asked, a caller's layout may reject the query with check or require, and Compose
// asks an AndroidView by measuring the view with an unspecified width, which a view may refuse. The caller then falls
// back to a size that doesn't need an answer. Only the query is caught: an exception from the real measurement that
// follows propagates.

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
