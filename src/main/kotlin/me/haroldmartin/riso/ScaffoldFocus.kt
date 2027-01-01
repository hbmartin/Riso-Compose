@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp

// A part of a scaffold that the focus can be in: what a pane shows, a pane's page buttons, or a slot docked above or
// below the panes. The page buttons are apart from what their pane shows because nothing is edited in them.
internal enum class ScaffoldArea(val pane: RisoPane? = null) {
    TopBar,
    PrimaryPane(pane = RisoPane.Primary),
    PrimaryPageButtons(pane = RisoPane.Primary),
    SecondaryPane(pane = RisoPane.Secondary),
    SecondaryPageButtons(pane = RisoPane.Secondary),
    Action,
    BottomBar,
}

// Which part of a scaffold has the focus, or none. With the soft keyboard open, that part is what's being edited, so
// it keeps its room before the others do.
@Stable
internal class ScaffoldFocus {
    var area: ScaffoldArea? by mutableStateOf(null)
        private set

    fun enter(entered: ScaffoldArea) {
        area = entered
    }

    // Focus that moves between two parts reports the one it left and the one it entered in either order.
    fun leave(left: ScaffoldArea) {
        if (area == left) area = null
    }
}

// What a scaffold keeps room for above the soft keyboard: the height to edit in, for the part that has the focus. The
// height is zero while the keyboard is closed, and then nothing is kept room for.
internal data class ScaffoldEditing(val editorHeight: Dp, val focus: ScaffoldFocus)

// Reports to [focus] whether the focus is inside this part of the scaffold.
internal fun Modifier.scaffoldFocus(focus: ScaffoldFocus, area: ScaffoldArea): Modifier =
    this then ScaffoldFocusElement(focus = focus, area = area)

private data class ScaffoldFocusElement(val focus: ScaffoldFocus, val area: ScaffoldArea) :
    ModifierNodeElement<ScaffoldFocusNode>() {
    override fun create(): ScaffoldFocusNode = ScaffoldFocusNode(this)

    override fun update(node: ScaffoldFocusNode) {
        node.update(this)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "scaffoldFocus"
        properties["area"] = area
    }
}

// A part can leave the composition with the focus still inside it, so the node reports the loss on its way out
// without waiting for a focus event.
private class ScaffoldFocusNode(initial: ScaffoldFocusElement) :
    Modifier.Node(),
    FocusEventModifierNode {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var element = initial

    @Suppress("AvoidVarsExceptWithDelegate")
    private var hasFocus = false

    fun update(new: ScaffoldFocusElement) {
        if (hasFocus) element.focus.leave(element.area)
        element = new
        if (hasFocus) new.focus.enter(new.area)
    }

    override fun onFocusEvent(focusState: FocusState) {
        hasFocus = focusState.hasFocus
        if (hasFocus) element.focus.enter(element.area) else element.focus.leave(element.area)
    }

    override fun onDetach() {
        hasFocus = false
        element.focus.leave(element.area)
    }
}
