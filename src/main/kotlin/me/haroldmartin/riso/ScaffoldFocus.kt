@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import android.view.View
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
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
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

// A part of a scaffold that the focus can be in: what a pane shows, a pane's page buttons, or a slot docked above or
// below the panes. The page buttons are apart from what their pane shows because nothing is edited in them.
internal enum class ScaffoldArea(val pane: RisoPane? = null, val isPageButtons: Boolean = false) {
    TopBar,
    PrimaryPane(pane = RisoPane.Primary),
    PrimaryPageButtons(pane = RisoPane.Primary, isPageButtons = true),
    SecondaryPane(pane = RisoPane.Secondary),
    SecondaryPageButtons(pane = RisoPane.Secondary, isPageButtons = true),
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

    private var pageButtonClaim: ScaffoldEditorClaim? by mutableStateOf(null)

    // The last measure records how much extra height it actually reserved for the editor.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var hasMeasuredWithKeyboard = false

    @Suppress("AvoidVarsExceptWithDelegate")
    private var measuredEditorClaim: ScaffoldEditorClaim? = null

    val pageButtonHeight: Int get() = pageButtonClaim?.height ?: 0

    fun editorIn(inArea: ScaffoldArea): ScaffoldEditor? = editor?.takeIf { it.area == inArea }

    fun editorHeight(inArea: ScaffoldArea): Int = editorIn(inArea)?.height ?: 0

    fun recordBodyMeasure(hasKeyboard: Boolean, field: ScaffoldEditor? = null, height: Int = 0) {
        hasMeasuredWithKeyboard = hasKeyboard
        measuredEditorClaim = field?.takeIf { height > 0 }?.claim(height)
    }

    // Called before the page buttons take focus, while the departing field can still be identified. Keep the height
    // the body used so shrinking the field on blur doesn't move the buttons. Without an IME layout yet, use the
    // measured field height and let the body check whether it fits when the IME opens.
    fun claimOnEntry(entering: ScaffoldArea): ScaffoldEditorClaim? {
        val field = editor ?: return null
        return when {
            !entering.isPageButtons || field.area != area || field.area.pane != entering.pane -> null
            hasMeasuredWithKeyboard -> measuredEditorClaim?.takeIf { it.field === field }
            else -> field.claim(field.height)
        }
    }

    fun editorFocusChanged(field: ScaffoldEditor, isFocused: Boolean) {
        if (isFocused) {
            editor = field
        } else if (editor === field) {
            editor = null
        }
    }

    fun removeEditor(field: ScaffoldEditor) {
        field.invalidateClaims()
        editorFocusChanged(field, isFocused = false)
        if (measuredEditorClaim?.field === field) measuredEditorClaim = null
        if (pageButtonClaim?.field === field) pageButtonClaim = null
    }

    fun enter(entered: ScaffoldArea, claim: ScaffoldEditorClaim? = null) {
        if (area == entered) return
        pageButtonClaim = claim?.takeIf { it.field.isCurrent(it) }
        area = entered
    }

    // Focus that moves between two parts reports the one it left and the one it entered in either order.
    fun leave(left: ScaffoldArea) {
        if (area == left) {
            pageButtonClaim = null
            area = null
        }
    }
}

internal data class ScaffoldEditorClaim(val field: ScaffoldEditor, val height: Int, val generation: Int)

// A layout modifier such as fillParentMaxHeight can read the viewport and use it to set a vertical constraint.
// Attribute reads to the modifier that changed the vertical constraints. A width-only modifier can read the
// viewport before a separate height modifier sets a fixed height. A modifier that lifts every vertical limit leaves
// the height to the field again, whatever had set the limit.
@Suppress("AvoidVarsExceptWithDelegate")
internal class ScaffoldCallerConstraints(private val pane: ScaffoldPaneSize) {
    private var isMeasuring = false
    private var isMeasuringField = false
    private var previousConstraints = Constraints()
    private var hasReadLayoutState = false
    private var hasStateDependentHeight = false

    fun measure(measurable: Measurable, constraints: Constraints): Placeable {
        if (constraints.hasBoundedHeight) return measurable.measure(constraints)
        previousConstraints = constraints
        hasReadLayoutState = false
        hasStateDependentHeight = false
        isMeasuring = true
        return try {
            // What is read while the field is judged and measured is no modifier's of the caller.
            Snapshot.observe(readObserver = { if (!isMeasuringField) hasReadLayoutState = true }) {
                measurable.measure(constraints)
            }
        } finally {
            isMeasuring = false
        }
    }

    // Measures what comes after one of the caller's modifiers.
    fun measureBoundary(measurable: Measurable, constraints: Constraints): Placeable =
        measureInside(measurable = measurable, constraints = constraints, field = null)

    // Measures the field, and tells it its height where that height is the field's own.
    fun measureField(measurable: Measurable, constraints: Constraints, field: ScaffoldEditor): Placeable =
        measureInside(measurable = measurable, constraints = constraints, field = field)

