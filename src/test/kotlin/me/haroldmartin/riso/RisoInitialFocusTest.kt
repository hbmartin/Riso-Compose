package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxxhdpi")
class RisoInitialFocusTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun disposableButton() = firstFocus(effect = Effect.Disposable, isField = false)

    @Test
    fun disposableField() = firstFocus(effect = Effect.Disposable, isField = true)

    @Test
    fun launchedButton() = firstFocus(effect = Effect.Launched, isField = false)

    @Test
    fun launchedField() = firstFocus(effect = Effect.Launched, isField = true)

    @Test
    fun sideButton() = firstFocus(effect = Effect.Side, isField = false)

    @Test
    fun sideField() = firstFocus(effect = Effect.Side, isField = true)


    private enum class Effect { Disposable, Launched, Side }

    // Enter keyboard mode before adding the target. The parent's effect is registered before the control.
    private fun firstFocus(effect: Effect, isField: Boolean) {
        lateinit var inputMode: InputModeManager
        val show = mutableStateOf(false)
        val target = FocusRequester()
        rule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                Column(Modifier.background(Color.White)) {
                    RisoButton(onClick = {}, modifier = Modifier.testTag("other")) { Text("Other") }
                    if (show.value) {
                        when (effect) {
                            Effect.Disposable -> DisposableEffect(Unit) {
                                target.requestFocus()
                                onDispose {}
                            }
                            Effect.Launched -> LaunchedEffect(Unit) { target.requestFocus() }
                            Effect.Side -> SideEffect { target.requestFocus() }
                        }
                        val modifier = Modifier.width(144.dp).focusRequester(target).testTag("target")
                        if (isField) {
                            RisoTextField(state = rememberTextFieldState(), modifier = modifier)
                        } else {
                            RisoButton(onClick = {}, modifier = modifier) { Text("OK") }
                        }
                    }
                }
            }
        }
        rule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val other = rule.onNodeWithTag("other")
        other.requestFocus().assertIsFocused()
        rule.runOnIdle { show.value = true }
        val control = rule.onNodeWithTag("target")
        // Compare the bands at the top of the control so a blinking cursor cannot affect the result.
        val bandHeight = with(rule.density) { 7.dp.roundToPx() }
        fun top() = control.captureToImage().toPixelMap(height = bandHeight).buffer

        control.assertIsFocused()
        val initial = top()
        other.requestFocus().assertIsFocused()
        control.assertIsNotFocused()
        val plain = top()
        control.requestFocus().assertIsFocused()
        val refocused = top()

        assertFalse("missing focus ring on refocus", refocused.contentEquals(plain))
        assertTrue("missing ring on initial focus", initial.contentEquals(refocused))
    }
}
