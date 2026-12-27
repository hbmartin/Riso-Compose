@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoExpandableSection
import me.haroldmartin.riso.RisoLayoutMode
import me.haroldmartin.riso.RisoOptionGroup
import me.haroldmartin.riso.RisoPageSwipeMode
import me.haroldmartin.riso.RisoPane
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.rememberRisoPagedListState
import me.haroldmartin.riso.risoVerticalScroll

private const val SYNC_ERROR_MESSAGE = "Couldn't sync articles. Check your connection."
private val LAB_CONTROLS_MAX_HEIGHT = 200.dp

internal sealed interface CollectionLabAction {
    data object InsertAbove : CollectionLabAction

    data class RemoveAnchor(val id: String?) : CollectionLabAction

    data object ToggleError : CollectionLabAction

    data object ToggleLoading : CollectionLabAction

    data object ClearData : CollectionLabAction

    data class SetSwipeMode(val mode: RisoPageSwipeMode) : CollectionLabAction
}

internal class CollectionViewModel : ViewModel() {
    var uiState: CollectionUiState by mutableStateOf(CollectionUiState(articles = sampleArticles()))
        private set

    private val insertedCount = mutableIntStateOf(0)

    fun selectArticle(id: String) {
        if (uiState.articles.any { it.id == id }) {
            uiState = uiState.copy(selectedId = id, activePane = RisoPane.Secondary)
        }
    }

    fun closeReader() {
        uiState = uiState.copy(activePane = RisoPane.Primary)
    }

    fun updateFilter(query: String = uiState.appliedQuery, filter: ArticleFilter = uiState.filter) {
        uiState = uiState.copy(appliedQuery = query, filter = filter)
    }

    fun toggleSaved(id: String) {
        uiState = uiState.copy(
            articles = uiState.articles.map { article ->
                if (article.id == id) article.copy(isSaved = !article.isSaved) else article
            },
        )
    }

    fun setPendingRemoval(id: String?) {
        val validId = id?.takeIf { target -> uiState.articles.any { it.id == target } }
        uiState = uiState.copy(pendingRemovalId = validId)
    }

    fun confirmRemove(id: String) {
        // Clear pending target synchronously so repeated activations cannot remove twice.
        if (uiState.pendingRemovalId != id) return
        val previous = uiState.articles
        val removed = previous.firstOrNull { it.id == id }
        val following = previous.dropWhile { it.id != id }.drop(1)
        val isRemovingSelected = uiState.selectedId == id
        uiState = uiState.copy(
            articles = previous.filterNot { it.id == id },
            pendingRemovalId = null,
            selectedId = if (isRemovingSelected) null else uiState.selectedId,
            activePane = if (isRemovingSelected) RisoPane.Primary else uiState.activePane,
            undo = removed?.let {
                ArticleUndo(message = "Article removed", article = it, followingIds = following.map(Article::id))
            },
        )
    }

    fun resolveUndo(isApply: Boolean) {
        val currentUndo = uiState.undo
        uiState = if (isApply && currentUndo != null) {
            uiState.copy(articles = uiState.articles.restore(currentUndo), undo = null)
        } else {
            uiState.copy(undo = null)
        }
    }

    fun retry() {
        val nextArticles = uiState.articles.ifEmpty { sampleArticles() }
        uiState = uiState.copy(articles = nextArticles, isLoading = false, errorMessage = null)
    }

    fun loadSamples() {
        uiState = uiState.copy(
            articles = sampleArticles(),
            isLoading = false,
            errorMessage = null,
            pendingRemovalId = null,
            undo = null,
        )
    }

    fun applyLabAction(action: CollectionLabAction) {
        uiState = when (action) {
            CollectionLabAction.InsertAbove -> {
                insertedCount.intValue += 1
                uiState.copy(
                    articles = listOf(insertedArticle(insertedCount.intValue)) + uiState.articles,
                    isLoading = false,
                )
            }

            is CollectionLabAction.RemoveAnchor -> {
                uiState.removeArticleForLab(action.id)
            }

            CollectionLabAction.ToggleError -> {
                uiState.copy(
                    errorMessage = if (uiState.errorMessage == null) SYNC_ERROR_MESSAGE else null,
                    isLoading = false,
                )
            }

            CollectionLabAction.ToggleLoading -> {
                uiState.toggleLoadingForLab()
            }

            CollectionLabAction.ClearData -> {
                uiState.copy(
                    articles = emptyList(),
                    isLoading = false,
                    selectedId = null,
                    activePane = RisoPane.Primary,
                    pendingRemovalId = null,
                    undo = null,
                )
            }

            is CollectionLabAction.SetSwipeMode -> {
                uiState.copy(swipeMode = action.mode)
            }
        }
    }
}

