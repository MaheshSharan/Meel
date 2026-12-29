package app.meel

import app.meel.core.design.Avatar
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.IntOffset
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import app.meel.core.design.R as DesignR

private class Tab(val key: NavKey, @StringRes val label: Int, @DrawableRes val icon: Int, @DrawableRes val selectedIcon: Int)

private val tabs = listOf(
    Tab(HomeKey, R.string.tab_home, DesignR.drawable.ic_house, DesignR.drawable.ic_house_fill),
    Tab(LogKey, R.string.tab_activity, DesignR.drawable.ic_list_bullets, DesignR.drawable.ic_list_bullets_fill),
    Tab(ProgressKey, R.string.tab_progress, DesignR.drawable.ic_chart_bar, DesignR.drawable.ic_chart_bar_fill),
    Tab(AccountKey, R.string.tab_account, DesignR.drawable.ic_user, DesignR.drawable.ic_user_fill),
)

private val BarShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val PillWidth = 68.dp
private val PillHeight = 36.dp

/** One marker for the open tab, which slides to the next one. */
@Composable
internal fun TabBar(current: NavKey, avatar: Int, name: String, onSelect: (NavKey) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val index = tabs.indexOfFirst { it.key == current }.coerceAtLeast(0)
    val place by animateFloatAsState(index.toFloat(), spring(dampingRatio = 0.8f, stiffness = 420f), label = "tab")
    BoxWithConstraints(
        Modifier.fillMaxWidth().background(colors.background).clip(BarShape).background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant, BarShape).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        val slot = maxWidth / tabs.size
        Box(
            Modifier.offset { IntOffset((slot * place + (slot - PillWidth) / 2).roundToPx(), 0) }
                .size(PillWidth, PillHeight).clip(CircleShape).background(colors.surfaceContainerHighest),
        )
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            tabs.forEach { tab ->
                val isSelected = tab.key == current
                val color by animateColorAsState(if (isSelected) colors.onBackground else colors.onSurfaceVariant, label = "tab colour")
                Column(
                    Modifier.weight(1f).selectable(isSelected, role = Role.Tab) { onSelect(tab.key) }.heightIn(min = 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(PillWidth, PillHeight), Alignment.Center) {
                        // The Account tab is the person: their picture, ringed while open.
                        if (tab.key == AccountKey && avatar > 0) {
                            Avatar(avatar, name, 26.dp, Modifier.border(if (isSelected) 2.dp else 0.dp, if (isSelected) color else colors.surface.copy(alpha = 0f), CircleShape))
                        } else {
                            Icon(painterResource(if (isSelected) tab.selectedIcon else tab.icon), null, Modifier.size(24.dp), color)
                        }
                    }
                    Text(stringResource(tab.label), Modifier.padding(top = 4.dp), color, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
