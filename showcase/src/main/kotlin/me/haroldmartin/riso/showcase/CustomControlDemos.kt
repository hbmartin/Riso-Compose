package me.haroldmartin.riso.showcase

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoClickable
import me.haroldmartin.riso.risoFocusRing
import me.haroldmartin.riso.risoFocusRingPadding

@Composable
internal fun ColumnScope.ClickableDemo() {
    var taps by rememberSaveable { mutableIntStateOf(0) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .risoClickable(role = Role.Button, onClick = { taps++ })
            .risoFocusRingPadding()
            .heightIn(min = RisoTheme.layout.minimumTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text("Borderless row, tapped $taps times") }
    val shape = RisoTheme.shapes.control
    Box(
        modifier = Modifier
            .risoClickable(role = Role.Button, outline = shape, onClick = { taps = 0 })
            .border(width = RisoTheme.borders.standard, color = RisoTheme.colors.outline, shape = shape)
            .heightIn(min = RisoTheme.layout.minimumTouchTarget)
            .padding(RisoTheme.spacing.smallMedium),
        contentAlignment = Alignment.Center,
    ) { Text("Outlined reset") }
}

@Composable
internal fun ColumnScope.FocusRingDemo() {
    Text("Move here with a keyboard to see the ring.")
    Box(
        modifier = Modifier
            .risoFocusRing()
            .focusable()
            .risoFocusRingPadding()
            .heightIn(min = RisoTheme.layout.minimumTouchTarget),
        contentAlignment = Alignment.Center,
    ) { Text("Focusable, but not clickable") }
}
