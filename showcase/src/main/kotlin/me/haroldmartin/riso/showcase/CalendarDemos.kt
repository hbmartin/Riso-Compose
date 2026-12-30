package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import me.haroldmartin.riso.RisoDayCell
import me.haroldmartin.riso.RisoMonthGrid
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme
import java.time.LocalDate
import java.time.YearMonth

private val demoMonth = YearMonth.parse("2026-12")
private val demoToday = LocalDate.parse("2026-12-24")
private val demoNotes = mapOf(
    "2026-12-03" to "Rent",
    "2026-12-10" to "Dentist",
    "2026-12-11" to "Gym",
    "2026-12-24" to "Library",
    "2026-12-29" to "Gym",
).mapKeys { (day, _) -> LocalDate.parse(day) }

// The month stands above the switches that change it, so it stays on the first page at any text size.
@Composable
internal fun ColumnScope.MonthGridDemo() {
    var chosen by rememberSaveable { mutableStateOf(LocalDate.parse("2026-12-10")) }
    var hasWeekNumbers by rememberSaveable { mutableStateOf(true) }
    var hasAdjacentDays by rememberSaveable { mutableStateOf(false) }
    Text("Chosen: $chosen")
    RisoMonthGrid(
        month = demoMonth,
        modifier = Modifier.selectableGroup(),
        showWeekNumbers = hasWeekNumbers,
        showAdjacentDays = hasAdjacentDays,
    ) { day ->
        val isInMonth = YearMonth.from(day) == demoMonth
        RisoDayCell(
            date = day,
            // A day of another month only shows here. An app could turn to that month instead.
            onClick = { chosen = day }.takeIf { isInMonth },
            selected = day == chosen,
            today = day == demoToday,
            adjacent = !isInMonth,
        ) {
            demoNotes[day]?.let { note ->
                Text(text = note, softWrap = false, maxLines = 1, style = RisoTheme.typography.supporting)
            }
        }
    }
    RisoSwitchRow(checked = hasWeekNumbers, onCheckedChange = { hasWeekNumbers = it }) { Text("Week numbers") }
    RisoSwitchRow(checked = hasAdjacentDays, onCheckedChange = { hasAdjacentDays = it }) {
        Text("Days of the months before and after")
    }
}
