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

// Each caller modifier has its own constraints and state reads. A later modifier can take height from width or
// width from height. A read before an exploratory measurement may also be reused when measuring the final field.
@Suppress("AvoidVarsExceptWithDelegate")
internal class ScaffoldCallerConstraints(private val pane: ScaffoldPaneSize) {
    private var caller: CallerMeasure? = null
    private var finalField: FieldMeasure? = null

    fun measure(measurable: Measurable, constraints: Constraints): Placeable {
        val hasCallerHeight = !constraints.hasBoundedHeight
        caller = CallerMeasure(constraints)
        return try {
            val placeable = if (hasCallerHeight) {
                Snapshot.observe(readObserver = { caller?.read = StateRead.Fresh }) {
                    measurable.measure(constraints)
                }
            } else {
                measurable.measure(constraints)
            }
            // Only the last field measurement supplies the caller's placeable. Earlier measurements can use
            // different constraints and should neither publish a claim nor affect the preceding sample.
            finalField?.let { reportHeight(measured = it, hasCallerHeight = hasCallerHeight) }
            placeable
        } finally {
            caller = null
            finalField = null
        }
    }

    fun measureBoundary(measurable: Measurable, constraints: Constraints): Placeable =
        measureInside(measurable = measurable, constraints = constraints, field = null)

    fun measureField(measurable: Measurable, constraints: Constraints, field: ScaffoldEditor): Placeable =
        measureInside(measurable = measurable, constraints = constraints, field = field)

    private fun measureInside(measurable: Measurable, constraints: Constraints, field: ScaffoldEditor?): Placeable {
        val outer = caller
        if (outer == null) {
            val placeable = measurable.measure(constraints)
            field?.updateHeight(height = 0)
            return placeable
        }
        val inner = outer.child(constraints)
        // Reads inside the decorated field belong to the field itself.
        caller = inner.takeIf { field == null }
        return try {
            val own = field?.takeIf { hadOwnHeight(it, limits = constraints) }?.let {
                measurable.measure(constraints.withoutHeightLimits()).takeIf { free ->
                    free.height in constraints.minHeight..constraints.maxHeight
                }
            }
            val placeable = own ?: measurable.measure(constraints)
            if (field != null) {
                finalField = FieldMeasure(
                    field = field,
                    height = placeable.height,
                    input = inner,
                    hasOwnHeight = own != null,
                )
            }
            placeable
        } finally {
            caller = outer
        }
    }

    // A loose limit can come to touch the field once the body reserves exactly the height the field had by itself.
    // That height says nothing about what is in the field now, so the field is then measured without the limit. A
    // height that still fits is the field's own, and that measurement stands: nothing inside the field is held to the
    // limit, so what grows there later reaches this measurement again, which a field cut to its limit never would.
    // A height that no longer fits is measured again with the limit, and the limit holds it. A field that never had a
    // height of its own, or isn't at the limit, is measured once as usual.
    private fun hadOwnHeight(field: ScaffoldEditor, limits: Constraints): Boolean = Snapshot.withoutReadObservation {
        val previous = field.measurement
        val height = previous.height
        val isAtLimit = height > 0 && (limits.minHeight == height || limits.maxHeight == height)
        isAtLimit && !previous.hasHeightToCheck && previous.paneSize?.width == pane.measured.width
    }

    private fun Constraints.withoutHeightLimits(): Constraints = copy(minHeight = 0, maxHeight = Constraints.Infinity)

    private fun reportHeight(measured: FieldMeasure, hasCallerHeight: Boolean) {
        val (field, height, input) = measured
        if (!hasCallerHeight || input.heightSource == HeightSource.LayoutState) {
            field.updateHeight(height = 0)
            return
        }
        val constraints = input.constraints
        val limit = when {
            measured.hasOwnHeight -> null
            height == constraints.minHeight -> constraints.minHeight.takeIf { it > 0 }
            height == constraints.maxHeight -> constraints.maxHeight.takeIf { constraints.hasBoundedHeight }
            else -> null
        }
        val hasWidthBasedHeight = input.hasDependentWidth && !constraints.hasFixedHeight
        val hasPossibleDependency = input.heightSource == HeightSource.Possible || hasWidthBasedHeight
        field.updateMeasurement(
            ScaffoldEditorMeasurement(
                height = height,
                paneSize = pane.measured,
                bindingLimit = limit,
                hasPossibleDependency = hasPossibleDependency,
            ),
        )
    }

    private class CallerMeasure(
        val constraints: Constraints,
        val heightSource: HeightSource = HeightSource.Own,
        val hasDependentWidth: Boolean = false,
    ) {
        var read = StateRead.None

        fun child(next: Constraints): CallerMeasure {
            val hasChangedWidth = next.minWidth != constraints.minWidth || next.maxWidth != constraints.maxWidth
            val hasWidthInput = hasChangedWidth && (read != StateRead.None || heightSource != HeightSource.Own)
            val hasWidth = (next.minWidth > 0 || next.hasBoundedWidth) && (hasDependentWidth || hasWidthInput)
            val source = childHeightSource(next)
            if (read == StateRead.Fresh) read = StateRead.PossiblyReused
            return CallerMeasure(constraints = next, heightSource = source, hasDependentWidth = hasWidth)
        }

        private fun childHeightSource(next: Constraints): HeightSource {
            val hasChangedHeight = next.minHeight != constraints.minHeight || next.maxHeight != constraints.maxHeight
            return when {
                !hasChangedHeight -> heightSource
                next.minHeight == 0 && !next.hasBoundedHeight -> HeightSource.Own
                read == StateRead.Fresh || heightSource == HeightSource.LayoutState -> HeightSource.LayoutState
                read == StateRead.PossiblyReused || hasDependentWidth -> HeightSource.Possible
                else -> heightSource
            }
        }
    }

    private data class FieldMeasure(
        val field: ScaffoldEditor,
        val height: Int,
        val input: CallerMeasure,
        val hasOwnHeight: Boolean,
    )

    private enum class HeightSource { Own, Possible, LayoutState }

    private enum class StateRead { None, Fresh, PossiblyReused }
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
    val hasPossibleDependency: Boolean = false,
) {
    val hasHeightToCheck: Boolean get() = bindingLimit != null || hasPossibleDependency
}

// Includes the whole decorated field. A height known to come from the pane at measure time reports zero.
// The body can check an uncertain height when keeping it would take room from a bar, the padding or a gap.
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
        measurement = value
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
