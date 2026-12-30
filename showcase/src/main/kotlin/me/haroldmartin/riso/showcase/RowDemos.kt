package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import me.haroldmartin.riso.RisoListItem
import me.haroldmartin.riso.RisoMarkPosition
import me.haroldmartin.riso.RisoSectionHeading
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoValueRow

private val weekStarts = listOf("Monday", "Saturday", "Sunday")
private val notebooks = listOf("Groceries", "Work", "Travel")

// A click on the first row takes the next value, where an app would open a picker.
@Composable
internal fun ColumnScope.ValueRowDemo() {
    var weekStart by rememberSaveable { mutableIntStateOf(0) }
    var isMarkAtEnd by rememberSaveable { mutableStateOf(false) }
    val markPosition = if (isMarkAtEnd) RisoMarkPosition.End else RisoMarkPosition.Start
    RisoValueRow(
        label = "Week starts on",
        value = weekStarts[weekStart],
        onClick = { weekStart = (weekStart + 1) % weekStarts.size },
        markPosition = markPosition,
    )
    RisoValueRow(
        label = "Length of a new event without an end time",
        value = "One hour and thirty minutes",
        onClick = {},
        markPosition = markPosition,
    )
    RisoValueRow(
        label = "Account",
        value = "Signed out",
        onClick = {},
        enabled = false,
        markPosition = markPosition,
    )
    RisoSwitchRow(checked = isMarkAtEnd, onCheckedChange = { isMarkAtEnd = it }) { Text("Ellipsis at the far end") }
}

@Composable
internal fun ColumnScope.SectionHeadingDemo() {
    var selected by rememberSaveable { mutableStateOf("Groceries") }
    RisoSectionHeading(text = "Notebooks")
    notebooks.forEach { notebook ->
        RisoListItem(
            title = { Text(notebook) },
            onClick = { selected = notebook },
            selected = notebook == selected,
        )
    }
    RisoSectionHeading(text = "Calendar")
    RisoValueRow(label = "Week starts on", value = "Monday", onClick = {})
}
