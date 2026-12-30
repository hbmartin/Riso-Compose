package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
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

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoScreenStructureTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()
    private var fontScale by mutableStateOf(1f)

    @Test
    fun aTopBarHasAHeadingBackAndActions() {
        setContent {
            RisoTopBar(title = "Groceries", onBack = { events += "back" }) { DeleteButton() }
        }
        composeRule.onNodeWithText("Groceries").assert(isHeading())

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithContentDescription("Delete").performClick()

        assertEquals(listOf("back", "delete"), events)
        val (back, title, delete) = topBarParts().map { it.getUnclippedBoundsInRoot() }
        assertTrue(back.right <= title.left && title.right <= delete.left)
        assertEquals(320.dp, delete.right)
    }

    @Test
    fun actionsMoveBelowATitleThatNeedsTheRoom() {
        setContent {
            RisoTopBar(title = "Groceries", modifier = Modifier.testTag("bar"), onBack = {}) {
                RisoButton(onClick = {}) { Text("Edit the list") }
            }
        }
        val edit = composeRule.onNodeWithText("Edit the list")
        val title = composeRule.onNodeWithText("Groceries")
        assertTrue(edit.getUnclippedBoundsInRoot().top < title.getUnclippedBoundsInRoot().bottom)

        fontScale = 2f

        composeRule.waitForIdle()
        assertTrue(edit.getUnclippedBoundsInRoot().top >= title.getUnclippedBoundsInRoot().bottom)
        assertEquals(320.dp, edit.getUnclippedBoundsInRoot().right)
        assertTrue(edit.getUnclippedBoundsInRoot().bottom <= barHeight())
    }

    @Test
    fun actionsBelowALongTitleStayInsideAShortBar() {
        setContent {
            RisoTopBar(
                title = "Everything we still need before the long weekend",
                modifier = Modifier.height(110.dp).testTag("bar"),
            ) {
                RisoButton(onClick = {}) { Text("Edit the whole list") }
            }
        }

        val bar = composeRule.onNodeWithTag("bar").getUnclippedBoundsInRoot()
        val edit = composeRule.onNodeWithText("Edit the whole list").getUnclippedBoundsInRoot()
        assertTrue("$edit in $bar", edit.bottom <= bar.bottom)
    }

    @Test
    fun actionsBelowALongTitleAndBackButtonStayInsideAShortBar() {
        setContent {
            RisoTopBar(
                title = "Everything we still need before the long weekend",
                modifier = Modifier.height(100.dp).testTag("bar"),
                onBack = {},
            ) {
                RisoButton(onClick = {}) { Text("Edit the whole list") }
            }
        }

        val bar = composeRule.onNodeWithTag("bar").getUnclippedBoundsInRoot()
        val edit = composeRule.onNodeWithText("Edit the whole list").getUnclippedBoundsInRoot()
        assertTrue("$edit in $bar", edit.bottom <= bar.bottom)
    }

    @Test
    fun wrappedActionsHaveNoTopGapWhenTitleHasNoRoom() {
        setContent {
            RisoTopBar(
                title = "Everything we still need before the long weekend",
                modifier = Modifier.height(48.dp).testTag("bar"),
            ) {
                RisoButton(onClick = {}) { Text("Edit the whole list") }
            }
        }

        val bar = composeRule.onNodeWithTag("bar").getUnclippedBoundsInRoot()
        val edit = composeRule.onNodeWithText("Edit the whole list").getUnclippedBoundsInRoot()
        assertTrue("$edit in $bar", edit.bottom <= bar.bottom)
    }

    // Like Arrangement.spacedBy, a bar takes a negative gap and overlaps its parts by it.
    @Test
    fun aBarTakesNegativeSpacing() {
        composeRule.setContent {
            RisoTheme(spacing = RisoSpacing(small = (-2).dp)) {
                Column(modifier = Modifier.requiredSize(width = 320.dp, height = 480.dp)) {
                    RisoTopBar(title = "Tasks", modifier = Modifier.testTag("bar"))
                    RisoTopBar(title = "Everything we still need before the long weekend") {
                        Spacer(modifier = Modifier.requiredSize(width = 200.dp, height = 48.dp).testTag("actions"))
                    }
                }
            }
        }

        assertTrue(barHeight() > 0.dp)
        val title = composeRule.onNodeWithText("Everything we still need before the long weekend")
        val actions = composeRule.onNodeWithTag("actions").getUnclippedBoundsInRoot()
        assertEquals(-2f, (actions.top - title.getUnclippedBoundsInRoot().bottom).value, 0.5f)
    }

    @Test
    fun aBarWithLargeNegativeSpacingKeepsValidBoundsAndIntrinsics() {
        composeRule.setContent {
            RisoTheme(spacing = RisoSpacing(small = (-60).dp)) {
                Column(modifier = Modifier.requiredSize(width = 240.dp, height = 480.dp)) {
                    BarLayout(
                        start = { Spacer(modifier = Modifier.requiredSize(width = 16.dp, height = 16.dp)) },
                        text = {
                            Box(modifier = Modifier.height(200.dp).testTag("boundedText")) {
                                Text("Everything we still need before the long weekend")
                            }
                        },
                        actions = { Spacer(modifier = Modifier.requiredSize(width = 200.dp, height = 0.dp)) },
                        modifier = Modifier.requiredSize(width = 240.dp, height = 48.dp).testTag("bounded"),
                    )
                    BarLayout(
                        start = { Spacer(modifier = Modifier.requiredSize(width = 16.dp, height = 16.dp)) },
                        text = { Text("Tasks") },
                        actions = { Spacer(modifier = Modifier.requiredSize(width = 200.dp, height = 24.dp)) },
                        modifier = Modifier
                            .width(IntrinsicSize.Min)
                            .height(IntrinsicSize.Min)
                            .testTag("intrinsic"),
                    )
                    RisoTopBar(
                        title = "Tasks",
                        modifier = Modifier.height(IntrinsicSize.Min).testTag("intrinsicTopBar"),
                    ) {
                        Spacer(modifier = Modifier.requiredSize(width = 200.dp, height = 24.dp))
                    }
                }
            }
        }

        val bounded = composeRule.onNodeWithTag("bounded").getUnclippedBoundsInRoot()
        val text = composeRule.onNodeWithTag("boundedText").getUnclippedBoundsInRoot()
        assertTrue("text height ${text.height} > bar height ${bounded.height}", text.height <= bounded.height)
        assertTrue("text width ${text.width} > bar width ${bounded.width}", text.width <= bounded.width)
        val intrinsic = composeRule.onNodeWithTag("intrinsic").getUnclippedBoundsInRoot()
        assertTrue(intrinsic.width >= 0.dp && intrinsic.height >= 0.dp)
        val intrinsicTopBar = composeRule.onNodeWithTag("intrinsicTopBar").getUnclippedBoundsInRoot()
        assertTrue(intrinsicTopBar.height >= 0.dp)
    }

    // A negative gap overlaps the parts of a bar. One larger than a part must not push the next one out of the bar.
    @Test
    fun aNegativeGapLargerThanAPartLeavesEveryPartInsideTheBar() {
        data class Case(val name: String, val start: Int, val text: String, val actions: Int, val isFixed: Boolean)
        val long = "Everything we still need before the long weekend"
        val cases = listOf(
            Case(name = "small start", start = 16, text = long, actions = 0, isFixed = true),
            Case(name = "small actions", start = 100, text = long, actions = 20, isFixed = true),
            Case(name = "wrapped actions", start = 16, text = long, actions = 230, isFixed = true),
            Case(name = "start wider than the text", start = 48, text = "To", actions = 0, isFixed = false),
            Case(name = "actions wider than the text", start = 0, text = "To", actions = 40, isFixed = false),
            Case(name = "all parts", start = 16, text = "Tasks", actions = 20, isFixed = false),
        )
        var case by mutableStateOf(cases.first())
        composeRule.setContent {
            RisoTheme(spacing = RisoSpacing(small = (-60).dp)) {
                Column(modifier = Modifier.requiredSize(width = 240.dp, height = 480.dp)) {
                    for (tag in listOf("bar", "intrinsic")) {
                        val width = when {
                            case.isFixed -> Modifier.requiredWidth(240.dp)
                            tag == "intrinsic" -> Modifier.width(IntrinsicSize.Max)
                            else -> Modifier
                        }
                        BarLayout(
                            start = {
                                if (case.start > 0) {
                                    Spacer(modifier = Modifier.requiredSize(case.start.dp, 16.dp).testTag("$tag start"))
                                }
                            },
                            text = { Text(case.text, modifier = Modifier.testTag("$tag text")) },
                            actions = {
                                if (case.actions > 0) {
                                    Spacer(
                                        modifier = Modifier
                                            .requiredSize(width = case.actions.dp, height = 24.dp)
                                            .testTag("$tag actions"),
                                    )
                                }
                            },
                            modifier = width
                                .then(if (tag == "intrinsic") Modifier.height(IntrinsicSize.Min) else Modifier)
                                .testTag(tag),
                        )
                    }
                }
            }
        }

        for (current in cases) {
            case = current
            composeRule.waitForIdle()
            for (tag in listOf("bar", "intrinsic")) {
                val bar = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                val parts = buildList {
                    add("text")
                    if (current.start > 0) add("start")
                    if (current.actions > 0) add("actions")
                }
                for (part in parts) {
                    val bounds = composeRule.onNodeWithTag("$tag $part").getUnclippedBoundsInRoot()
                    val message = "${current.name}: $tag $part $bounds in $bar"
                    assertTrue(message, bounds.left >= bar.left - 0.5.dp && bounds.right <= bar.right + 0.5.dp)
                    assertTrue(message, bounds.top >= bar.top - 0.5.dp && bounds.bottom <= bar.bottom + 0.5.dp)
                }
            }
            val bar = composeRule.onNodeWithTag("bar").getUnclippedBoundsInRoot()
            val intrinsic = composeRule.onNodeWithTag("intrinsic").getUnclippedBoundsInRoot()
            assertEquals(current.name, bar.width.value, intrinsic.width.value, 1f)
            assertEquals(current.name, bar.height.value, intrinsic.height.value, 1f)
        }
    }

    // Empty text must not add a phantom gap before actions or disagree with maxIntrinsicWidth.
    @Test
    fun anEmptyTextBarMatchesItsMaxIntrinsicWidth() {
        var hasStart by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.requiredSize(width = 240.dp, height = 200.dp)) {
                    for (tag in listOf("bar", "intrinsic")) {
                        BarLayout(
                            start = {
                                if (hasStart) Spacer(modifier = Modifier.requiredSize(16.dp))
                            },
                            text = { Text("") },
                            actions = { Spacer(modifier = Modifier.requiredSize(width = 40.dp, height = 24.dp)) },
                            modifier = (if (tag == "intrinsic") Modifier.width(IntrinsicSize.Max) else Modifier)
                                .testTag(tag),
                        )
                    }
                }
            }
        }

        for (withStart in listOf(false, true)) {
            hasStart = withStart
            composeRule.waitForIdle()
            val bar = composeRule.onNodeWithTag("bar").getUnclippedBoundsInRoot()
            val intrinsic = composeRule.onNodeWithTag("intrinsic").getUnclippedBoundsInRoot()
            assertEquals("hasStart=$withStart", intrinsic.width.value, bar.width.value, 0.5f)
            if (!withStart) assertEquals(40f, bar.width.value, 0.5f)
        }
    }

    // Min intrinsic width and bounded-height wrapped actions must also stay inside the bar under large negative gaps.
    @Test
    fun aNegativeGapKeepsMinIntrinsicWidthAndBoundedWrappedActionsInBounds() {
        composeRule.setContent {
            RisoTheme(spacing = RisoSpacing(small = (-60).dp)) {
                Column(modifier = Modifier.requiredSize(width = 240.dp, height = 480.dp)) {
                    BarLayout(
                        start = {
                            Spacer(modifier = Modifier.requiredSize(width = 48.dp, height = 16.dp).testTag("min start"))
                        },
                        text = { Text("To", modifier = Modifier.testTag("min text")) },
                        actions = {},
                        modifier = Modifier.width(IntrinsicSize.Min).testTag("min"),
                    )
                    BarLayout(
                        start = {
                            Spacer(
                                modifier = Modifier
                                    .requiredSize(width = 16.dp, height = 16.dp)
                                    .testTag("bounded start"),
                            )
                        },
                        text = {
                            Text(
                                "Everything we still need before the long weekend",
                                modifier = Modifier.testTag("bounded text"),
                            )
                        },
                        actions = {
                            Spacer(
                                modifier = Modifier
                                    .requiredSize(width = 230.dp, height = 24.dp)
                                    .testTag("bounded actions"),
                            )
                        },
                        modifier = Modifier.requiredSize(width = 240.dp, height = 48.dp).testTag("bounded"),
                    )
                }
            }
        }

        val minBar = composeRule.onNodeWithTag("min").getUnclippedBoundsInRoot()
        assertEquals(48f, minBar.width.value, 0.5f)
        for (part in listOf("min start", "min text")) {
            val bounds = composeRule.onNodeWithTag(part).getUnclippedBoundsInRoot()
            assertTrue(
                "$part $bounds in $minBar",
                bounds.left >= minBar.left - 0.5.dp && bounds.right <= minBar.right + 0.5.dp,
            )
        }

        val bounded = composeRule.onNodeWithTag("bounded").getUnclippedBoundsInRoot()
        for (part in listOf("bounded start", "bounded text", "bounded actions")) {
            val bounds = composeRule.onNodeWithTag(part).getUnclippedBoundsInRoot()
            val message = "$part $bounds in $bounded"
            assertTrue(message, bounds.left >= bounded.left - 0.5.dp && bounds.right <= bounded.right + 0.5.dp)
            assertTrue(message, bounds.top >= bounded.top - 0.5.dp && bounds.bottom <= bounded.bottom + 0.5.dp)
        }
    }

    @Test
    fun wrappedBarIntrinsicHeightSkipsGapForZeroHeightLine() {
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.requiredSize(width = 240.dp, height = 200.dp)) {
                    BarLayout(
                        start = {},
                        text = { Spacer(modifier = Modifier.requiredSize(width = 120.dp, height = 0.dp)) },
                        actions = { Spacer(modifier = Modifier.requiredSize(width = 200.dp, height = 48.dp)) },
                        modifier = Modifier.requiredWidth(240.dp).testTag("bar"),
                    )
                    BarLayout(
                        start = {},
                        text = { Spacer(modifier = Modifier.requiredSize(width = 120.dp, height = 0.dp)) },
                        actions = { Spacer(modifier = Modifier.requiredSize(width = 200.dp, height = 48.dp)) },
                        modifier = Modifier.requiredWidth(240.dp).height(IntrinsicSize.Min).testTag("intrinsic"),
                    )
                }
            }
        }

        val intrinsic = composeRule.onNodeWithTag("intrinsic").getUnclippedBoundsInRoot().height
        assertEquals(barHeight(), intrinsic)
    }

    // A parent that sizes a bar by its content gets the arrangement it's measured with.
    @Test
    fun aBarReportsTheHeightItTakes() {
        var width by mutableStateOf(320.dp)
        setContent {
            RisoBanner(
                message = "You're offline. Changes sync when you're back.",
                modifier = Modifier.requiredWidth(width).testTag("bar"),
                glyph = RisoGlyphKind.Error,
            ) { RisoButton(onClick = {}) { Text("Try again") } }
            RisoBanner(
                message = "You're offline. Changes sync when you're back.",
                modifier = Modifier.requiredWidth(width).height(IntrinsicSize.Min).testTag("intrinsic"),
                glyph = RisoGlyphKind.Error,
            ) { RisoButton(onClick = {}) { Text("Try again") } }
        }
        for (size in 160..620 step 20) {
            width = size.dp
            composeRule.waitForIdle()
            val intrinsic = composeRule.onNodeWithTag("intrinsic").getUnclippedBoundsInRoot().height
            assertEquals("at $size", barHeight(), intrinsic)
        }
    }

    @Test
    fun wrappedBarWidthIncludesLeadingSpace() {
        setContent {
            androidx.compose.foundation.layout.Box(modifier = Modifier.requiredWidth(240.dp)) {
                BarLayout(
                    start = {
                        Spacer(modifier = Modifier.requiredSize(48.dp))
                    },
                    text = { Text("A wrapped title", modifier = Modifier.testTag("title")) },
                    actions = { RisoButton(onClick = {}) { Text("Edit details") } },
                    modifier = Modifier.testTag("bar"),
                )
            }
        }
        val bar = composeRule.onNodeWithTag("bar").getUnclippedBoundsInRoot()
        val title = composeRule.onNodeWithTag("title").getUnclippedBoundsInRoot()
        val action = composeRule.onNodeWithText("Edit details").getUnclippedBoundsInRoot()
        assertTrue("actions should wrap below title", action.top >= title.bottom)
        assertTrue("title ${title.right} > bar ${bar.right}", title.right <= bar.right)
    }

    @Test
    fun scaffoldBarsStayWhileThePaneTurns() {
        val state = RisoScaffoldPagingState()
        var isUndoShown by mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { Spacer(modifier = Modifier.height(3000.dp).testTag("content")) },
                    modifier = Modifier.requiredSize(width = 320.dp, height = 480.dp),
                    topBar = { RisoTopBar(title = "Tasks") },
                    bottomBar = {
                        if (isUndoShown) RisoUndoBar(message = "Task deleted", onUndo = { events += "undo" })
                    },
                    pagingState = state,
                )
            }
        }
        val top = composeRule.onNodeWithText("Tasks").getUnclippedBoundsInRoot()
        val pages = composeRule.runOnIdle { checkNotNull(state.primary.page).total }

        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle { assertEquals(2, state.primary.page?.number) }
        assertEquals(top, composeRule.onNodeWithText("Tasks").getUnclippedBoundsInRoot())
        composeRule.onNodeWithText("Undo").assertIsDisplayed().performClick()
        assertEquals(listOf("undo"), events)
        val next = composeRule.onNodeWithContentDescription("Next page")
        val bottomWithBar = next.getUnclippedBoundsInRoot().bottom

        // The bar's room goes back to the pane.
        isUndoShown = false
        composeRule.runOnIdle { assertTrue(checkNotNull(state.primary.page).total < pages) }
        assertTrue(next.getUnclippedBoundsInRoot().bottom > bottomWithBar + 48.dp)
    }

    @Test
    fun anUndoBarStaysUntilTheCallerRemovesIt() {
        setContent {
            RisoUndoBar(message = "Task deleted", onUndo = { events += "undo" }, onDismiss = { events += "dismiss" })
        }
        val message = composeRule.onNodeWithText("Task deleted")
        message.assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

        composeRule.mainClock.advanceTimeBy(600_000)
        message.assertIsDisplayed()
        composeRule.onNodeWithText("Undo").performClick()
        composeRule.onNodeWithContentDescription("Dismiss").performClick()

        assertEquals(listOf("undo", "dismiss"), events)
        message.assertIsDisplayed()
    }

    @Test
    fun statesExplainThemselves() {
        setContent {
            RisoEmptyState(
                message = "Nothing due today",
                modifier = Modifier.height(200.dp).testTag("empty"),
                supporting = "Tasks with a date show up here",
                glyph = RisoGlyphKind.Check,
            ) { RisoButton(onClick = { events += "add" }) { Text("Add a task") } }
            RisoLoadingState(modifier = Modifier.height(100.dp), supporting = "120 of 400")
        }

        composeRule.onNodeWithText("Nothing due today").assertIsDisplayed()
        composeRule.onNodeWithText("Tasks with a date show up here").assertIsDisplayed()
        composeRule.onNodeWithText("Add a task").performClick()
        assertEquals(listOf("add"), events)
        composeRule.onNodeWithText("120 of 400").assertIsDisplayed()
        val loading = composeRule.onNodeWithText("Loading…").fetchSemanticsNode().config
        assertEquals(LiveRegionMode.Polite, loading.getOrNull(SemanticsProperties.LiveRegion))
        // It never animates, so the clock has nothing to wait for.
        composeRule.mainClock.autoAdvance = false
        composeRule.waitForIdle()
    }

    @Composable
    private fun DeleteButton() {
        RisoIconButton(onClick = { events += "delete" }, contentDescription = "Delete") {
            RisoGlyph(glyph = RisoGlyphKind.Close)
        }
    }

    private fun topBarParts(): List<SemanticsNodeInteraction> = listOf(
        composeRule.onNodeWithContentDescription("Back"),
        composeRule.onNodeWithText("Groceries"),
        composeRule.onNodeWithContentDescription("Delete"),
    )

    private fun barHeight() = composeRule.onNodeWithTag("bar").getUnclippedBoundsInRoot().height

    private fun setContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            val density = Density(density = LocalDensity.current.density, fontScale = fontScale)
            CompositionLocalProvider(LocalDensity provides density) {
                RisoTheme { Column { content() } }
            }
        }
    }
}
