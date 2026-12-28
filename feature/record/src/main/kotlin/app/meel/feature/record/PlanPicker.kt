package app.meel.feature.record

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.meel.core.design.Choice
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.Note
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.Stepper
import app.meel.core.design.card
import app.meel.core.model.Format
import app.meel.core.model.Intervals
import app.meel.core.model.SavedRoute
import app.meel.core.model.Units
import app.meel.feature.record.R as RecordR

private const val MOST_HALVES = 200
private const val MOST_MINUTES = 600

/** Goal and route for the next activity. */
@Composable
internal fun PlanPicker(draft: Draft, units: Units, routes: List<SavedRoute>, onChange: ((Draft) -> Draft) -> Unit, onDeleteRoute: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Choice(
            listOf(
                Goal.OPEN to stringResource(RecordR.string.record_goal_open), Goal.DISTANCE to stringResource(RecordR.string.record_goal_distance),
                Goal.TIME to stringResource(RecordR.string.record_time), Goal.INTERVALS to stringResource(RecordR.string.record_goal_intervals),
            ), draft.goal,
            { goal -> onChange { it.copy(goal = goal) } },
        )
        when (draft.goal) {
            Goal.OPEN -> Unit
            Goal.DISTANCE -> DistanceGoal(draft, units, onChange)
            Goal.TIME -> TimeGoal(draft, onChange)
            Goal.INTERVALS -> IntervalGoal(draft, onChange)
        }
        RoutePicker(routes, units, draft.routeId, { id -> onChange { it.copy(routeId = id) } }, onDeleteRoute)
    }
}

@Composable
private fun DistanceGoal(draft: Draft, units: Units, onChange: ((Draft) -> Draft) -> Unit) {
    val unit = Format.distanceUnit(units)
    Stepper(
        "${draft.halves / 2}.${if (draft.halves % 2 == 0) 0 else 5} $unit", stringResource(RecordR.string.record_distance_name),
        { onChange { it.copy(halves = it.halves - 1) } }.takeIf { draft.halves > 1 }, { onChange { it.copy(halves = it.halves + 1) } }.takeIf { draft.halves < MOST_HALVES },
    )
    Chips(listOf(6, 10, 20, 42).map { it to if (it == 42) "21 $unit" else "${it / 2} $unit" }, draft.halves) { halves -> onChange { it.copy(halves = halves) } }
}

@Composable
private fun TimeGoal(draft: Draft, onChange: ((Draft) -> Draft) -> Unit) {
    Stepper(
        stringResource(RecordR.string.record_minutes, draft.minutes.toString()), stringResource(RecordR.string.record_time_name),
        { onChange { it.copy(minutes = it.minutes - 5) } }.takeIf { draft.minutes > 5 }, { onChange { it.copy(minutes = it.minutes + 5) } }.takeIf { draft.minutes < MOST_MINUTES },
    )
    val resources = LocalResources.current
    Chips(listOf(15, 30, 45, 60).map { it to resources.getString(RecordR.string.record_minutes, it.toString()) }, draft.minutes) { minutes -> onChange { it.copy(minutes = minutes) } }
}

@Composable
private fun IntervalGoal(draft: Draft, onChange: ((Draft) -> Draft) -> Unit) {
    Chips(Work.entries.map { it to stringResource(it.label) }, draft.work) { work -> onChange { it.copy(work = work) } }
    Column(Modifier.card().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Setting(stringResource(RecordR.string.record_repeats), "${draft.repeats}×", draft.repeats, 1..Intervals.MAX_REPEATS, 1) { value -> onChange { it.copy(repeats = value) } }
        Setting(stringResource(RecordR.string.record_easy_between), Format.duration(draft.restSeconds * 1_000L), draft.restSeconds, 0..600, 15) { value -> onChange { it.copy(restSeconds = value) } }
        Setting(stringResource(RecordR.string.record_warm_up), stringResource(RecordR.string.record_minutes, draft.warmUpMinutes.toString()), draft.warmUpMinutes, 0..30, 1) { value -> onChange { it.copy(warmUpMinutes = value) } }
    }
}

@Composable
private fun Setting(name: String, shown: String, value: Int, range: IntRange, step: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Stepper(shown, name, { onChange(value - step) }.takeIf { value - step in range }, { onChange(value + step) }.takeIf { value + step in range }, isSmall = true)
    }
}

/** Quick picks in one row that scrolls when it does not fit. */
@Composable
private fun <T> Chips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                Modifier.clip(CircleShape).background(if (isSelected) colors.primary else colors.surfaceContainerHigh)
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(value) }.heightIn(min = 48.dp).padding(horizontal = 18.dp),
                Alignment.Center,
            ) { Text(label, color = if (isSelected) colors.onPrimary else colors.onSurface, style = MaterialTheme.typography.titleSmall) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutePicker(routes: List<SavedRoute>, units: Units, selected: Long?, onSelect: (Long?) -> Unit, onDelete: (Long) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val picked = routes.firstOrNull { it.id == selected }
    Row(
        Modifier.fillMaxWidth().card().clickable(role = Role.Button) { isOpen = true }.heightIn(min = 52.dp).padding(start = 14.dp, end = 4.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_path), null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text(picked?.name ?: stringResource(RecordR.string.record_follow_route), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (picked != null) RoundIcon(R.drawable.ic_x, stringResource(RecordR.string.record_follow_no_route), { onSelect(null) }, fill = Color.Transparent)
        else Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.padding(end = 12.dp).size(18.dp), MaterialTheme.colorScheme.outline)
    }
    if (isOpen) {
        ModalBottomSheet({ isOpen = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            Routes(routes, units, { onSelect(it); isOpen = false }, onDelete)
        }
    }
}

@Composable
internal fun Routes(routes: List<SavedRoute>, units: Units, onSelect: (Long) -> Unit, onDelete: (Long) -> Unit) {
    var leaving by remember { mutableStateOf<SavedRoute?>(null) }
    LazyColumn(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 12.dp, bottom = 16.dp)) {
        item { Text(stringResource(RecordR.string.record_saved_routes), Modifier.semantics { heading() }.padding(bottom = 8.dp), style = MaterialTheme.typography.titleLarge) }
        if (routes.isEmpty()) item { Note(stringResource(RecordR.string.record_no_routes), Modifier.padding(bottom = 16.dp)) }
        items(routes, key = { it.id }) { route ->
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onSelect(route.id) }.heightIn(min = 60.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(route.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Note("${Format.distance(route.distanceM, units, 1)} ${Format.distanceUnit(units)}")
                }
                RoundIcon(R.drawable.ic_trash, stringResource(RecordR.string.record_delete_named, route.name), { leaving = route })
            }
        }
    }
    leaving?.let { route ->
        ConfirmDialog(stringResource(RecordR.string.record_delete_route_title, route.name), stringResource(RecordR.string.record_delete_route_text), stringResource(RecordR.string.record_delete), { onDelete(route.id) }, { leaving = null })
    }
}
