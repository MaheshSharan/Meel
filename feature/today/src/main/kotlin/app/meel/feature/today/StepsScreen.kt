package app.meel.feature.today

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Choice
import app.meel.core.design.Page
import app.meel.core.design.PeriodMover
import app.meel.core.model.Format
import app.meel.core.model.Span
import java.time.LocalDate

internal enum class StepsTab(@StringRes val label: Int, val span: Span?) {
    DAY(R.string.today_tab_day, null), WEEK(R.string.today_tab_week, Span.WEEK), MONTH(R.string.today_tab_month, Span.MONTH), YEAR(R.string.today_tab_year, Span.YEAR)
}

internal class StepsActions(val onBack: () -> Unit, val onMove: (Int) -> Unit, val onShow: (LocalDate) -> Unit, val onGoal: (Int) -> Unit)

/** Every step number in one place: one day hour by hour, or a longer period day by day. */
@Composable
fun StepsScreen(onBack: () -> Unit, model: StepsViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    state?.let { StepsPage(it, StepsActions(onBack, model::move, model::show) { change -> model.changeGoal(change) }) }
}

@Composable
internal fun StepsPage(state: StepsState, actions: StepsActions) {
    var tab by rememberSaveable { mutableStateOf(StepsTab.DAY) }
    var measure by rememberSaveable { mutableStateOf(StepMeasure.STEPS) }
    // Each tab keeps its own open period, also while one of its days is being looked at.
    val periods = Span.entries.associateWith { span -> key(span) { rememberSaveable { mutableStateOf<Long?>(null) } } }
    // Without a weight there is no energy to show.
    val measures = StepMeasure.entries.filter { it != StepMeasure.ENERGY || state.profile.weightKg != null }
    val shown = measure.takeIf { it in measures } ?: StepMeasure.STEPS
    Page(stringResource(R.string.today_steps), onBack = actions.onBack) {
        Choice(StepsTab.entries.map { it to stringResource(it.label) }, tab, { tab = it })
        Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(14.dp)) {
            val span = tab.span
            val pick = @Composable { Choice(measures.map { it to stringResource(it.label) }, shown, { measure = it }) }
            if (span == null) {
                PeriodMover(
                    Format.day(state.date, state.today),
                    { actions.onMove(1) }.takeIf { state.date > state.first }, { actions.onMove(-1) }.takeIf { state.date < state.today },
                )
                pick()
                DaySteps(state, shown, actions.onGoal)
            } else {
                var opened by periods.getValue(span)
                val back = span.back(state.today, opened)
                val hasEarlier = span.slots(state.today, back).first().from > state.first
                PeriodMover(
                    span.title(state.today, back),
                    { opened = span.opened(state.today, back + 1) }.takeIf { hasEarlier },
                    { opened = span.opened(state.today, back - 1) }.takeIf { back > 0 },
                )
                pick()
                PeriodSteps(state, span, back, shown) {
                    actions.onShow(it)
                    tab = StepsTab.DAY
                }
            }
        }
    }
}
