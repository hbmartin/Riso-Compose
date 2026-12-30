@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso.showcase

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoBanner
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoButtonEmphasis
import me.haroldmartin.riso.RisoCheckbox
import me.haroldmartin.riso.RisoDatePicker
import me.haroldmartin.riso.RisoEmptyState
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoListItem
import me.haroldmartin.riso.RisoPageKeys
import me.haroldmartin.riso.RisoPagedColumn
import me.haroldmartin.riso.RisoPagedListState
import me.haroldmartin.riso.RisoPickerAction
import me.haroldmartin.riso.RisoPickerDialog
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoSegmentedControl
import me.haroldmartin.riso.RisoSelectField
import me.haroldmartin.riso.RisoTextField
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoTopBar
import me.haroldmartin.riso.RisoUndoBar
import me.haroldmartin.riso.rememberRisoPagedListState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// A small but complete to-do app in one file, to copy from: a filtered list that pages, an editor that validates, a
// due date dialog, undo, and offline and empty states. The view model holds sample todos where an app would load and
// save its own.

private val SAMPLE_TITLES = listOf(
    "Return library books",
    "Book the dentist",
    "Renew the passport before the summer trip, since it takes up to eight weeks",
    "Water the plants",
    "Send the invoice",
    "Buy a birthday present",
    "Descale the kettle",
    "Read the lease",
)
private const val SAMPLE_COUNT = 24
private const val DAYS_BETWEEN_SAMPLES = 3L
private const val DONE_INTERVAL = 6
private const val NEW_ID = 0

internal enum class TodoArea { Home, Work, Errands }

internal enum class TodoFilter {
    Open,
    Done,
    All,
    ;

    fun accepts(todo: Todo): Boolean = this == All || todo.isDone == (this == Done)
}

internal data class Todo(
    val id: Int = NEW_ID,
    val title: String = "",
    val area: TodoArea = TodoArea.Home,
    val due: LocalDate? = null,
    val isDone: Boolean = false,
)

// What the undo bar says, the todos to go back to, and which of them had changed.
internal data class TodoUndo(val message: String, val todos: List<Todo>, val changedId: Int)

internal class TodosViewModel : ViewModel() {
    var todos: List<Todo> by mutableStateOf(sampleTodos(LocalDate.now()))
        private set

    // Every change replaces it, so the bar never offers to undo something older than what's on screen.
    var undo: TodoUndo? by mutableStateOf(null)
        private set

    var isOffline: Boolean by mutableStateOf(true)
        private set

    fun save(todo: Todo) {
        undo = null
        todos = if (todo.id == NEW_ID) {
            listOf(todo.copy(id = todos.maxOfOrNull { it.id + 1 } ?: 1)) + todos
        } else {
            todos.map { if (it.id == todo.id) todo else it }
        }
    }

    fun setDone(todo: Todo, isDone: Boolean) {
        val message = if (isDone) "Marked as done" else "Marked as open"
        undo = TodoUndo(message = message, todos = todos, changedId = todo.id)
        todos = todos.map { if (it.id == todo.id) it.copy(isDone = isDone) else it }
    }

    fun delete(todo: Todo) {
        undo = TodoUndo(message = "Todo deleted", todos = todos, changedId = todo.id)
        todos = todos.filter { it.id != todo.id }
    }

    fun undo() {
        undo?.let { todos = it.todos }
        undo = null
    }

    fun dismissUndo() {
        undo = null
    }

    fun reconnect() {
        isOffline = false
    }
}

