package me.haroldmartin.riso

import android.app.Dialog
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.roundToInt

/**
 * A bounded, opaque dialog with a strong outline. Its width follows [RisoLayoutTokens.dialogWidthFraction] and
 * [RisoLayoutTokens.dialogMaxWidth]. By default its height fits its content up to
 * [RisoLayoutTokens.dialogHeightFraction] of the window height, passing a finite maximum height to [content] so a
 * scrollable column, [Modifier.risoVerticalScroll][risoVerticalScroll] or `LazyColumn` hugs short content and scrolls
 * inside the frame once it reaches the cap. Pass [RisoDialogHeight.Fill] for [height] to fill the height fraction
 * instead.
 *
 * The caller owns visibility and scrolling. The window opens and closes without the platform's window animation,
 * which an e-ink display can't show smoothly, and keeps the platform's dim behind it. The surface stays centered when
 * its content changes height, also without an animation. Use [RisoPickerDialog] for a standard picker.
 *
 * @param onDismissRequest Requests dismissal on Back or a tap outside the surface.
 * @param modifier Applied to the surface inside the window limits. It can request a smaller size or cap the height
 * further.
 * @param height Whether the dialog fits its content up to the height cap or fills the height fraction.
 * @param content The bounded area inside the dialog. Supply padding, scrolling, controls and navigation as needed.
 */
@Composable
@NonRestartableComposable
public fun RisoDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    height: RisoDialogHeight = RisoDialogHeight.FitContent,
    content: @Composable BoxScope.() -> Unit,
) {
    RisoDialogWindow(
        onDismissRequest = onDismissRequest,
        onBack = null,
        modifier = modifier,
        height = height,
        content = content,
    )
}

// A dialog whose Back can go somewhere other than out of it: with onBack, the system's Back and hardware Escape call
// that, and only a tap outside the surface still asks for dismissal.
@Composable
internal fun RisoDialogWindow(
    onDismissRequest: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    height: RisoDialogHeight = RisoDialogHeight.FitContent,
    content: @Composable BoxScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = onBack == null,
            usePlatformDefaultWidth = false,
        ),
    ) {
        // Compose's Dialog has no property for the window's animation or height, so set them as soon as the window
        // attaches, before it's measured. A window that wraps its content is measured again at the content's height,
        // so the height fraction would cut the content off, and it moves whenever the content changes height, which
        // Android animates. One that fills the height does neither, and Dialog centers the surface in it.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        if (onBack != null) DialogBackHandler(window = window, onBack = onBack)
        DisposableEffect(window) {
            window?.setWindowAnimations(0)
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            onDispose {}
        }
        SideEffect {
            val attrs = window?.attributes
            val match = ViewGroup.LayoutParams.MATCH_PARENT
            if (attrs != null && (attrs.width != match || attrs.height != match)) {
                window.setLayout(match, match)
            }
        }
        // The surface is the dialog's only content, so the window around it counts as outside the dialog.
        val layout = RisoTheme.layout
        val sizeModifier = when (height) {
            RisoDialogHeight.FitContent -> Modifier.fillMaxWidth()
            RisoDialogHeight.Fill -> Modifier.fillMaxSize()
        }
        RisoSurface(
            // Bound the size first, so the caller's modifier, even fillMaxSize(), works within the capped size and can
            // still ask for a smaller surface. Width fills whatever room is left; height fills only in Fill mode.
            modifier = Modifier
                .fractionOfWindow(
                    widthFraction = layout.dialogWidthFraction,
                    heightFraction = layout.dialogHeightFraction,
                    maxWidth = layout.dialogMaxWidth,
                )
                .then(modifier)
                .then(sizeModifier),
            borderWidth = RisoTheme.borders.strong,
            content = content,
        )
    }
}

// The dialog's window dismisses it on Back and Escape. System Back goes through the window's own dispatcher, not an
// activity owner that never hears a dialog's Back. Hardware Escape bypasses that dispatcher in Compose's Dialog, so
// the dialog's key listener offers it to focused children first and routes an unhandled release to onBack.
@Composable
private fun DialogBackHandler(window: Window?, onBack: () -> Unit) {
    val currentOnBack by rememberUpdatedState(onBack)
    val owner = LocalView.current.findViewTreeOnBackPressedDispatcherOwner()
    if (owner != null) {
        CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides owner) {
            BackHandler(onBack = onBack)
        }
    }
    DisposableEffect(window) {
        val dialog = window?.callback as? Dialog
        if (window != null && dialog != null) {
            val escape = DialogEscapeTracker()
            dialog.setOnKeyListener { _, keyCode, event ->
                when (escape.onKey(window = window, keyCode = keyCode, event = event)) {
                    DialogEscapeTracker.Result.Ignored -> {
                        false
                    }

                    DialogEscapeTracker.Result.Consumed -> {
                        true
                    }

                    DialogEscapeTracker.Result.GoBack -> {
                        currentOnBack()
                        true
                    }
                }
            }
            onDispose { dialog.setOnKeyListener(null) }
        } else {
            onDispose {}
        }
    }
}

// Tracks an unhandled Escape press on the dialog window so only a clean press-and-release invokes onBack.
@Suppress("AvoidVarsExceptWithDelegate")
private class DialogEscapeTracker {
    enum class Result {
        Ignored,
        Consumed,
        GoBack,
    }

    private var isPressed = false

    fun onKey(window: Window, keyCode: Int, event: KeyEvent): Result {
        if (keyCode != KeyEvent.KEYCODE_ESCAPE) return Result.Ignored
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (!window.superDispatchKeyEvent(event) && event.repeatCount == 0) isPressed = true
                Result.Consumed
            }

            KeyEvent.ACTION_UP -> {
                if (!isPressed) {
                    Result.Ignored
                } else {
                    isPressed = false
                    if (!window.superDispatchKeyEvent(event) && !event.isCanceled) {
                        Result.GoBack
                    } else {
                        Result.Consumed
                    }
                }
            }

            else -> {
                Result.Ignored
            }
        }
    }
}

// Sizes to a fraction of the incoming bounds, capping the width at maxWidth. The fraction applies to the window, not
// to the capped width, which fillMaxWidth followed by widthIn could not express.
private fun Modifier.fractionOfWindow(widthFraction: Float, heightFraction: Float, maxWidth: Dp): Modifier =
    layout { measurable, constraints ->
        val width = constraints.constrainWidth(
            minOf(a = (constraints.maxWidth * widthFraction).roundToInt(), b = maxWidth.roundToPx()),
        )
        val height = constraints.constrainHeight((constraints.maxHeight * heightFraction).roundToInt())
        val placeable = measurable.measure(Constraints(maxWidth = width, maxHeight = height))
        layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
    }
