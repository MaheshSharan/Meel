package app.meel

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

@Composable
internal fun TabBar(current: NavKey, onSelect: (NavKey) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.background(colors.background)) {
        HorizontalDivider(color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup()) {
            tabs.forEach { tab ->
                val isSelected = tab.key == current
                val color = if (isSelected) colors.onBackground else colors.onSurfaceVariant
                val pill by animateColorAsState(if (isSelected) colors.surfaceContainerHigh else Color.Transparent, label = "pill")
                Column(
                    Modifier.weight(1f).selectable(isSelected, role = Role.Tab) { onSelect(tab.key) }.heightIn(min = 64.dp).padding(vertical = 8.dp),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(56.dp, 32.dp).clip(CircleShape).background(pill), Alignment.Center) {
                        Icon(painterResource(if (isSelected) tab.selectedIcon else tab.icon), null, Modifier.size(24.dp), color)
                    }
                    Text(stringResource(tab.label), Modifier.padding(top = 4.dp), color, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