@Composable
internal fun TodosExample(onClose: () -> Unit, viewModel: TodosViewModel = viewModel()) {
    var filter by rememberSaveable { mutableStateOf(TodoFilter.Open) }
    var editedId by rememberSaveable { mutableStateOf<Int?>(null) }
    // Kept here rather than in the list screen, so the list is on the same page after editing.
    val listState = rememberRisoPagedListState()
    val openId = editedId
    if (openId == null) {
        TodoListScreen(
            todos = viewModel.todos,
            undo = viewModel.undo,
            isOffline = viewModel.isOffline,
            listState = listState,
            filter = filter,
            onFilterChange = { filter = it },
            onDoneChange = viewModel::setDone,
            onUndo = viewModel::undo,
            onDismissUndo = viewModel::dismissUndo,
            onReconnect = viewModel::reconnect,
            onEdit = { editedId = it },
            onClose = onClose,
        )
    } else {
        TodoEditor(
            todo = viewModel.todos.find { it.id == openId } ?: Todo(),
            onSave = { todo ->
                viewModel.save(todo)
                if (todo.id == NEW_ID) {
                    filter = TodoFilter.Open
                    listState.showItem(0)
                }
                editedId = null
            },
            onDelete = { todo ->
                viewModel.delete(todo)
                editedId = null
            },
            onCancel = { editedId = null },
        )
    }
}

@Composable
@Suppress("LongParameterList")
private fun TodoListScreen(
    todos: List<Todo>,
    undo: TodoUndo?,
    isOffline: Boolean,
    listState: RisoPagedListState,
    filter: TodoFilter,
    onFilterChange: (TodoFilter) -> Unit,
    onDoneChange: (Todo, Boolean) -> Unit,
    onUndo: () -> Unit,
    onDismissUndo: () -> Unit,
    onReconnect: () -> Unit,
    onEdit: (Int) -> Unit,
    onClose: () -> Unit,
) {
    // The device's page buttons turn the page even while nothing has focus.
    RisoPageKeys(pager = listState)
    RisoScaffold(
        primaryPane = {
            Column(verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.smallMedium)) {
                if (isOffline) {
                    RisoBanner(message = "You're offline. Changes sync later.", glyph = RisoGlyphKind.Error) {
                        RisoButton(onClick = onReconnect) { Text("Try again") }
                    }
                }
                RisoSegmentedControl(
                    options = TodoFilter.entries,
                    selected = filter,
                    onSelectionChange = { newFilter ->
                        onFilterChange(newFilter)
                        listState.showItem(0)
                    },
                ) { it.name }
                TodoList(
                    todos = todos.filter(filter::accepts),
                    listState = listState,
                    onDoneChange = onDoneChange,
                    onEdit = onEdit,
                    modifier = Modifier.weight(1f),
                )
            }
        },
        // The list turns its own pages.
        scrollPanes = false,
        topBar = {
            RisoTopBar(title = "Todos", onBack = onClose) {
                RisoButton(onClick = { onEdit(NEW_ID) }, emphasis = RisoButtonEmphasis.Strong) { Text("Add") }
            }
        },
        bottomBar = {
            undo?.let { change ->
                RisoUndoBar(
                    message = change.message,
                    onUndo = {
                        onUndo()
                        // A list keeps its place when a row comes back above it, so go to the row.
                        val index = change.todos.filter(filter::accepts).indexOfFirst { it.id == change.changedId }
                        if (index in 0..(listState.position?.firstIndex ?: 0)) listState.showItem(index)
                    },
                    onDismiss = onDismissUndo,
                )
            }
        },
    )
}

@Composable
private fun TodoList(
    todos: List<Todo>,
    listState: RisoPagedListState,
    onDoneChange: (Todo, Boolean) -> Unit,
    onEdit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (todos.isEmpty()) {
        RisoEmptyState(message = "Nothing here", modifier = modifier, glyph = RisoGlyphKind.Check)
    } else {
        Column(modifier = modifier) {
            PositionText(listState)
            RisoPagedColumn(
                items = todos,
                itemKey = { it.id },
                modifier = Modifier.weight(1f),
                state = listState,
            ) { todo ->
                TodoRow(todo = todo, onDoneChange = { onDoneChange(todo, it) }, onClick = { onEdit(todo.id) })
            }
        }
    }
}

// Reads the position on its own, so turning a page doesn't recompose the screen around it.
@Composable
private fun PositionText(listState: RisoPagedListState) {
    val position = listState.position
    Text(
        text = position?.let { "${it.firstIndex + 1}–${it.lastIndex + 1} of ${it.itemCount}" }.orEmpty(),
        style = RisoTheme.typography.supporting,
    )
}

