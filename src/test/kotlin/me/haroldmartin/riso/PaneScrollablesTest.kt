package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Which scrollables a pane finds at a finger. A short one gets a touch target of 48dp, so it can be beside the finger.
@RunWith(AndroidJUnit4::class)
class PaneScrollablesTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val gesture = PaneGesture(place = { error("The pane has no place here") }, isSnapping = { false })

    @Test
    fun aFingerInTheTouchTargetOfAShortListIsBesideIt() {
        showPane {
            Gap(height = 60.dp)
            ShortList()
            Gap(height = 60.dp)
        }

        assertCounts(y = 54.dp, under = 0, beside = 0)
        assertCounts(y = 58.dp, under = 0, beside = 1)
        assertCounts(y = 80.dp, under = 1, beside = 0)
        assertCounts(y = 102.dp, under = 0, beside = 1)
        assertCounts(y = 106.dp, under = 0, beside = 0)
    }

    @Test
    fun aFingerOnOneOfTwoShortListsIsNotBesideTheOther() {
        showPane { repeat(2) { ShortList() } }

        for (y in listOf(20.dp, 38.dp, 42.dp, 60.dp)) assertCounts(y = y, under = 1, beside = 0)
    }

    @Test
    fun aFingerOnAListIsBesideAShortListInIt() {
        showPane {
            Column(Modifier.width(200.dp).height(200.dp).verticalScroll(rememberScrollState())) {
                Gap(height = 60.dp)
                ShortList()
                Gap(height = 600.dp)
            }
        }

        assertCounts(y = 58.dp, under = 1, beside = 1)
        assertCounts(y = 80.dp, under = 2, beside = 0)
    }

    @Test
    fun aFingerOutsideAListIsNotBesideAShortListAtItsEdge() {
        showPane {
            Column(Modifier.width(200.dp).height(100.dp).verticalScroll(rememberScrollState())) {
                Gap(height = 60.dp)
                ShortList()
            }
            Gap(height = 60.dp)
        }

        assertCounts(y = 98.dp, under = 2, beside = 0)
        assertCounts(y = 102.dp, under = 0, beside = 0)
    }

    @Test
    fun aFingerOutsideAListIsNotBesideAShortListThatItCutsOff() {
        showPane {
            Column(Modifier.width(200.dp).height(100.dp).verticalScroll(rememberScrollState())) {
                Gap(height = 80.dp)
                ShortList()
            }
            Gap(height = 60.dp)
        }

        assertCounts(y = 78.dp, under = 1, beside = 1)
        assertCounts(y = 98.dp, under = 2, beside = 0)
        assertCounts(y = 102.dp, under = 0, beside = 0)
    }

    @Test
    fun aFingerIsNotBesideTheEdgeWhereATallWrapperCutsAShortListOff() {
        showPane {
            Box(Modifier.size(width = 200.dp, height = 100.dp).clipToBounds()) {
                ShortList(modifier = Modifier.offset(y = 80.dp))
            }
            Gap(height = 60.dp)
        }

        assertCounts(y = 78.dp, under = 0, beside = 1)
        assertCounts(y = 90.dp, under = 1, beside = 0)
        assertCounts(y = 102.dp, under = 0, beside = 0)
    }

    @Test
    fun aFingerInTheTouchTargetOfAShortClippingWrapperIsStillBesideTheList() {
        showPane {
            Gap(height = 60.dp)
            Box(Modifier.size(width = 200.dp, height = 20.dp).clipToBounds(), contentAlignment = Alignment.TopStart) {
                ShortList(modifier = Modifier.requiredHeight(40.dp))
            }
            Gap(height = 60.dp)
        }

        assertCounts(y = 44.dp, under = 0, beside = 0)
        assertCounts(y = 58.dp, under = 0, beside = 1)
        assertCounts(y = 70.dp, under = 1, beside = 0)
        assertCounts(y = 82.dp, under = 0, beside = 1)
        assertCounts(y = 96.dp, under = 0, beside = 0)
    }

    @Test
    fun aFingerOutsideATallWrapperIsNotBesideAListThatAShortWrapperAtItsEdgeCutsOff() {
        showPane {
            Gap(height = 60.dp)
            Box(Modifier.size(width = 200.dp, height = 100.dp).clipToBounds()) {
                Box(Modifier.size(width = 200.dp, height = 20.dp).clipToBounds()) {
                    ShortList(modifier = Modifier.requiredHeight(40.dp))
                }
            }
            Gap(height = 60.dp)
        }

        assertCounts(y = 58.dp, under = 0, beside = 0)
        assertCounts(y = 70.dp, under = 1, beside = 0)
        assertCounts(y = 82.dp, under = 0, beside = 1)
    }

    @Test
    fun aFingerOutsideATallWrapperIsNotBesideAShortListAtItsEdge() {
        showPane {
            Gap(height = 60.dp)
            Box(Modifier.size(width = 200.dp, height = 100.dp).clipToBounds()) { ShortList() }
            Gap(height = 60.dp)
        }

        assertCounts(y = 58.dp, under = 0, beside = 0)
        assertCounts(y = 102.dp, under = 0, beside = 1)
    }

    @Test
    fun aFingerOutsideATallBoxThatDoesNotClipIsBesideAShortListAtItsEdge() {
        showPane {
            Gap(height = 60.dp)
            Box(Modifier.size(width = 200.dp, height = 100.dp)) { ShortList() }
            Gap(height = 60.dp)
        }

        assertCounts(y = 58.dp, under = 0, beside = 1)
        assertCounts(y = 102.dp, under = 0, beside = 1)
    }

    private fun showPane(content: @Composable () -> Unit) {
        composeRule.setContent {
            Box { Column(Modifier.paneScrollables(gesture)) { content() } }
        }
    }

    private fun assertCounts(y: Dp, under: Int, beside: Int) {
        val position = with(composeRule.density) { Offset(x = 100.dp.toPx(), y = y.toPx()) }
        val found = composeRule.runOnIdle { gesture.scrollables?.scrollablesAt(position) }
        assertEquals("under and beside at $y", under to beside, found?.let { it.under.size to it.beside.size })
    }

    @Composable
    private fun ShortList(modifier: Modifier = Modifier) {
        Column(modifier.width(200.dp).height(40.dp).verticalScroll(rememberScrollState())) { Gap(height = 600.dp) }
    }

    @Composable
    private fun Gap(height: Dp) {
        Spacer(Modifier.size(width = 200.dp, height = height))
    }
}
