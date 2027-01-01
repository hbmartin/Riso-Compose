package me.haroldmartin.riso

import android.app.Dialog
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.view.Window
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Constraints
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
        var windowHeight = 0.dp
        composeRule.setContent {
            windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.fillMaxSize().testTag("dialog"),
                ) {}
            }
        }

        val bounds = composeRule.onNodeWithTag("dialog").assertWidthIsEqualTo(200.dp).getBoundsInRoot()
        val height = bounds.bottom - bounds.top
        assertEquals(
            (windowHeight * RisoThemeDefaults.layout.dialogHeightFraction).value,
            height.value,
            1f,
        )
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
    fun defaultDialogFitsShortContentHeightWhileFillingWidth() {
        var windowHeight = 0.dp
        composeRule.setContent {
            windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.testTag("dialog"),
                ) {
                    Box(Modifier.height(120.dp))
                }
            }
        }

        val bounds = composeRule.onNodeWithTag("dialog")
            .assertWidthIsEqualTo(200.dp)
            .assertHeightIsEqualTo(120.dp)
            .getBoundsInRoot()
        val cap = windowHeight * RisoThemeDefaults.layout.dialogHeightFraction
        assertTrue("short dialog (${bounds.bottom - bounds.top}) should be shorter than cap ($cap)", 120.dp < cap)
    }

    @Test
    fun fillHeightDialogFillsHeightFractionWithShortContent() {
        var windowHeight = 0.dp
        val fraction = 0.75f
        composeRule.setContent {
            windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp, dialogHeightFraction = fraction)) {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.testTag("dialog"),
                    height = RisoDialogHeight.Fill,
                ) {
                    Box(Modifier.height(120.dp))
                }
            }
        }

        val bounds = composeRule.onNodeWithTag("dialog")
            .assertWidthIsEqualTo(200.dp)
            .getBoundsInRoot()
        val height = bounds.bottom - bounds.top
        assertEquals((windowHeight * fraction).value, height.value, 1f)
        assertTrue("fill dialog ($height) should exceed short content", height > 120.dp)
    }

    @Test
    fun contentSlotReceivesFiniteMaxHeightInFitContentMode() {
        var windowHeightPx = 0
        var received = Constraints()
        val fraction = 0.6f
        composeRule.setContent {
            windowHeightPx = LocalWindowInfo.current.containerSize.height
            RisoTheme(layout = RisoLayoutTokens(dialogHeightFraction = fraction)) {
                RisoDialog(onDismissRequest = {}) {
                    BoxWithConstraints {
                        received = constraints
                        Box(Modifier.height(80.dp))
                    }
                }
            }
        }

        composeRule.runOnIdle {
            assertTrue("content slot must receive a finite maxHeight", received.hasBoundedHeight)
            assertEquals(0, received.minHeight)
            assertEquals(windowHeightPx * fraction, received.maxHeight.toFloat(), 1f)
        }
    }

    @Test
    fun risoVerticalScrollHugsShortContentAndScrollsAtHeightCap() {
        val scrollState = ScrollState(initial = 0)
        assertScrollableDialogHugsShortAndCapsTall(scrollState = scrollState) { modifier ->
            modifier.risoVerticalScroll(scrollState)
        }
    }

    @Test
    fun verticalScrollHugsShortContentAndScrollsAtHeightCap() {
        val scrollState = ScrollState(initial = 0)
        assertScrollableDialogHugsShortAndCapsTall(scrollState = scrollState) { modifier ->
            modifier.verticalScroll(scrollState)
        }
    }

    private fun assertScrollableDialogHugsShortAndCapsTall(
        scrollState: ScrollState,
        applyScroll: @Composable (Modifier) -> Modifier,
    ) {
        val isTall = mutableStateOf(false)
        var windowHeight = 0.dp
        val fraction = 0.6f
        composeRule.setContent {
            windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
            RisoTheme(layout = RisoLayoutTokens(dialogHeightFraction = fraction)) {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.testTag("dialog"),
                ) {
                    Column(modifier = applyScroll(Modifier.fillMaxWidth())) {
                        val count = if (isTall.value) 30 else 2
                        repeat(count) { index ->
                            Text("Row $index", modifier = Modifier.height(48.dp))
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("dialog").assertHeightIsEqualTo(96.dp)
        composeRule.runOnIdle {
            assertEquals(0, scrollState.maxValue)
            assertFalse(scrollState.canScrollForward)
        }

        composeRule.runOnIdle { isTall.value = true }
        val cappedBounds = composeRule.onNodeWithTag("dialog").getBoundsInRoot()
        val cappedHeight = cappedBounds.bottom - cappedBounds.top
        assertEquals((windowHeight * fraction).value, cappedHeight.value, 1f)
        composeRule.runOnIdle { assertTrue(scrollState.canScrollForward) }

        composeRule.onNodeWithText("Row 29").performScrollTo().assertIsDisplayed()
        assertEquals(cappedBounds, composeRule.onNodeWithTag("dialog").getBoundsInRoot())
    }

    @Test
    fun lazyColumnHugsShortContentAndScrollsLazilyAtHeightCap() {
        val count = mutableIntStateOf(2)
        val composed = mutableSetOf<Int>()
        var windowHeight = 0.dp
        val fraction = 0.6f
        composeRule.setContent {
            windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
            RisoTheme(layout = RisoLayoutTokens(dialogHeightFraction = fraction)) {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.testTag("dialog"),
                ) {
                    LazyColumn(Modifier.fillMaxWidth().testTag("list")) {
                        items(count.intValue) { index ->
                            SideEffect { composed.add(index) }
                            Text("Item $index", modifier = Modifier.height(48.dp))
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("dialog").assertHeightIsEqualTo(96.dp)

        composeRule.runOnIdle { count.intValue = 100 }
        val cappedBounds = composeRule.onNodeWithTag("dialog").getBoundsInRoot()
        assertEquals((windowHeight * fraction).value, (cappedBounds.bottom - cappedBounds.top).value, 1f)
        composeRule.runOnIdle { assertFalse("off-screen item should not be composed", 99 in composed) }

        composeRule.onNodeWithTag("list").performScrollToIndex(99)
        composeRule.onNodeWithText("Item 99").assertIsDisplayed()
        assertEquals(cappedBounds, composeRule.onNodeWithTag("dialog").getBoundsInRoot())
    }

    @Test
    fun stickyFooterWithNonFillingWeightHugsShortContentAndPinsAtCap() {
        val isTall = mutableStateOf(false)
        var windowHeight = 0.dp
        val fraction = 0.6f
        composeRule.setContent {
            windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
            RisoTheme(layout = RisoLayoutTokens(dialogHeightFraction = fraction)) {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.testTag("dialog"),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .risoVerticalScroll(rememberScrollState()),
                        ) {
                            val rows = if (isTall.value) 30 else 2
                            repeat(rows) { index ->
                                Text("Field $index", modifier = Modifier.height(48.dp))
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(48.dp)) {
                            Text("Save")
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("dialog").assertHeightIsEqualTo(144.dp)

        composeRule.runOnIdle { isTall.value = true }
        val cappedBounds = composeRule.onNodeWithTag("dialog").getBoundsInRoot()
        assertEquals((windowHeight * fraction).value, (cappedBounds.bottom - cappedBounds.top).value, 1f)
        val footerBounds = composeRule.onNodeWithText("Save").assertIsDisplayed().getBoundsInRoot()

        composeRule.onNodeWithText("Field 29").performScrollTo().assertIsDisplayed()
        assertEquals(cappedBounds, composeRule.onNodeWithTag("dialog").getBoundsInRoot())
        assertEquals(footerBounds, composeRule.onNodeWithText("Save").getBoundsInRoot())
    }

    @Test
    fun callerHeightInCapFurtherLimitsFitContentDialog() {
        val isTall = mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.heightIn(max = 180.dp).testTag("dialog"),
                ) {
                    Column(Modifier.fillMaxWidth().risoVerticalScroll(rememberScrollState())) {
                        val rows = if (isTall.value) 20 else 2
                        repeat(rows) { index ->
                            Text("Entry $index", modifier = Modifier.height(48.dp))
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("dialog").assertHeightIsEqualTo(96.dp)
        composeRule.runOnIdle { isTall.value = true }
        composeRule.onNodeWithTag("dialog").assertHeightIsEqualTo(180.dp)
        composeRule.onNodeWithText("Entry 19").performScrollTo().assertIsDisplayed()
    }

    // A device measures the window's content twice: with the room the window can take, then with the size it got.
    @Test
    fun dialogKeepsItsContentHeightWhenItsWindowIsSized() {
        lateinit var window: Window
        val contentHeight = mutableStateOf(120.dp)
        composeRule.setContent {
            RisoTheme {
                RisoDialog(onDismissRequest = {}, modifier = Modifier.testTag("dialog")) {
                    window = (LocalView.current.parent as DialogWindowProvider).window
                    Box(Modifier.height(contentHeight.value))
                }
            }
        }

        for (height in listOf(120.dp, 200.dp, 90.dp)) {
            composeRule.runOnIdle { contentHeight.value = height }
            composeRule.waitForIdle()
            composeRule.runOnIdle { window.sizeLikeADevice() }
            composeRule.onNodeWithTag("dialog").assertHeightIsEqualTo(height)
        }
    }

    // A window that changes size also moves, since it's centered, and Android animates the move.
    @Test
    fun dialogWindowKeepsItsSizeWhenItsContentChangesHeight() {
        lateinit var window: Window
        val contentHeight = mutableStateOf(120.dp)
        composeRule.setContent {
            RisoTheme {
                RisoDialog(onDismissRequest = {}, modifier = Modifier.testTag("dialog")) {
                    window = (LocalView.current.parent as DialogWindowProvider).window
                    Box(Modifier.height(contentHeight.value))
                }
            }
        }

        val heights = listOf(120.dp, 200.dp, 90.dp).map { height ->
            composeRule.runOnIdle { contentHeight.value = height }
            composeRule.waitForIdle()
            composeRule.runOnIdle {
                window.sizeLikeADevice()
                window.decorView.height
            }
        }

        assertEquals("the window's heights", 1, heights.toSet().size)
    }

    @Test
    fun dialogWindowKeepsFullLayoutAcrossRecomposition() {
        lateinit var window: Window
        val contentHeight = mutableStateOf(120.dp)
        val heightMode = mutableStateOf(RisoDialogHeight.FitContent)
        composeRule.setContent {
            RisoTheme {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.testTag("dialog"),
                    height = heightMode.value,
                ) {
                    window = (LocalView.current.parent as DialogWindowProvider).window
                    Box(Modifier.height(contentHeight.value))
                }
            }
        }

        // Even if the platform or Compose resets window attributes before recomposition, RisoDialog restores them.
        composeRule.runOnIdle {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            heightMode.value = RisoDialogHeight.Fill
        }
        composeRule.runOnIdle {
            assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, window.attributes.width)
            assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, window.attributes.height)
            heightMode.value = RisoDialogHeight.FitContent
            contentHeight.value = 150.dp
        }
        composeRule.runOnIdle { window.sizeLikeADevice() }
        composeRule.onNodeWithTag("dialog").assertHeightIsEqualTo(150.dp)
    }

    // A dialog is a window of its own, whatever the arrangement of the screen that opened it.
    @Test
    fun aDialogIsNotAPaneOfTheScreenThatOpenedIt() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { Text("List " + LocalRisoPaneArrangement.current.name) },
                    secondaryPane = {
                        RisoDialog(onDismissRequest = {}) {
                            Text("Dialog " + LocalRisoPaneArrangement.current.name)
                        }
                    },
                    layoutMode = RisoLayoutMode.TwoPane,
                )
            }
        }
        composeRule.onNodeWithText("List SideBySide").assertExists()
        composeRule.onNodeWithText("Dialog Single").assertExists()
    }

    @Test
    fun backAndOutsideTapsRequestDismissalOnceEach() {
        lateinit var window: Window
        var requests = 0
        composeRule.setContent {
            RisoTheme {
                RisoDialog(onDismissRequest = { requests++ }) {
                    window = (LocalView.current.parent as DialogWindowProvider).window
                    Box(Modifier.height(120.dp))
                }
            }
        }
        composeRule.runOnIdle {
            window.tap(window.decorView.width / 2f, window.decorView.height / 2f)
            assertEquals(0, requests)
            // Above the surface, inside its horizontal span.
            window.tap(window.decorView.width / 2f, 2f)
            assertEquals(1, requests)
            window.tap(2f, 2f)
            assertEquals(2, requests)
            @Suppress("DEPRECATION")
            (window.callback as Dialog).onBackPressed()
            assertEquals(3, requests)
        }
    }

    @Test
    fun boundedListScrollsIndependentlyOfCustomFooter() {
        var clicked = false
        var contentColor: Color? = null
        val composed = mutableSetOf<Int>()
        composeRule.setContent {
            RisoTheme(colors = RisoColors(content = Color.Blue)) {
                RisoDialog(
                    onDismissRequest = {},
                    modifier = Modifier.size(200.dp, 240.dp),
                    height = RisoDialogHeight.Fill,
                ) {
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

    // What ViewRootImpl does with a window: measure, take that size unless the window fills the display, measure again.
    private fun Window.sizeLikeADevice() {
        val display = decorView.resources.displayMetrics
        decorView.measure(
            rootMeasureSpec(available = display.widthPixels, requested = attributes.width),
            rootMeasureSpec(available = display.heightPixels, requested = attributes.height),
        )
        val frameWidth = decorView.measuredWidth
        val frameHeight = decorView.measuredHeight
        decorView.measure(
            rootMeasureSpec(available = frameWidth, requested = attributes.width),
            rootMeasureSpec(available = frameHeight, requested = attributes.height),
        )
        decorView.layout(0, 0, decorView.measuredWidth, decorView.measuredHeight)
    }

    private fun rootMeasureSpec(available: Int, requested: Int): Int = when (requested) {
        ViewGroup.LayoutParams.MATCH_PARENT -> MeasureSpec.makeMeasureSpec(available, MeasureSpec.EXACTLY)
        ViewGroup.LayoutParams.WRAP_CONTENT -> MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST)
        else -> MeasureSpec.makeMeasureSpec(requested, MeasureSpec.EXACTLY)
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
