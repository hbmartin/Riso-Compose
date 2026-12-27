package me.haroldmartin.riso

import android.os.Parcel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val LONG_LIST = 5_000
private const val DEEP = 4_000

private data class Todo(val id: String, val isDone: Boolean = false)

private fun todos(vararg ids: Int) = ids.map { Todo("t$it") }

private fun todos(ids: IntRange) = todos(*ids.toList().toIntArray())

// What Android gives back after it ended the app.
@Suppress("UNCHECKED_CAST")
private fun parcelled(saved: Map<String, List<Any?>>): Map<String, List<Any?>> {
    val parcel = Parcel.obtain()
    return try {
        parcel.writeValue(saved)
        parcel.setDataPosition(0)
        parcel.readValue(Todo::class.java.classLoader) as Map<String, List<Any?>>
    } finally {
        parcel.recycle()
    }
}

// Keeping the reader's place while the list changes under it. A page holds four 50dp rows unless a test says otherwise.
@RunWith(AndroidJUnit4::class)
class RisoPagedColumnChangesTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val turns = mutableListOf<RisoListPosition>()
    private val composed = mutableSetOf<String>()
    private lateinit var state: RisoPagedListState
    private lateinit var inputMode: InputModeManager
    private var items by mutableStateOf(emptyList<Todo>())
    private var width by mutableStateOf(300.dp)
    private var height by mutableStateOf(200.dp)
    private var fontScale by mutableStateOf(1f)
    private var isShown by mutableStateOf(true)

    @Test
    fun aLongListOfUnevenRowsReturnsToItsPlaceWithoutMeasuringTheRest() {
        val restoration = StateRestorationTester(composeRule)
        items = todos(0 until LONG_LIST)
        val heights = { todo: Todo -> (30 + todo.id.drop(1).toInt() * 7 % 60).dp }
        restoration.setContent { TodoList(rowHeight = heights) }
        composeRule.runOnIdle { state.showItem(DEEP) }
        composeRule.runOnIdle {
            assertEquals(DEEP, state.position?.firstIndex)
            assertTrue("composed ${composed.size}", composed.size < 20)
            composed.clear()
        }

        restoration.emulateSavedInstanceStateRestore()

        composeRule.runOnIdle { assertEquals(DEEP, state.position?.firstIndex) }
        assertRowsShown(DEEP)
        composeRule.runOnIdle { assertTrue("composed ${composed.size}", composed.size < 10) }
        composed.clear()
        repeat(3) { goBack() }
        repeat(3) { goForward() }
        composeRule.runOnIdle {
            assertEquals(DEEP, state.position?.firstIndex)
            assertTrue("composed ${composed.size}", composed.size < 40)
        }
    }

    @Test
    fun rowsSyncedAboveThePageDoNotMoveIt() {
        items = todos(0..99)
        showList()
        composeRule.runOnIdle { state.showItem(40) }
        assertPage(40..43)

        composeRule.runOnIdle { items = todos(1000..1024) + items }
        assertPage(65..68)
        assertRowsShown(40, 41, 42, 43)

        composeRule.runOnIdle { items = items.drop(50) }
        assertPage(15..18)
        assertRowsShown(40, 41, 42, 43)

        // Changes below the page leave it alone too.
        composeRule.runOnIdle { items = items.dropLast(20) }
        assertPage(15..18)
        composeRule.runOnIdle { assertEquals("only showItem turned", 1, turns.size) }
    }

    @Test
    fun goingBackAfterRowsArriveAboveStillReachesTheStart() {
        items = todos(0..19)
        showList()
        repeat(2) { goForward() }
        composeRule.runOnIdle { items = todos(100..101) + items }
        assertRowsShown(8, 9, 10, 11)

        goBack()
        assertRowsShown(4, 5, 6, 7)
        goBack()
        assertRowsShown(0, 1, 2, 3)
        goBack()

        // Two rows are left above, so the first page fills up with rows seen on the one before.
        assertPage(0..3)
        composeRule.runOnIdle { assertEquals(false, state.hasPrevious) }
    }

    @Test
    fun aFinishedTodoLeavesAndTheNextTakesItsPlace() {
        items = todos(0..11)
        showList()
        goForward()

        composeRule.runOnIdle { items = items.filter { it.id != "t4" } }
        assertPage(4..7)
        assertRowsShown(5, 6, 7, 8)

        composeRule.runOnIdle { items = items.filter { it.id != "t6" } }
        assertRowsShown(5, 7, 8, 9)
        composeRule.runOnIdle { assertEquals(1, turns.size) }
    }

    @Test
    fun aFinishedTodoSortedToTheEndDoesNotTakeThePageAlong() {
        items = todos(0..39)
        showList()
        goForward()

        composeRule.runOnIdle { items = items.filter { it.id != "t4" } + Todo("t4", isDone = true) }

        assertRowsShown(5, 6, 7, 8)
    }

    @Test
    fun removingEveryRowOnTheLastPageShowsThePageBefore() {
        items = todos(0..8)
        showList()
        repeat(2) { goForward() }
        assertPage(8..8)

        composeRule.runOnIdle { items = items.dropLast(1) }

        assertPage(4..7)
        composeRule.runOnIdle { assertEquals(false, state.hasNext) }
    }

    @Test
    fun anEmptiedListStartsOver() {
        items = todos(0..11)
        showList()
        goForward()

        composeRule.runOnIdle { items = emptyList() }
        composeRule.runOnIdle {
            assertNull(state.position)
            assertEquals(false, state.hasNext)
            state.nextPage()
            items = todos(20..29)
        }

        assertPage(0..3)
    }

    @Test
    fun aListRestoredBeforeItsItemsLoadStillReturnsToItsPlace() {
        val restoration = StateRestorationTester(composeRule)
        lateinit var load: (List<Todo>) -> Unit
        restoration.setContent {
            var loaded by remember { mutableStateOf(emptyList<Todo>()) }
            load = { loaded = it }
            state = rememberRisoPagedListState()
            RisoTheme {
                RisoPagedColumn(items = loaded, itemKey = { it.id }, state = state, modifier = Modifier.size(200.dp)) {
                    TodoRow(todo = it, height = 50.dp)
                }
            }
        }
        composeRule.runOnIdle { load(todos(0..99)) }
        composeRule.runOnIdle { state.showItem(60) }
        composeRule.runOnIdle { assertEquals(60, state.position?.firstIndex) }

        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle { assertNull(state.position) }
        // The list also gained rows above while the app was away.
        composeRule.runOnIdle { load(todos(200..209) + todos(0..99)) }

        composeRule.runOnIdle { assertEquals(70, state.position?.firstIndex) }
        assertRowsShown(60)
    }

    @Test
    fun rotationAndFontSizeKeepTheTopRow() {
        items = todos(0..99)
        showList(rowHeight = null)
        composeRule.runOnIdle { state.showItem(30) }

        composeRule.runOnIdle {
            width = 500.dp
            height = 120.dp
        }
        composeRule.runOnIdle { assertEquals(30, state.position?.firstIndex) }
        composeRule.runOnIdle { fontScale = 2f }
        composeRule.runOnIdle { assertEquals(30, state.position?.firstIndex) }
        composeRule.runOnIdle {
            width = 300.dp
            height = 200.dp
            fontScale = 1f
        }

        composeRule.runOnIdle {
            assertEquals(30, state.position?.firstIndex)
            assertEquals(1, turns.size)
        }
    }

    // A place inside a tall row stays in that row, on a slice that starts where the new page size puts one.
    @Test
    fun aTallRowKeepsItsPlaceWhenThePageShrinks() {
        items = todos(0..2)
        showList(rowHeight = { if (it.id == "t1") 700.dp else 50.dp })
        repeat(3) { goForward() }
        assertPage(1..1)

        composeRule.runOnIdle { height = 150.dp }

        assertPage(1..1)
        goBack()
        assertPage(1..1)
    }

    @Test
    fun theStateKeepsTheReadersPlaceWhileItsTabIsHidden() {
        items = todos(0..19)
        showList()
        goForward()
        composeRule.runOnIdle { isShown = false }
        composeRule.runOnIdle { isShown = true }

        assertPage(4..7)
    }

    @Test
    fun aSnapshotListCanChangeInPlace() {
        val list = mutableStateListOf(*todos(0..11).toTypedArray())
        items = list
        showList()
        goForward()

        composeRule.runOnIdle { list.removeAt(0) }
        assertPage(3..6)
        composeRule.runOnIdle { list.removeAt(3) }
        assertRowsShown(5, 6, 7, 8)
    }

    // Undoing a deletion brings a row back above the page and asks for it in the same click.
    @Test
    fun aRowAddedInTheSameClickCanBeShown() {
        items = todos(2..20)
        showList()
        assertPage(0..3)
        composeRule.runOnIdle {
            items = todos(1..20)
            state.showItem(0)
        }
        assertPage(0..3)
        assertRowsShown(1, 2, 3, 4)

        composeRule.runOnIdle {
            items = todos(1..40)
            state.showItem(30)
        }
        assertPage(30..33)
        assertRowsShown(31, 34)
    }

    @Test
    fun focusMovesToTheRowThatReplacesAFinishedOne() {
        items = todos(0..11)
        showList()
        goForward()
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        row(5).requestFocus()

        composeRule.runOnIdle { items = items.filter { it.id != "t5" } }
        row(6).assertIsFocused()

        // The last row on the last page has no row after it, so the one before takes over.
        composeRule.onNodeWithTag("list").performKeyInput { pressKey(Key.PageDown) }
        row(9).assertIsFocused()
        row(11).requestFocus()
        composeRule.runOnIdle { items = items.dropLast(1) }
        row(10).assertIsFocused()
    }

    // With nothing else to focus in the window, Android gives focus to the new first row before the list can.
    @Test
    fun focusMovesOnlyOneRowWhenTheFirstRowIsRemoved() {
        items = todos(0..11)
        showList()
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        row(0).requestFocus()

        composeRule.runOnIdle { items = items.drop(1) }
        row(1).assertIsFocused()
        composeRule.runOnIdle { items = items.drop(1) }
        row(2).assertIsFocused()
    }

    @Test
    fun aListWithoutFocusNeverTakesIt() {
        items = todos(0..11)
        composeRule.setContent {
            Column {
                RisoTheme { RisoButton(onClick = {}, modifier = Modifier.testTag("other")) { Text("Other") } }
                TodoList()
            }
        }
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("other").requestFocus()

        goForward()
        composeRule.runOnIdle { items = items.drop(6) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("other").assertIsFocused()
    }

    // A caller often looks a row's details up in the same data that changed.
    @Test
    fun aRemovedRowIsNotDrawnFromTheNewData() {
        var details by mutableStateOf(mapOf("a" to "Alpha", "b" to "Beta"))
        composeRule.setContent {
            val current = details
            RisoTheme {
                RisoPagedColumn(items = current.keys.toList(), itemKey = { it }, modifier = Modifier.size(200.dp)) {
                    Text(text = current.getValue(it), modifier = Modifier.height(50.dp))
                }
            }
        }

        composeRule.runOnIdle { details = mapOf("b" to "Bravo") }

        composeRule.onNodeWithText("Bravo").assertIsDisplayed()
        composeRule.onNodeWithText("Alpha").assertDoesNotExist()
    }

    @Test
    fun aRowKeepsItsSavedStateWhileItsPageIsAway() {
        items = todos(0..11)
        composeRule.setContent { OpenableList() }
        composeRule.onNodeWithText("t1 closed").performClick()

        goForward()
        goBack()

        composeRule.onNodeWithText("t1 open").assertIsDisplayed()
        composeRule.onNodeWithText("t0 closed").assertIsDisplayed()
    }

    // A filter or a refresh takes rows out of the list and brings them back.
    @Test
    fun aRowKeepsItsSavedStateWhileItsItemIsAway() {
        items = todos(0..11)
        composeRule.setContent { OpenableList() }
        composeRule.onNodeWithText("t1 closed").performClick()

        composeRule.runOnIdle { items = items.filter { it.id != "t1" } }
        composeRule.onNodeWithText("t1 open").assertDoesNotExist()
        composeRule.runOnIdle { items = todos(0..11) }
        composeRule.onNodeWithText("t1 open").assertIsDisplayed()

        composeRule.runOnIdle { items = emptyList() }
        composeRule.onNodeWithText("t1 open").assertDoesNotExist()
        composeRule.runOnIdle { items = todos(0..11) }
        composeRule.onNodeWithText("t1 open").assertIsDisplayed()
    }

    // An equal item keeps its row as it is, and a changed one redraws only itself.
    @Test
    fun aChangeRecomposesOnlyTheRowsThatChanged() {
        items = todos(0..11)
        showList()
        composeRule.runOnIdle { composed.clear() }

        composeRule.runOnIdle { items = items.map { if (it.id == "t2") it.copy(isDone = true) else it.copy() } }

        composeRule.runOnIdle { assertEquals(setOf("t2"), composed) }
    }

    // Hiding a pane saves it like Android saves the app, and so does navigating to another screen.
    @Test
    fun aRowKeepsItsSavedStateWhileItsItemAndItsPaneAreAway() {
        var pane by mutableStateOf(RisoPane.Primary)
        items = todos(0..11)
        composeRule.setContent {
            RisoAdaptivePaneLayout(
                layoutMode = RisoLayoutMode.SinglePane,
                activePane = pane,
                primaryPane = { OpenableList() },
                secondaryPane = { Text("Details") },
            )
        }
        composeRule.onNodeWithText("t1 closed").performClick()
        composeRule.runOnIdle { items = items.filter { it.id != "t1" } }

        composeRule.runOnIdle { pane = RisoPane.Secondary }
        composeRule.onNodeWithText("Details").assertIsDisplayed()
        composeRule.runOnIdle { pane = RisoPane.Primary }
        composeRule.onNodeWithText("t0 closed").assertIsDisplayed()
        composeRule.runOnIdle { items = todos(0..11) }

        composeRule.onNodeWithText("t1 open").assertIsDisplayed()
    }

    // Android saves an app that goes to the background, and usually the app comes back as it was.
    @Test
    fun savingTheAppLeavesARowsStateAlone() {
        val registry = SaveableStateRegistry(restoredValues = null, canBeSaved = { true })
        items = todos(0..11)
        composeRule.setContent {
            CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { OpenableList() }
        }
        composeRule.onNodeWithText("t1 closed").performClick()
        composeRule.runOnIdle { items = items.filter { it.id != "t1" } }

        composeRule.runOnIdle { registry.performSave() }
        composeRule.runOnIdle { items = todos(0..11) }

        composeRule.onNodeWithText("t1 open").assertIsDisplayed()
    }

    // Paging through a long list must not fill the Bundle with the keys of rows that have nothing to restore.
    @Test
    fun rowsWithoutStateSaveNothing() {
        val registry = SaveableStateRegistry(restoredValues = null, canBeSaved = { true })
        val listState = RisoPagedListState()
        var isStateful by mutableStateOf(false)
        items = todos(0..11)
        composeRule.setContent {
            CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                RisoTheme {
                    RisoPagedColumn(
                        items = items,
                        itemKey = { it.id },
                        modifier = Modifier.size(300.dp),
                        state = listState,
                        pageButtons = false,
                    ) {
                        if (isStateful && it.id == "t7") rememberSaveable { "typed" }
                        Box(modifier = Modifier.height(50.dp))
                    }
                }
            }
        }

        // Page past stateless rows so they leave composition before saving.
        composeRule.runOnIdle { listState.nextPage() }
        composeRule.runOnIdle {
            assertEquals(6..11, listState.position?.run { firstIndex..lastIndex })
            val saved = registry.performSave()
            assertTrue("$saved", saved.isEmpty())
            isStateful = true
        }

        // Page back so the stateful row leaves composition while stateless rows are on screen.
        composeRule.runOnIdle { listState.previousPage() }
        composeRule.runOnIdle {
            assertEquals(0..5, listState.position?.run { firstIndex..lastIndex })
            val saved = parcelled(registry.performSave()).toString()
            assertEquals(saved, setOf("t7"), Regex("\\bt\\d+\\b").findAll(saved).map { it.value }.toSet())
        }
    }

    // Android restores a saved map in another order, so the order of the rows has to be saved apart from their state.
    @Test
    fun theOrderRowsWereShownInSurvivesAParcel() {
        var registry by mutableStateOf(SaveableStateRegistry(restoredValues = null, canBeSaved = { true }))
        val saved = mutableMapOf<String, Int>()
        var created = 0
        items = todos(0..149)
        composeRule.setContent {
            CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                RisoTheme {
                    if (isShown) {
                        RisoPagedColumn(
                            items = items,
                            itemKey = { it.id },
                            modifier = Modifier.size(300.dp),
                            pageButtons = false,
                        ) {
                            val number = rememberSaveable { created++ }
                            saved[it.id] = number
                            Box(modifier = Modifier.height(1.dp))
                        }
                    }
                }
            }
        }
        val restart = {
            val restored = composeRule.runOnIdle { parcelled(registry.performSave()) }
            composeRule.runOnIdle { isShown = false }
            composeRule.runOnIdle {
                registry = SaveableStateRegistry(restoredValues = restored, canBeSaved = { true })
                isShown = true
            }
        }
        val before = composeRule.runOnIdle { saved.toMap() }
        assertEquals(150, before.size)

        // Leaves t51 to t149, then t10, which was shown again.
        composeRule.runOnIdle { items = todos(10) }
        composeRule.runOnIdle { items = todos(0..9) }
        restart()
        // Another ten rows leave, so the ten that were away for longest go.
        composeRule.runOnIdle { items = todos(200..259) }
        restart()
        composeRule.runOnIdle { items = todos(0..149) }

        composeRule.runOnIdle {
            val kept = saved.filter { (id, number) -> before[id] == number }.keys
            assertEquals((todos(0..10) + todos(61..149)).map { it.id }.toSet(), kept)
        }
    }

    // Otherwise a long-lived list would save the state of every row it ever showed.
    @Test
    fun savedStateIsLimitedForRowsThatLeft() {
        val restoration = StateRestorationTester(composeRule)
        val saved = mutableMapOf<String, Int>()
        var created = 0
        items = todos(0..149)
        restoration.setContent {
            RisoTheme {
                RisoPagedColumn(
                    items = items,
                    itemKey = { it.id },
                    modifier = Modifier.size(300.dp),
                    pageButtons = false,
                ) {
                    val number = rememberSaveable { created++ }
                    saved[it.id] = number
                    Box(modifier = Modifier.height(1.dp))
                }
            }
        }
        val before = composeRule.runOnIdle { saved.toMap() }
        assertEquals(150, before.size)

        // Ten rows stay listed and 140 leave.
        composeRule.runOnIdle { items = items.take(10) }
        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle { items = todos(0..149) }

        composeRule.runOnIdle {
            val kept = saved.filter { (id, number) -> before[id] == number }.keys
            assertEquals(110, kept.size)
            assertTrue("$kept", kept.containsAll(items.take(10).map { it.id }))
        }
    }

    @Test
    fun rowsStaySavedWhileTheItemsAreStillLoading() {
        val restoration = StateRestorationTester(composeRule)
        items = todos(0..11)
        restoration.setContent { OpenableList() }
        composeRule.onNodeWithText("t1 closed").performClick()

        composeRule.runOnIdle { items = emptyList() }
        repeat(2) { restoration.emulateSavedInstanceStateRestore() }
        composeRule.runOnIdle { items = todos(0..11) }

        composeRule.onNodeWithText("t1 open").assertIsDisplayed()
    }

    // Revisiting a row refreshes its recency so earlier untouched rows are evicted before it.
    @Test
    fun savedStateEvictsLeastRecentlyShownAbsentRows() {
        val restoration = StateRestorationTester(composeRule)
        val saved = mutableMapOf<String, Int>()
        var created = 0
        items = todos(0..149)
        restoration.setContent {
            RisoTheme {
                RisoPagedColumn(
                    items = items,
                    itemKey = { it.id },
                    modifier = Modifier.size(300.dp),
                    pageButtons = false,
                ) {
                    val number = rememberSaveable { created++ }
                    saved[it.id] = number
                    Box(modifier = Modifier.height(1.dp))
                }
            }
        }
        val before = composeRule.runOnIdle { saved.toMap() }
        assertEquals(150, before.size)

        // Show t10 again so it becomes the most recently shown absent row.
        composeRule.runOnIdle { items = todos(10) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { items = todos(0..9) }
        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle { items = todos(0..149) }

        composeRule.runOnIdle {
            val kept = saved.filter { (id, number) -> before[id] == number }.keys
            assertEquals(110, kept.size)
            assertTrue("expected revisited row t10 to be kept: $kept", "t10" in kept)
            assertTrue("expected oldest absent row t11 to be evicted: $kept", "t11" !in kept)
        }
    }

    // Filtering an active list down to zero matches still caps saved absent rows instead of writing everything.
    @Test
    fun emptyingAListAfterShowingItemsStillCapsSavedState() {
        val restoration = StateRestorationTester(composeRule)
        val saved = mutableMapOf<String, Int>()
        var created = 0
        items = todos(0..149)
        restoration.setContent {
            RisoTheme {
                RisoPagedColumn(
                    items = items,
                    itemKey = { it.id },
                    modifier = Modifier.size(300.dp),
                    pageButtons = false,
                ) {
                    val number = rememberSaveable { created++ }
                    saved[it.id] = number
                    Box(modifier = Modifier.height(1.dp))
                }
            }
        }
        val before = composeRule.runOnIdle { saved.toMap() }
        assertEquals(150, before.size)

        composeRule.runOnIdle { items = emptyList() }
        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle { items = todos(0..149) }

        composeRule.runOnIdle {
            val kept = saved.filter { (id, number) -> before[id] == number }.keys
            assertEquals(100, kept.size)
            assertTrue("expected most recent absent row t149 to be kept: $kept", "t149" in kept)
            assertTrue("expected oldest absent row t0 to be evicted: $kept", "t0" !in kept)
        }
    }

    // Even without saving the app, paging through new rows caps absent row state in memory.
    @Test
    fun longSessionWithoutSavingStillCapsAbsentRowsInMemory() {
        val saved = mutableMapOf<String, Int>()
        var created = 0
        items = todos(0..149)
        composeRule.setContent {
            RisoTheme {
                RisoPagedColumn(
                    items = items,
                    itemKey = { it.id },
                    modifier = Modifier.size(300.dp),
                    pageButtons = false,
                ) {
                    val number = rememberSaveable { created++ }
                    saved[it.id] = number
                    Box(modifier = Modifier.height(1.dp))
                }
            }
        }
        val before = composeRule.runOnIdle { saved.toMap() }
        assertEquals(150, before.size)

        composeRule.runOnIdle { items = todos(150..299) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { items = todos(0..149) }

        composeRule.runOnIdle {
            val kept = saved.filter { (id, number) -> before[id] == number }.keys
            assertEquals(100, kept.size)
            assertTrue("expected oldest absent row t0 to be evicted: $kept", "t0" !in kept)
            assertTrue("expected most recent absent row t149 to be kept: $kept", "t149" in kept)
        }
    }

    // Emptying or collapsing a list right after removing its focused row must not request focus on a detached row.
    @Test
    fun emptyingAListDuringFocusHandoffDoesNotCrash() {
        items = todos(0..5)
        showList()
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        row(0).requestFocus()

        composeRule.mainClock.autoAdvance = false
        try {
            items = items.drop(1)
            composeRule.mainClock.advanceTimeByFrame()
            items = emptyList()
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        composeRule.runOnIdle { assertNull(state.position) }
    }

    // P01: pre-attachment showItem while empty populates to the requested item or last full page without premature turns.
    @Test
    fun showItemBeforeAttachmentShowsRequestedOrLastFullPageAfterPopulatingAndResizing() {
        var activeState by mutableStateOf(RisoPagedListState().apply { showItem(40) })
        items = emptyList()
        composeRule.setContent {
            RisoTheme {
                RisoPagedColumn(
                    items = items,
                    itemKey = { it.id },
                    state = activeState,
                    modifier = Modifier.width(width).height(height).testTag("list"),
                    pageButtons = false,
                    onPageTurn = { turns += it },
                ) { todo ->
                    TodoRow(todo = todo, height = 50.dp)
                }
            }
        }

        composeRule.runOnIdle {
            assertNull(activeState.position)
            assertTrue("no premature turn while empty", turns.isEmpty())
        }

        composeRule.runOnIdle { items = todos(0..99) }
        composeRule.runOnIdle {
            assertEquals(40..43, activeState.position?.run { firstIndex..lastIndex })
            assertTrue("initial populate should not report a turn", turns.isEmpty())
        }
        assertRowsShown(40)

        composeRule.runOnIdle {
            width = 500.dp
            height = 150.dp
        }
        composeRule.runOnIdle {
            assertEquals(40..42, activeState.position?.run { firstIndex..lastIndex })
            assertTrue("resize should not report a turn", turns.isEmpty())
        }
        assertRowsShown(40)

        // Repeat with an oversized index before attachment.
        composeRule.runOnIdle {
            items = emptyList()
            activeState = RisoPagedListState().apply { showItem(500) }
        }
        composeRule.runOnIdle {
            assertNull(activeState.position)
            assertTrue(turns.isEmpty())
            items = todos(0..49)
        }
        composeRule.runOnIdle {
            assertEquals(47..49, activeState.position?.run { firstIndex..lastIndex })
            assertEquals(false, activeState.hasNext)
            assertTrue(turns.isEmpty())
            assertThrows(IllegalArgumentException::class.java) { RisoPagedListState(-1) }
            assertThrows(IllegalArgumentException::class.java) { activeState.showItem(-1) }
        }
        assertRowsShown(47, 48, 49)
    }

    // P02: insert/remove above anchor, recreate with saveable keys, remove anchor, and clamp at the end without turns.
    @Test
    fun anchorSurvivesInsertRemoveAboveAndClampsAfterAnchorRemovalAndRecreation() {
        val restoration = StateRestorationTester(composeRule)
        items = todos(0..29)
        restoration.setContent { TodoList() }
        composeRule.runOnIdle { state.showItem(10) }
        assertPage(10..13)
        composeRule.runOnIdle { turns.clear() }

        composeRule.runOnIdle { items = todos(100..104) + items }
        assertPage(15..18)
        assertRowsShown(10)

        composeRule.runOnIdle { items = items.drop(3) }
        assertPage(12..15)
        assertRowsShown(10)

        restoration.emulateSavedInstanceStateRestore()
        assertPage(12..15)
        assertRowsShown(10)

        composeRule.runOnIdle { items = items.filterNot { it.id == "t10" } }
        assertPage(12..15)
        assertRowsShown(11)
        composeRule.runOnIdle { assertTrue("no spurious turns on updates or restore: $turns", turns.isEmpty()) }

        // Remove the anchor at the very end and verify clamping without spurious turns.
        composeRule.runOnIdle { state.showItem(items.lastIndex) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { turns.clear() }
        composeRule.runOnIdle { items = items.dropLast(4) }
        composeRule.runOnIdle {
            val pos = checkNotNull(state.position)
            assertEquals(items.lastIndex, pos.lastIndex)
            assertEquals(false, pos.hasNext)
            assertTrue("clamping at end should not fire onPageTurn: $turns", turns.isEmpty())
        }
    }

    // P07: 10,000 variable-height rows compose, measure, and enumerate keys only near the viewport.
    @Test
    fun tenThousandVariableHeightRowsOnlyComposeAndMeasureNearbyRows() {
        val allItems = todos(0 until 10_000)
        val keyedIds = mutableSetOf<String>()
        val composedIds = mutableSetOf<String>()
        val measuredIds = mutableSetOf<String>()
        val listState = RisoPagedListState()
        composeRule.setContent {
            RisoTheme {
                RisoPagedColumn(
                    items = allItems,
                    itemKey = { todo ->
                        keyedIds += todo.id
                        todo.id
                    },
                    state = listState,
                    modifier = Modifier.size(width = 300.dp, height = 240.dp).testTag("list"),
                    pageButtons = false,
                ) { todo ->
                    composedIds += todo.id
                    val idNumber = todo.id.drop(1).toInt()
                    val rowHeight = (36 + idNumber * 13 % 54).dp
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                            .layout { measurable, constraints ->
                                measuredIds += todo.id
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
                            },
                    ) {
                        Text(todo.id)
                    }
                }
            }
        }

        composeRule.runOnIdle {
            assertTrue("initial keyed ${keyedIds.size}", keyedIds.size < 20)
            assertTrue("initial composed ${composedIds.size}", composedIds.size < 20)
            assertTrue("initial measured ${measuredIds.size}", measuredIds.size < 20)
            assertFalse("sentinel t5000 keyed", "t5000" in keyedIds)
            assertFalse("sentinel t9999 keyed", "t9999" in keyedIds)
            assertFalse("sentinel t9999 composed", "t9999" in composedIds)
            assertFalse("sentinel t9999 measured", "t9999" in measuredIds)
            keyedIds.clear()
            composedIds.clear()
            measuredIds.clear()
            listState.nextPage()
        }

        composeRule.runOnIdle {
            val pos = checkNotNull(listState.position)
            assertTrue("expected forward turn from 0, got $pos", pos.firstIndex > 0)
            assertTrue("turn keyed ${keyedIds.size}", keyedIds.size < 25)
            assertTrue("turn composed ${composedIds.size}", composedIds.size < 20)
            assertTrue("turn measured ${measuredIds.size}", measuredIds.size < 20)
            assertFalse("sentinel t5000 touched on turn", "t5000" in keyedIds || "t5000" in measuredIds)
            assertFalse("sentinel t9999 touched on turn", "t9999" in keyedIds || "t9999" in measuredIds)
        }
    }

    @Composable
    private fun OpenableList() {
        state = rememberRisoPagedListState()
        RisoTheme {
            RisoPagedColumn(items = items, itemKey = { it.id }, state = state, modifier = Modifier.size(200.dp)) {
                var isOpen by rememberSaveable { mutableStateOf(false) }
                Text(
                    text = "${it.id} ${if (isOpen) "open" else "closed"}",
                    modifier = Modifier.fillMaxWidth().height(50.dp).risoClickable(onClick = { isOpen = true }),
                )
            }
        }
    }

    private fun showList(rowHeight: ((Todo) -> Dp)? = { 50.dp }) {
        composeRule.setContent { TodoList(rowHeight) }
    }

    @Composable
    private fun TodoList(rowHeight: ((Todo) -> Dp)? = { 50.dp }) {
        inputMode = LocalInputModeManager.current
        state = rememberRisoPagedListState()
        val density = Density(density = LocalDensity.current.density, fontScale = fontScale)
        CompositionLocalProvider(LocalDensity provides density) {
            RisoTheme {
                if (isShown) {
                    RisoPagedColumn(
                        items = items,
                        itemKey = { it.id },
                        state = state,
                        modifier = Modifier.width(width).height(height).testTag("list"),
                        pageButtons = false,
                        onPageTurn = { turns += it },
                    ) { todo ->
                        TodoRow(todo = todo, height = rowHeight?.invoke(todo))
                    }
                }
            }
        }
    }

    @Composable
    private fun TodoRow(todo: Todo, height: Dp?) {
        composed += todo.id
        val size = if (height == null) Modifier else Modifier.height(height)
        Box(modifier = size.fillMaxWidth().testTag(todo.id).risoClickable(onClick = {})) {
            Text("${todo.id}: buy a book about mountains, rivers and the sea")
        }
    }

    private fun row(id: Int) = composeRule.onNodeWithTag("t$id")

    private fun goForward() {
        composeRule.runOnIdle { state.nextPage() }
        composeRule.waitForIdle()
    }

    private fun goBack() {
        composeRule.runOnIdle { state.previousPage() }
        composeRule.waitForIdle()
    }

    private fun assertPage(expected: IntRange) {
        composeRule.runOnIdle { assertEquals(expected, state.position?.run { firstIndex..lastIndex }) }
    }

    private fun assertRowsShown(vararg ids: Int) {
        ids.forEach { row(it).assertIsDisplayed() }
    }
}
