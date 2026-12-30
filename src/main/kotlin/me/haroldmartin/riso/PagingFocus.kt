@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import kotlinx.coroutines.launch

internal fun Modifier.clearPagingKeysOnBlur(keys: PagingKeys, isFocusMoving: () -> Boolean = { false }): Modifier =
    then(PagingFocus(keys = keys, isFocusMoving = isFocusMoving))

private data class PagingFocus(val keys: PagingKeys, val isFocusMoving: () -> Boolean) :
    ModifierNodeElement<PagingFocusNode>() {
    override fun create(): PagingFocusNode = PagingFocusNode(this)

    override fun update(node: PagingFocusNode) {
        node.config = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "clearPagingKeysOnBlur"
    }
}

@Suppress("AvoidVarsExceptWithDelegate")
private class PagingFocusNode(initial: PagingFocus) :
    Modifier.Node(),
    FocusEventModifierNode {
    var config = initial
    private var hasFocus = false

    override fun onFocusEvent(focusState: FocusState) {
        val hasLostFocus = hasFocus && !focusState.hasFocus
        hasFocus = focusState.hasFocus
        if (hasLostFocus && !config.isFocusMoving()) {
            // Disabling Next on the last page briefly drops focus before Previous takes it in a SideEffect.
            coroutineScope.launch {
                withFrameNanos { if (!hasFocus) config.keys.clear() }
            }
        }
    }

    override fun onDetach() {
        hasFocus = false
        config.keys.clear()
    }
}
