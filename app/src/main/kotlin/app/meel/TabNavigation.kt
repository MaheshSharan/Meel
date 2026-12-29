package app.meel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator

/**
 * One back stack for each tab, so leaving a tab keeps its filter, scroll and open period.
 * The first stack is Home: Back from any other tab goes there.
 */
internal class TabNavigation(private val stacks: List<NavBackStack<NavKey>>, private val selected: MutableIntState) {
    private val roots = stacks.map { it.first() }
    private val stack get() = stacks[selected.intValue]

    /** 1 when the next screen lies to the right of this one, -1 when to the left. */
    var direction = 1
        private set

    /** Set by Home's import button, for the log to open its file picker. */
    var isImportAsked by mutableStateOf(false)

    val tab: NavKey get() = roots[selected.intValue]
    val top: NavKey get() = stack.last()
    val isAtRoot: Boolean get() = stack.size == 1

    fun open(key: NavKey) {
        direction = 1
        if (stack.lastOrNull() != key) stack.add(key)
    }

    fun back() {
        direction = -1
        if (stack.size > 1) stack.removeLastOrNull() else selected.intValue = 0
    }

    /** Choosing the tab that is already open goes back to its first screen. */
    fun openTab(key: NavKey) {
        val index = roots.indexOf(key)
        direction = if (index < selected.intValue) -1 else 1
        if (index == selected.intValue) reset(index) else selected.intValue = index
    }

    /**
     * The Home tab, for a screen asked for from outside. What lies on it is closed, down to an open edit:
     * that stays, so nothing typed is lost, and Back returns to it.
     */
    fun goHome() {
        selected.intValue = 0
        val home = stacks[0]
        while (home.size > 1 && home.last() !is EditKey) home.removeLastOrNull()
    }

    fun remove(key: NavKey) = stacks.forEach { it.remove(key) }

    private fun reset(index: Int) {
        while (stacks[index].size > 1) stacks[index].removeLastOrNull()
    }

    /** Every stack stays decorated, which is what keeps the hidden ones alive. */
    @Composable
    fun entries(provider: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
        val all = stacks.map {
            rememberDecoratedNavEntries(it, listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()), provider)
        }
        return if (selected.intValue == 0) all[0] else all[0] + all[selected.intValue]
    }
}

@Composable
internal fun rememberTabNavigation(): TabNavigation {
    val stacks = listOf(rememberNavBackStack(HomeKey), rememberNavBackStack(LogKey), rememberNavBackStack(ProgressKey), rememberNavBackStack(AccountKey))
    val selected = rememberSaveable { mutableIntStateOf(0) }
    return remember(stacks, selected) { TabNavigation(stacks, selected) }
}
