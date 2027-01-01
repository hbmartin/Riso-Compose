package me.haroldmartin.riso.showcase

import androidx.activity.compose.BackHandler
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import me.haroldmartin.riso.LocalRisoPaneArrangement
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoListItem
import me.haroldmartin.riso.RisoPagedColumn
import me.haroldmartin.riso.RisoPagedScroll
import me.haroldmartin.riso.RisoPane
import me.haroldmartin.riso.RisoPaneArrangement
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoTextField

private const val NOTE_COUNT = 40

@Composable
internal fun ListEditorExample() {
    var notes by rememberSaveable { mutableStateOf(List(NOTE_COUNT) { "Note ${it + 1}" }) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var active by rememberSaveable { mutableStateOf(RisoPane.Primary) }
    BackHandler(enabled = active == RisoPane.Secondary) { active = RisoPane.Primary }
    RisoScaffold(
        activePane = active,
        pageKeyPane = RisoPane.Primary,
        scrollPanes = false,
        primaryPane = {
            RisoPagedColumn(items = notes.indices.toList(), itemKey = { it }) { index ->
                RisoListItem(
                    title = { Text(notes[index]) },
                    selected = index == selected,
                    onClick = {
                        selected = index
                        active = RisoPane.Secondary
                    },
                )
            }
        },
        secondaryPane = {
            RisoPagedScroll {
                RisoTextField(
                    label = "Note",
                    value = notes[selected],
                    onValueChange = { text -> notes = notes.mapIndexed { i, old -> if (i == selected) text else old } },
                )
                if (LocalRisoPaneArrangement.current == RisoPaneArrangement.Single) {
                    RisoButton(onClick = { active = RisoPane.Primary }) { Text("All notes") }
                }
            }
        },
    )
}
