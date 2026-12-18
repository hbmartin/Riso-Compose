package me.haroldmartin.riso

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.window.Dialog
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoHideSystemBarsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hidesInsideDialogAndDisposesCleanly() {
        val isShown = mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                if (isShown.value) {
                    Dialog(onDismissRequest = {}) {
                        RisoHideSystemBars()
                        Text("Preview")
                    }
                }
            }
        }

        composeRule.onNodeWithText("Preview").assertIsDisplayed()
        composeRule.runOnIdle { isShown.value = false }
        composeRule.onNodeWithText("Preview").assertDoesNotExist()
    }

    @Test
    fun outsideDialogDoesNothing() {
        composeRule.setContent {
            RisoTheme {
                RisoHideSystemBars()
                Text("Screen")
            }
        }

        composeRule.onNodeWithText("Screen").assertIsDisplayed()
    }
}
