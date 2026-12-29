package me.haroldmartin.riso

import androidx.compose.ui.node.DelegatableNode

// Where a finger was pressed. A scrollable is given by any part of it, such as its overscroll effect's node.

private fun Set<DelegatableNode>.find(scrollable: DelegatableNode): DelegatableNode? =
    firstOrNull { it.node === scrollable.node }

internal fun Finger.isPressedOn(scrollable: DelegatableNode): Boolean = scrollables?.find(scrollable) != null

internal fun Finger.isBeside(scrollable: DelegatableNode): Boolean = beside.find(scrollable) != null

// The part of the scrollable that the pane found under or beside the finger.
internal fun Finger.pressedScrollable(scrollable: DelegatableNode): DelegatableNode? =
    scrollables?.find(scrollable) ?: beside.find(scrollable)

internal fun Finger.couldBeOn(scrollable: DelegatableNode): Boolean =
    scrollables == null || pressedScrollable(scrollable) != null

// True when some scrollable could have both fingers.
internal fun Finger.couldShareScrollable(other: Finger): Boolean =
    scrollables == null || (scrollables + beside).any(other::couldBeOn)
