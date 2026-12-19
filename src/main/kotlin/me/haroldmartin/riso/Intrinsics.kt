package me.haroldmartin.riso

import androidx.compose.ui.layout.IntrinsicMeasurable

// A layout's intrinsic size, or null when it can't report one. Compose's lazy lists and subcomposing layouts, such as
// BoxWithConstraints, throw IllegalStateException when asked, and a caller's own layout may reject a query with check
// or require, which throw IllegalStateException or IllegalArgumentException. Asking only measures in advance, so a
// failed query leaves nothing behind, and the caller falls back to a size that doesn't need the answer.

internal fun IntrinsicMeasurable.maxIntrinsicWidthOrNull(height: Int): Int? = try {
    maxIntrinsicWidth(height = height)
} catch (expected: IllegalStateException) {
    null
} catch (expected: IllegalArgumentException) {
    null
}

internal fun IntrinsicMeasurable.maxIntrinsicHeightOrNull(width: Int): Int? = try {
    maxIntrinsicHeight(width = width)
} catch (expected: IllegalStateException) {
    null
} catch (expected: IllegalArgumentException) {
    null
}

internal fun IntrinsicMeasurable.minIntrinsicHeightOrNull(width: Int): Int? = try {
    minIntrinsicHeight(width = width)
} catch (expected: IllegalStateException) {
    null
} catch (expected: IllegalArgumentException) {
    null
}
