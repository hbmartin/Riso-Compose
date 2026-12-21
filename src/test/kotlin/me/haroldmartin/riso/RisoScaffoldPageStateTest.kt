package me.haroldmartin.riso

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoScaffoldPageStateTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun routesTurnsToEachPaneAndRestoresHiddenPaneWithoutATurn() {
        val state = RisoScaffoldPagingState()
        val turns = mutableListOf<RisoPageTurn>()
        val layout = mutableStateOf(RisoLayoutMode.TwoPane)
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { Spacer(Modifier.height(3000.dp)) },
                    pagingState = state,
                    layoutMode = layout.value,
                    onPageTurn = { turn ->
                        val paneState = if (turn.pane == RisoPane.Primary) state.primary else state.secondary
                        assertEquals(turn.currentPage, paneState.page?.number)
                        turns.add(turn)
                    },
                ) { Spacer(Modifier.height(3000.dp)) }
            }
        }
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(1, state.secondary.page?.number)
            state.primary.previousPage()
            state.primary.nextPage()
            state.primary.nextPage()
            state.secondary.nextPage()
        }
        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(2, state.secondary.page?.number)
            assertEquals(
                listOf(RisoPageTurn(1, 2, RisoPane.Primary), RisoPageTurn(2, 3, RisoPane.Primary)),
                turns.filter { it.pane == RisoPane.Primary },
            )
            assertEquals(listOf(RisoPageTurn(1, 2, RisoPane.Secondary)), turns.filter { it.pane == RisoPane.Secondary })
            layout.value = RisoLayoutMode.SinglePane
        }
        composeRule.runOnIdle {
            assertNull(state.secondary.page)
            layout.value = RisoLayoutMode.TwoPane
        }
        composeRule.runOnIdle {
            assertEquals(2, state.secondary.page?.number)
            assertEquals(3, turns.size)
        }
    }
}
