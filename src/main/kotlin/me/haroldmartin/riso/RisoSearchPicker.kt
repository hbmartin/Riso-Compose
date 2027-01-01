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
import androidx.compose.ui.focus.FocusRequester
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
import java.text.Normalizer

// A row's key is its place among the options shown: options needn't be unique or fit in a Bundle, and a new query
// starts the list over anyway.
private val placeKey: (IndexedValue<*>) -> Any = { it.index }

/**
 * A search field and single-choice paged list whose query and filtering the app controls.
 * For short lists, consider [RisoRadioGroup] or [RisoSelectField]. This picker fills its space, so it needs a
 * bounded height, as a pane of a [RisoPickerDialog] or of a [RisoScaffold] with `scrollPanes = false` has.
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
 * show. The search field keeps editing keys. When the page buttons don't fit, the arrow keys move focus across
 * page boundaries regardless of [keys]. From the first or last visible result, the side arrows can reach controls
 * above or below the list. From a result taller than the list, they go to the search field and to the control that
 * follows the list in the focus order.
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
 * @param keys Whether dedicated page keys turn pages. Volume paging also requires [RisoPaging.volumeKeys].
 * This overrides only [RisoPaging.keys] in the theme.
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
    keys: Boolean = RisoTheme.paging.keys,
    optionLabel: @Composable (T) -> String,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    // The first text is the one the list was at already, at the start and when the screen comes back.
    LaunchedEffect(key1 = state, key2 = listState) {
        snapshotFlow { state.text.toString() }.drop(count = 1).collect { listState.showItem(index = 0) }
    }
    // One choice has one mark, and options needn't be unique. A null selection means none, even if options hold null.
    val selectedPlace = remember(options, selected) { if (selected == null) -1 else options.indexOf(selected) }
    val fieldFocus = remember { FocusRequester() }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        RisoSearchFieldContent(
            state = state,
            label = label,
            onSearch = { keyboard?.hide() },
            onClear = { state.clearText() },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            placeholder = placeholder,
            fieldFocus = fieldFocus,
        )
        if (options.isEmpty()) {
            RisoEmptyState(message = emptyMessage, modifier = Modifier.weight(1f).fillMaxWidth())
        } else {
            val focusManager = LocalFocusManager.current
            val layoutDirection = LocalLayoutDirection.current
            val exits = remember(focusManager, layoutDirection) {
                ResultExits(layoutDirection = layoutDirection, focusManager = focusManager, searchField = fieldFocus)
            }
            RisoPagedColumn(
                items = remember(options) { options.withIndex().toList() },
                itemKey = placeKey,
                modifier = Modifier.weight(1f).fillMaxWidth().onKeyEvent { event ->
                    listState.onResultArrow(event, exits)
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
 * A single-choice paged list with built-in label search that ignores case and accents by default.
 * For short lists, consider [RisoRadioGroup] or [RisoSelectField]. This picker fills its space, so it needs a
 * bounded height, as a pane of a [RisoPickerDialog] or of a [RisoScaffold] with `scrollPanes = false` has.
 *
 * This overload keeps the query itself and shows the options whose label contains it, ignoring case, accents
 * and surrounding spaces. For large datasets or searches beyond the label, use the overload that takes
 * the query and the options to show.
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
 * The list opens on the page that starts with [selected]. A new query returns it to its first page. The search field
 * keeps editing keys. When the page buttons don't fit, the Up and Down arrow keys can move focus across page boundaries
 * regardless of [keys]. From the first or last visible result, the side arrows can reach controls above or below
 * the list. From a result taller than the list, they go to the search field and to the control that follows the list
 * in the focus order.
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
 * @param keys Whether dedicated page keys turn pages. Volume paging also requires [RisoPaging.volumeKeys].
 * This overrides only [RisoPaging.keys] in the theme.
 * @param matches Optional matcher given the original label and trimmed query, for language-specific rules.
 * @param optionLabel The text of an option's row, which the query is looked for in.
 */
@Composable
public fun <T> RisoSearchPicker(
    options: List<T>,
    selected: T?,
    onSelectionChange: (T) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String? = null,
    emptyMessage: String = stringResource(R.string.riso_no_matches),
    keys: Boolean = RisoTheme.paging.keys,
    matches: ((label: String, query: String) -> Boolean)? = null,
    optionLabel: @Composable (T) -> String,
) {
    val state = rememberTextFieldState()
    val labels = options.map { optionLabel(it) }
    val query by remember(state) { derivedStateOf { state.text.toString().trim() } }
    val comparable = remember(labels, matches) { if (matches == null) labels.map { it.foldAccents() } else labels }
    val shown = remember(options, comparable, query, matches) {
        val needle = if (matches == null) query.foldAccents() else query
        options.filterIndexed { index, _ ->
            matches?.invoke(comparable[index], needle) ?: comparable[index].contains(needle, ignoreCase = true)
        }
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
        // The list holds the options shown, which a matcher can narrow even for an empty query.
        listState = rememberRisoPagedListState(
            initialIndex = if (selected == null) 0 else shown.indexOf(selected).coerceAtLeast(minimumValue = 0),
        ),
        keys = keys,
        optionLabel = optionLabel,
    )
}

private fun RisoPagedListState.onResultArrow(event: KeyEvent, exits: ResultExits): Boolean {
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
            exits.leave(
                key = event.key,
                isTall = focused in place.tallKeys,
                isAtBackwardEdge = isAtBackwardEdge,
                isAtForwardEdge = isAtForwardEdge,
            )
        }

        else -> {
            false
        }
    }
}

// The ways out of the results for a side arrow, from the first or last of them on a page.
private class ResultExits(
    private val layoutDirection: LayoutDirection,
    private val focusManager: FocusManager,
    private val searchField: FocusRequester,
) {
    fun leave(key: Key, isTall: Boolean, isAtBackwardEdge: Boolean, isAtForwardEdge: Boolean): Boolean {
        val isLeft = key == Key.DirectionLeft
        val isTowardStart = isLeft == (layoutDirection == LayoutDirection.Ltr)
        val isAtEdge = if (isTowardStart) isAtBackwardEdge else isAtForwardEdge
        val sideways = if (isLeft) FocusDirection.Left else FocusDirection.Right
        // Prefer an actual neighbor on that side, such as a second pane.
        return isAtEdge && (focusManager.moveFocus(sideways) || moveOutside(isTowardStart, isTall))
    }

    // A search by position starts from the whole of the row. A row taller than the list reaches past the field above it
    // and the controls below it, so nothing is above or below: go by the order of focus instead.
    private fun moveOutside(isTowardStart: Boolean, isTall: Boolean): Boolean = when {
        isTall && isTowardStart -> searchField.requestFocus()
        isTall -> focusManager.moveFocus(FocusDirection.Next)
        isTowardStart -> focusManager.moveFocus(FocusDirection.Up)
        else -> focusManager.moveFocus(FocusDirection.Down)
    }
}

// Preserve vowel signs and variation selectors outside the combining diacritics block.
private fun String.foldAccents(): String = Normalizer.normalize(this, Normalizer.Form.NFD)
    .filterNot { it in '\u0300'..'\u036f' }
