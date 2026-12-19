package me.haroldmartin.riso

import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

// A caller's label that can't report its size in advance.
internal class NoIntrinsicSize : MeasurePolicy {
    var queries = 0
        private set

    private fun unexpectedQuery(): Nothing {
        queries++
        error("Unexpected intrinsic query")
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val placeables = measurables.map { measurable -> measurable.measure(constraints) }
        return layout(
            width = placeables.maxOfOrNull { placeable -> placeable.width } ?: 0,
            height = placeables.maxOfOrNull { placeable -> placeable.height } ?: 0,
        ) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        unexpectedQuery()

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        unexpectedQuery()

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        unexpectedQuery()

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        unexpectedQuery()
}

@RunWith(AndroidJUnit4::class)
class RisoComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun buttonHasMinimumTargetAndDisabledState() {
        composeRule.setContent {
            RisoTheme {
                RisoButton(onClick = {}, enabled = false) { Text("Disabled") }
            }
        }

        composeRule.onNodeWithText("Disabled")
            .assertIsNotEnabled()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun switchRowChangesImmediately() {
        composeRule.setContent {
            val checked = remember { mutableStateOf(false) }
            RisoTheme {
                RisoSwitchRow(checked = checked.value, onCheckedChange = { checked.value = it }) {
                    Text("Calendar")
                }
            }
        }

        composeRule.onNodeWithText("Calendar").performClick().assertIsOn()
    }

    @Test
    fun stepperHonorsBounds() {
        val value = mutableIntStateOf(0)
        composeRule.setContent {
            RisoTheme {
                RisoStepper(value = value.intValue, onValueChange = { value.intValue = it }, valueRange = 0..1)
            }
        }

        composeRule.onNodeWithContentDescription("Decrease").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Increase").performClick()
        composeRule.runOnIdle { assertEquals(1, value.intValue) }
        composeRule.onNodeWithContentDescription("Increase").assertIsNotEnabled()
    }

