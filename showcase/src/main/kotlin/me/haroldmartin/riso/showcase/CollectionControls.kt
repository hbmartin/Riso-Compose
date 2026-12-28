package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoPickerAction
import me.haroldmartin.riso.RisoPickerDialog
import me.haroldmartin.riso.RisoSearchField
import me.haroldmartin.riso.RisoSegmentedControl
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoVerticalScroll

// Room for the search field and its label when the keyboard leaves the controls dialog little height.
private val MINIMUM_CONTROLS_HEIGHT = 96.dp

// A pane too short for the controls and the list opens the controls in a dialog. The keyboard can shorten the pane too,
// so the search field stays for as long as it has the focus.
@Composable
@Suppress("LongParameterList")
internal fun CollectionControls(
    searchState: TextFieldState,
    appliedQuery: String,
    filter: ArticleFilter,
    isShortWindow: Boolean,
    isVeryShortWindow: Boolean,
    isEditing: Boolean,
    isDialogOpen: Boolean,
    onDialogOpenChange: (Boolean) -> Unit,
    onEditingChange: (Boolean) -> Unit,
    onSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onFilterChange: (ArticleFilter) -> Unit,
) {
    // Opening the dialog hides the keyboard, so the pane can grow under the dialog while the window keeps its height.
    val windowHeight = LocalWindowInfo.current.containerSize.height
    var heightOpenedOverKeyboard by rememberSaveable { mutableStateOf<Int?>(null) }
    val isDialogNeeded = isShortWindow || heightOpenedOverKeyboard == windowHeight
    val isSearchVisible = !isVeryShortWindow || isEditing
    val dialogTitle = if (isSearchVisible) "Filters" else "Search and filters"
    if (isDialogOpen && !isDialogNeeded) {
        SideEffect { onDialogOpenChange(false) }
    }
    if (isShortWindow && !(isVeryShortWindow && isEditing)) {
        ControlsDialogButton(
            title = dialogTitle,
            isEditing = isEditing,
            onOpen = { isOverKeyboard ->
                heightOpenedOverKeyboard = windowHeight.takeIf { isOverKeyboard }
                onDialogOpenChange(true)
            },
        )
    }
    if (isSearchVisible) {
        ArticleSearchField(
            state = searchState,
            onSearch = onSearch,
            onClear = onClearSearch,
            modifier = Modifier.onFocusChanged { onEditingChange(it.hasFocus) },
        )
    }
    if (!isShortWindow) ArticleFilterControl(filter = filter, onFilterChange = onFilterChange)
    if (isDialogOpen && isDialogNeeded) {
        CollectionControlsDialog(
            title = dialogTitle,
            searchState = searchState,
            appliedQuery = appliedQuery,
            filter = filter,
            isSearchIncluded = !isSearchVisible,
            onDismiss = { onDialogOpenChange(false) },
            onSearch = onSearch,
            onClearSearch = onClearSearch,
            onFilterChange = onFilterChange,
        )
    }
}

@Composable
private fun ControlsDialogButton(title: String, isEditing: Boolean, onOpen: (isOverKeyboard: Boolean) -> Unit) {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    RisoButton(
        onClick = {
            // A keyboard that is still on its way out has left the field already.
            onOpen(isEditing || keyboard.getBottom(density) > 0)
            if (isEditing) focusManager.clearFocus()
        },
    ) { Text(title) }
}

@Composable
@Suppress("LongParameterList")
private fun CollectionControlsDialog(
    title: String,
    searchState: TextFieldState,
    appliedQuery: String,
    filter: ArticleFilter,
    isSearchIncluded: Boolean,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onFilterChange: (ArticleFilter) -> Unit,
) {
    ControlsDialog(
        title = title,
        onDismiss = onDismiss,
        onConfirm = {
            val query = searchState.text.toString()
            if (isSearchIncluded && query != appliedQuery) onSearch(query)
            onDismiss()
        },
    ) {
        if (isSearchIncluded) {
            ArticleSearchField(
                state = searchState,
                onSearch = { query ->
                    onSearch(query)
                    onDismiss()
                },
                onClear = onClearSearch,
            )
        }
        ArticleFilterControl(filter = filter, onFilterChange = onFilterChange)
    }
}

@Composable
private fun ControlsDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    RisoPickerDialog(
        onDismissRequest = onDismiss,
        title = title,
        primaryPane = {
            Column(
                modifier = Modifier.fillMaxSize().risoVerticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
                content = content,
            )
        },
        confirm = RisoPickerAction(label = "Done", onClick = onConfirm),
        minimumPaneHeight = MINIMUM_CONTROLS_HEIGHT,
    )
}

@Composable
private fun ArticleSearchField(
    state: TextFieldState,
    onSearch: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RisoSearchField(
        state = state,
        label = "Search articles",
        onSearch = onSearch,
        onClear = onClear,
        modifier = modifier.fillMaxWidth(),
        placeholder = "Title or topic",
    )
}

@Composable
private fun ArticleFilterControl(filter: ArticleFilter, onFilterChange: (ArticleFilter) -> Unit) {
    RisoSegmentedControl(
        options = ArticleFilter.entries,
        selected = filter,
        onSelectionChange = onFilterChange,
    ) { it.name }
}
