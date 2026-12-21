package me.haroldmartin.riso

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoWholeRowPagingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = RisoPageState()
    private val turns = mutableListOf<RisoPageTurn>()

    @Test
    fun showsOnlyCompleteRowsAndTurnsThroughAnOversizedRow() {
        showRows(listOf(60, 60, 230, 40))

        shown(0)
        row(1).assertIsNotDisplayed()
        assertNull(state.page?.total)
        goForward()
        shown(1)
        row(2).assertIsNotDisplayed()

        repeat(3) {
            goForward()
            shown(2)
            row(3).assertIsNotDisplayed()
            assertEquals(it + 3, state.page?.number)
        }
        goForward()
        shown(3)
        assertEquals(RisoPageInfo(number = 6, total = 6, hasPrevious = true, hasNext = false), state.page)

        goForward()
        assertEquals((1..5).map { RisoPageTurn(it, it + 1) }, turns)
        composeRule.runOnIdle { state.previousPage() }
        shown(2)
        assertEquals(RisoPageTurn(6, 5), turns.last())
    }

    @Test
    fun viewportReflowAndItemRemovalKeepTheReadingAnchor() {
        val items = mutableStateOf(listOf(0, 1, 2, 3, 4))
        val height = mutableStateOf(156.dp)
        composeRule.setContent {
            RisoTheme {
                RisoPagedColumn(
                    items = items.value,
                    itemKey = { it },
                    state = state,
                    modifier = Modifier.size(width = 240.dp, height = height.value),
                    onPageTurn = { turns.add(it) },
                ) { item ->
                    Box(Modifier.height(60.dp).testTag("row$item")) { Text("Row $item") }
                }
            }
        }
        goForward()
        goForward()
        shown(2)
        composeRule.runOnIdle { height.value = 176.dp }
        shown(2)
        assertEquals(2, state.page?.number)

        composeRule.runOnIdle { items.value = listOf(0, 1, 3, 4) }
        shown(3)
        row(2).assertIsNotDisplayed()
        assertEquals(listOf(RisoPageTurn(1, 2), RisoPageTurn(2, 3)), turns)
    }

    @Test
    fun discoversPagesLazilyAndProcessesQueuedMovesInOrder() {
        val composed = mutableSetOf<Int>()
        composeRule.setContent {
            RisoTheme {
                RisoPagedColumn(
                    items = (0..499).toList(),
                    itemKey = { it },
                    state = state,
                    modifier = Modifier.size(width = 240.dp, height = 156.dp),
                    onPageTurn = {
                        assertEquals(it.currentPage, state.page?.number)
                        turns.add(it)
                    },
                ) { item ->
                    composed.add(item)
                    Spacer(Modifier.height(60.dp).fillMaxWidth().testTag("row$item"))
                }
            }
        }
        shown(0)
        assertTrue(composed.size <= 4)
        assertNull(state.page?.total)

        composeRule.runOnIdle {
            state.nextPage()
            state.nextPage()
        }
        shown(2)
        assertEquals(listOf(RisoPageTurn(1, 2), RisoPageTurn(2, 3)), turns)
    }

    @Test
    fun appIndicatorCanAddTheTotalWithoutChangingTheListSize() {
        composeRule.setContent {
            RisoTheme {
                Column {
                    val page = state.page
                    val label = page?.let { info ->
                        info.total?.let { "Page ${info.number} of $it" } ?: "Page ${info.number}"
                    }.orEmpty()
                    Text(text = label, modifier = Modifier.height(36.dp), maxLines = 1)
                    RisoPagedColumn(
                        items = listOf("Work", "Personal", "Family"),
                        itemKey = { it },
                        state = state,
                        modifier = Modifier.size(width = 240.dp, height = 156.dp).testTag("pager"),
                    ) { Text(it, Modifier.height(60.dp)) }
                }
            }
        }
        composeRule.onNodeWithText("Page 1").assertIsDisplayed()
        val bounds = composeRule.onNodeWithTag("pager").fetchSemanticsNode().boundsInRoot
        goForward()
        composeRule.onNodeWithText("Page 2").assertIsDisplayed()
        goForward()
        composeRule.onNodeWithText("Page 3 of 3").assertIsDisplayed()
        assertEquals(bounds, composeRule.onNodeWithTag("pager").fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun volumeKeysAreOptionalAndAKeyAtTheEndPassesThrough() {
        val isVolumeEnabled = mutableStateOf(false)
        val passed = mutableListOf<Key>()
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                Box(Modifier.onKeyEvent {
                    passed.add(it.key)
                    false
                }) {
                    RisoPagedColumn(
                        items = listOf(0, 1),
                        itemKey = { it },
                        state = state,
                        modifier = Modifier.size(width = 240.dp, height = 156.dp),
                        volumeKeyPaging = isVolumeEnabled.value,
                    ) { item -> Box(Modifier.height(60.dp).testTag("row$item")) { Text("Row $item") } }
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val forward = composeRule.onNodeWithContentDescription("Next page").requestFocus()
        forward.performKeyInput { pressKey(Key.VolumeDown) }
        shown(0)
        assertTrue(Key.VolumeDown in passed)

        composeRule.runOnIdle {
            passed.clear()
            isVolumeEnabled.value = true
        }
        forward.performKeyInput { pressKey(Key.VolumeDown) }
        shown(1)
        assertTrue(passed.isEmpty())
        composeRule.onNodeWithContentDescription("Previous page").requestFocus().performKeyInput {
            pressKey(Key.VolumeDown)
        }
        assertTrue(Key.VolumeDown in passed)
    }

    @Test
    fun defaultSwipeKeepsContentStillUntilRelease() {
        showRows(listOf(60, 60, 60))
        val list = composeRule.onNodeWithTag("pager")
        list.performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 25f), delayMillis = 50)
        }
        shown(0)
        assertTrue(turns.isEmpty())
        list.performTouchInput { up() }
        shown(1)
        assertEquals(listOf(RisoPageTurn(1, 2)), turns)
    }

    @Test
    fun followFingerMovesContentAndCancellationReturnsToTheSamePage() {
        showRows(listOf(80, 80, 80), swipeMode = RisoPageSwipeMode.FollowFinger)
        val list = composeRule.onNodeWithTag("pager")
        val originalTop = row(0).fetchSemanticsNode().positionInRoot.y
        list.performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 25f), delayMillis = 50)
        }
        assertTrue(row(0).fetchSemanticsNode().positionInRoot.y < originalTop)
        assertEquals(1, state.page?.number)
        list.performTouchInput { cancel() }
        assertEquals(originalTop, row(0).fetchSemanticsNode().positionInRoot.y)
        assertTrue(turns.isEmpty())
    }

    @Test
    fun passThroughLeavesTheSwipeToTheParent() {
        var parentDistance = 0f
        composeRule.setContent {
            RisoTheme {
                Box(Modifier.pointerInput(Unit) {
                    detectVerticalDragGestures { _, amount -> parentDistance += amount }
                }) {
                    RisoPagedColumn(
                        items = listOf("A", "B"),
                        itemKey = { it },
                        state = state,
                        modifier = Modifier.size(width = 240.dp, height = 156.dp).testTag("pager"),
                        swipeMode = RisoPageSwipeMode.PassThrough,
                    ) { Text(it, Modifier.height(60.dp)) }
                }
            }
        }
        composeRule.onNodeWithTag("pager").performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 25f))
            up()
        }
        assertTrue(parentDistance < 0f)
        assertEquals(1, state.page?.number)
    }

    @Test
    fun aSwipeOnAnOversizedCheckboxTurnsWithoutTogglingIt() {
        val checked = mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoPagedColumn(
                    items = listOf("Calendar"),
                    itemKey = { it },
                    state = state,
                    modifier = Modifier.size(width = 240.dp, height = 156.dp).testTag("pager"),
                    onPageTurn = { turns.add(it) },
                ) { calendar ->
                    RisoCheckboxRow(
                        checked = checked.value,
                        modifier = Modifier.height(230.dp).testTag("calendarChoice"),
                        onCheckedChange = { checked.value = it },
                    ) { Text(calendar) }
                }
            }
        }
        composeRule.onNodeWithTag("pager").performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 25f))
            up()
        }
        composeRule.runOnIdle {
            assertEquals(false, checked.value)
            assertEquals(RisoPageTurn(1, 2), turns.single())
        }
        composeRule.onNodeWithTag("calendarChoice").performClick().assertIsOn()
        goForward()
        composeRule.onNodeWithTag("calendarChoice").assertIsOn()
        assertEquals(RisoPageTurn(2, 3), turns.last())
    }

    @Test
    fun pageButtonsAndAccessibilityExposeNavigation() {
        showRows(listOf(60, 60))
        composeRule.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
            assertTrue(it(0f, 100f))
        }
        shown(1)
        composeRule.onNodeWithContentDescription("Previous page").performClick()
        shown(0)
    }

    private fun showRows(heights: List<Int>, swipeMode: RisoPageSwipeMode = RisoPageSwipeMode.OnRelease) {
        composeRule.setContent {
            RisoTheme {
                RisoPagedColumn(
                    items = heights.indices.toList(),
                    itemKey = { it },
                    state = state,
                    modifier = Modifier.size(width = 240.dp, height = 156.dp).testTag("pager"),
                    swipeMode = swipeMode,
                    onPageTurn = { turns.add(it) },
                ) { index ->
                    Box(Modifier.height(heights[index].dp).testTag("row$index")) { Text("Row $index") }
                }
            }
        }
    }

    private fun goForward() {
        composeRule.runOnIdle { state.nextPage() }
        composeRule.waitForIdle()
    }

    private fun row(index: Int) = composeRule.onNodeWithTag("row$index")

    private fun shown(index: Int) {
        row(index).assertIsDisplayed()
    }
}
