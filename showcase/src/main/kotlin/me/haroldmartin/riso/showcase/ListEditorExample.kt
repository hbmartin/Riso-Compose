package me.haroldmartin.riso.showcase

import androidx.activity.compose.BackHandler
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
            val isAlone = LocalRisoPaneArrangement.current == RisoPaneArrangement.Single
            // Side by side the list is showing already, so Back has nothing to return to and leaves the screen.
            BackHandler(enabled = isAlone && active == RisoPane.Secondary) { active = RisoPane.Primary }
            RisoPagedScroll {
                // Each note gets a field of its own, so undo can't bring back the text of the note shown before.
                key(selected) {
                    RisoTextField(
                        label = "Note",
                        value = notes[selected],
                        onValueChange = { text ->
                            notes = notes.mapIndexed { i, old -> if (i == selected) text else old }
                        },
                    )
                }
                if (isAlone) RisoButton(onClick = { active = RisoPane.Primary }) { Text("All notes") }
            }
        },
    )
}