    // Compose lets a modifier measure what is inside it more than once. Each of those measurements starts from what
    // that modifier had read and been given, so put that back when this one is done.
    private fun measureInside(measurable: Measurable, constraints: Constraints, field: ScaffoldEditor?): Placeable {
        if (!isMeasuring) {
            val placeable = measurable.measure(constraints)
            field?.updateHeight(height = 0)
            return placeable
        }
        val outerConstraints = previousConstraints
        val hasOuterRead = hasReadLayoutState
        val hasOuterDependency = hasStateDependentHeight
        val hasHeightChanged = constraints.minHeight != outerConstraints.minHeight ||
            constraints.maxHeight != outerConstraints.maxHeight
        hasStateDependentHeight = when {
            !hasHeightChanged -> hasOuterDependency
            constraints.minHeight == 0 && !constraints.hasBoundedHeight -> false
            else -> hasOuterDependency || hasOuterRead
        }
        previousConstraints = constraints
        hasReadLayoutState = false
        isMeasuringField = field != null
        return try {
            val placeable = measurable.measure(constraints)
            if (field != null) reportHeight(field = field, constraints = constraints, height = placeable.height)
            placeable
        } finally {
            isMeasuringField = false
            previousConstraints = outerConstraints
            hasReadLayoutState = hasOuterRead
            hasStateDependentHeight = hasOuterDependency
        }
    }

    private fun reportHeight(field: ScaffoldEditor, constraints: Constraints, height: Int) {
        if (hasStateDependentHeight) {
            field.updateHeight(height = 0)
            return
        }
        val limit = when (height) {
            constraints.minHeight -> constraints.minHeight.takeIf { it > 0 }
            constraints.maxHeight -> constraints.maxHeight.takeIf { constraints.hasBoundedHeight }
            else -> null
        }
        val measured = ScaffoldEditorMeasurement(height = height, paneSize = pane.measured, bindingLimit = limit)
        field.updateMeasurement(measured)
    }
}

internal fun Modifier.scaffoldCallerConstraints(caller: ScaffoldCallerConstraints): Modifier {
    val start = ScaffoldCallerElement(caller, isOuter = true)
    val boundary = ScaffoldCallerElement(caller, isOuter = false)
    return foldIn<Modifier>(start) { chain, element ->
        val measured = if (chain === start) chain else chain.then(boundary)
        measured.then(element)
    }
}

private data class ScaffoldCallerElement(val caller: ScaffoldCallerConstraints, val isOuter: Boolean) :
    ModifierNodeElement<ScaffoldCallerNode>() {
    override fun create(): ScaffoldCallerNode = ScaffoldCallerNode(this)

    override fun update(node: ScaffoldCallerNode) {
        node.update(this)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "scaffoldCallerConstraints"
    }
}

private class ScaffoldCallerNode(initial: ScaffoldCallerElement) :
    Modifier.Node(),
    ScaffoldMeasureNode {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var element = initial

    fun update(new: ScaffoldCallerElement) {
        element = new
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = if (element.isOuter) {
            element.caller.measure(measurable, constraints)
        } else {
            element.caller.measureBoundary(measurable, constraints)
        }
        return layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
    }
}

// A pane the scaffold scrolls reports its viewport after layout. A pane that handles its own scrolling reports its
// size before measuring its fields, so a field can say which pane size produced its height.
@Stable
internal class ScaffoldPaneSize {
    var measured: IntSize by mutableStateOf(IntSize.Zero)
        private set

    fun update(size: IntSize) {
        measured = size
    }
}

internal fun Modifier.scaffoldPaneSize(size: ScaffoldPaneSize): Modifier = this then ScaffoldPaneSizeElement(size)

private data class ScaffoldPaneSizeElement(val size: ScaffoldPaneSize) : ModifierNodeElement<ScaffoldPaneSizeNode>() {
    override fun create(): ScaffoldPaneSizeNode = ScaffoldPaneSizeNode(size)

    override fun update(node: ScaffoldPaneSizeNode) {
        node.size = size
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "scaffoldPaneSize"
    }
}

private class ScaffoldPaneSizeNode(initial: ScaffoldPaneSize) :
    Modifier.Node(),
    ScaffoldMeasureNode {
    @Suppress("AvoidVarsExceptWithDelegate")
    var size = initial

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        if (!isLookingAhead) size.update(IntSize(width = constraints.maxWidth, height = constraints.maxHeight))
        val placeable = measurable.measure(constraints)
        return layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
    }
}

internal data class ScaffoldEditorMeasurement(
    val height: Int,
    val paneSize: IntSize? = null,
    val bindingLimit: Int? = null,
)

// Includes the whole decorated field. A height known to come from the pane at measure time reports zero.
// The body can check a numeric caller limit when keeping the editor's height would displace a bar.
@Stable
internal class ScaffoldEditor(val area: ScaffoldArea) {
    // Keep the height observable on its own. A lazy item's new height can arrive after the body has measured.
    // The detailed sample is used only when the body has a competing bar to check.
    private val measuredHeight = mutableIntStateOf(0)

