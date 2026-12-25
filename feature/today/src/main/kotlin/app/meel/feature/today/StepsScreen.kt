package app.meel.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Choice
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.model.Format
import app.meel.core.model.Span

internal enum class StepsTab(val label: String, val span: Span?) {
    DAY("Day", null), WEEK("Week", Span.WEEK), MONTH("Month", Span.MONTH), YEAR("Year", Span.YEAR)
}

/** Every step number in one place: one day hour by hour, or a longer period day by day. */
@Composable
fun StepsScreen(onBack: () -> Unit, model: StepsViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(StepsTab.DAY) }
    state?.let { StepsPage(it, tab, { tab = it }, onBack, model::move) { change -> model.changeGoal(change) } }
}

@Composable
internal fun StepsPage(state: StepsState, tab: StepsTab, onTab: (StepsTab) -> Unit, onBack: () -> Unit, onMove: (Int) -> Unit, onGoal: (Int) -> Unit) {
    var measure by rememberSaveable { mutableStateOf(StepMeasure.STEPS) }
    // Without a weight there is no energy to show.
    val measures = StepMeasure.entries.filter { it != StepMeasure.ENERGY || state.profile.weightKg != null }
    val shown = measure.takeIf { it in measures } ?: StepMeasure.STEPS
    Page("Steps", onBack = onBack) {
        Choice(StepsTab.entries.map { it to it.label }, tab, onTab)
        Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(14.dp)) {
            val span = tab.span
            val pick = @Composable { Choice(measures.map { it to it.label }, shown, { measure = it }) }
            if (span == null) {
                Mover(Format.day(state.date, state.today), state.date < state.today, onMove)
                pick()
                DaySteps(state, shown, onGoal)
            } else {
                var back by rememberSaveable(span) { mutableIntStateOf(0) }
                Mover(span.title(state.today, back), back > 0) { back = (back + it).coerceAtLeast(0) }
                pick()
                PeriodSteps(state, span, back, shown)
            }
        }
    }
}

/** Steps through days or periods. [onMove] gets 1 for earlier and -1 for later. */
@Composable
private fun Mover(title: String, hasLater: Boolean, onMove: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(R.drawable.ic_caret_left, "Earlier", { onMove(1) })
        Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        if (hasLater) RoundIcon(R.drawable.ic_caret_right, "Later", { onMove(-1) }) else Spacer(Modifier.size(48.dp))
    }
}
