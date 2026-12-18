package me.haroldmartin.riso

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// Clickable without ripple, since e-ink panels cannot animate feedback. Keyboard and D-pad focus draws a static ring
// inside the bounds, so clipping containers can't hide it. A control that draws its own outline or fill passes an
// indication made for it. Apply this before any clip, so the whole layout bounds stay touchable.
@Composable
internal fun Modifier.risoClickable(
    enabled: Boolean = true,
    role: Role? = null,
    indication: IndicationNodeFactory = rememberRisoFocusIndication(),
    onClick: () -> Unit,
): Modifier = clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = indication,
    enabled = enabled,
    role = role,
    onClick = onClick,
)

// The focus ring every interactive component shares. On an outlined control it is inset past the strongest outline
// with a gap, so it stays distinct from strong borders, which mean selection or emphasis. On a borderless control it
// runs along the edge. It uses the accent color, unless the accent doesn't stand out from what's behind the ring. Pass
// fill only for a control that paints one. Any other control shows the backdrop of the Riso surface it sits on, or an
// unknown host background, where the ring keeps the accent.
@Composable
internal fun rememberRisoFocusIndication(
    shape: Shape = RisoTheme.shapes.control,
    outlined: Boolean = false,
    fill: Color = Color.Unspecified,
): IndicationNodeFactory {
    val borders = RisoTheme.borders
    val behindRing = fill.paintedOver(LocalRisoBackdrop.current)
    val style = rememberUpdatedState(
        RisoFocusIndication.Style(
            color = focusRingColorOn(accent = RisoTheme.colors.accent, fill = behindRing),
            width = borders.strong,
            inset = if (outlined) borders.strong + borders.standard else 0.dp,
            shape = shape,
        ),
    )
    return remember { RisoFocusIndication(style) }
}

// Each remembered instance is its own indication, so clickable keeps the same node, and with it the focus state, while
// the theme changes the style. The node reads the style during draw, so a change only redraws it.
internal class RisoFocusIndication(private val style: State<Style>) : IndicationNodeFactory {
    data class Style(val color: Color, val width: Dp, val inset: Dp, val shape: Shape)

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        FocusRingNode(interactionSource = interactionSource, style = style)

    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = System.identityHashCode(this)

    private class FocusRingNode(private val interactionSource: InteractionSource, private val style: State<Style>) :
        Modifier.Node(),
        DrawModifierNode {
        // Reading this state in draw() makes focus changes redraw the node.
        private var isFocused by mutableStateOf(false)

        override fun onAttach() {
            coroutineScope.launch {
                interactionSource.interactions.collect { interaction ->
                    when (interaction) {
                        is FocusInteraction.Focus -> isFocused = true
                        is FocusInteraction.Unfocus -> isFocused = false
                    }
                }
            }
        }

        override fun onDetach() {
            isFocused = false
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (!isFocused) return
            val ring = style.value
            val strokeWidth = ring.width.toPx()
            val offset = ring.inset.toPx() + strokeWidth / 2
            val ringSize = Size(width = size.width - offset * 2, height = size.height - offset * 2)
            if (ringSize.minDimension <= 0f) return
            val outline = ring.shape.createOutline(size = ringSize, layoutDirection = layoutDirection, density = this)
            translate(left = offset, top = offset) {
                drawOutline(outline = outline, color = ring.color, style = Stroke(width = strokeWidth))
            }
        }
    }
}
