package app.meel

import androidx.compose.runtime.mutableIntStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Test

class TabNavigationTest {
    private val home = NavBackStack<NavKey>(HomeKey)
    private val nav = TabNavigation(listOf(home, NavBackStack<NavKey>(LogKey)), mutableIntStateOf(0))

    @Test
    fun `a request from outside closes everything down to an open edit`() {
        listOf(ActivityKey(1), EditKey(1), StepsKey).forEach(nav::open)
        nav.goHome()
        assertEquals(listOf(HomeKey, ActivityKey(1), EditKey(1)), home.toList())
    }

    @Test
    fun `without an edit it lands on Home alone`() {
        nav.open(ActivityKey(1))
        nav.openTab(LogKey)
        nav.goHome()
        assertEquals(listOf<NavKey>(HomeKey), home.toList())
        assertEquals(HomeKey, nav.tab)
    }
}
