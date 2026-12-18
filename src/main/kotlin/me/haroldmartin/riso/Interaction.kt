package me.haroldmartin.riso

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.launch

// Clickable without ripple, since e-ink panels cannot animate feedback. Keyboard and D-pad focus draws a static ring
// outside the bounds, so callers must not clip before this modifier.
@Composable
internal fun Modifier.risoClickable(
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    shape: Shape = RisoTheme.shapes.control,
    onClick: () -> Unit,
): Modifier = clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = rememberRisoFocusIndication(shape),
    enabled = enabled,
    role = role,
    onClickLabel = onClickLabel,
    onClick = onClick,
)

// The focus ring every interactive component shares: an outline of the accent color, separated from the control's own
// outline by a gap, so it stays distinct from strong borders, which mean selection or emphasis.
@Composable
internal fun rememberRisoFocusIndication(shape: Shape = RisoTheme.shapes.control): RisoFocusIndication {
    val color = RisoTheme.colors.accent
    val width = RisoTheme.borders.strong
    val gap = RisoTheme.borders.standard
    return remember(color, width, gap, shape) {
        RisoFocusIndication(color = color, width = width, gap = gap, shape = shape)
    }
}

internal data class RisoFocusIndication(val color: Color, val width: Dp, val gap: Dp, val shape: Shape) :
    IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        FocusRingNode(interactionSource = interactionSource, ring = this)

    private class FocusRingNode(
        private val interactionSource: InteractionSource,
        private val ring: RisoFocusIndication,
    ) : Modifier.Node(),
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
            val strokeWidth = ring.width.toPx()
            val offset = ring.gap.toPx() + strokeWidth / 2
            val outline = ring.shape.createOutline(
                size = Size(width = size.width + offset * 2, height = size.height + offset * 2),
                layoutDirection = layoutDirection,
                density = this,
            )
            translate(left = -offset, top = -offset) {
                drawOutline(outline = outline, color = ring.color, style = Stroke(width = strokeWidth))
            }
        }
    }
}
