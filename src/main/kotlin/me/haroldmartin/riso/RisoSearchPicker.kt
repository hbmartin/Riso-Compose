package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.flow.drop

// A row's key is its place among the options shown: options needn't be unique or fit in a Bundle, and a new query
// starts the list over anyway.
private val placeKey: (IndexedValue<*>) -> Any = { it.index }

/**
 * A search field above a paged list of options, one of which is selected: for a choice among more options than a
 * [RisoRadioGroup] or a [RisoSelectField] shows well, such as a time zone. It fills its space, so it needs a bounded
 * height, as a pane of a [RisoPickerDialog] or of a [RisoScaffold] with `scrollPanes = false` has.
 *
 * This overload leaves the filtering to the caller: pass the options that match [state]'s text, in the order to show
 * them. Use it to search more than the labels, to rank the matches, or to search a list too long to hold.
 *
 * ```
 * val query = rememberTextFieldState()
 * RisoSearchPicker(
 *     state = query,
 *     options = zones.filter { it.matches(query.text) },
 *     selected = zone,
 *     onSelectionChange = { zone = it },
 *     label = "Time zone",
 * ) { it.city }
 * ```
 *
 * A new query returns the list to its first page. The keyboard's search button hides the keyboard, so the matches
 * show. Unless [keys] is false, Page Up, Page Down and the volume keys turn the list's pages while focus is in the
 * list, not while it is in the field. For keys that turn pages wherever focus is, pass [listState] to [RisoPageKeys],
 * which has a switch of its own. When the page buttons don't fit, the Up and Down arrow keys can move focus across
 * page boundaries regardless of [keys]. From the first or last visible result, the side arrows can reach controls
 * above or below the list.
 *
 * @param T The type of the options.
 * @param state Holds the query. Create it with `rememberTextFieldState()`. The field's clear button empties it.
 * @param options The options to show for the query, in display order.
 * @param selected The selected option, or `null` for none. It is marked when it is among [options]. If several
 * options equal it, only the first is marked.
 * @param onSelectionChange Called with an option when it is clicked.
 * @param label The label shown above the search field and announced with it.
 * @param modifier The modifier applied to the field and the list together.
 * @param enabled Whether the field accepts input and the options can be clicked.
 * @param placeholder A hint shown in italics while the query is empty, or `null` for none.
 * @param emptyMessage What the list's place says when [options] is empty.
 * @param listState The list's position and page controls.
 * @param keys Whether Page Up and Page Down, and the volume keys, turn the list's pages while focus is inside the
 * list. When false, the volume keys pass through, and Page Up and Page Down use Compose's default focus movement.
 * @param optionLabel The text of an option's row.
 */
@Composable
@Suppress("LongParameterList")
public fun <T> RisoSearchPicker(
    state: TextFieldState,
    options: List<T>,
    selected: T?,
    onSelectionChange: (T) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String? = null,
    emptyMessage: String = stringResource(R.string.riso_no_matches),
    listState: RisoPagedListState = rememberRisoPagedListState(),
    keys: Boolean = true,
    optionLabel: @Composable (T) -> String,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    // The first text is the one the list was at already, at the start and when the screen comes back.
    LaunchedEffect(key1 = state, key2 = listState) {
        snapshotFlow { state.text.toString() }.drop(count = 1).collect { listState.showItem(index = 0) }
    }
    // One choice has one mark, and options needn't be unique. A null selection means none, even if options hold null.
    val selectedPlace = remember(options, selected) { if (selected == null) -1 else options.indexOf(selected) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        RisoSearchField(
            state = state,
            label = label,
            onSearch = { keyboard?.hide() },
            onClear = { state.clearText() },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            placeholder = placeholder,
        )
        if (options.isEmpty()) {
            RisoEmptyState(message = emptyMessage, modifier = Modifier.weight(1f).fillMaxWidth())
        } else {
            val focusManager = LocalFocusManager.current
            val layoutDirection = LocalLayoutDirection.current
            RisoPagedColumn(
                items = remember(options) { options.withIndex().toList() },
                itemKey = placeKey,
                modifier = Modifier.weight(1f).fillMaxWidth().onKeyEvent { event ->
                    listState.onResultArrow(event, focusManager, layoutDirection)
                },
                state = listState,
                keys = keys,
            ) { (place, option) ->
                RisoRadioRow(
                    selected = place == selectedPlace,
                    onClick = { onSelectionChange(option) },
                    enabled = enabled,
                ) { Text(optionLabel(option)) }
            }
        }
    }
}

