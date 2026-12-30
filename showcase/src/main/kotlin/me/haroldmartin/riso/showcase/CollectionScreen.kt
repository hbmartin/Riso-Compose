@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso.showcase

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoBanner
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoButtonEmphasis
import me.haroldmartin.riso.RisoCheckbox
import me.haroldmartin.riso.RisoConfirmationDialog
import me.haroldmartin.riso.RisoEmptyState
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoLayoutMode
import me.haroldmartin.riso.RisoListItem
import me.haroldmartin.riso.RisoLoadingState
import me.haroldmartin.riso.RisoPageKeys
import me.haroldmartin.riso.RisoPageSwipeMode
import me.haroldmartin.riso.RisoPagedColumn
import me.haroldmartin.riso.RisoPagedListState
import me.haroldmartin.riso.RisoPane
import me.haroldmartin.riso.RisoPickerAction
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoTopBar
import me.haroldmartin.riso.RisoUndoBar
import me.haroldmartin.riso.rememberRisoPagedListState

private val SHORT_PANE_FILTER_COLLAPSE_HEIGHT = 260.dp
private val VERY_SHORT_PANE_COLLAPSE_HEIGHT = 180.dp
private const val ACTION_REMOVE = "Remove"
private const val ACTION_RETRY = "Retry"

@Immutable
internal data class CollectionUiState(
    val articles: List<Article>,
    val appliedQuery: String = "",
    val filter: ArticleFilter = ArticleFilter.All,
    val selectedId: String? = null,
    val activePane: RisoPane = RisoPane.Primary,
    val pendingRemovalId: String? = null,
    val undo: ArticleUndo? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val swipeMode: RisoPageSwipeMode = RisoPageSwipeMode.OnRelease,
    val isHardwarePagingEnabled: Boolean = true,
)

@Immutable
internal data class CollectionCallbacks(
    val onBack: () -> Unit,
    val onSelectArticle: (String) -> Unit,
    val onCloseReader: () -> Unit,
    val onSearch: (String) -> Unit,
    val onClearSearch: () -> Unit,
    val onFilterChange: (ArticleFilter) -> Unit,
    val onClearFilters: () -> Unit,
    val onToggleSaved: (String) -> Unit,
    val onRequestRemove: (String) -> Unit,
    val onConfirmRemove: (String) -> Unit,
    val onCancelRemove: () -> Unit,
    val onUndo: () -> Unit,
    val onDismissUndo: () -> Unit,
    val onRetry: () -> Unit,
    val onLoadSamples: () -> Unit,
)

