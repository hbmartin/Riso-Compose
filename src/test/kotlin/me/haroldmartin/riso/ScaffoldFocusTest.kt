package me.haroldmartin.riso

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Where a scaffold's focus is, which decides what keeps its room above the soft keyboard.
@RunWith(AndroidJUnit4::class)
class ScaffoldFocusTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun thePartWithTheFocusInsideItIsTheOneReported() {
        val focus = ScaffoldFocus()
        var focusManager: FocusManager? = null
        composeRule.setContent {
            focusManager = LocalFocusManager.current
            Column {
                Box(modifier = Modifier.scaffoldFocus(focus, ScaffoldArea.TopBar)) {
                    Box(modifier = Modifier.testTag("bar").size(48.dp).focusable())
                }
                Box(modifier = Modifier.scaffoldFocus(focus, ScaffoldArea.PrimaryPane)) {
                    Box(modifier = Modifier.testTag("pane").size(48.dp).focusable())
                }
            }
        }
        composeRule.runOnIdle { assertNull(focus.area) }

        composeRule.onNodeWithTag("bar").requestFocus().assertIsFocused()
        composeRule.runOnIdle { assertEquals(ScaffoldArea.TopBar, focus.area) }

        composeRule.onNodeWithTag("pane").requestFocus().assertIsFocused()
        composeRule.runOnIdle { assertEquals(ScaffoldArea.PrimaryPane, focus.area) }

        composeRule.runOnIdle { focusManager?.clearFocus() }
        composeRule.runOnIdle { assertNull(focus.area) }
    }

    @Test
    fun aPartThatLeavesWithTheFocusInsideItNoLongerHasIt() {
        val focus = ScaffoldFocus()
        var isShown by mutableStateOf(true)
        composeRule.setContent {
            if (isShown) {
                Box(modifier = Modifier.scaffoldFocus(focus, ScaffoldArea.BottomBar)) {
                    Box(modifier = Modifier.testTag("bar").size(48.dp).focusable())
                }
            }
        }
        composeRule.onNodeWithTag("bar").requestFocus().assertIsFocused()
        composeRule.runOnIdle { assertEquals(ScaffoldArea.BottomBar, focus.area) }

        composeRule.runOnIdle { isShown = false }

        composeRule.runOnIdle { assertNull(focus.area) }
    }

    @Test
    fun aPartThatBecomesAnotherOneTakesItsFocusAlong() {
        val focus = ScaffoldFocus()
        var area by mutableStateOf(ScaffoldArea.PrimaryPane)
        composeRule.setContent {
            Box(modifier = Modifier.scaffoldFocus(focus, area)) {
                Box(modifier = Modifier.testTag("pane").size(48.dp).focusable())
            }
        }
        composeRule.onNodeWithTag("pane").requestFocus().assertIsFocused()
        composeRule.runOnIdle { assertEquals(ScaffoldArea.PrimaryPane, focus.area) }

        composeRule.runOnIdle { area = ScaffoldArea.SecondaryPane }

        composeRule.runOnIdle { assertEquals(ScaffoldArea.SecondaryPane, focus.area) }
    }

    @Test
    fun aPartThatLostTheFocusDoesNotTakeItFromThePartThatGotIt() {
        val focus = ScaffoldFocus()

        focus.enter(ScaffoldArea.Action)
        focus.leave(ScaffoldArea.TopBar)
        assertEquals(ScaffoldArea.Action, focus.area)

        focus.leave(ScaffoldArea.Action)
        assertNull(focus.area)
    }

    @Test
    fun redirectingDuringFocusLossClearsThePreviouslyFocusedArea() {
        val tracked = ScaffoldFocus()
        val requestSecond = FocusRequester()
        val requestOutside = FocusRequester()
        var redirectArmed = false
        composeRule.setContent {
            Column {
                Box(modifier = Modifier.scaffoldFocus(tracked, ScaffoldArea.PrimaryPane)) {
                    Box(
                        modifier = Modifier
                            .testTag("first")
                            .size(48.dp)
                            .onFocusChanged {
                                if (!it.isFocused && redirectArmed) requestOutside.requestFocus()
                            }
                            .focusable(),
                    )
                }
                Box(modifier = Modifier.scaffoldFocus(tracked, ScaffoldArea.SecondaryPane)) {
                    Box(
                        modifier = Modifier.size(48.dp).focusRequester(requestSecond).focusable(),
                    )
                }
                Box(
                    modifier = Modifier.testTag("outside").size(48.dp).focusRequester(requestOutside).focusable(),
                )
            }
        }
        composeRule.onNodeWithTag("first").requestFocus().assertIsFocused()
        composeRule.runOnIdle {
            assertEquals(ScaffoldArea.PrimaryPane, tracked.area)
            redirectArmed = true
            requestSecond.requestFocus()
        }
        composeRule.onNodeWithTag("outside").assertIsFocused()
        composeRule.runOnIdle { assertNull(tracked.area) }
    }
}