private fun CollectionUiState.toggleLoadingForLab(): CollectionUiState = if (isLoading) {
    copy(isLoading = false, articles = articles.ifEmpty { sampleArticles() })
} else {
    copy(
        articles = emptyList(),
        isLoading = true,
        errorMessage = null,
        selectedId = null,
        activePane = RisoPane.Primary,
        pendingRemovalId = null,
        undo = null,
    )
}

private fun CollectionUiState.removeArticleForLab(id: String?): CollectionUiState {
    if (id == null) return this
    val isRemovingSelected = selectedId == id
    return copy(
        articles = articles.filterNot { it.id == id },
        selectedId = if (isRemovingSelected) null else selectedId,
        activePane = if (isRemovingSelected) RisoPane.Primary else activePane,
        pendingRemovalId = if (pendingRemovalId == id) null else pendingRemovalId,
    )
}

@Composable
internal fun CollectionExample(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CollectionViewModel = viewModel(),
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
) {
    val searchState = rememberTextFieldState()
    val listPager = rememberRisoPagedListState()
    val state = viewModel.uiState
    val filtered = remember(state.articles, state.appliedQuery, state.filter) {
        filterArticles(articles = state.articles, query = state.appliedQuery, filter = state.filter)
    }
    var areLabControlsOpen by rememberSaveable { mutableStateOf(false) }
    val callbacks = remember(viewModel, searchState, onClose) {
        CollectionCallbacks(
            onBack = onClose,
            onSelectArticle = viewModel::selectArticle,
            onCloseReader = viewModel::closeReader,
            onSearch = { query -> viewModel.updateFilter(query = query) },
            onClearSearch = {
                searchState.clearText()
                viewModel.updateFilter(query = "")
            },
            onFilterChange = { filter -> viewModel.updateFilter(filter = filter) },
            onClearFilters = {
                searchState.clearText()
                viewModel.updateFilter(query = "", filter = ArticleFilter.All)
            },
            onToggleSaved = viewModel::toggleSaved,
            onRequestRemove = { id -> viewModel.setPendingRemoval(id) },
            onConfirmRemove = viewModel::confirmRemove,
            onCancelRemove = { viewModel.setPendingRemoval(null) },
            onUndo = { viewModel.resolveUndo(isApply = true) },
            onDismissUndo = { viewModel.resolveUndo(isApply = false) },
            onRetry = viewModel::retry,
            onLoadSamples = viewModel::loadSamples,
        )
    }
    Column(modifier = modifier.fillMaxSize()) {
        CollectionScreen(
            state = state,
            searchState = searchState,
            callbacks = callbacks,
            modifier = Modifier.weight(1f),
            listPager = listPager,
            layoutMode = layoutMode,
        )
        CollectionLabBar(
            expanded = areLabControlsOpen,
            onExpandedChange = { areLabControlsOpen = it },
            swipeMode = state.swipeMode,
            hasAnchor = listPager.position != null,
            onAction = { action ->
                val resolved = if (action is CollectionLabAction.RemoveAnchor) {
                    val anchorId = listPager.position?.firstIndex?.let(filtered::getOrNull)?.id
                    CollectionLabAction.RemoveAnchor(anchorId)
                } else {
                    action
                }
                viewModel.applyLabAction(resolved)
            },
        )
    }
}

// Showcase-only controls kept outside CollectionScreen so the screen itself remains copyable.
@Composable
private fun CollectionLabBar(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    swipeMode: RisoPageSwipeMode,
    hasAnchor: Boolean,
    onAction: (CollectionLabAction) -> Unit,
) {
    RisoExpandableSection(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        title = { Text("Showcase controls") },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = RisoTheme.spacing.medium, vertical = RisoTheme.spacing.small),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = LAB_CONTROLS_MAX_HEIGHT)
                .risoVerticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
                verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
            ) {
                RisoButton(onClick = { onAction(CollectionLabAction.InsertAbove) }) { Text("Insert above") }
                RisoButton(
                    onClick = { onAction(CollectionLabAction.RemoveAnchor(null)) },
                    enabled = hasAnchor,
                ) { Text("Remove anchor") }
                RisoButton(onClick = { onAction(CollectionLabAction.ToggleError) }) { Text("Toggle error") }
                RisoButton(onClick = { onAction(CollectionLabAction.ToggleLoading) }) { Text("Toggle loading") }
                RisoButton(onClick = { onAction(CollectionLabAction.ClearData) }) { Text("Clear data") }
            }
            RisoOptionGroup(
                options = RisoPageSwipeMode.entries,
                selected = swipeMode,
                onSelectionChange = { mode -> onAction(CollectionLabAction.SetSwipeMode(mode)) },
                label = "Swipe mode",
                optionLabel = { it.name },
            )
        }
    }
}