@Composable
private fun TodoRow(todo: Todo, onDoneChange: (Boolean) -> Unit, onClick: () -> Unit) {
    RisoListItem(
        title = {
            // Struck through rather than grayed out, which an e-ink display renders as a coarse pattern.
            Text(text = todo.title, textDecoration = if (todo.isDone) TextDecoration.LineThrough else null)
        },
        onClick = onClick,
        onClickLabel = "Edit",
        supporting = { Text(listOfNotNull(todo.area.name, todo.due?.shortText()).joinToString(separator = " · ")) },
        leading = {
            RisoCheckbox(
                checked = todo.isDone,
                onCheckedChange = onDoneChange,
                modifier = Modifier.semantics { contentDescription = "Done: ${todo.title}" },
            )
        },
    )
}

// Edits a draft. The caller's todo changes only when the user saves.
@Composable
private fun TodoEditor(todo: Todo, onSave: (Todo) -> Unit, onDelete: (Todo) -> Unit, onCancel: () -> Unit) {
    val title = rememberTextFieldState(todo.title)
    var area by rememberSaveable { mutableStateOf(todo.area) }
    var due by rememberSaveable { mutableStateOf(todo.due) }
    // An empty title is only an error once the user tries to save it.
    var isTitleRequired by rememberSaveable { mutableStateOf(false) }
    val isTitleMissing = isTitleRequired && title.text.isBlank()
    val isNew = todo.id == NEW_ID
    BackHandler(onBack = onCancel)
    RisoScaffold(
        primaryPane = {
            Column(verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium)) {
                RisoTextField(
                    state = title,
                    modifier = Modifier.fillMaxWidth(),
                    label = "Title",
                    isError = isTitleMissing,
                    supportingText = if (isTitleMissing) "Enter a title to save this todo" else null,
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
                    placeholder = "What needs doing?",
                )
                RisoSelectField(
                    options = TodoArea.entries,
                    selected = area,
                    onSelectionChange = { area = it },
                    label = "Area",
                ) { it.name }
                DueDateRow(due = due, onDueChange = { due = it })
            }
        },
        topBar = {
            RisoTopBar(title = if (isNew) "New todo" else "Edit todo", onBack = onCancel) {
                if (!isNew) RisoButton(onClick = { onDelete(todo) }) { Text("Delete") }
            }
        },
        bottomBar = {
            RisoButton(
                onClick = {
                    isTitleRequired = true
                    val text = title.text.toString().trim()
                    if (text.isNotEmpty()) onSave(todo.copy(title = text, area = area, due = due))
                },
                modifier = Modifier.fillMaxWidth(),
                emphasis = RisoButtonEmphasis.Strong,
            ) { Text("Save") }
        },
    )
}

@Composable
private fun DueDateRow(due: LocalDate?, onDueChange: (LocalDate?) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    RisoActionRow(onClick = { isOpen = true }) { Text("Due: ${due?.shortText() ?: "no date"}") }
    if (isOpen) {
        // Asked each time the dialog opens, since the app may have stayed open overnight.
        val today = remember { LocalDate.now() }
        var draft by rememberSaveable { mutableStateOf(due) }
        RisoPickerDialog(
            onDismissRequest = { isOpen = false },
            title = "Due date",
            primaryPane = {
                RisoDatePicker(date = draft, onDateChange = { draft = it }, today = today, minDate = today)
            },
            dismiss = RisoPickerAction(label = "Cancel", onClick = { isOpen = false }),
            confirm = RisoPickerAction(
                label = "Set",
                onClick = {
                    onDueChange(draft)
                    isOpen = false
                },
            ),
            auxiliary = RisoPickerAction(label = "Clear", onClick = { draft = null }, enabled = draft != null),
        )
    }
}

private fun LocalDate.shortText(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

private fun sampleTodos(today: LocalDate): List<Todo> = List(SAMPLE_COUNT) { index ->
    Todo(
        id = index + 1,
        title = SAMPLE_TITLES[index % SAMPLE_TITLES.size],
        area = TodoArea.entries[index % TodoArea.entries.size],
        due = if (index % 2 == 0) today.plusDays(index / 2 * DAYS_BETWEEN_SAMPLES) else null,
        isDone = index % DONE_INTERVAL == DONE_INTERVAL - 1,
    )
}
