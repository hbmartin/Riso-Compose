@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.platform.InspectorInfo

internal const val PAGE_KEYS_TRAVERSAL_KEY = "me.haroldmartin.riso.PageKeys"

// A paging container's place in the tree, which tells the targets inside it from the ones beside it.
internal interface PageTargetNode : TraversableNode {
    val target: PageTarget
}

internal fun PageTargetNode.claimTarget() {
    target.node = this
}

internal fun PageTargetNode.releaseTarget() {
    if (target.node === this) target.node = null
}

internal fun PageTargetNode.enclosingTargets(): List<PageTarget> = buildList {
    if (node.isAttached) {
        traverseAncestors(PAGE_KEYS_TRAVERSAL_KEY) { ancestor ->
            if (ancestor is PageTargetNode) add(ancestor.target)
            true
        }
    }
}

internal fun PageTargetNode.isInView(): Boolean =
    node.isAttached && !requireLayoutCoordinates().boundsInWindow().isEmpty

// Gives a container that pages without a scroll of Compose's its place among the page targets, and its keys.
internal fun Modifier.pageTarget(target: PageTarget): Modifier = this then PageTargetElement(target)

private data class PageTargetElement(val target: PageTarget) : ModifierNodeElement<ListKeysNode>() {
    override fun create(): ListKeysNode = ListKeysNode(target)

    override fun update(node: ListKeysNode) {
        node.replaceTarget(target)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pageTarget"
    }
}

private class ListKeysNode(initial: PageTarget) :
    Modifier.Node(),
    KeyInputModifierNode,
    PageTargetNode {
    override var target: PageTarget = initial
        private set

    override val traverseKey: Any = PAGE_KEYS_TRAVERSAL_KEY

    fun replaceTarget(replacement: PageTarget) {
        if (replacement === target) return
        releaseTarget()
        target = replacement
        if (isAttached) claimTarget()
    }

    override fun onAttach() = claimTarget()

    override fun onDetach() = releaseTarget()

    override fun onPreKeyEvent(event: KeyEvent): Boolean = false

    override fun onKeyEvent(event: KeyEvent): Boolean = target.focused(event)
}
