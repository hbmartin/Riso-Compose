@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat

/**
 * Chooses which [pager] gets unhandled page keys. A single list or pane already pages after a tap, and so does a
 * list inside a scrolling pane, which pages before the pane does.
 * Use this for custom routing, such as two independent lists. Focused controls get the first chance.
 * While any registration exists in the window, automatic routing yields to these registrations, even if
 * all are disabled. The last enabled registration that can turn a page wins.
 *
 * At the edge the key passes through. A key that is held down stays with the pager it first turned until it is
 * released. While a text field has focus it keeps Page Up and Page Down. Volume paging requires
 * [RisoPaging.volumeKeys]. Call inside a dialog to affect only its window. On Android 8 the host must be an AndroidX
 * ComponentActivity.
 *
 * @param pager The state of the list or pane to move.
 * @param enabled Whether this registration handles keys. Defaults to the theme's hardware paging switch.
 */
@Composable
public fun RisoPageKeys(pager: RisoPager, enabled: Boolean = RisoTheme.paging.keys) {
    rememberPageTarget(pager = pager, paging = RisoTheme.paging.copy(keys = enabled), isExplicit = true)
}

// A pane can host its own list or scroll instead of the scaffold's scroll.
@Suppress("CompositionLocalAllowlist")
internal val LocalPageTarget = staticCompositionLocalOf { PageKeyScope() }

// Whether what's inside comes first for the keys nothing is focused for. With two panes showing, the one the keys are
// meant for does, and the other still gets them while the first has nothing to page. A scope ranks only what's in its
// own window: a dialog or a popup opened from inside it starts over, since it's all there is to page there.
internal class PageKeyScope(
    private val view: View? = null,
    private val isPreferred: Boolean = true,
    private val parent: PageKeyScope? = null,
) {
    fun prefers(root: View): Boolean = view?.rootView !== root || (isPreferred && parent?.prefers(root) != false)
}

@Composable
internal fun rememberPageTarget(
    pager: RisoPager,
    paging: RisoPaging,
    isExplicit: Boolean = false,
    isAutomatic: Boolean = true,
): PageTarget {
    val view = LocalView.current
    val current by rememberUpdatedState(pager)
    val options by rememberUpdatedState(paging)
    val isOffered by rememberUpdatedState(isAutomatic)
    val scope by rememberUpdatedState(LocalPageTarget.current)
    val target = remember(key1 = view, key2 = isExplicit) {
        PageTarget(
            view = view,
            isExplicit = isExplicit,
            pager = { current },
            paging = { options },
            isAutomatic = { isOffered },
            scope = { scope },
        )
    }
    // Swapping pagers leaves priority alone. Re-enabling moves a registration to the front.
    DisposableEffect(target) {
        val window = view.rootView.pageKeys()
        window.add(target)
        onDispose { window.remove(target) }
    }
    if (isExplicit && paging.keys) {
        DisposableEffect(target) {
            view.rootView.pageKeys().prioritize(target)
            onDispose {}
        }
    }
    return target
}

internal class PageTarget(
    val view: View,
    val isExplicit: Boolean,
    val pager: () -> RisoPager,
    val paging: () -> RisoPaging,
    val isAutomatic: () -> Boolean,
    private val scope: () -> PageKeyScope,
) {
    // Where the container is in the tree, while it's there. A target of RisoPageKeys has no place of its own.
    @Suppress("AvoidVarsExceptWithDelegate")
    var node: PageTargetNode? = null

    fun focused(event: KeyEvent): Boolean = view.rootView.pageKeys().dispatch(event, this)

    // The targets whose content this one is part of, from the nearest out.
    fun enclosing(): List<PageTarget> = node?.enclosingTargets().orEmpty()

    // Whether any of it shows. A container scrolled out of the one around it isn't what the keys are meant for.
    fun isInView(): Boolean = node?.isInView() != false

    fun isPreferred(): Boolean = scope().prefers(view.rootView)

    fun accepts(event: KeyEvent): Boolean {
        val config = paging()
        return config.keys && (!event.isVolumeKey() || config.volumeKeys)
    }
}

private fun View.pageKeys(): WindowPageKeys =
    getTag(R.id.riso_page_keys) as? WindowPageKeys ?: WindowPageKeys(this).also { setTag(R.id.riso_page_keys, it) }

// The decor view owns pending presses, including across a focus or enabled-state change. Keeping only one
// listener also makes AndroidX's pre-28 dispatch order agree with Android's own.
@Suppress("AvoidVarsExceptWithDelegate")
private class WindowPageKeys(private val root: View) {
    private var targets = emptyList<PageTarget>()
    private val keys = PagingKeys()
    private var focusedEvent: android.view.KeyEvent? = null
    private val listener = ViewCompat.OnUnhandledKeyEventListenerCompat { _, event -> dispatch(KeyEvent(event)) }

