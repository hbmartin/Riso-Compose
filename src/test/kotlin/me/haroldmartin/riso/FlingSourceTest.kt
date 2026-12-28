package me.haroldmartin.riso

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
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
