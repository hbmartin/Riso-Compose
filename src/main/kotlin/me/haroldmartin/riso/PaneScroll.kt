package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset

// One scroll by a finger's drag. The delta is the whole distance, before anything scrolled. It reaches the pane if the
// pane was left with some of it, even if the pane couldn't move. Direct scrolls are the pane's own, without a
// scrollable inside the pane in between.
internal data class PaneScroll(
    val delta: Offset,
    val isReachingPane: Boolean,
    val isPaneMoved: Boolean,
    val isDirect: Boolean,
)