// A reusable, copyable two-pane collection and reader screen built only with public Riso APIs.
@Composable
@Suppress("LongParameterList", "LongMethod")
internal fun CollectionScreen(
    state: CollectionUiState,
    searchState: TextFieldState,
    callbacks: CollectionCallbacks,
    modifier: Modifier = Modifier,
    listPager: RisoPagedListState = rememberRisoPagedListState(),
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
) {
    val filtered = remember(state.articles, state.appliedQuery, state.filter) {
        filterArticles(articles = state.articles, query = state.appliedQuery, filter = state.filter)
    }
    val selectedArticle = remember(state.articles, state.selectedId) {
        state.articles.findById(state.selectedId)
    }
    val pendingRemoval = remember(state.articles, state.pendingRemovalId) {
        state.articles.findById(state.pendingRemovalId)
    }
    val readerPager = key(selectedArticle?.id) { rememberRisoPagedListState() }
    var isEditing by remember { mutableStateOf(false) }
    var isControlsDialogOpen by rememberSaveable { mutableStateOf(false) }
    // The scaffold composes only the active pane when it shows one, so a reader can open without its list ever showing.
    var isPrimaryAttached by remember {
        mutableStateOf(
            state.activePane == RisoPane.Primary ||
                layoutMode == RisoLayoutMode.TwoPane ||
                layoutMode == RisoLayoutMode.Stacked,
        )
    }
    var isSecondaryAttached by remember { mutableStateOf(false) }
    var pagingTarget by rememberSaveable { mutableStateOf(RisoPane.Primary) }
    val focusManager = LocalFocusManager.current
    val isControlsDialogVisible = isControlsDialogOpen && isPrimaryAttached
    // The controls dialog doesn't outlast its pane. The pane can't close the dialog when it's disposed of, because a
    // configuration change also disposes of it, after the dialog's state was saved.
    if (isControlsDialogOpen && isSecondaryAttached && !isPrimaryAttached) {
        SideEffect { isControlsDialogOpen = false }
    }
    val selectedId = selectedArticle?.id
    DisposableEffect(selectedId) {
        pagingTarget = if (selectedId != null) RisoPane.Secondary else RisoPane.Primary
        onDispose {}
    }
    val routing = PaneRouting(
        hasSelection = selectedArticle != null,
        isPrimaryAttached = isPrimaryAttached,
        isSecondaryAttached = isSecondaryAttached,
        pagingTarget = pagingTarget,
        isEditing = isEditing,
        activePane = state.activePane,
        isDialogVisible = pendingRemoval != null || isControlsDialogVisible,
        isHardwarePagingEnabled = state.isHardwarePagingEnabled,
    )
    // One fallback registration above the pane branches keeps each physical key press owned by a single pager.
    RisoPageKeys(pager = if (routing.isReaderActive) readerPager else listPager, enabled = routing.isKeysAllowed)
    BackHandler(enabled = routing.isCompactReader && !routing.isDialogVisible, onBack = callbacks.onCloseReader)
    RisoScaffold(
        modifier = modifier,
        layoutMode = layoutMode,
        activePane = routing.visiblePane,
        scrollPanes = false,
        topBar = {
            CollectionTopBar(
                compactArticle = selectedArticle.takeIf { routing.isCompactReader },
                callbacks = callbacks,
            )
        },
        bottomBar = {
            state.undo?.let { undo ->
                RisoUndoBar(message = undo.message, onUndo = callbacks.onUndo, onDismiss = callbacks.onDismissUndo)
            }
        },
        primaryPane = {
            DisposableEffect(Unit) {
                isPrimaryAttached = true
                onDispose {
                    isPrimaryAttached = false
                    isEditing = false
                }
            }
            CollectionPrimaryPane(
                state = state,
                filtered = filtered,
                searchState = searchState,
                listPager = listPager,
                isKeysEnabled = routing.isListKeysEnabled,
                callbacks = callbacks,
                isEditing = isEditing,
                isControlsDialogOpen = isControlsDialogOpen,
                onControlsDialogOpenChange = { isControlsDialogOpen = it },
                onEditingChange = { isEditing = it },
                onTargetPrimary = { pagingTarget = RisoPane.Primary },
                onOpenArticle = { id ->
                    // A tap leaves the focus in the search field, which keeps the keyboard open and page keys off.
                    if (isEditing) focusManager.clearFocus()
                    pagingTarget = RisoPane.Secondary
                    callbacks.onSelectArticle(id)
                },
            )
        },
        secondaryPane = {
            DisposableEffect(Unit) {
                isSecondaryAttached = true
                onDispose { isSecondaryAttached = false }
            }
            CollectionReaderPane(
                article = selectedArticle,
                readerPager = readerPager,
                swipeMode = state.swipeMode,
                isKeysEnabled = routing.isReaderKeysEnabled,
                isHeaderShown = !routing.isCompactReader,
                onTargetSecondary = { pagingTarget = RisoPane.Secondary },
                onRequestRemove = callbacks.onRequestRemove,
            )
        },
    )
    if (pendingRemoval != null) {
        RemoveArticleDialog(
            article = pendingRemoval,
            onConfirm = { callbacks.onConfirmRemove(pendingRemoval.id) },
            onDismiss = callbacks.onCancelRemove,
        )
    }
}

private data class PaneRouting(
    val hasSelection: Boolean,
    val isPrimaryAttached: Boolean,
    val isSecondaryAttached: Boolean,
    val pagingTarget: RisoPane,
    val isEditing: Boolean,
    val activePane: RisoPane,
    val isDialogVisible: Boolean,
    val isHardwarePagingEnabled: Boolean,
) {
    // The keyboard can shrink a stacked layout to one pane while search still has focus.
    val visiblePane: RisoPane get() = if (isEditing) RisoPane.Primary else activePane
    val isKeysAllowed: Boolean get() = !isEditing && !isDialogVisible && isHardwarePagingEnabled
    val isCompactReader: Boolean get() = hasSelection && !isPrimaryAttached
    private val isTwoPaneSecondary: Boolean get() = isSecondaryAttached && pagingTarget == RisoPane.Secondary
    val isReaderActive: Boolean get() = hasSelection && (!isPrimaryAttached || isTwoPaneSecondary)
    val isListKeysEnabled: Boolean get() = isKeysAllowed && !isReaderActive
    val isReaderKeysEnabled: Boolean get() = isKeysAllowed && isReaderActive
}

