package app.meel.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.EmptyState
import app.meel.core.design.Page
import app.meel.core.design.PandaPose
import app.meel.core.design.PeriodMover
import app.meel.core.model.Span

/** One week of running and walking against the weekly goal. */
@Composable
fun WeekScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, onStart: (isWalk: Boolean) -> Unit, model: WeekViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    state?.let { WeekPage(it, onBack, onOpen, onStart) { by -> model.changeGoal(by) } }
}

@Composable
internal fun WeekPage(state: WeekState, onBack: () -> Unit, onOpen: (Long) -> Unit, onStart: (isWalk: Boolean) -> Unit, onGoal: (Int) -> Unit) {
    var back by rememberSaveable { mutableIntStateOf(0) }
    val days = state.days(back)
    Page("Week", onBack = onBack) {
        PeriodMover(
            Span.WEEK.title(state.today, back), { back += 1 }.takeIf { state.hasEarlier(back) }, { back -= 1 }.takeIf { back > 0 },
        )
        Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(14.dp)) {
            WeekGoal(state, days, back, onGoal)
            val isQuiet = days.all { it.activities.isEmpty() }
            if (!isQuiet) {
                WeekChart(state, days, back)
                WeekNumbers(state, days, back)
            } else if (back == 0) {
                EmptyState(PandaPose.WALK, "No outings yet this week", "A short walk already counts.", action = "Start a walk", onAction = { onStart(true) })
            }
            DayByDay(state, days, onOpen)
        }
    }
}