    var measurement: ScaffoldEditorMeasurement by mutableStateOf(ScaffoldEditorMeasurement(height = 0))
        private set

    @Suppress("AvoidVarsExceptWithDelegate")
    private var claimGeneration = 0

    val height: Int get() = measuredHeight.intValue

    fun updateHeight(height: Int) {
        measurement = ScaffoldEditorMeasurement(height)
        measuredHeight.intValue = height
    }

    fun updateMeasurement(value: ScaffoldEditorMeasurement) {
        // A loose limit may come to touch the field after the body reserves exactly its natural height. An unchanged
        // field at the same width still has that natural height, regardless of what the new limit happens to be.
        val previous = Snapshot.withoutReadObservation { measurement }
        val hasSameNaturalHeight = previous.paneSize != null && previous.paneSize.width == value.paneSize?.width &&
            previous.bindingLimit == null && previous.height == value.height
        measurement = if (hasSameNaturalHeight) value.copy(bindingLimit = null) else value
        measuredHeight.intValue = value.height
    }

    fun claim(height: Int): ScaffoldEditorClaim = ScaffoldEditorClaim(this, height, claimGeneration)

    // A previously captured claim may still be waiting for the focus callbacks to settle.
    fun invalidateClaims() {
        claimGeneration++
    }

    fun isCurrent(claim: ScaffoldEditorClaim): Boolean = claim.generation == claimGeneration
}

// What a field needs to tell its pane about itself: the part of the scaffold it's in, the view the pane is in, the
// pane's height, and whether the scaffold scrolls the pane.
internal data class ScaffoldPaneEditing(
    val focus: ScaffoldFocus,
    val area: ScaffoldArea,
    val view: View,
    val size: ScaffoldPaneSize,
    val isScrolled: Boolean,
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

    @Suppress("AvoidVarsExceptWithDelegate")
    private var entryClaim: ScaffoldEditorClaim? = null

    private val target = delegate(
        FocusTargetModifierNode(focusability = Focusability.Never) { _, current ->
            reportFocus(current.hasFocus)
        },
    )

    override fun applyFocusProperties(focusProperties: FocusProperties) {
        focusProperties.onEnter = {
            entryClaim = element.focus.claimOnEntry(element.area)
            reconcileAfterTransfer()
        }
        focusProperties.onExit = { reconcileAfterTransfer() }
    }

    fun update(new: ScaffoldFocusElement) {
        element.focus.leave(element.area)
        element = new
        entryClaim = null
        reportFocus(target.focusState.hasFocus)
    }

    private fun reconcileAfterTransfer() {
        coroutineScope.launch {
            yield()
            if (isAttached) reportFocus(target.focusState.hasFocus)
        }
    }

    private fun reportFocus(hasFocus: Boolean) {
        val claim = entryClaim
        entryClaim = null
        if (hasFocus) element.focus.enter(element.area, claim) else element.focus.leave(element.area)
    }

    override fun onDetach() {
        entryClaim = null
        element.focus.leave(element.area)
    }
}

// Report the decorated field's height. A pane the scaffold scrolls gives it unbounded content space.
// For other panes, the measurement around the caller's modifiers tells us whether the pane could have set its height.
internal fun Modifier.scaffoldEditorHeight(field: ScaffoldEditor, caller: ScaffoldCallerConstraints? = null): Modifier =
    this then ScaffoldEditorHeightElement(field = field, caller = caller)

private data class ScaffoldEditorHeightElement(val field: ScaffoldEditor, val caller: ScaffoldCallerConstraints?) :
    ModifierNodeElement<ScaffoldEditorHeightNode>() {
    override fun create(): ScaffoldEditorHeightNode = ScaffoldEditorHeightNode(this)

    override fun update(node: ScaffoldEditorHeightNode) {
        node.update(this)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "scaffoldEditorHeight"
    }
}

private class ScaffoldEditorHeightNode(initial: ScaffoldEditorHeightElement) :
    Modifier.Node(),
    ScaffoldMeasureNode {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var element = initial

    fun update(new: ScaffoldEditorHeightElement) {
        if (new.field !== element.field) element.field.updateHeight(height = 0)
        element = new
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val caller = element.caller
        val field = element.field
        val placeable = when {
            isLookingAhead -> measurable.measure(constraints)
            caller != null -> caller.measureField(measurable = measurable, constraints = constraints, field = field)
            else -> measurable.measure(constraints).also { field.updateHeight(height = it.height) }
        }
        return layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
    }

    // A field that leaves has no height to keep room for.
    override fun onDetach() {
        element.field.updateHeight(height = 0)
    }
}

// Intrinsic queries must pass through the probes without recording a measurement or changing the active observation.
private interface ScaffoldMeasureNode : LayoutModifierNode {
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        measurable.minIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        measurable.maxIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        measurable.minIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        measurable.maxIntrinsicHeight(width)
}
