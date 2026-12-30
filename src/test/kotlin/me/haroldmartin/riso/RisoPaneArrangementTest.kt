package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

// Where the panes go in each arrangement, and which arrangement Auto chooses. The layout is 501 by 300 with a gap of
// 21, so two panes share an odd length and a centered pane is half a pixel off center.
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h1600dp-port-mdpi")
class RisoPaneArrangementTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var layoutMode by mutableStateOf(RisoLayoutMode.Stacked)

    @Test
    fun stackedPanesShareTheHeightAndKeepTheSinglePaneWidth() {
        showFilledPanes(direction = LayoutDirection.Ltr)

        assertEquals(DpRect(left = 151.dp, top = 0.dp, right = 351.dp, bottom = 139.dp), paneBounds("primary"))
        assertEquals(DpRect(left = 151.dp, top = 160.dp, right = 351.dp, bottom = 300.dp), paneBounds("secondary"))
    }

    @Test
    fun stackedPanesAreCenteredTheSameWayInRightToLeft() {
        showFilledPanes(direction = LayoutDirection.Rtl)

        assertEquals(DpRect(left = 151.dp, top = 0.dp, right = 351.dp, bottom = 139.dp), paneBounds("primary"))
        assertEquals(DpRect(left = 151.dp, top = 160.dp, right = 351.dp, bottom = 300.dp), paneBounds("secondary"))
    }

    @Test
    fun primaryPaneFractionDividesTheHeightOfStackedPanes() {
        showFilledPanes(direction = LayoutDirection.Ltr, primaryPaneFraction = 0.25f)

        assertEquals(DpRect(left = 151.dp, top = 0.dp, right = 351.dp, bottom = 70.dp), paneBounds("primary"))
        assertEquals(DpRect(left = 151.dp, top = 91.dp, right = 351.dp, bottom = 300.dp), paneBounds("secondary"))
    }

    @Test
    fun primaryPaneFractionDividesTheWidthOfPanesSideBySide() {
        layoutMode = RisoLayoutMode.TwoPane
        showFilledPanes(direction = LayoutDirection.Ltr, primaryPaneFraction = 0.25f)

        assertEquals(DpRect(left = 0.dp, top = 0.dp, right = 120.dp, bottom = 300.dp), paneBounds("primary"))
        assertEquals(DpRect(left = 141.dp, top = 0.dp, right = 501.dp, bottom = 300.dp), paneBounds("secondary"))
    }

    @Test
    fun primaryPaneFractionStartsFromTheRightInRightToLeft() {
        layoutMode = RisoLayoutMode.TwoPane
        showFilledPanes(direction = LayoutDirection.Rtl, primaryPaneFraction = 0.25f)

        assertEquals(DpRect(left = 381.dp, top = 0.dp, right = 501.dp, bottom = 300.dp), paneBounds("primary"))
        assertEquals(DpRect(left = 0.dp, top = 0.dp, right = 360.dp, bottom = 300.dp), paneBounds("secondary"))
    }

    @Test
    fun maxContentWidthCentersPanesSideBySide() {
        layoutMode = RisoLayoutMode.TwoPane
        showFilledPanes(direction = LayoutDirection.Ltr, maxContentWidth = 300.dp)

        assertEquals(DpRect(left = 101.dp, top = 0.dp, right = 240.dp, bottom = 300.dp), paneBounds("primary"))
        assertEquals(DpRect(left = 261.dp, top = 0.dp, right = 401.dp, bottom = 300.dp), paneBounds("secondary"))
    }

    @Test
    fun maxContentWidthReplacesTheSinglePaneCap() {
        layoutMode = RisoLayoutMode.SinglePane
        showFilledPanes(direction = LayoutDirection.Ltr, maxContentWidth = 300.dp)
        assertEquals(DpRect(left = 101.dp, top = 0.dp, right = 401.dp, bottom = 300.dp), paneBounds("primary"))

        composeRule.runOnIdle { layoutMode = RisoLayoutMode.Stacked }
        assertEquals(DpRect(left = 101.dp, top = 0.dp, right = 401.dp, bottom = 139.dp), paneBounds("primary"))
        assertEquals(DpRect(left = 101.dp, top = 160.dp, right = 401.dp, bottom = 300.dp), paneBounds("secondary"))
    }

    @Test
    fun infiniteMaxContentWidthFillsTheLayout() {
        layoutMode = RisoLayoutMode.SinglePane
        showFilledPanes(direction = LayoutDirection.Ltr, maxContentWidth = Dp.Infinity)
        assertEquals(DpRect(left = 0.dp, top = 0.dp, right = 501.dp, bottom = 300.dp), paneBounds("primary"))

        composeRule.runOnIdle { layoutMode = RisoLayoutMode.Stacked }
        assertEquals(DpRect(left = 0.dp, top = 160.dp, right = 501.dp, bottom = 300.dp), paneBounds("secondary"))
    }

    @Test
    fun autoStacksAnAreaThatIsTallerThanWide() {
        val size = showAutoPanes(size = DpSize(width = 480.dp, height = 840.dp))
        val primary = composeRule.onNodeWithText("Main").getBoundsInRoot()
        val secondary = composeRule.onNodeWithText("Side").getBoundsInRoot()
        assertEquals(primary.left, secondary.left)
        assertEquals(true, secondary.top > primary.bottom)

        // One short of the height it needs, and then one short of the width.
        composeRule.runOnIdle { size.value = DpSize(width = 480.dp, height = 839.dp) }
        composeRule.onNodeWithText("Side").assertDoesNotExist()
        composeRule.runOnIdle { size.value = DpSize(width = 479.dp, height = 840.dp) }
        composeRule.onNodeWithText("Side").assertDoesNotExist()
    }

    @Test
    fun autoPutsPanesSideBySideInASquareOrWiderArea() {
        showAutoPanes(size = DpSize(width = 900.dp, height = 900.dp))

        val primary = composeRule.onNodeWithText("Main").getBoundsInRoot()
        val secondary = composeRule.onNodeWithText("Side").getBoundsInRoot()
        assertEquals(primary.top, secondary.top)
        assertEquals(true, secondary.left > primary.right)
    }

    @Test
    fun autoNeverStacksWhenTheBreakpointIsInfinite() {
        showAutoPanes(
            size = DpSize(width = 900.dp, height = 1000.dp),
            layout = RisoLayoutTokens(stackedPaneBreakpoint = Dp.Infinity),
        )

        val primary = composeRule.onNodeWithText("Main").getBoundsInRoot()
        val secondary = composeRule.onNodeWithText("Side").getBoundsInRoot()
        assertEquals(primary.top, secondary.top)
    }

    // A height without a limit, as inside a scrolling column, can't be compared with the width.
    @Test
    fun autoDoesNotStackAnAreaOfUnboundedHeight() {
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.width(900.dp).wrapContentHeight(unbounded = true)) {
                    RisoAdaptivePaneLayout(primaryPane = { Text("Main") }, secondaryPane = { Text("Side") })
                }
            }
        }

        val primary = composeRule.onNodeWithText("Main").getBoundsInRoot()
        val secondary = composeRule.onNodeWithText("Side").getBoundsInRoot()
        assertEquals(primary.top, secondary.top)
    }

    @Test
    fun panesKeepStateAndFocusBetweenSideBySideAndStacked() {
        layoutMode = RisoLayoutMode.TwoPane
        composeRule.setContent {
            RisoTheme {
                RisoAdaptivePaneLayout(
                    layoutMode = layoutMode,
                    primaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Name",
                            modifier = Modifier.testTag("field"),
                        )
                    },
                    secondaryPane = {
                        val clicks = remember { mutableIntStateOf(0) }
                        RisoButton(onClick = { clicks.intValue++ }) { Text("Side ${clicks.intValue}") }
                    },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        composeRule.onNodeWithText("Side 0").performClick()
        field.requestFocus()
        field.performTextInput("Milk")

        composeRule.runOnIdle { layoutMode = RisoLayoutMode.Stacked }
        composeRule.onNodeWithText("Side 1").assertIsDisplayed()
        field.assertIsFocused().performTextInput(" and eggs")

        composeRule.runOnIdle { layoutMode = RisoLayoutMode.TwoPane }
        composeRule.onNodeWithText("Side 1").assertIsDisplayed()
        field.assertIsFocused().assertTextContains("Milk and eggs")
    }

    @Test
    fun stackedLayoutShowsOnePaneWithoutASecondaryPane() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(singlePaneMaxWidth = 200.dp)) {
                RisoAdaptivePaneLayout(
                    modifier = Modifier.size(width = 501.dp, height = 300.dp).testTag("layout"),
                    layoutMode = RisoLayoutMode.Stacked,
                    primaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("primary")) },
                )
            }
        }

        assertEquals(DpRect(left = 151.dp, top = 0.dp, right = 351.dp, bottom = 300.dp), paneBounds("primary"))
    }

    @Test
    fun scaffoldBarsAreAsWideAsStackedPanes() {
        var maxContentWidth by mutableStateOf(Dp.Unspecified)
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(singlePaneMaxWidth = 300.dp, screenPadding = 10.dp)) {
                RisoScaffold(
                    modifier = Modifier.testTag("layout"),
                    scrollPanes = false,
                    topBar = { Box(modifier = Modifier.fillMaxWidth().height(20.dp).testTag("bar")) },
                    maxContentWidth = maxContentWidth,
                    primaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("primary")) },
                    secondaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("secondary")) },
                )
            }
        }
        // The window is taller than wide, so Auto stacks the panes, and each stops at the single pane's width.
        val bar = paneBounds("bar")
        assertEquals(300.dp, bar.right - bar.left)
        assertEquals(bar.left, paneBounds("primary").left)
        assertEquals(bar.right, paneBounds("secondary").right)
        assertEquals(true, paneBounds("secondary").top > paneBounds("primary").bottom)

        composeRule.runOnIdle { maxContentWidth = Dp.Infinity }
        val layout = composeRule.onNodeWithTag("layout").getBoundsInRoot()
        val filled = paneBounds("bar")
        assertEquals(layout.right - layout.left - 20.dp, filled.right - filled.left)
        assertEquals(filled.left, paneBounds("primary").left)
        assertEquals(filled.right, paneBounds("secondary").right)
    }

    @Test
    fun paneSizesOutOfRangeAreRefused() {
        for (fraction in listOf(0f, 1f, -0.5f, Float.NaN)) {
            assertThrows(IllegalArgumentException::class.java) {
                requirePaneSizes(primaryPaneFraction = fraction, maxContentWidth = Dp.Unspecified)
            }
        }
        for (width in listOf(0.dp, (-1).dp)) {
            assertThrows(IllegalArgumentException::class.java) {
                requirePaneSizes(primaryPaneFraction = 0.5f, maxContentWidth = width)
            }
        }
        requirePaneSizes(primaryPaneFraction = 0.5f, maxContentWidth = Dp.Infinity)
    }

    // A parent that asks how large the layout wants to be gets the size at which each pane fits its share.
    @Test
    fun intrinsicSizesUseTheSameSplitAsMeasuring() {
        var arrangement by mutableStateOf(PaneArrangement.SideBySide)
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(paneGap = 21.dp)) {
                Box(modifier = Modifier.width(IntrinsicSize.Min).height(IntrinsicSize.Min).testTag("layout")) {
                    PaneLayout(
                        arrangement = arrangement,
                        activePane = RisoPane.Primary,
                        primaryPaneFraction = 0.25f,
                        maxWidth = Dp.Infinity,
                        primaryPane = { Box(modifier = Modifier.size(width = 50.dp, height = 40.dp)) },
                        secondaryPane = { Box(modifier = Modifier.size(width = 90.dp, height = 30.dp)) },
                    )
                }
            }
        }
        // Side by side, the primary pane needs 200 for its quarter to be 50. Both panes are as tall as the taller.
        assertEquals(DpSize(width = 221.dp, height = 40.dp), layoutSize())

        // Stacked, the primary pane needs 160 for its quarter to be 40. Both panes are as wide as the wider.
        composeRule.runOnIdle { arrangement = PaneArrangement.Stacked }
        assertEquals(DpSize(width = 90.dp, height = 181.dp), layoutSize())

        composeRule.runOnIdle { arrangement = PaneArrangement.Single }
        assertEquals(DpSize(width = 50.dp, height = 40.dp), layoutSize())
    }

    @Test
    fun autoRespectsFiniteMaxContentWidth() {
        var area by mutableStateOf(DpSize(width = 1000.dp, height = 900.dp))
        composeRule.setContent {
            RisoTheme {
                RisoAdaptivePaneLayout(
                    modifier = Modifier.size(area).testTag("layout"),
                    maxContentWidth = 500.dp,
                    primaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("primary")) },
                    secondaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("secondary")) },
                )
            }
        }
        // Capped to 500 by 900, Auto stacks instead of cramming two panes side by side into 500dp.
        val primary = paneBounds("primary")
        val secondary = paneBounds("secondary")
        assertEquals(500.dp, primary.right - primary.left)
        assertEquals(primary.left, secondary.left)
        assertEquals(true, secondary.top > primary.bottom)

        // Capped to 500 by 600, Auto falls back to a single pane.
        composeRule.runOnIdle { area = DpSize(width = 1000.dp, height = 600.dp) }
        composeRule.onNodeWithTag("secondary").assertDoesNotExist()
        assertEquals(500.dp, paneBounds("primary").right - paneBounds("primary").left)
    }

    @Test
    fun scaffoldAutoRespectsFiniteMaxContentWidth() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                RisoScaffold(
                    modifier = Modifier.size(width = 1000.dp, height = 900.dp).testTag("layout"),
                    scrollPanes = false,
                    maxContentWidth = 500.dp,
                    primaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("primary")) },
                    secondaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("secondary")) },
                )
            }
        }

        val primary = paneBounds("primary")
        val secondary = paneBounds("secondary")
        assertEquals(500.dp, primary.right - primary.left)
        assertEquals(primary.left, secondary.left)
        assertEquals(true, secondary.top > primary.bottom)
    }

    @Test
    fun intrinsicQueriesHandleTinyPrimaryPaneFractionWithoutOverflow() {
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.width(IntrinsicSize.Min).height(IntrinsicSize.Min).testTag("layout")) {
                    PaneLayout(
                        arrangement = PaneArrangement.SideBySide,
                        activePane = RisoPane.Primary,
                        primaryPaneFraction = Float.MIN_VALUE,
                        maxWidth = Dp.Infinity,
                        primaryPane = { Box(modifier = Modifier.size(width = 50.dp, height = 40.dp)) },
                        secondaryPane = { Box(modifier = Modifier.size(width = 90.dp, height = 30.dp)) },
                    )
                }
            }
        }

        assertEquals(true, layoutSize().width > 0.dp)
    }

    private fun layoutSize(): DpSize {
        val bounds = composeRule.onNodeWithTag("layout").getBoundsInRoot()
        return DpSize(width = bounds.right - bounds.left, height = bounds.bottom - bounds.top)
    }

    private fun showFilledPanes(
        direction: LayoutDirection,
        primaryPaneFraction: Float = 0.5f,
        maxContentWidth: Dp = Dp.Unspecified,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme(layout = RisoLayoutTokens(singlePaneMaxWidth = 200.dp, paneGap = 21.dp)) {
                    RisoAdaptivePaneLayout(
                        modifier = Modifier.size(width = 501.dp, height = 300.dp).testTag("layout"),
                        layoutMode = layoutMode,
                        primaryPaneFraction = primaryPaneFraction,
                        maxContentWidth = maxContentWidth,
                        primaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("primary")) },
                        secondaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("secondary")) },
                    )
                }
            }
        }
    }

    private fun showAutoPanes(
        size: DpSize,
        layout: RisoLayoutTokens = RisoThemeDefaults.layout,
    ): androidx.compose.runtime.MutableState<DpSize> {
        val area = mutableStateOf(size)
        composeRule.setContent {
            RisoTheme(layout = layout) {
                RisoAdaptivePaneLayout(
                    modifier = Modifier.size(area.value),
                    primaryPane = { Text("Main") },
                    secondaryPane = { Text("Side") },
                )
            }
        }
        return area
    }

    // Relative to the layout, which the test's root can place anywhere.
    private fun paneBounds(tag: String): DpRect {
        val layout = composeRule.onNodeWithTag("layout").getBoundsInRoot()
        val pane = composeRule.onNodeWithTag(tag).getBoundsInRoot()
        return DpRect(
            left = pane.left - layout.left,
            top = pane.top - layout.top,
            right = pane.right - layout.left,
            bottom = pane.bottom - layout.top,
        )
    }
}
