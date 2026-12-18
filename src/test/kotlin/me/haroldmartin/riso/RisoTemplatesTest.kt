package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class RisoTemplatesTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hiddenPaneRestoresSaveableStateWhenShownAgain() {
        val layoutMode = mutableStateOf(RisoLayoutMode.TwoPane)
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(900.dp, 600.dp)) {
                    RisoAdaptivePaneLayout(
                        layoutMode = layoutMode.value,
                        primaryPane = { Text("Primary") },
                        secondaryPane = {
                            val clicks = rememberSaveable { mutableIntStateOf(0) }
                            RisoButton(onClick = { clicks.intValue++ }) { Text("Secondary ${clicks.intValue}") }
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Secondary 0").performClick()
        composeRule.runOnIdle { layoutMode.value = RisoLayoutMode.SinglePane }
        composeRule.onNodeWithText("Secondary 1").assertDoesNotExist()
        composeRule.runOnIdle { layoutMode.value = RisoLayoutMode.TwoPane }

        composeRule.onNodeWithText("Secondary 1").assertIsDisplayed()
    }

    @Test
    fun visiblePaneKeepsRememberedStateWhenLayoutChanges() {
        val layoutMode = mutableStateOf(RisoLayoutMode.TwoPane)
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(900.dp, 600.dp)) {
                    RisoAdaptivePaneLayout(
                        layoutMode = layoutMode.value,
                        activePane = RisoPane.Secondary,
                        primaryPane = { Text("Primary") },
                        secondaryPane = {
                            val clicks = remember { mutableIntStateOf(0) }
                            RisoButton(onClick = { clicks.intValue++ }) { Text("Secondary ${clicks.intValue}") }
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Secondary 0").performClick()
        composeRule.runOnIdle { layoutMode.value = RisoLayoutMode.SinglePane }

        composeRule.onNodeWithText("Secondary 1").assertIsDisplayed()
        composeRule.onNodeWithText("Primary").assertDoesNotExist()
    }

    @Test
    fun singlePaneHonorsMaxWidth() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(singlePaneMaxWidth = 120.dp)) {
                Box(modifier = Modifier.size(300.dp, 400.dp)) {
                    RisoAdaptivePaneLayout(
                        primaryPane = { Box(modifier = Modifier.fillMaxWidth().height(10.dp).testTag("pane")) },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("pane").assertWidthIsEqualTo(120.dp)
    }

    @Test
    fun scaffoldHonorsMaxWidth() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                Box(modifier = Modifier.size(600.dp, 400.dp)) {
                    RisoScaffold(
                        primaryPane = { Box(modifier = Modifier.fillMaxWidth().height(10.dp).testTag("pane")) },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("pane").assertWidthIsEqualTo(200.dp)
    }

    @Test
    fun pickerDialogCapsItsWidth() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    modifier = Modifier.testTag("picker"),
                )
            }
        }

        composeRule.onNodeWithTag("picker").assertWidthIsEqualTo(200.dp)
    }

    @Test
    fun pickerDialogLeavesAnOutsideMargin() {
        var windowWidth = 0.dp
        composeRule.setContent {
            windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    modifier = Modifier.testTag("picker"),
                )
            }
        }

        val pickerWidth = composeRule.onNodeWithTag("picker").getBoundsInRoot().let { it.right - it.left }
        assertTrue(
            "$pickerWidth fills the window",
            pickerWidth <= windowWidth * RisoThemeDefaults.layout.dialogWidthFraction + 1.dp,
        )
    }

    // Text measurement needs native graphics; legacy graphics measures every label a few pixels wide.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun pickerActionsWrapInsteadOfSqueezingConfirm() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    confirmButton = { RisoButton(onClick = {}) { Text("Done") } },
                    dismissButton = {
                        RisoButton(onClick = {}) {
                            Text("Discard every change made in this dialog and return to the previous screen")
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Done").assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("Done", useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action
            ?.invoke(layouts)
        val doneLabel = layouts.single()
        assertEquals("Confirm's label wrapped", 1, doneLabel.lineCount)
        assertTrue(
            "Confirm's label was squeezed",
            doneLabel.size.width >= doneLabel.multiParagraph.intrinsics.maxIntrinsicWidth,
        )
    }

    @Test
    fun scaffoldLetsPanesScrollThemselves() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        LazyColumn {
                            items(count = 100) { index -> Text("Item $index") }
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Item 0").assertIsDisplayed()
    }

    @Test
    fun scaffoldActionNeverCoversPaneContent() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    floatingActionButton = {
                        RisoFloatingActionButton(onClick = {}, modifier = Modifier.testTag("action")) { Text("Add") }
                    },
                    primaryPane = {
                        repeat(times = 30) { index -> Text("Row $index") }
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            RisoButton(onClick = {}, modifier = Modifier.testTag("last")) { Text("Last") }
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithTag("last").performScrollTo().assertIsDisplayed()
        val last = composeRule.onNodeWithTag("last").getBoundsInRoot()
        val action = composeRule.onNodeWithTag("action").getBoundsInRoot()
        assertTrue("$last overlaps $action", last.bottom <= action.top)
    }

    @Test
    fun surfacesProvideTheirContentColor() {
        val inverse = RisoColors(
            background = Color.Black,
            surface = Color.Black,
            content = Color.White,
            outline = Color.White,
        )
        var cardContent = Color.Unspecified
        var surfaceContent = Color.Unspecified
        var pickerContent = Color.Unspecified
        composeRule.setContent {
            RisoTheme(colors = inverse) {
                // A surrounding provider must not leak into the card, which draws its own background.
                CompositionLocalProvider(LocalContentColor provides Color.Red) {
                    RisoCard { cardContent = LocalContentColor.current }
                }
                RisoSurface(backgroundColor = Color.White, contentColor = Color.Black) {
                    surfaceContent = LocalContentColor.current
                }
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = {},
                    primaryPane = { pickerContent = LocalContentColor.current },
                )
            }
        }

        composeRule.runOnIdle {
            assertEquals(Color.White, cardContent)
            assertEquals(Color.Black, surfaceContent)
            assertEquals(Color.White, pickerContent)
        }
    }
}
