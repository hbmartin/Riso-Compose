package me.haroldmartin.riso

import androidx.compose.ui.node.DelegatableNode

// The scrollables under a finger, outermost first, and those beside it that are too short for a touch target. Compose
// gives the finger to one beside it only if nothing else was under it, and what else there was isn't known here.
internal data class PressedScrollables(val under: Set<DelegatableNode>, val beside: Set<DelegatableNode>)
