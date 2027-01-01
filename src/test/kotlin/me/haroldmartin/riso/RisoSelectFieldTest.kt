package me.haroldmartin.riso

import android.view.KeyEvent
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoSelectFieldTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var options by mutableStateOf(listOf("Never", "Daily", "Weekly"))
    private var selected: String? by mutableStateOf(null)
    private var isError by mutableStateOf(false)
    private var isEnabled by mutableStateOf(true)
    private var hasPageKeys by mutableStateOf(true)
    private var picks = 0
    private lateinit var input: InputModeManager

    private val field get() = composeRule.onNode(hasRole(Role.DropdownList))

    @Test
    fun oneTapPicksAnOptionAndCloses() {
        showField()
        field.assertTextEquals("Repeat", "Choose one").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNode(isDialog()).assertIsDisplayed()
        options.forEach { composeRule.onNodeWithText(it).assertIsNotSelected() }

        composeRule.onNodeWithText("Weekly").performClick()

        composeRule.onNode(isDialog()).assertDoesNotExist()
        assertEquals("Weekly" to 1, selected to picks)
        field.assertTextEquals("Repeat", "Weekly").performClick()
        composeRule.onNode(hasRole(Role.RadioButton) and isSelected())
            .assertTextEquals("Weekly")
    }

    @Test
    fun nullIsNoChoiceEvenWhenItIsAnOption() {
        composeRule.setContent {
            RisoTheme {
                RisoSelectField(
                    options = listOf(null, "Daily"),
                    selected = null,
                    onSelectionChange = {},
                    label = "Repeat",
                    placeholder = "Choose one",
                ) { it ?: "Never" }
            }
        }

        field.assertTextEquals("Repeat", "Choose one").performClick()

        composeRule.onNodeWithText("Never").assertIsNotSelected()
    }

    @Test
    fun cancelKeepsTheChoice() {
        selected = "Daily"
        showField()
        field.performClick()

        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onNode(isDialog()).assertDoesNotExist()
        assertEquals("Daily" to 0, selected to picks)
    }

    @Test
    fun aLongListOpensAtTheChoiceAndAShortOneShowsEverything() {
        selected = "Weekly"
        showField()
        field.performClick()
        options.forEach { inDialog(it).assertIsDisplayed() }
        composeRule.onNodeWithText("Cancel").performClick()

        options = (1..200).map { "Option $it" }
        selected = "Option 120"
        field.performClick()

        inDialog("Option 120").assertIsDisplayed().assertIsSelected()
        inDialog("Option 119").assertDoesNotExist()
    }

    // The dialog has its own window, where the caller can't add RisoPageKeys.
    @Test
    fun pageButtonsTurnTheDialogsPages() {
        options = (1..200).map { "Option $it" }
        showField()
        field.performClick()
        inDialog("Option 1").assertIsDisplayed()

        assertTrue(sendToDialog(KeyEvent.KEYCODE_PAGE_DOWN))

        inDialog("Option 1").assertIsNotDisplayed()
    }

    @Test
    fun withoutPageKeysTheDialogLeavesThemAloneWithOrWithoutFocus() {
        hasPageKeys = false
        options = (1..200).map { "Option $it" }
        showField()
        field.performClick()

        assertFalse(sendToDialog(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFalse(sendToDialog(KeyEvent.KEYCODE_VOLUME_DOWN))
        inDialog("Option 1").assertIsDisplayed()

        focusInDialog("Option 1")
        assertFalse(sendToDialog(KeyEvent.KEYCODE_VOLUME_DOWN))
        inDialog("Option 1").assertIsDisplayed().assertIsFocused()

        // Compose moves focus down on a Page Down that nothing takes, and the page stays.
        assertTrue(sendToDialog(KeyEvent.KEYCODE_PAGE_DOWN))
        inDialog("Option 1").assertIsDisplayed()
        inDialog("Option 2").assertIsFocused()
    }

    // The dialog's body pages too when it's taller than the window, so a key the list leaves alone must not reach it.
    @Test
    @Config(qualifiers = "w320dp-h240dp")
    fun withoutPageKeysADialogTallerThanItsWindowStaysWhereItIs() {
        hasPageKeys = false
        options = (1..200).map { "Option $it" }
        showField()
        field.performClick()
        focusInDialog("Option 1")
        inDialog("Cancel").assertIsNotDisplayed()
        val top = inDialog("Repeat").getUnclippedBoundsInRoot().top

        assertFalse(sendToDialog(KeyEvent.KEYCODE_VOLUME_DOWN))

        assertEquals(top, inDialog("Repeat").getUnclippedBoundsInRoot().top)
    }

    // After a tap nothing has focus, and both the list and the dialog's body can page. The list is the inner one.
    @Test
    @Config(qualifiers = "w320dp-h240dp")
    fun afterATapTheListPagesBeforeTheBodyOfADialogTallerThanItsWindow() {
        options = (1..200).map { "Option $it" }
        showField()
        field.performClick()
        inDialog("Option 1").assertIsDisplayed()
        inDialog("Cancel").assertIsNotDisplayed()
        val top = inDialog("Repeat").getUnclippedBoundsInRoot().top

        assertTrue(sendToDialog(KeyEvent.KEYCODE_PAGE_DOWN))

        inDialog("Option 1").assertIsNotDisplayed()
        assertEquals(top, inDialog("Repeat").getUnclippedBoundsInRoot().top)
    }

    @Test
    fun anErrorIsAnnouncedOnce() {
        isError = true
        showField()

        field.assertTextEquals("Repeat", "Choose one")
        val config = field.fetchSemanticsNode().config
        assertEquals("Say how often", config.getOrNull(SemanticsProperties.Error))

        isError = false
        isEnabled = false
        field.assertIsNotEnabled().assertTextEquals("Repeat", "Choose one", "Say how often")
        assertNull(field.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Error))
    }

    @Test
    fun disablingClosesAnOpenDialog() {
        showField()
        field.performClick()
        composeRule.onNode(isDialog()).assertIsDisplayed()

        isEnabled = false
        composeRule.onNode(isDialog()).assertDoesNotExist()

        isEnabled = true
        composeRule.onNode(isDialog()).assertDoesNotExist()
    }

    // The caller holds the state, so it has to hear that the dialog closed.
    @Test
    fun disablingAsksTheCallerToCloseTheDialog() {
        var isExpanded by mutableStateOf(true)
        val changes = mutableListOf<Boolean>()
        composeRule.setContent {
            RisoTheme {
                RisoSelectField(
                    options = options,
                    selected = selected,
                    onSelectionChange = { selected = it },
                    label = "Repeat",
                    expanded = isExpanded,
                    onExpandedChange = {
                        isExpanded = it
                        changes += it
                    },
                    enabled = isEnabled,
                ) { it }
            }
        }
        composeRule.onNode(isDialog()).assertIsDisplayed()

        isEnabled = false
        composeRule.onNode(isDialog()).assertDoesNotExist()
        isEnabled = true
        composeRule.onNode(isDialog()).assertDoesNotExist()

        assertEquals(listOf(false), changes)
    }

    // A caller that closes asynchronously must not be notified again on unrelated recompositions.
    @Test
    fun disablingAsksTheCallerToCloseOnlyOnceAcrossRecompositions() {
        var supportingText by mutableStateOf("Initial")
        val changes = mutableListOf<Boolean>()
        composeRule.setContent {
            RisoTheme {
                RisoSelectField(
                    options = options,
                    selected = selected,
                    onSelectionChange = { selected = it },
                    label = "Repeat",
                    expanded = true,
                    onExpandedChange = { changes += it },
                    enabled = isEnabled,
                    supportingText = supportingText,
                ) { it }
            }
        }
        composeRule.onNode(isDialog()).assertIsDisplayed()

        isEnabled = false
        composeRule.onNode(isDialog()).assertDoesNotExist()
        supportingText = "Updated"
        composeRule.waitForIdle()
        supportingText = "Updated again"
        composeRule.waitForIdle()

        assertEquals(listOf(false), changes)
    }

    private fun sendToDialog(keyCode: Int): Boolean {
        // The dialog may still be opening.
        composeRule.waitForIdle()
        val isHandled = composeRule.runOnUiThread {
            val dialog = checkNotNull(ShadowDialog.getLatestDialog())
            checkNotNull(dialog.window).sendKey(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        }
        composeRule.waitForIdle()
        return isHandled
    }

    private fun focusInDialog(text: String) {
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        inDialog(text).requestFocus().assertIsFocused()
    }

    private fun inDialog(text: String) = composeRule.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    private fun showField() {
        composeRule.setContent {
            RisoTheme {
                RisoSelectField(
                    options = options,
                    selected = selected,
                    onSelectionChange = {
                        selected = it
                        picks++
                    },
                    label = "Repeat",
                    modifier = Modifier.width(300.dp),
                    enabled = isEnabled,
                    placeholder = "Choose one",
                    isError = isError,
                    supportingText = if (isError || !isEnabled) "Say how often" else null,
                    keys = hasPageKeys,
                ) { option ->
                    // The options are drawn in the dialog's own window.
                    input = LocalInputModeManager.current
                    option
                }
            }
        }
    }
}