    private val windowFocus = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
        if (!hasFocus) {
            keys.clear()
            focusedEvent = null
        }
    }

    fun add(target: PageTarget) {
        if (targets.isEmpty()) {
            root.viewTreeObserver.addOnWindowFocusChangeListener(windowFocus)
            ViewCompat.addOnUnhandledKeyEventListener(root, listener)
        }
        targets += target
    }

    fun prioritize(target: PageTarget) {
        targets = targets - target + target
    }

    fun remove(target: PageTarget) {
        targets -= target
        if (targets.isEmpty()) {
            root.viewTreeObserver.removeOnWindowFocusChangeListener(windowFocus)
            ViewCompat.removeOnUnhandledKeyEventListener(root, listener)
            root.setTag(R.id.riso_page_keys, null)
        }
    }

    fun dispatch(event: KeyEvent, focused: PageTarget? = null): Boolean = when {
        !event.isPagingKey() -> false

        event.type == KeyEventType.KeyUp -> keys.onKey(event, pager = focused?.pager())

        else -> {
            val holder = keys.holder(event.key).takeIf { event.nativeKeyEvent.repeatCount > 0 } as? PageTarget
            val target = resolve(event = event, focused = focused, holder = holder)
            keys.onKey(event, pager = target?.pager(), holder = target) ||
                (holder != null && focused != null && focused !== holder && focused.isKeptFrom(event))
        }
    }

    private fun resolve(event: KeyEvent, focused: PageTarget?, holder: PageTarget?): PageTarget? {
        if (focused != null) {
            // Suppress only the fallback for this dispatch. Android can recycle the native event.
            focusedEvent = event.nativeKeyEvent
            root.post { focusedEvent = null }
        }
        // A nested scroll hears a held key before the pane that is turning for it.
        val target = if (holder == null) focused ?: unhandled(event) else holder.takeIf { it in targets }
        return target?.takeIf { !event.isLeftToEditor() && it.accepts(event) }
    }

    // A scroll takes for itself the Page Up or Page Down its handler lets go, and moves without regard for pages. A
    // key held for something else gets past a handler only if the handler's own pager has nowhere to go either.
    private fun PageTarget.isKeptFrom(event: KeyEvent): Boolean =
        !event.isVolumeKey() && pager().canTurn(isForward = event.isForward())

    // A text field keeps Page Up and Page Down, whatever comes with them. The volume keys mean nothing to it.
    private fun KeyEvent.isLeftToEditor(): Boolean = !isVolumeKey() && root.findFocus()?.onCheckIsTextEditor() == true

    private fun unhandled(event: KeyEvent): PageTarget? {
        val isForward = event.isForward()
        val explicit = targets.filter { it.isExplicit }
        return when {
            explicit.isNotEmpty() -> explicit.lastOrNull { it.accepts(event) && it.pager().canTurn(isForward) }
            focusedEvent === event.nativeKeyEvent -> null
            else -> automatic(event = event, isForward = isForward)
        }
    }

    // What pages when nothing says what should: whatever is showing, takes this key and has pages. Targets inside one
    // another page from the inside out, as they do when focus is in the inner one, and one scrolled out of view waits
    // for the one around it to bring it back. Targets beside one another are left alone, because nothing says which is
    // meant.
    private fun automatic(event: KeyEvent, isForward: Boolean): PageTarget? {
        val able = targets.filter { it.isAutomatic() && it.isShown() && it.accepts(event) && it.hasPages() }
        val candidates = able.filter { it.isPreferred() }.ifEmpty { able }
        val innermost = candidates.maxByOrNull { target -> target.enclosing().count { it in candidates } }
        val nested = listOfNotNull(innermost) + innermost?.enclosing().orEmpty().filter { it in candidates }
        return nested.takeIf { it.size == candidates.size }?.firstOrNull { it.pager().canTurn(isForward) }
    }

    private fun PageTarget.isShown(): Boolean = view.isShown && isInView()

    private fun PageTarget.hasPages(): Boolean = pager().hasNext || pager().hasPrevious
}

internal const val PAGE_KEYS_TRAVERSAL_KEY = "me.haroldmartin.riso.PageKeys"

// A paging container's place in the tree, which tells the targets inside it from the ones beside it.
internal interface PageTargetNode : TraversableNode {
    val target: PageTarget
}

internal fun PageTargetNode.claimTarget() {
    target.node = this
}

internal fun PageTargetNode.releaseTarget() {
    if (target.node === this) target.node = null
}

private fun PageTargetNode.enclosingTargets(): List<PageTarget> = buildList {
    if (!node.isAttached) return@buildList
    traverseAncestors(PAGE_KEYS_TRAVERSAL_KEY) { ancestor ->
        if (ancestor is PageTargetNode) add(ancestor.target)
        true
    }
}

private fun PageTargetNode.isInView(): Boolean =
    node.isAttached && !requireLayoutCoordinates().boundsInWindow().isEmpty

// Gives a container that pages without a scroll of Compose's its place among the page targets, and its keys.
internal fun Modifier.pageTarget(target: PageTarget): Modifier = this then PageTargetElement(target)

private data class PageTargetElement(val target: PageTarget) : ModifierNodeElement<ListKeysNode>() {
    override fun create(): ListKeysNode = ListKeysNode(target)

    override fun update(node: ListKeysNode) {
        node.replaceTarget(target)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pageTarget"
    }
}

private class ListKeysNode(initial: PageTarget) :
    Modifier.Node(),
    KeyInputModifierNode,
    PageTargetNode {
    override var target: PageTarget = initial
        private set

    override val traverseKey: Any = PAGE_KEYS_TRAVERSAL_KEY

    fun replaceTarget(replacement: PageTarget) {
        if (replacement === target) return
        releaseTarget()
        target = replacement
        if (isAttached) claimTarget()
    }

    override fun onAttach() = claimTarget()

    override fun onDetach() = releaseTarget()

    override fun onPreKeyEvent(event: KeyEvent): Boolean = false

    override fun onKeyEvent(event: KeyEvent): Boolean = target.focused(event)
}

private fun KeyEvent.isVolumeKey(): Boolean = key == Key.VolumeDown || key == Key.VolumeUp

private fun KeyEvent.isForward(): Boolean = key == Key.PageDown || key == Key.VolumeDown

private fun KeyEvent.isPagingKey(): Boolean = key == Key.PageDown || key == Key.PageUp || isVolumeKey()
