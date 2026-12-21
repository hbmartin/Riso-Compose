package me.haroldmartin.riso

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

// Rows and links near the sizes Compose can represent: 262,142 px in Constraints, which IntrinsicSize modifiers build
// from an intrinsic query, and 2^24 - 1 px in an ordinary layout.
@RunWith(AndroidJUnit4::class)
class RisoIntrinsicLimitsTest {
    @get:Rule
    val composeRule = createComposeRule()

    // The parent adds padding, spacing and siblings to the row's own answer, and the sum must still fit in Constraints.
    @Test
    fun infiniteIntrinsicWidthLeavesRoomForPaddingAndSiblings() {
        val sizes = listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        composeRule.setContent {
            RisoTheme {
                Column {
                    sizes.forEach { (tag, size) ->
                        Box(modifier = Modifier.width(200.dp)) {
                            Column(modifier = Modifier.width(size).testTag("padded_$tag")) {
                                RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) { InfiniteIntrinsics() }
                            }
                        }
                        Box(modifier = Modifier.width(200.dp)) {
                            Row(modifier = Modifier.width(size).testTag("siblings_$tag")) {
                                RisoCheckboxRow(false, {}, Modifier.weight(1f)) { InfiniteIntrinsics() }
                                RisoSwitchRow(false, {}, Modifier.weight(1f)) { InfiniteIntrinsics() }
                                Text("x")
                            }
                        }
                    }
                }
            }
        }

        sizes.forEach { (tag, _) ->
            composeRule.onNodeWithTag("padded_$tag").assertWidthIsEqualTo(200.dp)
            composeRule.onNodeWithTag("siblings_$tag").assertWidthIsEqualTo(200.dp)
        }
    }

    @Test
    fun infiniteIntrinsicHeightLeavesRoomForPaddingAndSiblings() {
        val sizes = listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(200.dp)) {
                    sizes.forEach { (tag, size) ->
                        Box(modifier = Modifier.height(100.dp)) {
                            Column(modifier = Modifier.height(size).testTag("column_$tag")) {
                                RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) { InfiniteIntrinsics() }
                                Text("x")
                            }
                        }
                    }
                }
            }
        }

        sizes.forEach { (tag, _) -> composeRule.onNodeWithTag("column_$tag").assertHeightIsEqualTo(100.dp) }
    }

    // Only sizes Constraints can't hold are replaced. Wide content that fits keeps the width it asked for.
    @Test
    fun representableIntrinsicWidthIsNotCapped() {
        composeRule.setContent {
            RisoTheme {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Column(modifier = Modifier.width(IntrinsicSize.Max).testTag("parent")) {
                        RisoCheckboxRow(false, {}) { FixedPixels(width = WIDE, height = 10, tag = "content") }
                    }
                }
            }
        }

        assertEquals(WIDE + rowInsetsPx(), node("parent").size.width)
        assertEquals(WIDE, node("content").size.width)
    }

    // Measuring isn't limited to what Constraints can hold. A row that reported less than its content would center it
    // at a negative offset, where no scroll position reaches its start.
    @Test
    fun contentBeyondConstraintsLimitKeepsItsStartReachable() {
        composeRule.setContent {
            RisoTheme {
                Column {
                    Row(modifier = Modifier.height(100.dp).horizontalScroll(rememberScrollState())) {
                        RisoCheckboxRow(false, {}, Modifier.testTag("wideRow")) {
                            FixedPixels(width = BEYOND_CONSTRAINTS, height = 10, tag = "wide")
                        }
                    }
                    Column(modifier = Modifier.height(100.dp).verticalScroll(rememberScrollState())) {
                        RisoCheckboxRow(false, {}, Modifier.testTag("tallRow")) {
                            FixedPixels(width = 10, height = BEYOND_CONSTRAINTS, tag = "tall")
                        }
                    }
                }
            }
        }

        val ring = px(RisoThemeDefaults.borders.ringDepth())
        val wideRow = node("wideRow")
        assertEquals(BEYOND_CONSTRAINTS + rowInsetsPx(), wideRow.size.width)
        val start = (node("wide").positionInRoot.x - wideRow.positionInRoot.x).roundToInt()
        assertEquals("content starts after the ring, the checkbox and the gap", rowInsetsPx() - ring, start)

        val tallRow = node("tallRow")
        assertEquals(BEYOND_CONSTRAINTS + ring * 2, tallRow.size.height)
        val top = (node("tall").positionInRoot.y - tallRow.positionInRoot.y).roundToInt()
        assertEquals("content starts below the ring", ring, top)
    }

    // A parent sizing a link by its intrinsics gives it the size it takes on its own, with the ring space included.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun linkIntrinsicsMatchItsMeasuredSize() {
        val text = "A considerably longer link that wraps onto several lines"
        composeRule.setContent {
            RisoTheme {
                Column {
                    Row { RisoLink("Privacy policy", {}, Modifier.testTag("natural")) }
                    Row(modifier = Modifier.width(IntrinsicSize.Max)) {
                        RisoLink("Privacy policy", {}, Modifier.testTag("maxWidth"))
                    }
                    Column(modifier = Modifier.width(120.dp)) {
                        RisoLink(text, {}, Modifier.testTag("wrapped"))
                        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                            RisoLink(text, {}, Modifier.testTag("minHeight"))
                        }
                        Row(modifier = Modifier.height(IntrinsicSize.Max)) {
                            RisoLink(text, {}, Modifier.testTag("maxHeight"))
                        }
                    }
                }
            }
        }

        assertEquals(node("natural").size, node("maxWidth").size)
        val wrapped = node("wrapped").size
        assertTrue("expected the link to wrap", wrapped.height > px(RisoThemeDefaults.layout.minimumTouchTarget))
        assertEquals(wrapped, node("minHeight").size)
        assertEquals(wrapped, node("maxHeight").size)
    }

    private fun node(tag: String): SemanticsNode =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

    private fun px(size: Dp): Int = with(composeRule.density) { size.roundToPx() }

    // Everything a checkbox row adds to the width of its content.
    private fun rowInsetsPx(): Int = px(RisoThemeDefaults.borders.ringDepth()) * 2 +
        px(RisoThemeDefaults.layout.checkboxSize) + px(RisoThemeDefaults.spacing.small)
}

private const val WIDE = 100_000
private const val BEYOND_CONSTRAINTS = 300_000

@Composable
private fun InfiniteIntrinsics() {
    Layout(content = {}, measurePolicy = InfiniteIntrinsicsMeasurePolicy)
}

// Reports the same size to intrinsic queries and to measuring, whatever the constraints.
@Composable
private fun FixedPixels(width: Int, height: Int, tag: String) {
    Layout(content = {}, modifier = Modifier.testTag(tag)) { _, _ -> layout(width = width, height = height) {} }
}

private object InfiniteIntrinsicsMeasurePolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult =
        layout(width = constraints.constrainWidth(width = 10), height = constraints.constrainHeight(height = 10)) {}

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        Constraints.Infinity

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        Constraints.Infinity

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        Constraints.Infinity

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        Constraints.Infinity
}
