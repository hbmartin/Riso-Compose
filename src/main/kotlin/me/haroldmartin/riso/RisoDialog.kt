package me.haroldmartin.riso

import android.content.DialogInterface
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
import android.app.Dialog as PlatformDialog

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
 * @param onDismissRequest Requests dismissal on Back, Escape or a tap outside the surface.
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

// A dialog whose Back can go somewhere other than out of it: with onBack, the system's Back and Escape call that, and
// only a tap outside the surface still asks for dismissal.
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
        // Compose's dialog counts Escape as Back, so with a Back of its own neither of them asks for dismissal.
        properties = DialogProperties(dismissOnBackPress = onBack == null, usePlatformDefaultWidth = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        if (onBack != null) {
            DialogBackHandler(onBack = onBack)
            DialogEscapeHandler(window = window, onBack = onBack)
        }
        // Compose's Dialog has no property for the window's animation or height, so set them as soon as the window
        // attaches, before it's measured. A window that wraps its content is measured again at the content's height,
        // so the height fraction would cut the content off, and it moves whenever the content changes height, which
        // Android animates. One that fills the height does neither, and Dialog centers the surface in it.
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
            // A dialog isn't one of the panes of the screen that opened it, whatever their arrangement is.
            content = {
                CompositionLocalProvider(LocalResolvedArrangement provides RisoPaneArrangement.Single) { content() }
            },
        )
    }
}

// Takes the system's Back for the dialog. The dialog asks for dismissal on Back only without an onBack, so no other
// handler of its window competes with this one. The owner is the window's own, and not one an app has provided for
// its activity, which never hears a dialog's Back.
@Composable
private fun DialogBackHandler(onBack: () -> Unit) {
    val owner = LocalView.current.findViewTreeOnBackPressedDispatcherOwner() ?: return
    CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides owner) { BackHandler(onBack = onBack) }
}

// Escape doesn't go through the dispatcher that Back does: Compose's dialog answers it by itself, and where the
// system's Back arrives as a callback the platform's dialog leaves it alone. So the dialog's key listener takes it.
// The dialog is the owner of its window's Back, which is how DialogBackHandler reaches it too. It is the window's
// callback as well, but only until something that watches windows puts its own callback around it.
@Composable
private fun DialogEscapeHandler(window: Window?, onBack: () -> Unit) {
    val currentOnBack by rememberUpdatedState(newValue = onBack)
    val view = LocalView.current
    DisposableEffect(view, window) {
        val dialog = view.findViewTreeOnBackPressedDispatcherOwner() as? PlatformDialog
            ?: window?.callback as? PlatformDialog
        val keys = dialog?.window
        if (keys != null) dialog.setOnKeyListener(EscapeToBack(window = keys) { currentOnBack() })
        onDispose { dialog?.setOnKeyListener(null) }
    }
}

// Sends Escape where Back goes, when the dialog's content leaves the key alone. The listener hears a key before the
// content does, so it hands Escape to the content first. It goes back when the key comes up, as the platform does,
// and only for a press that began here and that the content left alone from its first event to its last. A held key
// repeats its press, and a repeat begins nothing: it only ends a press, if the content takes it.
@Suppress("AvoidVarsExceptWithDelegate")
private class EscapeToBack(private val window: Window, private val onBack: () -> Unit) : DialogInterface.OnKeyListener {
    private var isPressed = false

    override fun onKey(dialog: DialogInterface, keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_ESCAPE) return false
        val isLeftAlone = !window.superDispatchKeyEvent(event)
        val isDown = event.action == KeyEvent.ACTION_DOWN
        val isBack = isLeftAlone && isPressed && event.action == KeyEvent.ACTION_UP && !event.isCanceled
        isPressed = isLeftAlone && isDown && (isPressed || event.repeatCount == 0)
        if (isBack) onBack()
        return true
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
