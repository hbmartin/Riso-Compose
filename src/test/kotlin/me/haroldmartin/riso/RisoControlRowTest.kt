package me.haroldmartin.riso

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class RisoControlRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun checkbox() = exercise(Role.Checkbox)

    @Test
    fun switch() = exercise(Role.Switch)

    @Test
    fun radio() = exercise(Role.RadioButton)

    @Test
    fun disclosure() = exercise(Role.Button)

    private fun exercise(role: Role) {
        lateinit var input: InputModeManager
        val enabled = mutableStateOf(true)
        val calls = mutableListOf<Boolean>()
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                val modifier = Modifier.width(280.dp).testTag("row")
                val content: @Composable RowScope.() -> Unit = {
                    Text("Name\nAccount", Modifier.weight(1f))
                    Text("+")
                }
                val change: (Boolean) -> Unit = { calls.add(it) }
                when (role) {
                    Role.Checkbox -> RisoCheckboxRow(false, change, modifier, enabled.value, content)
                    Role.Switch -> RisoSwitchRow(false, change, modifier, enabled.value, content)
                    Role.RadioButton -> RisoRadioRow(false, { change(true) }, modifier, enabled.value, content)
                    Role.Button -> RisoDisclosureRow(false, change, modifier, enabled.value, content)
                    else -> error("Unexpected role")
                }
            }
        }
        val row = composeRule.onNodeWithTag("row")
        row.assertHeightIsAtLeast(48.dp).assertTextEquals("Name\nAccount", "+")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, role))
        when (role) {
            Role.Checkbox, Role.Switch -> row.assertIsOff()
            Role.RadioButton -> row.assertIsNotSelected()
            Role.Button -> row.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
        }
        composeRule.onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodes(isFocusable(), useUnmergedTree = true).assertCountEquals(1)
        listOf(12.dp, 72.dp, 240.dp).forEachIndexed { index, x ->
            row.performTouchInput { click(Offset(x.toPx(), centerY)) }
            composeRule.runOnIdle { assertEquals(List(index + 1) { true }, calls) }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        row.requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        composeRule.runOnIdle { assertEquals(List(4) { true }, calls) }

        composeRule.runOnIdle { enabled.value = false }
        row.assertIsNotEnabled().performTouchInput { click() }
        composeRule.runOnIdle { assertEquals(4, calls.size) }
        // A disabled disclosure offers no expand action to accessibility services either.
        if (role == Role.Button) row.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Expand))
    }

    // A parent sizing a row to its content gets the size measuring gives it: the label keeps the width left
    // after the mark and the gap, instead of wrapping beside a mark reported as wide as the whole row.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun parentIntrinsicSizesMatchMeasuredRows() {
        val short = "Wrap edges"
        val wrapping = "A considerably longer action row label that wraps onto another line"
        var textWidth = 0
        composeRule.setContent {
            RisoTheme {
                textWidth = rememberTextMeasurer().measure(text = short, style = RisoTheme.typography.body).size.width
                Column(modifier = Modifier.width(280.dp)) {
                    RisoCheckboxRow(false, {}, Modifier.testTag("measured")) { Text(short) }
                    RisoActionRow({}, Modifier.testTag("measuredEnd"), markPosition = RisoMarkPosition.End) {
                        Text(wrapping, Modifier.testTag("measuredEndLabel"))
                    }
                    Row(modifier = Modifier.height(IntrinsicSize.Min).testTag("min")) {
                        RisoCheckboxRow(false, {}, Modifier.weight(1f)) { Text(short) }
                    }
                    Row(modifier = Modifier.height(IntrinsicSize.Max).testTag("maxEnd")) {
                        RisoActionRow({}, Modifier.weight(1f), markPosition = RisoMarkPosition.End) {
                            Text(wrapping, Modifier.testTag("maxEndLabel"))
                        }
                    }
                    Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                        RisoCheckboxRow(false, {}, Modifier.testTag("fitted")) {
                            Text(short, Modifier.testTag("fittedLabel"))
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("min").assertHeightIsEqualTo(heightOf("measured"))
        composeRule.onNodeWithTag("maxEnd").assertHeightIsEqualTo(heightOf("measuredEnd"))
        val measuredEndLayout = textLayout("measuredEndLabel")
        val maxEndLayout = textLayout("maxEndLabel")
        assertTrue("expected the end-marked label to wrap", measuredEndLayout.lineCount > 1)
        assertFalse("measured end-marked label overflowed", measuredEndLayout.didOverflowHeight)
        assertEquals(measuredEndLayout.lineCount, maxEndLayout.lineCount)
        assertFalse("intrinsic end-marked label overflowed", maxEndLayout.didOverflowHeight)

        val fitted = with(composeRule.density) {
            textWidth.toDp() + RisoThemeDefaults.borders.ringDepth() * 2 + RisoThemeDefaults.layout.checkboxSize +
                RisoThemeDefaults.spacing.small
        }
        composeRule.onNodeWithTag("fitted").assertWidthIsEqualTo(fitted)
        val fittedLayout = textLayout("fittedLabel")
        assertEquals(1, fittedLayout.lineCount)
        assertFalse("fitted label overflowed", fittedLayout.didOverflowHeight)
    }

    // IntrinsicSize.Min and Max heights match directly measured wrapping rows above the 48dp minimum touch target,
    // including a boundary-calibrated switch width where omitting the preferred gap would change the line count.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun parentIntrinsicHeightsMatchWrappingRowsAboveTouchTarget() {
        val wrapping = "A considerably longer control row label that wraps onto another line"
        val boundaryLabel = "Enable automatic refresh"
        composeRule.setContent {
            RisoTheme {
                val boundaryTextWidth = rememberTextMeasurer()
                    .measure(text = boundaryLabel, style = RisoTheme.typography.body)
                    .size
                    .width
                val switchBoundaryWidth = with(composeRule.density) {
                    boundaryTextWidth.toDp() + RisoTheme.borders.ringDepth() * 2 +
                        RisoTheme.layout.switchWidth + RisoTheme.spacing.small - 4.dp
                }
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Column(modifier = Modifier.width(220.dp)) {
                        listOf("plain" to Modifier, "min" to Modifier.height(IntrinsicSize.Min), "max" to Modifier.height(IntrinsicSize.Max))
                            .forEach { (tag, rowHeight) ->
                                Row(modifier = rowHeight) {
                                    RisoCheckboxRow(false, {}, Modifier.weight(1f).testTag("check_$tag")) {
                                        Text(wrapping, Modifier.testTag("checkLabel_$tag"))
                                    }
                                    val rule = Modifier.width(4.dp).testTag("checkRule_$tag")
                                    Box(modifier = if (tag == "plain") rule else rule.fillMaxHeight())
                                }
                            }
                        listOf("plain" to Modifier, "min" to Modifier.height(IntrinsicSize.Min))
                            .forEach { (tag, rowHeight) ->
                                Row(modifier = rowHeight) {
                                    RisoDisclosureRow(false, {}, Modifier.weight(1f).testTag("disclosure_$tag")) {
                                        Text(wrapping, Modifier.testTag("disclosureLabel_$tag"))
                                    }
                                    val rule = Modifier.width(4.dp).testTag("disclosureRule_$tag")
                                    Box(modifier = if (tag == "plain") rule else rule.fillMaxHeight())
                                }
                            }
                    }
                    Column(modifier = Modifier.width(switchBoundaryWidth)) {
                        RisoSwitchRow(false, {}, Modifier.testTag("switch_plain")) {
                            Text(boundaryLabel, Modifier.testTag("switchLabel_plain"))
                        }
                        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                            RisoSwitchRow(false, {}, Modifier.weight(1f).testTag("switch_min")) {
                                Text(boundaryLabel, Modifier.testTag("switchLabel_min"))
                            }
                        }
                    }
                }
            }
        }

        val checkPlainHeight = heightPxOf("check_plain")
        val minTouchPx = with(composeRule.density) { RisoThemeDefaults.layout.minimumTouchTarget.roundToPx() }
        assertTrue("expected wrapping checkbox row taller than 48dp", checkPlainHeight > minTouchPx)
        listOf("min", "max").forEach { tag ->
            assertEquals("checkbox $tag height", checkPlainHeight, heightPxOf("check_$tag"))
            assertEquals("checkbox $tag rule height", checkPlainHeight, heightPxOf("checkRule_$tag"))
        }
        listOf("plain", "min", "max").forEach { tag ->
            val layout = textLayout("checkLabel_$tag")
            assertTrue("checkbox $tag should wrap", layout.lineCount > 1)
            assertFalse("checkbox $tag overflowed", layout.didOverflowHeight)
        }

        val disclosurePlainHeight = heightPxOf("disclosure_plain")
        assertTrue("expected wrapping disclosure row taller than 48dp", disclosurePlainHeight > minTouchPx)
        assertEquals("disclosure min height", disclosurePlainHeight, heightPxOf("disclosure_min"))
        assertEquals("disclosure min rule height", disclosurePlainHeight, heightPxOf("disclosureRule_min"))
        listOf("plain", "min").forEach { tag ->
            val layout = textLayout("disclosureLabel_$tag")
            assertTrue("disclosure $tag should wrap", layout.lineCount > 1)
            assertFalse("disclosure $tag overflowed", layout.didOverflowHeight)
        }

        val switchPlainHeight = heightPxOf("switch_plain")
        assertTrue("expected boundary switch row taller than 48dp", switchPlainHeight > minTouchPx)
        assertEquals("boundary switch min height", switchPlainHeight, heightPxOf("switch_min"))
        listOf("plain", "min").forEach { tag ->
            val layout = textLayout("switchLabel_$tag")
            assertEquals("boundary switch $tag line count", 2, layout.lineCount)
            assertFalse("boundary switch $tag overflowed", layout.didOverflowHeight)
        }
    }

    // Both IntrinsicSize.Min and IntrinsicSize.Max widths include the ring space, each component's own mark width,
    // the preferred gap and the label's min or max intrinsic width (including multi-child RowScope content).
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun parentMinAndMaxIntrinsicWidthsFitMarksAndContent() {
        val twoWords = "Automatic refresh"
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Column(modifier = Modifier.width(IntrinsicSize.Min)) {
                        RisoCheckboxRow(false, {}, Modifier.testTag("checkMin")) {
                            Text(twoWords, Modifier.testTag("checkMinLabel"))
                        }
                    }
                    Column(modifier = Modifier.width(IntrinsicSize.Min)) {
                        RisoSwitchRow(false, {}, Modifier.testTag("switchMin")) {
                            Text(twoWords, Modifier.testTag("switchMinLabel"))
                        }
                    }
                    Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                        RisoSwitchRow(false, {}, Modifier.testTag("switchMax")) {
                            Text(twoWords, Modifier.testTag("switchMaxLabel"))
                        }
                    }
                    Column(modifier = Modifier.width(IntrinsicSize.Min)) {
                        RisoActionRow({}, Modifier.testTag("multiMin"), markPosition = RisoMarkPosition.End) {
                            Text(twoWords, Modifier.weight(1f).testTag("multiMinLabel"))
                            Text("+", Modifier.testTag("multiMinPlus"))
                        }
                    }
                    Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                        RisoActionRow({}, Modifier.testTag("multiMax"), markPosition = RisoMarkPosition.End) {
                            Text(twoWords, Modifier.weight(1f).testTag("multiMaxLabel"))
                            Text("+")
                        }
                    }
                }
            }
        }

        val ringPx = with(composeRule.density) { RisoThemeDefaults.borders.ringDepth().roundToPx() * 2 }
        val gapPx = with(composeRule.density) { RisoThemeDefaults.spacing.small.roundToPx() }
        val checkboxPx = with(composeRule.density) { RisoThemeDefaults.layout.checkboxSize.roundToPx() }
        val switchPx = with(composeRule.density) { RisoThemeDefaults.layout.switchWidth.roundToPx() }
        val glyphPx = with(composeRule.density) { RisoThemeDefaults.layout.glyphSize.roundToPx() }

        val checkMinLayout = textLayout("checkMinLabel")
        val minWordPx = ceil(checkMinLayout.multiParagraph.intrinsics.minIntrinsicWidth).toInt()
        val maxLinePx = ceil(checkMinLayout.multiParagraph.intrinsics.maxIntrinsicWidth).toInt()
        assertEquals("checkbox min width", ringPx + checkboxPx + gapPx + minWordPx, widthPxOf("checkMin"))
        assertEquals("checkbox min should wrap between words", 2, checkMinLayout.lineCount)
        assertFalse("checkbox min overflowed", checkMinLayout.didOverflowHeight)

        assertEquals("switch min width", ringPx + switchPx + gapPx + minWordPx, widthPxOf("switchMin"))
        assertEquals("switch max width", ringPx + switchPx + gapPx + maxLinePx, widthPxOf("switchMax"))
        assertEquals("switch max stays on one line", 1, textLayout("switchMaxLabel").lineCount)

        val plusLayout = textLayout("multiMinPlus")
        val plusMinPx = ceil(plusLayout.multiParagraph.intrinsics.minIntrinsicWidth).toInt()
        val plusMaxPx = ceil(plusLayout.multiParagraph.intrinsics.maxIntrinsicWidth).toInt()
        assertEquals(
            "multi-child action min width",
            ringPx + glyphPx + gapPx + minWordPx + gapPx + plusMinPx,
            widthPxOf("multiMin"),
        )
        assertEquals(
            "multi-child action max width",
            ringPx + glyphPx + gapPx + maxLinePx + gapPx + plusMaxPx,
            widthPxOf("multiMax"),
        )
        assertFalse("multi-child action min overflowed", textLayout("multiMinLabel").didOverflowHeight)
        assertEquals("multi-child action max stays on one line", 1, textLayout("multiMaxLabel").lineCount)
    }

    // Edge cases for ControlRowMeasurePolicy intrinsics: unbounded width (horizontalScroll), narrow width below the
    // mark width, weighted multi-child RowScope content, a tall mark, infinite-width child saturation, and RTL.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun intrinsicQueriesHandleUnboundedNarrowTallWeightedOverflowAndRtlEdgeCases() {
        val wrapping = "A considerably longer action row label that wraps onto another line"
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        Column(modifier = Modifier.height(IntrinsicSize.Min)) {
                            RisoActionRow({}, markPosition = RisoMarkPosition.End) {
                                Text(wrapping, Modifier.testTag("unboundedMinLabel"))
                            }
                        }
                        Column(modifier = Modifier.height(IntrinsicSize.Max)) {
                            RisoActionRow({}, markPosition = RisoMarkPosition.End) {
                                Text(wrapping, Modifier.testTag("unboundedMaxLabel"))
                            }
                        }
                    }
                    Column(modifier = Modifier.width(16.dp)) {
                        Row(modifier = Modifier.height(IntrinsicSize.Min).testTag("narrowMin")) {
                            RisoSwitchRow(false, {}, Modifier.weight(1f)) { Text("On") }
                        }
                        Row(modifier = Modifier.height(IntrinsicSize.Max).testTag("narrowMax")) {
                            RisoSwitchRow(false, {}, Modifier.weight(1f)) { Text("On") }
                        }
                    }
                    Column(modifier = Modifier.width(220.dp)) {
                        RisoCheckboxRow(false, {}, Modifier.testTag("weightedPlain")) {
                            Text(wrapping, Modifier.weight(1f).testTag("weightedPlainLabel"))
                            Text("12px")
                        }
                        Row(modifier = Modifier.height(IntrinsicSize.Min).testTag("weightedMin")) {
                            RisoCheckboxRow(false, {}, Modifier.weight(1f)) {
                                Text(wrapping, Modifier.weight(1f).testTag("weightedMinLabel"))
                                Text("12px")
                            }
                        }
                        Row(modifier = Modifier.height(IntrinsicSize.Max).testTag("weightedMax")) {
                            RisoCheckboxRow(false, {}, Modifier.weight(1f)) {
                                Text(wrapping, Modifier.weight(1f).testTag("weightedMaxLabel"))
                                Text("12px")
                            }
                        }
                    }
                    RisoTheme(layout = RisoLayoutTokens(switchHeight = 64.dp)) {
                        Column(modifier = Modifier.width(220.dp)) {
                            Row(modifier = Modifier.height(IntrinsicSize.Min).testTag("tallMarkMin")) {
                                RisoSwitchRow(false, {}, Modifier.weight(1f)) { Text("On") }
                            }
                            Row(modifier = Modifier.height(IntrinsicSize.Max).testTag("tallMarkMax")) {
                                RisoSwitchRow(false, {}, Modifier.weight(1f)) { Text("On") }
                            }
                        }
                    }
                    Box(modifier = Modifier.width(200.dp)) {
                        Column(modifier = Modifier.width(IntrinsicSize.Min).testTag("infWidthMin")) {
                            RisoCheckboxRow(false, {}) {
                                Layout(content = {}, measurePolicy = InfiniteWidthMeasurePolicy)
                            }
                        }
                    }
                    Box(modifier = Modifier.width(200.dp)) {
                        Column(modifier = Modifier.width(IntrinsicSize.Max).testTag("infWidthMax")) {
                            RisoCheckboxRow(false, {}) {
                                Layout(content = {}, measurePolicy = InfiniteWidthMeasurePolicy)
                            }
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Column(modifier = Modifier.width(220.dp)) {
                            RisoActionRow({}, Modifier.testTag("rtlPlain"), markPosition = RisoMarkPosition.End) {
                                Text(wrapping, Modifier.testTag("rtlPlainLabel"))
                            }
                            Row(modifier = Modifier.height(IntrinsicSize.Min).testTag("rtlMin")) {
                                RisoActionRow({}, Modifier.weight(1f), markPosition = RisoMarkPosition.End) {
                                    Text(wrapping, Modifier.testTag("rtlMinLabel"))
                                }
                            }
                        }
                    }
                }
            }
        }

        listOf("unboundedMinLabel", "unboundedMaxLabel").forEach { tag ->
            val layout = textLayout(tag)
            assertEquals("$tag should stay on one line at unbounded width", 1, layout.lineCount)
            assertFalse("$tag overflowed", layout.didOverflowHeight)
        }

        composeRule.onNodeWithTag("narrowMin").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("narrowMax").assertHeightIsAtLeast(48.dp)

        val weightedPlainHeight = heightPxOf("weightedPlain")
        assertEquals("weighted min height", weightedPlainHeight, heightPxOf("weightedMin"))
        assertEquals("weighted max height", weightedPlainHeight, heightPxOf("weightedMax"))
        listOf("weightedPlainLabel", "weightedMinLabel", "weightedMaxLabel").forEach { tag ->
            val layout = textLayout(tag)
            assertTrue("$tag should wrap", layout.lineCount > 1)
            assertFalse("$tag overflowed", layout.didOverflowHeight)
        }

        val expectedTallMark = 64.dp + RisoThemeDefaults.borders.ringDepth() * 2
        composeRule.onNodeWithTag("tallMarkMin").assertHeightIsEqualTo(expectedTallMark)
        composeRule.onNodeWithTag("tallMarkMax").assertHeightIsEqualTo(expectedTallMark)

        composeRule.onNodeWithTag("infWidthMin").assertWidthIsEqualTo(200.dp)
        composeRule.onNodeWithTag("infWidthMax").assertWidthIsEqualTo(200.dp)

        assertEquals("RTL min height", heightPxOf("rtlPlain"), heightPxOf("rtlMin"))
        val rtlPlainLayout = textLayout("rtlPlainLabel")
        val rtlMinLayout = textLayout("rtlMinLabel")
        assertTrue("RTL label should wrap", rtlPlainLayout.lineCount > 1)
        assertEquals(rtlPlainLayout.lineCount, rtlMinLayout.lineCount)
        assertFalse("RTL min label overflowed", rtlMinLayout.didOverflowHeight)
    }

    private fun heightOf(tag: String): Dp = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot().height

    private fun heightPxOf(tag: String): Int = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.height

    private fun widthPxOf(tag: String): Int = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width

    private fun textLayout(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue("$tag has no text layout", getLayout(layouts))
            }
        return layouts.single()
    }
}

private object InfiniteWidthMeasurePolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult =
        layout(width = constraints.minWidth, height = constraints.minHeight) {}

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        Constraints.Infinity

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        Constraints.Infinity
}
