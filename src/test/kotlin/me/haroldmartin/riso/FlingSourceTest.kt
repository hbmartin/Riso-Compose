package me.haroldmartin.riso

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.withoutVisualEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.currentCoroutineContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// A scaffold pane wraps the overscroll effects of the lists in it, which mustn't change what those effects do.
@RunWith(AndroidJUnit4::class)
class FlingSourceTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aListInAPaneKeepsTheCallersOverscrollEffect() {
        val effect = RecordingEffect()
        showList(factory = RecordingFactory(effect))

        composeRule.runOnIdle { assertTrue("the effect must be able to draw", effect.node.isAttached) }
        composeRule.onNodeWithTag("list").performTouchInput { swipeUp() }

        composeRule.runOnIdle {
            assertTrue("scrolls", effect.scrolled < 0f)
            assertEquals("flings", 1, effect.flings)
        }
    }

    @Test
    fun aListInAPaneStillScrollsWithoutAnOverscrollEffect() {
        var shownItems = emptySet<Int>()
        showList(factory = null, onShown = { shownItems = shownItems + it })
        val before = composeRule.runOnIdle { shownItems.max() }

        composeRule.onNodeWithTag("list").performTouchInput { swipeUp() }

        composeRule.runOnIdle { assertTrue("the list must have scrolled", shownItems.max() > before) }
    }

    @Test
    fun nestedProvideFlingSourcesDoesNotDoubleWrapTheCallersEffect() {
        val effect = RecordingEffect()
        var outerFactory: OverscrollFactory? = null
        var innerFactory: OverscrollFactory? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalOverscrollFactory provides RecordingFactory(effect)) {
                ProvideFlingSources {
                    outerFactory = LocalOverscrollFactory.current
                    ProvideFlingSources {
                        innerFactory = LocalOverscrollFactory.current
                        LazyColumn(Modifier.testTag("list").size(width = 200.dp, height = 200.dp)) {
                            items(100) { Spacer(Modifier.size(width = 200.dp, height = 40.dp)) }
                        }
                    }
                }
            }
        }

        composeRule.runOnIdle { assertTrue("nested provider must reuse outer wrapper", outerFactory === innerFactory) }
        composeRule.onNodeWithTag("list").performTouchInput { swipeUp() }

        composeRule.runOnIdle {
            assertTrue("scrolls", effect.scrolled < 0f)
            assertEquals("flings", 1, effect.flings)
        }
    }

    // An app can wrap the effects of the outer pane before the inner pane does.
    @Test
    fun aListInANestedPaneNamesItsFlingLikeItsScrolls() {
        val names = RecordingNames()
        composeRule.setContent {
            ProvideFlingSources {
                CompositionLocalProvider(LocalOverscrollFactory provides HiddenFactory(LocalOverscrollFactory.current)) {
                    ProvideFlingSources {
                        LazyColumn(Modifier.nestedScroll(names).testTag("list").size(width = 200.dp, height = 200.dp)) {
                            items(100) { Spacer(Modifier.size(width = 200.dp, height = 40.dp)) }
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("list").performTouchInput { swipeUp() }

        composeRule.runOnIdle {
            assertNotNull("a scroll must be named", names.scrolled)
            assertSame(names.scrolled, names.flung)
        }
    }

    @Test
    fun theContentOfANestedPaneKeepsItsStateWhenTheOverscrollFactoryChanges() {
        var isOverscrollOff by mutableStateOf(false)
        var starts = 0
        composeRule.setContent {
            ProvideFlingSources {
                val current = LocalOverscrollFactory.current
                CompositionLocalProvider(LocalOverscrollFactory provides if (isOverscrollOff) null else current) {
                    ProvideFlingSources {
                        DisposableEffect(Unit) {
                            starts++
                            onDispose { }
                        }
                    }
                }
            }
        }

        for (isOff in listOf(true, false)) {
            composeRule.runOnIdle { isOverscrollOff = isOff }
            composeRule.runOnIdle { assertEquals("the content must not start over", 1, starts) }
        }
    }

    // A row that leaves the list during a drag never ends the drag with a fling, and the list uses it again for another
    // item. If the row still counted as dragged, the next tap on it would start a drag instead.
    @Test
    fun aRowThatIsReusedAfterItLeftDuringADragStillTakesTaps() {
        val state = LazyListState()
        val clicked = mutableListOf<Int>()
        composeRule.setContent {
            ProvideFlingSources {
                LazyColumn(Modifier.testTag("list").size(width = 200.dp, height = 200.dp), state = state) {
                    items(100) { index ->
                        Row(Modifier.testTag("row $index").fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            Spacer(Modifier.size(width = 1000.dp, height = 40.dp).clickable { clicked += index })
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("list").performTouchInput {
            down(Offset(centerX, 5f))
            repeat(3) { moveBy(Offset(-20f, 0f)) }
        }
        // The list keeps the rows that leave with the first jump, and uses them for those that come with the second.
        for (item in listOf(40, 80)) {
            composeRule.runOnIdle { state.requestScrollToItem(item) }
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("list").performTouchInput { cancel() }
        val shown = 80 until 85
        for (index in shown) composeRule.onNodeWithTag("row $index").performTouchInput { click(Offset(10f, 10f)) }

        composeRule.runOnIdle { assertEquals(shown.toList(), clicked) }
    }

    @Test
    fun aShadowedInnerFlingSourceEffectDoesNotStayInProgressWhenWrapped() {
        var innerEffect: OverscrollEffect? = null
        composeRule.setContent {
            ProvideFlingSources {
                val outerFactory = checkNotNull(LocalOverscrollFactory.current)
                val skippingFactory = object : OverscrollFactory {
                    override fun createOverscrollEffect(): OverscrollEffect {
                        val inner = outerFactory.createOverscrollEffect()
                        innerEffect = inner
                        return object : OverscrollEffect by inner {
                            override suspend fun applyToFling(
                                velocity: Velocity,
                                performFling: suspend (Velocity) -> Velocity,
                            ) {
                                val _ = performFling(velocity)
                            }
                        }
                    }

                    override fun equals(other: Any?): Boolean = this === other

                    override fun hashCode(): Int = System.identityHashCode(this)
                }
                CompositionLocalProvider(LocalOverscrollFactory provides skippingFactory) {
                    ProvideFlingSources {
                        LazyColumn(Modifier.testTag("list").size(width = 200.dp, height = 200.dp)) {
                            items(100) { Spacer(Modifier.size(width = 200.dp, height = 40.dp)) }
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("list").performTouchInput { swipeUp() }

        composeRule.runOnIdle {
            assertEquals("shadowed inner wrapper must not stay in progress", false, innerEffect?.isInProgress)
        }
    }

    private fun showList(factory: OverscrollFactory?, onShown: (Int) -> Unit = {}) {
        composeRule.setContent {
            CompositionLocalProvider(LocalOverscrollFactory provides factory) {
                RisoTheme {
                    Box(Modifier.size(width = 300.dp, height = 480.dp)) {
                        RisoScaffold(
                            primaryPane = {
                                LazyColumn(Modifier.testTag("list").height(200.dp)) {
                                    items(100) { index ->
                                        onShown(index)
                                        Spacer(Modifier.size(width = 200.dp, height = 40.dp))
                                    }
                                }
                                Spacer(Modifier.height(2000.dp))
                            },
                        )
                    }
                }
            }
        }
    }

    private class RecordingFactory(private val effect: OverscrollEffect) : OverscrollFactory {
        override fun createOverscrollEffect(): OverscrollEffect = effect

        override fun equals(other: Any?): Boolean = other is RecordingFactory && other.effect === effect

        override fun hashCode(): Int = effect.hashCode()
    }

    private data class HiddenFactory(private val factory: OverscrollFactory?) : OverscrollFactory {
        override fun createOverscrollEffect(): OverscrollEffect =
            checkNotNull(factory).createOverscrollEffect().withoutVisualEffect()
    }

    private class RecordingNames : NestedScrollConnection {
        var scrolled: DelegatableNode? = null
        var flung: DelegatableNode? = null

        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput) scrolled = currentScrollSource()
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            flung = currentCoroutineContext()[FlingSource]?.scrollable
            return Velocity.Zero
        }
    }

    private class RecordingEffect : OverscrollEffect {
        var scrolled = 0f
        var flings = 0

        override val isInProgress = false
        override val node = object : Modifier.Node() {}

        override fun applyToScroll(
            delta: Offset,
            source: NestedScrollSource,
            performScroll: (Offset) -> Offset,
        ): Offset {
            scrolled += delta.y
            return performScroll(delta)
        }

        override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
            flings++
            performFling(velocity)
        }
    }
}
