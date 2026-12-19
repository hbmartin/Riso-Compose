package me.haroldmartin.riso

import android.app.Dialog
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Window
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dialogCapsItsWidth() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.testTag("dialog"),
                ) {}
            }
        }

        composeRule.onNodeWithTag("dialog").assertWidthIsEqualTo(200.dp)
    }

    @Test
    fun dialogLeavesAnOutsideMargin() {
        var windowWidth = 0.dp
        composeRule.setContent {
            windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
            RisoTheme {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.testTag("dialog"),
                ) {}
            }
        }

        val dialogWidth = composeRule.onNodeWithTag("dialog").getBoundsInRoot().let { it.right - it.left }
        assertTrue(
            "$dialogWidth fills the window",
            dialogWidth <= windowWidth * RisoThemeDefaults.layout.dialogWidthFraction + 1.dp,
        )
    }

    @Test
    fun dialogCapsACallerFillMaxSize() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.fillMaxSize().testTag("dialog"),
                ) {}
            }
        }

        composeRule.onNodeWithTag("dialog").assertWidthIsEqualTo(200.dp)
    }

    @Test
    fun dialogTakesASmallerSizeFromTheCaller() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.width(120.dp).height(160.dp).testTag("dialog"),
                ) {}
            }
        }

        composeRule.onNodeWithTag("dialog")
            .assertWidthIsEqualTo(120.dp)
            .assertHeightIsEqualTo(160.dp)
    }

    @Test
    fun backAndOutsideTapsRequestDismissalOnceEach() {
        lateinit var window: Window
        var requests = 0
        composeRule.setContent {
            RisoTheme {
                RisoDialog(onDismissRequest = { requests++ }) {
                    window = (LocalView.current.parent as DialogWindowProvider).window
                }
            }
        }
        composeRule.runOnIdle {
            window.tap(window.decorView.width / 2f, window.decorView.height / 2f)
            assertEquals(0, requests)
            window.tap(2f, 2f)
            assertEquals(1, requests)
            @Suppress("DEPRECATION")
            (window.callback as Dialog).onBackPressed()
            assertEquals(2, requests)
        }
    }

    @Test
    fun boundedListScrollsIndependentlyOfCustomFooter() {
        var clicked = false
        var contentColor: Color? = null
        val composed = mutableSetOf<Int>()
        composeRule.setContent {
            RisoTheme(colors = RisoColors(content = Color.Blue)) {
                RisoDialog(onDismissRequest = {}, modifier = Modifier.size(200.dp, 240.dp)) {
                    contentColor = LocalContentColor.current
                    Column(Modifier.fillMaxSize().padding(12.dp)) {
                        LazyColumn(Modifier.weight(1f).testTag("list")) {
                            items(500) { index ->
                                SideEffect { composed.add(index) }
                                Text("Item $index", Modifier.height(48.dp))
                            }
                        }
                        RisoLink("Finish", onClick = { clicked = true })
                    }
                }
            }
        }
        val footer = composeRule.onNodeWithText("Finish").assertIsDisplayed().getBoundsInRoot()
        composeRule.runOnIdle {
            assertEquals(Color.Blue, contentColor)
            assertFalse(499 in composed)
        }
        composeRule.onNodeWithTag("list").performScrollToIndex(499)
        composeRule.onNodeWithText("Item 499").assertIsDisplayed()
        assertEquals(footer, composeRule.onNodeWithText("Finish").getBoundsInRoot())
        composeRule.onNodeWithText("Finish").performClick()
        composeRule.runOnIdle { assertTrue(clicked) }
    }

    // Sends a whole tap through the dialog, as the platform delivers it, so the dialog's outside-tap handling runs.
    private fun Window.tap(x: Float, y: Float) {
        val time = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            val event = MotionEvent.obtain(time, time, action, x, y, 0)
            callback.dispatchTouchEvent(event)
            event.recycle()
        }
    }

}
