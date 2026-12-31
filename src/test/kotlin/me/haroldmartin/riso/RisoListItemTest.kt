package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class RisoListItemTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()

    @Test
    fun theThreePartsAreSeparateTargets() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoListItem(
                    title = { Text("Buy milk") },
                    modifier = Modifier.width(320.dp),
                    onClick = { events += "open" },
                    onClickLabel = "Edit",
                    supporting = { Text("Today") },
                    leading = { RisoCheckbox(checked = true, onCheckedChange = { events += "done $it" }) },
                    trailing = {
                        RisoIconButton(onClick = { events += "delete" }, contentDescription = "Delete") {
                            RisoGlyph(glyph = RisoGlyphKind.Close)
                        }
                    },
                )
            }
        }
        val checkbox = composeRule.onNode(isToggleable()).assertIsOn()
        val body = composeRule.onNodeWithText("Buy milk").assertTextEquals("Buy milk", "Today")
        val delete = composeRule.onNodeWithContentDescription("Delete")

        listOf(checkbox, body, delete).forEach { it.performClick() }

        composeRule.runOnIdle { assertEquals(listOf("done false", "open", "delete"), events) }
        val config = body.fetchSemanticsNode().config
        assertEquals(Role.Button, config.getOrNull(SemanticsProperties.Role))
        assertEquals("Edit", config.getOrNull(SemanticsActions.OnClick)?.label)
        body.assertHeightIsAtLeast(48.dp)
        // They share the row without overlapping, so a tap has only one meaning.
        val bounds = listOf(checkbox, body, delete).map { it.getUnclippedBoundsInRoot() }
        bounds.zipWithNext().forEach { (start, end) -> assertTrue("$start overlaps $end", start.right <= end.left) }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        listOf(checkbox, body, delete).forEach { it.requestFocus().assertIsFocused() }
    }

    @Test
    fun aPlainItemLinesUpWithAClickableOne() {
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(320.dp)) {
                    RisoListItem(title = { Text("Plain", modifier = Modifier.testTag("plain")) })
                    RisoListItem(
                        title = { Text("Clickable", modifier = Modifier.testTag("clickable")) },
                        onClick = {},
                        enabled = false,
                    )
                }
            }
        }

        composeRule.onNodeWithText("Plain").assertHasNoClickAction()
        composeRule.onNodeWithText("Clickable").assertIsNotEnabled()
        val (plain, clickable) = listOf("plain", "clickable").map { tag ->
            composeRule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        }
        assertEquals(plain.left, clickable.left)
        assertEquals(plain.height, clickable.height)
    }

    @Test
    fun aSelectedItemIsAnnouncedAndTakesNoMoreRoom() {
        var selected by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(320.dp)) {
                    RisoListItem(
                        title = { Text("Groceries", modifier = Modifier.testTag("title")) },
                        modifier = Modifier.testTag("row"),
                        onClick = {},
                        selected = selected,
                        supporting = { Text("12 notes") },
                    )
                    RisoListItem(title = { Text("Work") }, onClick = {})
                }
            }
        }
        val row = composeRule.onNodeWithTag("row")
        val title = composeRule.onNodeWithTag("title", useUnmergedTree = true)
        val next = composeRule.onNodeWithText("Work")
        val before = listOf(row, next).map { it.getUnclippedBoundsInRoot() }
        val titleBefore = title.getUnclippedBoundsInRoot()
        val body = composeRule.onNodeWithText("Groceries")
        assertEquals(null, body.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected))

        selected = true
        composeRule.waitForIdle()

        body.assertIsSelected()
        assertEquals(before, listOf(row, next).map { it.getUnclippedBoundsInRoot() })
        assertEquals(titleBefore.left, title.getUnclippedBoundsInRoot().left)
        assertEquals(titleBefore.top, title.getUnclippedBoundsInRoot().top)
        // A row that isn't selected says nothing about it: most lists have nothing to select.
        assertEquals(null, next.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected))
    }

    // The outline is on the row's edge, where the focus ring would be. The ring moves inside it on every side the
    // body shares with the row, and stays off the place where the title starts.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theFocusRingOfASelectedItemShowsInsideItsOutline() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                Column(modifier = Modifier.width(320.dp).background(Color.White)) {
                    RisoListItem(title = {}, modifier = Modifier.testTag("row"), onClick = {}, selected = true)
                }
            }
        }
        val row = composeRule.onNodeWithTag("row")
        val unfocused = row.captureToImage().toPixelMap()
        val middle = unfocused.width / 2
        val halfway = unfocused.height / 2
        assertTrue("the outline", unfocused[middle, 0].isInk() && unfocused[middle, 1].isInk())
        assertTrue("nothing inside the outline", (2..8).none { y -> unfocused[middle, y].isInk() })

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNode(hasClickAction()).requestFocus().assertIsFocused()
        val focused = row.captureToImage().toPixelMap()

        assertEquals(unfocused.height, focused.height)
        assertTrue("the outline stays", focused[middle, 0].isInk() && focused[middle, 1].isInk())
        assertTrue("a gap below the outline", !focused[middle, 2].isInk())
        assertTrue("the ring above", focused[middle, 3].isInk() && focused[middle, 4].isInk())
        assertTrue("the ring below", focused[middle, focused.height - 4].isInk())
        assertTrue("a gap beside the outline", !focused[2, halfway].isInk())
        assertTrue("the ring at the start", focused[3, halfway].isInk() && focused[4, halfway].isInk())
        assertTrue("the ring at the end", focused[focused.width - 4, halfway].isInk())
        assertTrue("the title's place stays clear", (5..12).none { x -> focused[x, halfway].isInk() })
    }

    // Beside a control the body's edge is inside the row, away from the outline, and the ring stays on it.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theFocusRingOfASelectedItemStaysOnTheBodysEdgeBesideAControl() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                Column(modifier = Modifier.width(320.dp).background(Color.White)) {
                    RisoListItem(
                        title = {},
                        modifier = Modifier.testTag("row"),
                        onClick = {},
                        selected = true,
                        leading = { RisoCheckbox(checked = false, onCheckedChange = {}) },
                    )
                }
            }
        }
        val bodyStart = with(composeRule.density) {
            (RisoThemeDefaults.layout.minimumTouchTarget + RisoThemeDefaults.spacing.extraSmall).roundToPx()
        }

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNode(hasClickAction() and isToggleable().not()).requestFocus().assertIsFocused()
        val focused = composeRule.onNodeWithTag("row").captureToImage().toPixelMap()
        val halfway = focused.height / 2

        assertTrue("nothing before the body", !focused[bodyStart - 1, halfway].isInk())
        assertTrue("the ring on the body's edge", focused[bodyStart, halfway].isInk())
        assertTrue("a gap beside the outline", !focused[focused.width - 3, halfway].isInk())
        assertTrue("the ring inside the outline", focused[focused.width - 4, halfway].isInk())
    }

    // A control at the row's edge has three sides of its ring on the outline. The fourth still shows, and closes a
    // box around the control.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theFocusRingOfAControlInASelectedItemStillShows() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                Column(modifier = Modifier.width(320.dp).background(Color.White)) {
                    RisoListItem(
                        title = {},
                        modifier = Modifier.testTag("row"),
                        onClick = {},
                        selected = true,
                        leading = { RisoCheckbox(checked = false, onCheckedChange = {}) },
                    )
                }
            }
        }
        val row = composeRule.onNodeWithTag("row")
        val unfocused = row.captureToImage().toPixelMap()
        val halfway = unfocused.height / 2
        val ringSide = with(composeRule.density) { RisoThemeDefaults.layout.minimumTouchTarget.roundToPx() } - 1
        assertTrue("nothing beside the checkbox", !unfocused[ringSide, halfway].isInk())

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNode(isToggleable()).requestFocus().assertIsFocused()

        assertTrue("the ring's side", row.captureToImage().toPixelMap()[ringSide, halfway].isInk())
    }

    // In RTL with a trailing control, the trailing edge sits on the left and the ring stays on the body's edge beside
    // the control while sitting inside the outline at the start (right) edge.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theFocusRingOfASelectedItemStaysOnTheBodysEdgeBesideATrailingControlInRtl() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                RisoTheme {
                    Column(modifier = Modifier.width(320.dp).background(Color.White)) {
                        RisoListItem(
                            title = {},
                            modifier = Modifier.testTag("row"),
                            onClick = {},
                            selected = true,
                            trailing = { RisoCheckbox(checked = false, onCheckedChange = {}) },
                        )
                    }
                }
            }
        }
        val bodyLeft = with(composeRule.density) {
            (RisoThemeDefaults.layout.minimumTouchTarget + RisoThemeDefaults.spacing.extraSmall).roundToPx()
        }

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNode(hasClickAction() and isToggleable().not()).requestFocus().assertIsFocused()
        val focused = composeRule.onNodeWithTag("row").captureToImage().toPixelMap()
        val halfway = focused.height / 2

        assertTrue("nothing before the body on the left", !focused[bodyLeft - 1, halfway].isInk())
        assertTrue("the ring on the body's edge beside the trailing control", focused[bodyLeft, halfway].isInk())
        assertTrue("a gap beside the start outline on the right", !focused[focused.width - 3, halfway].isInk())
        assertTrue("the ring inside the start outline on the right", focused[focused.width - 4, halfway].isInk())
    }

    // Under thick borders, a tall selected item still keeps its title and supporting text clear of the top and bottom
    // focus ring inside the outline.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aTallSelectedItemClearsItsTopAndBottomFocusRingUnderThickBorders() {
        val thickBorders = RisoBorders(standard = 2.dp, strong = 4.dp)
        composeRule.setContent {
            RisoTheme(borders = thickBorders) {
                Column(modifier = Modifier.width(240.dp).background(Color.White)) {
                    RisoListItem(
                        title = {
                            Text(
                                text = "A title that wraps onto more than one line inside a narrow list item",
                                modifier = Modifier.testTag("title"),
                            )
                        },
                        supporting = {
                            Text(
                                text = "Supporting text below that also wraps cleanly",
                                modifier = Modifier.testTag("supporting"),
                            )
                        },
                        modifier = Modifier.testTag("row"),
                        onClick = {},
                        selected = true,
                    )
                }
            }
        }

        val ringReach = thickBorders.outlineRingInset(outlineWidth = thickBorders.strong) + thickBorders.ringDepth()
        val rowBounds = composeRule.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val titleBounds = composeRule.onNodeWithTag("title", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val supportingBounds = composeRule.onNodeWithTag("supporting", useUnmergedTree = true).getUnclippedBoundsInRoot()

        assertTrue(
            "title top ${titleBounds.top - rowBounds.top} < ring reach $ringReach",
            titleBounds.top - rowBounds.top >= ringReach - 0.5.dp,
        )
        assertTrue(
            "supporting bottom clearance ${rowBounds.bottom - supportingBounds.bottom} < ring reach $ringReach",
            rowBounds.bottom - supportingBounds.bottom >= ringReach - 0.5.dp,
        )
    }

    private fun Color.isInk(): Boolean = luminance() < 0.5f
}