@Composable
private fun CollectionTopBar(compactArticle: Article?, callbacks: CollectionCallbacks) {
    if (compactArticle != null) {
        RisoTopBar(title = compactArticle.title, onBack = callbacks.onCloseReader) {
            RisoButton(onClick = { callbacks.onRequestRemove(compactArticle.id) }) { Text(ACTION_REMOVE) }
        }
    } else {
        RisoTopBar(title = "Articles", onBack = callbacks.onBack) {
            RisoButton(onClick = callbacks.onRetry, emphasis = RisoButtonEmphasis.Strong) { Text("Sync") }
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun CollectionPrimaryPane(
    state: CollectionUiState,
    filtered: List<Article>,
    searchState: TextFieldState,
    listPager: RisoPagedListState,
    isKeysEnabled: Boolean,
    callbacks: CollectionCallbacks,
    isEditing: Boolean,
    isControlsDialogOpen: Boolean,
    onControlsDialogOpenChange: (Boolean) -> Unit,
    onEditingChange: (Boolean) -> Unit,
    onTargetPrimary: () -> Unit,
    onOpenArticle: (String) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isShortWindow = maxHeight < SHORT_PANE_FILTER_COLLAPSE_HEIGHT
        val isVeryShortWindow = maxHeight < VERY_SHORT_PANE_COLLAPSE_HEIGHT
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        ) {
            CollectionControls(
                searchState = searchState,
                appliedQuery = state.appliedQuery,
                filter = state.filter,
                isShortWindow = isShortWindow,
                isVeryShortWindow = isVeryShortWindow,
                isEditing = isEditing,
                isDialogOpen = isControlsDialogOpen,
                onDialogOpenChange = onControlsDialogOpenChange,
                onEditingChange = onEditingChange,
                onSearch = { query ->
                    callbacks.onSearch(query)
                    listPager.showItem(0)
                    // Closes the keyboard over the results and points the page keys at them, also when an article is
                    // open beside them.
                    onTargetPrimary()
                    if (isEditing) focusManager.clearFocus()
                },
                onClearSearch = {
                    callbacks.onClearSearch()
                    listPager.showItem(0)
                    onTargetPrimary()
                },
                onFilterChange = { next ->
                    callbacks.onFilterChange(next)
                    listPager.showItem(0)
                    onTargetPrimary()
                },
            )
            if (state.errorMessage != null && state.articles.isNotEmpty()) {
                RisoBanner(message = state.errorMessage, glyph = RisoGlyphKind.Error) {
                    RisoButton(onClick = callbacks.onRetry) { Text(ACTION_RETRY) }
                }
            }
            CollectionListBody(
                state = state,
                filtered = filtered,
                listPager = listPager,
                isKeysEnabled = isKeysEnabled,
                callbacks = callbacks,
                onTargetPrimary = onTargetPrimary,
                onOpenArticle = onOpenArticle,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun CollectionListBody(
    state: CollectionUiState,
    filtered: List<Article>,
    listPager: RisoPagedListState,
    isKeysEnabled: Boolean,
    callbacks: CollectionCallbacks,
    onTargetPrimary: () -> Unit,
    onOpenArticle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        state.isLoading && state.articles.isEmpty() -> RisoLoadingState(
            modifier = modifier.fillMaxWidth(),
            message = "Loading articles…",
            supporting = "Fetching your reading list",
        )

        state.errorMessage != null && state.articles.isEmpty() -> RisoEmptyState(
            message = state.errorMessage,
            modifier = modifier.fillMaxWidth(),
            supporting = "Could not load your articles.",
            glyph = RisoGlyphKind.Error,
        ) { RisoButton(onClick = callbacks.onRetry) { Text(ACTION_RETRY) } }

        state.articles.isEmpty() -> RisoEmptyState(
            message = "No articles yet",
            modifier = modifier.fillMaxWidth(),
            supporting = "Load the sample collection to start reading.",
            glyph = RisoGlyphKind.Check,
        ) { RisoButton(onClick = callbacks.onLoadSamples) { Text("Load sample articles") } }

        filtered.isEmpty() -> RisoEmptyState(
            message = "No matching articles",
            modifier = modifier.fillMaxWidth(),
            supporting = "Change the query or reset the active filter.",
            glyph = RisoGlyphKind.Ellipsis,
        ) {
            RisoButton(
                onClick = {
                    callbacks.onClearFilters()
                    listPager.showItem(0)
                    onTargetPrimary()
                },
            ) { Text("Clear filters") }
        }

        else -> Column(modifier = modifier.fillMaxWidth()) {
            CollectionPositionText(state = listPager)
            RisoPagedColumn(
                items = filtered,
                itemKey = { it.id },
                modifier = Modifier.weight(1f).trackPaneTarget(onTargetPrimary),
                state = listPager,
                swipeMode = state.swipeMode,
                keys = isKeysEnabled,
            ) { article ->
                ArticleRow(
                    article = article,
                    onOpen = { onOpenArticle(article.id) },
                    onToggleSave = { callbacks.onToggleSaved(article.id) },
                )
            }
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun CollectionReaderPane(
    article: Article?,
    readerPager: RisoPagedListState,
    swipeMode: RisoPageSwipeMode,
    isKeysEnabled: Boolean,
    isHeaderShown: Boolean,
    onTargetSecondary: () -> Unit,
    onRequestRemove: (String) -> Unit,
) {
    if (article == null) {
        RisoEmptyState(
            message = "Select an article",
            modifier = Modifier.fillMaxSize(),
            supporting = "Choose an article from the list to read it here.",
        )
    } else {
        Column(
            modifier = Modifier.fillMaxSize().trackPaneTarget(onTargetSecondary),
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        ) {
            if (isHeaderShown) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = article.title,
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = RisoTheme.typography.subheading,
                    )
                    RisoButton(onClick = { onRequestRemove(article.id) }) { Text(ACTION_REMOVE) }
                }
            }
            Text(text = article.supporting, style = RisoTheme.typography.supporting)
            CollectionPositionText(state = readerPager)
            RisoPagedColumn(
                items = article.paragraphs,
                itemKey = { it.id },
                modifier = Modifier.weight(1f),
                state = readerPager,
                swipeMode = swipeMode,
                keys = isKeysEnabled,
            ) { paragraph ->
                Text(
                    text = paragraph.text,
                    modifier = Modifier.fillMaxWidth().padding(vertical = RisoTheme.spacing.small),
                    style = RisoTheme.typography.body,
                )
            }
        }
    }
}

// Reads position independently so turning a page does not recompose the surrounding screen. The text keeps its line
// while there is no position: a list with no room has none, and a line that came and went with it would take that room
// again.
@Composable
private fun CollectionPositionText(state: RisoPagedListState) {
    val position = state.position
    Text(
        text = position?.let { "${it.firstIndex + 1}–${it.lastIndex + 1} of ${it.itemCount}" }.orEmpty(),
        modifier = if (position == null) Modifier.clearAndSetSemantics {} else Modifier,
        style = RisoTheme.typography.supporting,
    )
}

@Composable
private fun ArticleRow(article: Article, onOpen: () -> Unit, onToggleSave: () -> Unit) {
    RisoListItem(
        title = { Text(article.title) },
        onClick = onOpen,
        onClickLabel = "Read",
        supporting = { Text(article.supporting) },
        trailing = {
            val action = if (article.isSaved) "Saved" else "Save"
            RisoCheckbox(
                checked = article.isSaved,
                onCheckedChange = { onToggleSave() },
                modifier = Modifier.semantics {
                    contentDescription = "$action: ${article.title} (${article.supporting})"
                },
            )
        },
    )
}

@Composable
private fun RemoveArticleDialog(article: Article, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    RisoConfirmationDialog(
        title = "Remove this article?",
        message = "Removing \"${article.title}\" takes it out of your reading list. You can undo " +
            "this change immediately from the bottom bar.",
        confirm = RisoPickerAction(label = ACTION_REMOVE, onClick = onConfirm),
        dismissLabel = "Keep article",
        onDismissRequest = onDismiss,
    )
}

private fun Modifier.trackPaneTarget(onTarget: () -> Unit): Modifier = this
    .onFocusChanged { if (it.hasFocus) onTarget() }
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press) onTarget()
            }
        }
    }
