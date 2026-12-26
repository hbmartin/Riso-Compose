package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoScaffoldPageStateTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = RisoScaffoldPagingState()
    private val turns = mutableListOf<RisoPageTurn>()
    private var layout by mutableStateOf(RisoLayoutMode.TwoPane)
    private var contentHeight: Dp by mutableStateOf(3000.dp)
    private var isScrolling by mutableStateOf(true)

    @Test
    fun turnsEachPaneOnItsOwnAndRestoresAHiddenOneWithoutATurn() {
        showScaffold()
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(1, state.secondary.page?.number)
            state.primary.previousPage()
            repeat(2) { state.primary.nextPage() }
            state.secondary.nextPage()
        }
        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(2, state.secondary.page?.number)
            assertEquals(
                listOf(
                    RisoPageTurn(pane = RisoPane.Primary, previousPage = 1, currentPage = 2),
                    RisoPageTurn(pane = RisoPane.Primary, previousPage = 2, currentPage = 3),
                ),
                turns.filter { it.pane == RisoPane.Primary },
            )
            assertEquals(
                listOf(RisoPageTurn(pane = RisoPane.Secondary, previousPage = 1, currentPage = 2)),
                turns.filter { it.pane == RisoPane.Secondary },
            )
            layout = RisoLayoutMode.SinglePane
        }
        composeRule.runOnIdle {
            assertNull(state.secondary.page)
            assertEquals(false, state.secondary.hasNext)
            layout = RisoLayoutMode.TwoPane
        }
        composeRule.runOnIdle {
            assertEquals(2, state.secondary.page?.number)
            assertEquals(3, turns.size)
        }
    }

    @Test
    fun buttonsAndSwipesReportTheTurnToo() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)

        composeRule.onNodeWithContentDescription("Next page").performClick()
        composeRule.runOnIdle { assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage }) }

        composeRule.onNodeWithTag("scaffold").performTouchInput {
            down(Offset(center.x, 300f))
            moveTo(Offset(center.x, 40f), delayMillis = 50)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(listOf(1 to 2, 2 to 3), turns.map { it.previousPage to it.currentPage })
            assertEquals(3, state.primary.page?.number)
        }
    }

    @Test
    fun scrollingWithoutADragReportsTheTurnOnce() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)
        val pane = composeRule.onNode(hasScrollAction())

        // What TalkBack does.
        pane.performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 400f) }
        composeRule.runOnIdle { assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage }) }

        pane.performMouseInput {
            moveTo(center)
            scroll(delta = 20f)
        }
        composeRule.runOnIdle {
            assertEquals(2, turns.size)
            assertEquals(2, turns.last().previousPage)
            assertEquals(state.primary.page?.number, turns.last().currentPage)
        }
    }

    // A cancelled drag, such as one the system takes for a gesture, still leaves the pane on the page it reached.
    @Test
    fun aCancelledDragReportsThePageItReached() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)

        composeRule.onNodeWithTag("scaffold").performTouchInput {
            down(Offset(center.x, 290f))
            repeat(4) { moveBy(Offset(0f, -90f), delayMillis = 50) }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scaffold").performTouchInput { cancel() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // A scroll that stays on its page isn't a turn.
    @Test
    fun aSmallScrollIsNotATurn() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)

        composeRule.onNode(hasScrollAction())
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 20f) }

        composeRule.runOnIdle { assertTrue(turns.isEmpty()) }
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = "w900dp-h600dp")
    fun singlePaneBarsAndActionAlignWithSinglePaneMaxWidth() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(singlePaneMaxWidth = 360.dp, dialogMaxWidth = 700.dp)) {
                Box(modifier = Modifier.size(width = 900.dp, height = 600.dp)) {
                    RisoScaffold(
                        primaryPane = { Box(modifier = Modifier.fillMaxWidth().height(20.dp).testTag("pane")) },
                        layoutMode = RisoLayoutMode.SinglePane,
                        topBar = { RisoTopBar(title = "Tasks", modifier = Modifier.testTag("top")) },
                        bottomBar = { RisoBanner(message = "Saved", modifier = Modifier.testTag("bottom")) },
                        floatingActionButton = {
                            RisoFloatingActionButton(onClick = {}, modifier = Modifier.testTag("fab")) { Text("Add") }
                        },
                    )
                }
            }
        }

        val pane = composeRule.onNodeWithTag("pane").getUnclippedBoundsInRoot()
        val top = composeRule.onNodeWithTag("top").getUnclippedBoundsInRoot()
        val bottom = composeRule.onNodeWithTag("bottom").getUnclippedBoundsInRoot()
        val fab = composeRule.onNodeWithTag("fab").getUnclippedBoundsInRoot()
        assertEquals(360f, pane.width.value, 0.5f)
        assertEquals(pane.left.value, top.left.value, 0.5f)
        assertEquals(pane.right.value, top.right.value, 0.5f)
        assertEquals(pane.left.value, bottom.left.value, 0.5f)
        assertEquals(pane.right.value, bottom.right.value, 0.5f)
        assertEquals(pane.right.value, fab.right.value, 0.5f)
    }

    @Test
    fun totalsFollowTheContentWithoutCountingAsATurn() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)
        composeRule.runOnIdle { repeat(20) { state.primary.nextPage() } }
        val last = composeRule.runOnIdle { checkNotNull(state.primary.page) }
        assertEquals(last.total, last.number)
        assertEquals(false, last.hasNext)
        val turnCount = turns.size

        composeRule.runOnIdle { contentHeight = 900.dp }

        composeRule.runOnIdle {
            val page = checkNotNull(state.primary.page)
            assertTrue("$page after $last", page.total < last.total)
            assertEquals(page.total, page.number)
            contentHeight = 50.dp
        }
        composeRule.runOnIdle {
            assertEquals(
                RisoPageInfo(number = 1, total = 1, hasPrevious = false, hasNext = false),
                state.primary.page,
            )
            assertEquals(turnCount, turns.size)
        }
    }

    @Test
    fun aPaneThatScrollsItselfHasNoPage() {
        isScrolling = false
        showScaffold(hasSecondary = false)

        composeRule.runOnIdle {
            assertNull(state.primary.page)
            state.primary.nextPage()
        }

        composeRule.runOnIdle { assertTrue(turns.isEmpty()) }
    }

    private fun showScaffold(modifier: Modifier = Modifier.fillMaxSize(), hasSecondary: Boolean = true) {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { Spacer(modifier = Modifier.height(contentHeight)) },
                    modifier = modifier.testTag("scaffold"),
                    layoutMode = layout,
                    scrollPanes = isScrolling,
                    pagingState = state,
                    onPageTurn = { turn ->
                        val pane = if (turn.pane == RisoPane.Primary) state.primary else state.secondary
                        assertEquals("the page is up to date in the callback", turn.currentPage, pane.page?.number)
                        turns += turn
                    },
                    secondaryPane = if (hasSecondary) {
                        { Spacer(modifier = Modifier.height(3000.dp)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}