    @Test
    fun colorChooserExposesNamedSelectedChoices() {
        composeRule.setContent {
            val selection = remember { mutableStateOf<RisoColorChoice>(RisoColorChoice.Random) }
            RisoTheme {
                RisoColorChooser(
                    selection = selection.value,
                    onSelectionChange = { selection.value = it },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Random").assertIsSelected()
        composeRule.onNodeWithContentDescription("Red").performClick().assertIsSelected()
    }

    @Test
    fun forcedPaneModesRenderExpectedSlots() {
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(900.dp, 600.dp)) {
                    RisoAdaptivePaneLayout(
                        layoutMode = RisoLayoutMode.TwoPane,
                        primaryPane = { Text("Primary") },
                        secondaryPane = { Text("Secondary") },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Primary").assertIsDisplayed()
        composeRule.onNodeWithText("Secondary").assertIsDisplayed()
    }

    @Test
    fun adaptivePaneRetainsStateWhenPaneLambdasChange() {
        val primaryVersion = mutableIntStateOf(0)
        val secondaryVersion = mutableIntStateOf(0)
        composeRule.setContent {
            RisoTheme {
                val currentPrimaryVersion = primaryVersion.intValue
                val currentSecondaryVersion = secondaryVersion.intValue
                RisoAdaptivePaneLayout(
                    layoutMode = RisoLayoutMode.TwoPane,
                    primaryPane = {
                        val clicks = remember { mutableIntStateOf(0) }
                        RisoButton(onClick = { clicks.intValue++ }) {
                            Text("Primary ${clicks.intValue} v$currentPrimaryVersion")
                        }
                    },
                    secondaryPane = {
                        val clicks = remember { mutableIntStateOf(0) }
                        RisoButton(onClick = { clicks.intValue++ }) {
                            Text("Secondary ${clicks.intValue} v$currentSecondaryVersion")
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Primary 0 v0").performClick()
        composeRule.onNodeWithText("Secondary 0 v0").performClick()
        composeRule.runOnIdle {
            primaryVersion.intValue++
            secondaryVersion.intValue++
        }

        composeRule.onNodeWithText("Primary 1 v1").assertIsDisplayed()
        composeRule.onNodeWithText("Secondary 1 v1").assertIsDisplayed()
    }

    @Test
    fun pickerDialogKeepsActionsOnScreen() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = { Box(modifier = Modifier.heightIn(max = 360.dp)) },
                    confirmButton = { RisoButton(onClick = {}) { Text("Done") } },
                    dismissButton = { RisoButton(onClick = {}) { Text("Cancel") } },
                )
            }
        }

        composeRule.onNodeWithText("Done").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
    }

    // A row's label is the caller's, so a row in a tight size never asks it its size in advance.
    @Test
    fun tightRowLeavesItsLabelsSizeAlone() {
        val policy = NoIntrinsicSize()
        composeRule.setContent {
            RisoTheme {
                RisoCheckboxRow(
                    checked = false,
                    onCheckedChange = {},
                    modifier = Modifier.size(width = 180.dp, height = 48.dp),
                ) {
                    Layout(
                        content = { Text("Notify me") },
                        measurePolicy = policy,
                    )
                }
            }
        }

        composeRule.runOnIdle { assertEquals(0, policy.queries) }
        // The row merges its label into its own node, so the label is found in the unmerged tree.
        composeRule.onNodeWithText("Notify me", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Notify me").assertIsDisplayed().assertIsOff()
    }

    // A row in a tight size gives its label the room it needs first, so two lines of body text fit a 48dp row.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun tightRowsFitTwoLinesOfLabel() {
        val tight = Modifier.size(width = 180.dp, height = 48.dp)
        composeRule.setContent {
            RisoTheme {
                Column {
                    RisoCheckboxRow(checked = false, onCheckedChange = {}, modifier = tight) {
                        TwoLineLabel("checkbox")
                    }
                    RisoSwitchRow(checked = false, onCheckedChange = {}, modifier = tight) { TwoLineLabel("switch") }
                    RisoRadioRow(selected = false, onClick = {}, modifier = tight) { TwoLineLabel("radio") }
                }
            }
        }

        listOf("checkbox", "switch", "radio").forEach { row ->
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithTag(row, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                    assertTrue("$row label has no layout", getLayout(layouts))
                }
            assertEquals("$row label's lines", 2, layouts.single().lineCount)
            assertFalse("$row label overflows its height", layouts.single().didOverflowHeight)
        }
    }

    @Test
    fun unconstrainedRowAddsTheRingAroundTallContent() {
        composeRule.setContent {
            RisoTheme {
                RisoCheckboxRow(false, {}, Modifier.width(180.dp).testTag("row")) {
                    Box(Modifier.height(48.dp))
                }
            }
        }
        composeRule.onNodeWithTag("row").assertHeightIsEqualTo(54.dp)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun largeWeightedTextCanGrowWithTheRow() {
        composeRule.setContent {
            val large = Density(LocalDensity.current.density, fontScale = 2f)
            CompositionLocalProvider(LocalDensity provides large) {
                RisoTheme {
                    RisoSwitchRow(false, {}, Modifier.width(240.dp).testTag("row")) {
                        Text("Name\nAccount", Modifier.weight(1f).testTag("label"))
                    }
                }
            }
        }
        val label = composeRule.onNodeWithTag("label", useUnmergedTree = true).fetchSemanticsNode()
        val row = composeRule.onNodeWithTag("row").fetchSemanticsNode()
        assertTrue(label.size.height > with(composeRule.density) { 48.dp.roundToPx() })
        assertEquals(label.size.height + with(composeRule.density) { 3.dp.roundToPx() * 2 }, row.size.height)
    }

    @Test
    fun rowPropagatesLayoutFailures() {
        val failure = assertThrows(IllegalStateException::class.java) {
            composeRule.setContent {
                RisoTheme {
                    RisoCheckboxRow(false, {}) {
                        Layout(content = {}) { _, _ -> error("real measurement") }
                    }
                }
            }
        }
        assertEquals("real measurement", failure.message)
    }

    @Composable
    private fun TwoLineLabel(tag: String) {
        Text("Email me\nweekly", modifier = Modifier.testTag(tag))
    }

    // A bounded row passes a bounded width even on the first measure of an Android view.
    @Test
    fun tightRowMeasuresAViewThatCantReportItsSize() {
        val widthModes = mutableListOf<Int>()
        lateinit var view: View
        composeRule.setContent {
            RisoTheme {
                RisoCheckboxRow(
                    checked = false,
                    onCheckedChange = {},
                    modifier = Modifier.size(width = 180.dp, height = 48.dp),
                ) {
                    AndroidView(
                        factory = { context -> boundedWidthView(context, widthModes).also { view = it } },
                        modifier = Modifier.testTag("view"),
                    )
                }
            }
        }

        composeRule.onNodeWithTag("view", useUnmergedTree = true).assertIsDisplayed()
        composeRule.runOnIdle {
            assertFalse("row probed the view with an unspecified width", View.MeasureSpec.UNSPECIFIED in widthModes)
            assertNotEquals("the view's last width mode", View.MeasureSpec.UNSPECIFIED, widthModes.last())
            assertTrue("the view is ${view.width}px wide", view.width > 0)
        }
    }

    // A view that needs a bounded width, as some custom views do, and records each width mode it's measured with.
    private fun boundedWidthView(context: Context, widthModes: MutableList<Int>): View = object : View(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val mode = MeasureSpec.getMode(widthMeasureSpec)
            widthModes += mode
            if (mode == MeasureSpec.UNSPECIFIED) throw UnsupportedOperationException("needs a bounded width")
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), getDefaultSize(0, heightMeasureSpec))
        }
    }

    @Test
    fun stepperClampsWithoutOverflowing() {
        val value = mutableIntStateOf(Int.MAX_VALUE - 1)
        composeRule.setContent {
            RisoTheme {
                RisoStepper(
                    value = value.intValue,
                    onValueChange = { value.intValue = it },
                    valueRange = 0..Int.MAX_VALUE,
                    step = 2,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Increase").performClick()
        composeRule.runOnIdle { assertEquals(Int.MAX_VALUE, value.intValue) }
    }

    @Test
    fun colorChooserGroupsItsChoices() {
        composeRule.setContent {
            RisoTheme {
                RisoColorChooser(selection = null, onSelectionChange = {})
            }
        }

        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).assertExists()
    }

    @Test
    fun selectingRandomKeepsItsLabelAndSize() {
        composeRule.setContent {
            val selection = remember { mutableStateOf<RisoColorChoice?>(null) }
            RisoTheme {
                RisoColorChooser(
                    selection = selection.value,
                    onSelectionChange = { selection.value = it },
                    modifier = Modifier.width(300.dp),
                )
            }
        }
        val before = composeRule.onNodeWithContentDescription("Random").getBoundsInRoot()

        composeRule.onNodeWithContentDescription("Random").performClick().assertIsSelected()

        assertEquals(before, composeRule.onNodeWithContentDescription("Random").getBoundsInRoot())
        composeRule.onNodeWithText("Random", useUnmergedTree = true).assertIsDisplayed()
    }

    // Text measurement needs native graphics; legacy graphics measures every label a few pixels wide.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun randomSwatchGrowsToFitLargeText() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density = density.density, fontScale = 2f)) {
                RisoTheme {
                    // Inside a scrolling container the chooser takes every row's height instead of scrolling itself.
                    Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        RisoColorChooser(
                            selection = RisoColorChoice.Random,
                            onSelectionChange = {},
                            modifier = Modifier.width(100.dp),
                        )
                    }
                }
            }
        }

        val swatch = composeRule.onNodeWithContentDescription("Random").fetchSemanticsNode()
        val label = composeRule.onNodeWithText("Random", useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        val getLayout = label.config[SemanticsActions.GetTextLayoutResult].action
        assertTrue("label has no layout", getLayout?.invoke(layouts) == true)
        val labelLayout = layouts.single()
        assertFalse("label clipped vertically", labelLayout.didOverflowHeight)
        val touchTarget = with(composeRule.density) { 48.dp.roundToPx() }
        assertTrue("swatch shorter than its touch target", swatch.size.height >= touchTarget)
        val swatchBounds = Rect(offset = swatch.positionInRoot, size = swatch.size.toSize())
        val labelBounds = Rect(offset = label.positionInRoot, size = label.size.toSize())
        assertTrue("$labelBounds spills out of $swatchBounds", swatchBounds.intersect(labelBounds) == labelBounds)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun boundedChooserKeepsEveryChoiceReachableWithLargeText() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density = density.density, fontScale = 2f)) {
                RisoTheme {
                    RisoColorChooser(
                        selection = null,
                        onSelectionChange = {},
                        modifier = Modifier.size(width = 112.dp, height = 330.dp),
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Random")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun disclosureRowExposesExpandedStateAndActions() {
        val expanded = mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoExpandableSection(
                    expanded = expanded.value,
                    onExpandedChange = { expanded.value = it },
                    title = { Text("Advanced") },
                ) {
                    Text("Details")
                }
            }
        }

        composeRule.onNodeWithText("Advanced")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Collapse))
            .performSemanticsAction(SemanticsActions.Expand)

        composeRule.runOnIdle { assertTrue(expanded.value) }
        composeRule.onNodeWithText("Details").assertIsDisplayed()
        composeRule.onNodeWithText("Advanced")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Expand))
            .performSemanticsAction(SemanticsActions.Collapse)
        composeRule.runOnIdle { assertFalse(expanded.value) }
    }
}