/**
 * A search field above a paged list of options, one of which is selected: for a choice among more options than a
 * [RisoRadioGroup] or a [RisoSelectField] shows well, such as a time zone. It fills its space, so it needs a bounded
 * height, as a pane of a [RisoPickerDialog] or of a [RisoScaffold] with `scrollPanes = false` has.
 *
 * This overload keeps the query itself and shows the options whose label contains it, ignoring case and the spaces
 * around it. It asks for the label of every option to do so, so for thousands of options, or to search more than the
 * labels, use the overload that takes the query and the options to show.
 *
 * ```
 * RisoSearchPicker(
 *     options = zones,
 *     selected = zone,
 *     onSelectionChange = { zone = it },
 *     label = "Time zone",
 * ) { it.city }
 * ```
 *
 * The list opens on the page that starts with [selected]. A new query returns it to its first page. Unless [keys] is
 * false, Page Up, Page Down and the volume keys turn its pages while focus is in the list, not while it is in the
 * field. When the page buttons don't fit, the Up and Down arrow keys can move focus across page boundaries
 * regardless of [keys]. From the first or last visible result, the side arrows can reach controls above or below
 * the list.
 *
 * @param T The type of the options.
 * @param options All the options, in display order.
 * @param selected The selected option, or `null` for none. It is marked when it is among [options]. If several
 * options equal it, only the first is marked.
 * @param onSelectionChange Called with an option when it is clicked.
 * @param label The label shown above the search field and announced with it.
 * @param modifier The modifier applied to the field and the list together.
 * @param enabled Whether the field accepts input and the options can be clicked.
 * @param placeholder A hint shown in italics while the query is empty, or `null` for none.
 * @param emptyMessage What the list's place says when no option matches.
 * @param keys Whether Page Up and Page Down, and the volume keys, turn the list's pages while focus is inside the
 * list. When false, the volume keys pass through, and Page Up and Page Down use Compose's default focus movement.
 * @param optionLabel The text of an option's row, which the query is looked for in.
 */
@Composable
@Suppress("LongParameterList")
public fun <T> RisoSearchPicker(
    options: List<T>,
    selected: T?,
    onSelectionChange: (T) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String? = null,
    emptyMessage: String = stringResource(R.string.riso_no_matches),
    keys: Boolean = true,
    optionLabel: @Composable (T) -> String,
) {
    val state = rememberTextFieldState()
    val labels = options.map { optionLabel(it) }
    val query by remember(state) { derivedStateOf { state.text.toString().trim() } }
    val shown = remember(key1 = options, key2 = labels, key3 = query) {
        options.filterIndexed { index, _ -> labels[index].contains(other = query, ignoreCase = true) }
    }
    RisoSearchPicker(
        state = state,
        options = shown,
        selected = selected,
        onSelectionChange = onSelectionChange,
        label = label,
        modifier = modifier,
        enabled = enabled,
        placeholder = placeholder,
        emptyMessage = emptyMessage,
        listState = rememberRisoPagedListState(
            initialIndex = if (selected == null) 0 else options.indexOf(selected).coerceAtLeast(minimumValue = 0),
        ),
        keys = keys,
        optionLabel = optionLabel,
    )
}

private fun RisoPagedListState.onResultArrow(
    event: KeyEvent,
    focusManager: FocusManager,
    layoutDirection: LayoutDirection,
): Boolean {
    val focused = place.focusedKey
    val isArrowPagingAvailable = place.arePageButtonsHiddenForSpace && event.nativeKeyEvent.hasNoModifiers()
    if (focused == null || !isArrowPagingAvailable || event.type != KeyEventType.KeyDown) return false
    val isAtBackwardEdge = hasPrevious && focused == place.shownKeys.firstOrNull()
    val isAtForwardEdge = hasNext && focused == place.shownKeys.lastOrNull()
    return when (event.key) {
        Key.DirectionDown -> {
            isAtForwardEdge && turnFromArrow(isForward = true)
        }

        Key.DirectionUp -> {
            isAtBackwardEdge && turnFromArrow(isForward = false)
        }

        Key.DirectionLeft, Key.DirectionRight -> {
            focusManager.moveOutsideResults(
                key = event.key,
                layoutDirection = layoutDirection,
                isAtBackwardEdge = isAtBackwardEdge,
                isAtForwardEdge = isAtForwardEdge,
            )
        }

        else -> {
            false
        }
    }
}

private fun FocusManager.moveOutsideResults(
    key: Key,
    layoutDirection: LayoutDirection,
    isAtBackwardEdge: Boolean,
    isAtForwardEdge: Boolean,
): Boolean {
    val isLeft = key == Key.DirectionLeft
    val isTowardStart = isLeft == (layoutDirection == LayoutDirection.Ltr)
    val isAtEdge = if (isTowardStart) isAtBackwardEdge else isAtForwardEdge
    val sideways = if (isLeft) FocusDirection.Left else FocusDirection.Right
    val outside = if (isTowardStart) FocusDirection.Up else FocusDirection.Down
    // Prefer an actual neighbor on that side, such as a second pane.
    return isAtEdge && (moveFocus(sideways) || moveFocus(outside))
}
