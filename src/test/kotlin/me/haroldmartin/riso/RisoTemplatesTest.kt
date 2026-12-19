package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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
    fun removedSecondaryPaneForgetsItsSavedState() {
        val hasSecondary = mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(900.dp, 600.dp)) {
                    RisoAdaptivePaneLayout(
                        layoutMode = RisoLayoutMode.TwoPane,
                        primaryPane = { Text("Primary") },
                        secondaryPane = if (hasSecondary.value) {
                            {
                                val clicks = rememberSaveable { mutableIntStateOf(0) }
                                RisoButton(onClick = { clicks.intValue++ }) { Text("Secondary ${clicks.intValue}") }
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Secondary 0").performClick()
        composeRule.onNodeWithText("Secondary 1").assertIsDisplayed()
        composeRule.runOnIdle { hasSecondary.value = false }
        composeRule.onNodeWithText("Secondary 1").assertDoesNotExist()
        composeRule.runOnIdle { hasSecondary.value = true }

        composeRule.onNodeWithText("Secondary 0").assertIsDisplayed()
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
    fun shortScaffoldKeepsTheActionAtFullSize() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 300.dp, height = 50.dp)) {
                    RisoScaffold(
                        floatingActionButton = {
                            RisoFloatingActionButton(onClick = {}, modifier = Modifier.testTag("action")) {
                                Text("Add")
                            }
                        },
                        primaryPane = { Text("Pane") },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("action").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun scaffoldGapsTheActionOnlyWhenItShows() {
        val action = mutableStateOf<(@Composable () -> Unit)?>(null)
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    floatingActionButton = action.value,
                    primaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("pane")) },
                )
            }
        }
        val withoutAction = composeRule.onNodeWithTag("pane").getBoundsInRoot()

        composeRule.runOnIdle { action.value = {} }
        assertEquals(withoutAction, composeRule.onNodeWithTag("pane").getBoundsInRoot())

        composeRule.runOnIdle {
            action.value = {
                RisoFloatingActionButton(onClick = {}, modifier = Modifier.testTag("action")) { Text("Add") }
            }
        }
        val pane = composeRule.onNodeWithTag("pane").getBoundsInRoot()
        val shown = composeRule.onNodeWithTag("action").getBoundsInRoot()
        assertEquals(RisoThemeDefaults.spacing.medium, shown.top - pane.bottom)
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
                    title = "Picker",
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
