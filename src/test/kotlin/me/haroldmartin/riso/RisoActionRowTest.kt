package me.haroldmartin.riso

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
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
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class RisoActionRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun startMarkIsAButtonWithNoDisclosureState() = exercise(RisoMarkPosition.Start)

    @Test
    fun endMarkIsAButtonWithNoDisclosureState() = exercise(RisoMarkPosition.End)

    // An action row that announced "collapsed" and offered "expand" would promise inline content it doesn't have.
    private fun exercise(position: RisoMarkPosition) {
        lateinit var input: InputModeManager
        val enabled = mutableStateOf(true)
        val clicks = mutableIntStateOf(0)
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoActionRow(
                    onClick = { clicks.intValue++ },
                    modifier = Modifier.width(280.dp).testTag("row"),
                    enabled = enabled.value,
                    markPosition = position,
                ) {
                    Text("Pattern")
                    Text("Glider")
                }
            }
        }
        val row = composeRule.onNodeWithTag("row")
        row.assertHeightIsAtLeast(48.dp).assertTextEquals("Pattern", "Glider")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Expand))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Collapse))
        composeRule.onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodes(isFocusable(), useUnmergedTree = true).assertCountEquals(1)
        // The mark, the label and the empty space between them all take the click.
        listOf(12.dp, 72.dp, 140.dp, 268.dp).forEachIndexed { index, x ->
            row.performTouchInput { click(Offset(x.toPx(), centerY)) }
            composeRule.runOnIdle { assertEquals(index + 1, clicks.intValue) }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        row.requestFocus().assertIsFocused().performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.Spacebar)
            pressKey(Key.DirectionCenter)
        }
        composeRule.runOnIdle { assertEquals(7, clicks.intValue) }

        composeRule.runOnIdle { enabled.value = false }
        composeRule.waitForIdle()
        row.assertIsNotEnabled().performTouchInput { click() }
        composeRule.onAllNodes(isFocusable(), useUnmergedTree = true).assertCountEquals(0)
        row.performKeyInput { pressKey(Key.Enter) }
        composeRule.runOnIdle { assertEquals(7, clicks.intValue) }
    }

    // With the default tokens the ellipsis is as wide as a checkbox, so labels in a mixed column start together.
    @Test
    fun startMarkLinesUpWithACheckboxRowLabelInLtr() = checkStartAlignment(LayoutDirection.Ltr)

    @Test
    fun startMarkLinesUpWithACheckboxRowLabelInRtl() = checkStartAlignment(LayoutDirection.Rtl)

    private fun checkStartAlignment(direction: LayoutDirection) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme {
                    Column(modifier = Modifier.width(280.dp)) {
                        RisoCheckboxRow(checked = false, onCheckedChange = {}) {
                            Text("Wrap edges", modifier = Modifier.testTag("checkbox"))
                        }
                        RisoActionRow(onClick = {}) { Text("Pattern", modifier = Modifier.testTag("action")) }
                        RisoActionRow(onClick = {}) {
                            Text(
                                "A considerably longer action row label that wraps onto another line",
                                modifier = Modifier.testTag("wrapping"),
                            )
                        }
                    }
                }
            }
        }

        if (direction == LayoutDirection.Ltr) {
            assertEquals(label("checkbox").left, label("action").left, 0.5f)
            assertEquals(label("checkbox").left, label("wrapping").left, 0.5f)
        } else {
            assertEquals(label("checkbox").right, label("action").right, 0.5f)
            assertEquals(label("checkbox").right, label("wrapping").right, 0.5f)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun endMarkSitsAtTheFarEndInLtr() = checkEndMark(LayoutDirection.Ltr)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun endMarkSitsAtTheFarEndInRtl() = checkEndMark(LayoutDirection.Rtl)

    // The content starts where every row's does, the ellipsis pixels sit at the far end even for a short label,
    // and filling or wrapping labels still leave the mark its width and gap.
    private fun checkEndMark(direction: LayoutDirection) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme {
                    Column(modifier = Modifier.width(280.dp)) {
                        RisoActionRow(
                            onClick = {},
                            modifier = Modifier.testTag("short"),
                            markPosition = RisoMarkPosition.End,
                        ) { Text("Pattern", modifier = Modifier.testTag("shortLabel")) }
                        RisoActionRow(
                            onClick = {},
                            modifier = Modifier.testTag("weighted"),
                            markPosition = RisoMarkPosition.End,
                        ) { Text("Pattern", modifier = Modifier.weight(1f).testTag("weightedLabel")) }
                        RisoActionRow(
                            onClick = {},
                            modifier = Modifier.testTag("filling"),
                            markPosition = RisoMarkPosition.End,
                        ) { Text("Pattern", modifier = Modifier.fillMaxWidth().testTag("fillingLabel")) }
                        RisoActionRow(
                            onClick = {},
                            modifier = Modifier.testTag("wrapping"),
                            markPosition = RisoMarkPosition.End,
                        ) {
                            Text(
                                "A considerably longer action row label that wraps onto another line cleanly",
                                modifier = Modifier.testTag("wrappingLabel"),
                            )
                        }
                    }
                }
            }
        }
        val density = composeRule.density
        val depth = with(density) { RisoThemeDefaults.borders.rowInset(spacing = RisoThemeDefaults.spacing).toPx() }
        val glyphWidth = with(density) { RisoThemeDefaults.layout.glyphSize.toPx() }
        val markRoom = with(density) { (RisoThemeDefaults.layout.glyphSize + RisoThemeDefaults.spacing.small).toPx() }
        val isLtr = direction == LayoutDirection.Ltr

        val short = row("short")
        val shortLabel = label("shortLabel")
        val start = if (isLtr) shortLabel.left - short.left else short.right - shortLabel.right
        assertEquals(depth, start, 1f)

        // Verify the ellipsis is actually painted inside the far-end mark box, and the middle whitespace stays blank.
        val shortPixels = composeRule.onNodeWithTag("short").captureToImage().toPixelMap()
        val markStart = if (isLtr) {
            (shortPixels.width - depth - glyphWidth).toInt()
        } else {
            depth.toInt()
        }
        val markEnd = (markStart + glyphWidth.toInt()).coerceAtMost(shortPixels.width)
        val midY = shortPixels.height / 2
        val markInk = (markStart until markEnd).count { x -> shortPixels[x, midY].isDark() }
        assertTrue("expected ellipsis ink at far end ($markStart..$markEnd), found $markInk", markInk > 0)
        val centerRange = (shortPixels.width / 2 - 10)..(shortPixels.width / 2 + 10)
        val middleInk = centerRange.count { x -> shortPixels[x, midY].isDark() }
        assertEquals("expected empty space between short label and far-end mark", 0, middleInk)

        listOf("weighted" to "weightedLabel", "filling" to "fillingLabel").forEach { (rowTag, labelTag) ->
            val r = row(rowTag)
            val l = label(labelTag)
            val end = if (isLtr) r.right - l.right else l.left - r.left
            assertEquals("end clearance for $rowTag", depth + markRoom, end, 1f)
        }

        val wrappingRow = row("wrapping")
        val wrappingLabel = label("wrappingLabel")
        val wrappingEnd = if (isLtr) wrappingRow.right - wrappingLabel.right else wrappingLabel.left - wrappingRow.left
        assertTrue("wrapping label encroached on mark room: $wrappingEnd < ${depth + markRoom}", wrappingEnd >= depth + markRoom - 1f)
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag("wrappingLabel", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout -> assertTrue(getLayout(layouts)) }
        assertTrue("expected wrapping label to take multiple lines", layouts.single().lineCount > 1)
        assertFalse("wrapping label clipped vertically", layouts.single().didOverflowHeight)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun endMarkKeepsLabelVisibleInAnUnboundedRow() {
        var textWidth = 0
        composeRule.setContent {
            RisoTheme {
                textWidth = rememberTextMeasurer().measure(text = "Pattern: Glider", style = RisoTheme.typography.body).size.width
                Column {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        RisoActionRow(
                            onClick = {},
                            modifier = Modifier.testTag("startRow"),
                            markPosition = RisoMarkPosition.Start,
                        ) {
                            Text("Pattern: Glider", modifier = Modifier.testTag("startLabel"))
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        RisoActionRow(
                            onClick = {},
                            modifier = Modifier.testTag("endRow"),
                            markPosition = RisoMarkPosition.End,
                        ) {
                            Text("Pattern: Glider", modifier = Modifier.testTag("endLabel"))
                        }
                    }
                }
            }
        }

        val chrome = with(composeRule.density) {
            (RisoThemeDefaults.borders.rowInset(spacing = RisoThemeDefaults.spacing) * 2 + RisoThemeDefaults.layout.glyphSize + RisoThemeDefaults.spacing.small).toPx()
        }
        assertEquals(row("startRow").width, row("endRow").width, 1f)
        assertEquals(label("startLabel").width, label("endLabel").width, 1f)
        assertTrue("row width ${row("endRow").width} narrower than text + chrome", row("endRow").width >= textWidth + chrome - 1f)
        assertTrue("label width ${label("endLabel").width} collapsed below text width $textWidth", label("endLabel").width >= textWidth - 1f)
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag("endLabel", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout -> assertTrue(getLayout(layouts)) }
        assertEquals(1, layouts.single().lineCount)
        assertFalse(layouts.single().didOverflowHeight)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun ellipsisInheritsInvertedSurfaceContentColorAndDimsWhenDisabled() {
        var disabledLabelColor = Color.Unspecified
        val disabledColor = Color(0xFF708090)
        composeRule.setContent {
            RisoTheme(colors = RisoColors(disabled = disabledColor)) {
                Column {
                    RisoSurface(
                        backgroundColor = Color.Black,
                        contentColor = Color.White,
                        borderWidth = Dp.Unspecified,
                    ) {
                        RisoActionRow(onClick = {}, modifier = Modifier.width(200.dp).testTag("inverted")) {
                            Text("Pattern")
                        }
                    }
                    RisoActionRow(
                        onClick = {},
                        modifier = Modifier.width(200.dp).testTag("disabled"),
                        enabled = false,
                    ) {
                        disabledLabelColor = LocalContentColor.current
                        Text("Calendars")
                    }
                }
            }
        }

        val depth = with(composeRule.density) { RisoThemeDefaults.borders.rowInset(spacing = RisoThemeDefaults.spacing).toPx() }.toInt()
        val glyphWidth = with(composeRule.density) { RisoThemeDefaults.layout.glyphSize.toPx() }.toInt()

        val invertedPixels = composeRule.onNodeWithTag("inverted").captureToImage().toPixelMap()
        val whiteMarkPixels = (depth until depth + glyphWidth).count { x ->
            invertedPixels[x, invertedPixels.height / 2] == Color.White
        }
        assertTrue("expected white ellipsis on inverted black surface, found $whiteMarkPixels", whiteMarkPixels > 0)

        assertEquals(disabledColor, disabledLabelColor)
        val disabledPixels = composeRule.onNodeWithTag("disabled").captureToImage().toPixelMap()
        val disabledMarkPixels = (depth until depth + glyphWidth).count { x ->
            disabledPixels[x, disabledPixels.height / 2] == disabledColor
        }
        assertTrue("expected disabled-colored ellipsis, found $disabledMarkPixels", disabledMarkPixels > 0)
    }

    @Test
    fun togglingMarkPositionFlipsLayoutAndPreservesState() {
        val position = mutableStateOf(RisoMarkPosition.Start)
        val clicks = mutableIntStateOf(0)
        var markInitCount = 0
        var contentInitCount = 0
        var markToken = 0
        var contentToken = 0
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(280.dp)) {
                    RisoActionRow(
                        onClick = { clicks.intValue++ },
                        modifier = Modifier.testTag("action"),
                        markPosition = position.value,
                    ) {
                        Text("Pattern", modifier = Modifier.testTag("actionLabel"))
                    }
                    ControlRow(
                        role = Role.Button,
                        onClick = {},
                        state = {},
                        mark = {
                            markToken = remember { ++markInitCount }
                            Box(modifier = Modifier.size(24.dp))
                        },
                        markPosition = position.value,
                    ) {
                        contentToken = remember { ++contentInitCount }
                        Text("Stateful")
                    }
                }
            }
        }

        val startLeft = label("actionLabel").left
        composeRule.runOnIdle { position.value = RisoMarkPosition.End }
        composeRule.waitForIdle()
        val endLeft = label("actionLabel").left
        assertTrue("expected end-marked label ($endLeft) to move left of start-marked label ($startLeft)", endLeft < startLeft)
        composeRule.onNodeWithTag("action").performTouchInput { click() }
        composeRule.runOnIdle { assertEquals(1, clicks.intValue) }

        composeRule.runOnIdle { position.value = RisoMarkPosition.Start }
        composeRule.waitForIdle()
        assertEquals(startLeft, label("actionLabel").left, 0.5f)
        assertEquals(1, markInitCount)
        assertEquals(1, contentInitCount)
        assertEquals(1, markToken)
        assertEquals(1, contentToken)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun tightHeightEndMarkShrinksGapYieldsPaddingAndAvoidsIntrinsicQueries() {
        val singleLine = "Open settings"
        val twoLine = "Open pattern settings dialog"
        composeRule.setContent {
            RisoTheme {
                val style = RisoTheme.typography.body
                Column {
                    CompositionLocalProvider(
                        LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f),
                    ) {
                        val natural = rememberTextMeasurer().measure(text = singleLine, style = style)
                        val width = with(LocalDensity.current) { natural.size.width.toDp() + 2.dp }
                        val total = width + RisoTheme.layout.glyphSize + RisoTheme.spacing.small
                        RisoActionRow(
                            onClick = {},
                            modifier = Modifier.width(total).height(48.dp),
                            markPosition = RisoMarkPosition.End,
                        ) {
                            Text(text = singleLine, style = style)
                        }
                        RisoActionRow(
                            onClick = {},
                            modifier = Modifier.width(total).height(48.dp),
                            markPosition = RisoMarkPosition.End,
                        ) {
                            Layout(content = {}, measurePolicy = NoIntrinsicMeasurePolicy)
                        }
                    }
                    // At 1x font scale two body lines are 48dp; 8dp vertical padding must yield so the second line fits.
                    RisoActionRow(
                        onClick = {},
                        modifier = Modifier.width(180.dp).height(48.dp),
                        markPosition = RisoMarkPosition.End,
                    ) {
                        Text(text = twoLine, style = style)
                    }
                }
            }
        }

        val singleLayouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(singleLine, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue(getLayout(singleLayouts))
            }
        assertEquals("unnecessary wrap at tight height", 1, singleLayouts.single().lineCount)
        assertFalse("single-line label clipped", singleLayouts.single().didOverflowHeight)

        val twoLineLayouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(twoLine, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue(getLayout(twoLineLayouts))
            }
        assertEquals("expected two-line wrap", 2, twoLineLayouts.single().lineCount)
        assertFalse("vertical padding should yield before clipping text", twoLineLayouts.single().didOverflowHeight)
    }

    private fun row(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun label(tag: String): Rect =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun Color.isDark(): Boolean = alpha > 0.5f && red + green + blue < 1.5f
}

private object NoIntrinsicMeasurePolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult =
        layout(width = 40.coerceAtMost(constraints.maxWidth), height = 20.coerceAtMost(constraints.maxHeight)) {}

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        error("minIntrinsicWidth must not be queried")

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        error("maxIntrinsicWidth must not be queried")

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        error("minIntrinsicHeight must not be queried")

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        error("maxIntrinsicHeight must not be queried")
}
