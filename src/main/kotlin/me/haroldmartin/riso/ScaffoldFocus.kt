@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import android.view.View
import androidx.compose.runtime.IntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusPropertiesModifierNode
import androidx.compose.ui.focus.FocusTargetModifierNode
import androidx.compose.ui.focus.Focusability
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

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

    // The Riso field that has the focus, in one of the panes.
    private var editor: ScaffoldEditor? by mutableStateOf(null)

    // The field the body kept room for when it was last measured.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var kept: ScaffoldEditor? = null

    // How tall the field with the focus is, when it's in this part.
    fun editorHeight(inArea: ScaffoldArea): Int = editor?.takeIf { it.area == inArea }?.height ?: 0

    // The field whose pane keeps room for it: the one with the focus, or the one its pane kept room for until the
    // focus went to that pane's page buttons, so that no bar comes back for the room as it does. Nothing reports that
    // move in one piece. The field and the two parts each report their half of it, in any order, and a field that
    // loses the focus to something else in its pane reports the same as one that loses it to the page buttons. So the
    // body asks each time it is measured, which is never halfway through a move, and the answer is kept for the next
    // time. It asks with the keyboard closed too, or the answer would be out of date when the keyboard opens.
    fun editedField(): ScaffoldEditor? {
        val focused = area
        val field = editor?.takeIf { it.area == focused }
            ?: kept?.takeIf { it.area != focused && it.area.pane == focused?.pane }
        kept = field
        return field
    }

    fun editorFocusChanged(field: ScaffoldEditor, isFocused: Boolean) {
        if (isFocused) {
            editor = field
        } else if (editor === field) {
            editor = null
        }
    }

    fun enter(entered: ScaffoldArea) {
        area = entered
    }

    // Focus that moves between two parts reports the one it left and the one it entered in either order.
    fun leave(left: ScaffoldArea) {
        if (area == left) area = null
    }
}

// How tall a Riso field in a pane is, label and supporting text included, where the pane's height had no part in
// that. It is zero where the field's height might come from the pane's, as it does for a field that fills a pane the
// scaffold doesn't scroll: a pane that kept room for that height would be keeping whatever it last gave the field.
@Stable
internal class ScaffoldEditor(val area: ScaffoldArea) {
    private val measuredHeight = mutableIntStateOf(0)
    val height: Int get() = measuredHeight.intValue

    fun updateHeight(height: Int) {
        measuredHeight.intValue = height
    }
}

// What a field needs to tell its pane about itself: the part of the scaffold it's in, the view the pane is in, and the
// height the pane shows when the scaffold scrolls it.
internal data class ScaffoldPaneEditing(
    val focus: ScaffoldFocus,
    val area: ScaffoldArea,
    val view: View,
    val viewport: IntState?,
)

internal data class ScaffoldEditing(val hasKeyboard: Boolean, val touchTarget: Dp, val focus: ScaffoldFocus) {
    val editorHeight: Dp get() = touchTarget * 2
}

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

// The slot itself is not a focus stop. Its focus target lets us read where focus settled after a callback redirects
// a transfer, since Compose can stop dispatching the outgoing events from the original transfer.
private class ScaffoldFocusNode(initial: ScaffoldFocusElement) :
    DelegatingNode(),
    FocusPropertiesModifierNode {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var element = initial

    private val target = delegate(
        FocusTargetModifierNode(focusability = Focusability.Never) { _, current ->
            reportFocus(current.hasFocus)
        },
    )

    override fun applyFocusProperties(focusProperties: FocusProperties) {
        focusProperties.onEnter = { reconcileAfterTransfer() }
        focusProperties.onExit = { reconcileAfterTransfer() }
    }

    fun update(new: ScaffoldFocusElement) {
        element.focus.leave(element.area)
        element = new
        reportFocus(target.focusState.hasFocus)
    }

    private fun reconcileAfterTransfer() {
        coroutineScope.launch {
            yield()
            if (isAttached) reportFocus(target.focusState.hasFocus)
        }
    }

    private fun reportFocus(hasFocus: Boolean) {
        if (hasFocus) element.focus.enter(element.area) else element.focus.leave(element.area)
    }

    override fun onDetach() {
        element.focus.leave(element.area)
    }
}

// Tells [field] how tall the field it's on is. A pane the scaffold scrolls gives what it shows any height, so the
// height there is the field's own, and so is one that was measured without a height limit anywhere else, as in a list
// that a pane scrolls by itself. Any other height may be the pane's.
internal fun Modifier.scaffoldEditorHeight(field: ScaffoldEditor, isPaneScrolling: Boolean): Modifier =
    this then ScaffoldEditorHeightElement(field = field, isPaneScrolling = isPaneScrolling)

private data class ScaffoldEditorHeightElement(val field: ScaffoldEditor, val isPaneScrolling: Boolean) :
    ModifierNodeElement<ScaffoldEditorHeightNode>() {
    override fun create(): ScaffoldEditorHeightNode = ScaffoldEditorHeightNode(this)

    override fun update(node: ScaffoldEditorHeightNode) {
        node.update(this)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "scaffoldEditorHeight"
        properties["isPaneScrolling"] = isPaneScrolling
    }
}

// A layout modifier and not a size callback, because only the constraints say whether the height had a limit. It
// answers intrinsic queries from the field itself: answered by measuring, as they are by default, they would report
// heights nobody measured the field at.
private class ScaffoldEditorHeightNode(initial: ScaffoldEditorHeightElement) :
    Modifier.Node(),
    LayoutModifierNode {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var element = initial

    fun update(new: ScaffoldEditorHeightElement) {
        if (new.field !== element.field) element.field.updateHeight(height = 0)
        element = new
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        val isOwnHeight = element.isPaneScrolling || !constraints.hasBoundedHeight
        element.field.updateHeight(height = if (isOwnHeight) placeable.height else 0)
        return layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        measurable.minIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        measurable.maxIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        measurable.minIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        measurable.maxIntrinsicHeight(width)

    // A field that leaves has no height to keep room for.
    override fun onDetach() {
        element.field.updateHeight(height = 0)
    }
}
