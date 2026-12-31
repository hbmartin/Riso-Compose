package me.haroldmartin.riso

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

// Robolectric's own text is one pixel wide for each letter, so nothing would ever wrap: these tests measure real text.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoValueRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val long = "A setting whose name is long enough to need the row to itself"

    private fun text(text: String): DpRect =
        composeRule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun row(): DpRect = composeRule.onNodeWithTag("row").getUnclippedBoundsInRoot()

    private fun setRow(
        label: String = "Week starts on",
        value: String = "Monday",
        width: Dp = 320.dp,
        direction: LayoutDirection = LayoutDirection.Ltr,
        markPosition: RisoMarkPosition = RisoMarkPosition.Start,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme {
                    Column(modifier = Modifier.width(width)) {
                        RisoValueRow(
                            label = label,
                            value = value,
                            onClick = {},
                            modifier = Modifier.testTag("row"),
                            markPosition = markPosition,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun theRowIsOneButtonThatSaysTheNameAndTheValue() {
        var clicks by mutableStateOf(0)
        var enabled by mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                RisoValueRow(
                    label = "Week starts on",
                    value = "Monday",
                    onClick = { clicks++ },
                    modifier = Modifier.testTag("row"),
                    enabled = enabled,
                )
            }
        }
        val row = composeRule.onNodeWithTag("row")

        row.assertTextEquals("Week starts on", "Monday").performClick()

        composeRule.runOnIdle { assertEquals(1, clicks) }
        assertEquals(Role.Button, row.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        enabled = false
        row.assertIsNotEnabled().performClick()
        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun theValueStandsAtTheFarEndOnTheNamesLine() {
        setRow()
        val name = text("Week starts on")
        val value = text("Monday")

        assertTrue("$name and $value overlap", name.right < value.left)
        assertEquals(row().right - inset, value.right)
        // The smaller text sits on the larger one's baseline, so it is neither above it nor below it.
        assertTrue("$value isn't within $name", value.top >= name.top && value.bottom <= name.bottom)
        assertEquals(RisoThemeDefaults.layout.minimumTouchTarget, row().height)
    }

    @Test
    fun theValueStandsAtTheStartOfTheLineFromRightToLeft() {
        setRow(direction = LayoutDirection.Rtl)
        val name = text("Week starts on")
        val value = text("Monday")

        assertEquals(row().left + inset, value.left)
        assertTrue("$value isn't before $name", value.right < name.left)
    }

    @Test
    fun theValueStandsBeforeAnEllipsisAtTheFarEnd() {
        setRow(markPosition = RisoMarkPosition.End)
        val name = text("Week starts on")
        val value = text("Monday")
        val markRoom = RisoThemeDefaults.layout.glyphSize + RisoThemeDefaults.spacing.small

        assertEquals(row().left + inset, name.left)
        assertEquals(row().right - inset - markRoom, value.right)
    }

    @Test
    fun aValueThatDoesNotFitGoesBelowTheNameAndBothWrap() {
        setRow(label = long, value = "A value that is every bit as long as the name it belongs to")
        val name = text(long)
        val value = text("A value that is every bit as long as the name it belongs to")

        assertEquals(name.left, value.left)
        assertEquals(name.bottom, value.top)
        assertTrue("the name didn't wrap: $name", name.height > value.height / 2 && name.right <= row().right)
        assertTrue("the value is cut: $value", value.right <= row().right && value.bottom <= row().bottom)
    }

    @Test
    fun theNameAndTheValueNeedTheGapBetweenThemToShareALine() {
        var width by mutableStateOf(400.dp)
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.width(width)) {
                    RisoValueRow(
                        label = "Week starts on",
                        value = "Monday",
                        onClick = {},
                        modifier = Modifier.testTag("row"),
                    )
                }
            }
        }
        // The width the two need on one line: their own, the gap, and what the row keeps around them.
        val needed = text("Week starts on").width + RisoThemeDefaults.spacing.medium + text("Monday").width
        val around = text("Week starts on").left - row().left + (row().right - text("Monday").right)

        width = needed + around
        composeRule.waitForIdle()

        assertEquals(text("Week starts on").right + RisoThemeDefaults.spacing.medium, text("Monday").left)
        assertTrue("one line", text("Monday").top < text("Week starts on").bottom)

        width -= 1.dp
        composeRule.waitForIdle()

        assertEquals(text("Week starts on").bottom, text("Monday").top)
        assertEquals(text("Week starts on").left, text("Monday").left)
    }

    @Test
    fun aParentThatAsksForTheRowsHeightGetsTheHeightItTakes() {
        var label by mutableStateOf("Week starts on")
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(320.dp)) {
                    Box(modifier = Modifier.height(IntrinsicSize.Min).testTag("asked")) {
                        RisoValueRow(label = label, value = "Monday", onClick = {})
                    }
                    RisoValueRow(label = label, value = "Monday", onClick = {}, modifier = Modifier.testTag("row"))
                }
            }
        }
        val asked = composeRule.onNodeWithTag("asked")

        assertEquals(row().height, asked.getUnclippedBoundsInRoot().height)
        label = long
        composeRule.waitForIdle()

        assertTrue("the row didn't grow", row().height > RisoThemeDefaults.layout.minimumTouchTarget)
        assertEquals(row().height, asked.getUnclippedBoundsInRoot().height)
    }

    @Test
    fun withoutAWidthToFillTheValueFollowsTheNameAfterTheGap() {
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    RisoValueRow(label = "Week starts on", value = "Monday", onClick = {})
                }
            }
        }

        assertEquals(text("Week starts on").right + RisoThemeDefaults.spacing.medium, text("Monday").left)
    }

    @Test
    fun aSectionHeadingIsAHeadingThatStartsWhereARowsTextStarts() {
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(320.dp)) {
                    RisoSectionHeading(text = "Calendar", modifier = Modifier.testTag("heading"))
                    RisoListItem(title = { Text("Holidays", modifier = Modifier.testTag("title")) }, onClick = {})
                }
            }
        }
        val heading = composeRule.onNodeWithTag("heading")

        heading.assertTextEquals("Calendar").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        // The heading's own bounds reach the column's edge, and its text starts inside them where a row's does.
        val title = composeRule.onNodeWithTag("title", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(0.dp, heading.getUnclippedBoundsInRoot().left)
        assertEquals(inset, title.left)
    }

    // A selected item's outline is on the row's edge and its focus ring just inside that, so every row keeps what
    // comes first in it clear of both, selected or not, and a heading starts there too.
    @Test
    fun aHeadingAndWhatComesFirstInEachRowStartTogetherClearOfASelectedItemsRing() {
        var borders by mutableStateOf(RisoBorders())
        composeRule.setContent {
            RisoTheme(borders = borders) {
                Column(modifier = Modifier.width(320.dp)) {
                    Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        RisoSectionHeading(text = "Calendar", modifier = Modifier.testTag("heading"))
                    }
                    RisoListItem(title = { Text("Holidays") }, onClick = {}, selected = true)
                    RisoListItem(title = { Text("Birthdays") }, onClick = {})
                    RisoValueRow(
                        label = "Week starts on",
                        value = "Monday",
                        onClick = {},
                        markPosition = RisoMarkPosition.End,
                    )
                }
            }
        }

        listOf(RisoBorders(), RisoBorders(standard = 2.dp, strong = 4.dp)).forEach { theme ->
            borders = theme
            composeRule.waitForIdle()
            val ring = theme.outlineRingInset(outlineWidth = theme.strong) + theme.ringDepth()
            val start = text("Holidays").left
            // The heading is as wide as its text and the room it keeps at both sides.
            val heading = composeRule.onNodeWithTag("heading")
            val textWidth = with(composeRule.density) { heading.textLayout().size.width.toDp() }

            assertTrue("the title starts at $start, under a ring that reaches $ring", start >= ring)
            assertEquals(theme.rowInset(spacing = RisoThemeDefaults.spacing), start)
            assertEquals(start, text("Birthdays").left)
            assertEquals(start, text("Week starts on").left)
            assertEquals(start, (heading.getUnclippedBoundsInRoot().width - textWidth) / 2)
        }
    }

    // A RisoValueRow held to 48dp stays aligned with unconstrained rows while its label and value fit without
    // borrowing tight-row slack.
    @Test
    fun aTightHeightValueRowKeepsTheRoomAtItsEndsWhileItsTextsFit() {
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(320.dp)) {
                    RisoValueRow(label = "Week starts on", value = "Monday", onClick = {})
                    RisoValueRow(
                        label = "Tight start",
                        value = "Tue",
                        onClick = {},
                        modifier = Modifier.height(48.dp),
                    )
                    RisoValueRow(
                        label = "Time zone",
                        value = "Berlin",
                        onClick = {},
                        markPosition = RisoMarkPosition.End,
                    )
                    RisoValueRow(
                        label = "Tight end",
                        value = "Oslo",
                        onClick = {},
                        modifier = Modifier.height(48.dp),
                        markPosition = RisoMarkPosition.End,
                    )
                }
            }
        }

        assertEquals(text("Week starts on").left, text("Tight start").left)
        assertEquals(text("Monday").right, text("Tue").right)
        assertEquals(text("Time zone").left, text("Tight end").left)
        assertEquals(text("Berlin").right, text("Oslo").right)
    }

    // When a 48dp RisoValueRow needs tight-row slack to keep both texts on one line, it borrows only what it needs.
    @Test
    fun aTightHeightValueRowBorrowsSlackWhenItsTextsNeedItToStayOnOneLine() {
        val labelText = "Week starts on"
        val valueText = "Monday"
        composeRule.setContent {
            RisoTheme {
                val width = with(composeRule.density) {
                    val measurer = rememberTextMeasurer()
                    val labelWidth = measurer.measure(text = labelText, style = RisoTheme.typography.body).size.width
                    val valueWidth = measurer.measure(
                        text = valueText,
                        style = RisoTheme.typography.supporting,
                    ).size.width
                    // 4dp narrower than the normal inset width, so the pair only fits on one line by borrowing slack.
                    (labelWidth + valueWidth).toDp() + RisoTheme.spacing.medium +
                        RisoTheme.layout.glyphSize + RisoTheme.spacing.small + inset * 2 - 4.dp
                }
                Column(modifier = Modifier.width(width)) {
                    RisoValueRow(label = labelText, value = valueText, onClick = {}, modifier = Modifier.height(48.dp))
                }
            }
        }

        val labelBounds = text(labelText)
        val valueBounds = text(valueText)
        assertTrue("expected one line, got label=$labelBounds value=$valueBounds", labelBounds.right < valueBounds.left)
        assertTrue("value wrapped below label", valueBounds.top >= labelBounds.top && valueBounds.bottom <= labelBounds.bottom)
    }

    private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout -> assertTrue(getLayout(layouts)) }
        return layouts.single()
    }

    private fun assertEquals(expected: Dp, actual: Dp) = assertEquals(expected.value, actual.value, 0.51f)

    // How far from its edge a row's content starts.
    private val inset = RisoThemeDefaults.borders.rowInset(spacing = RisoThemeDefaults.spacing)
}
