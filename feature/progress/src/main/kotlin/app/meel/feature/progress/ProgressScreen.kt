package app.meel.feature.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Choice
import app.meel.core.design.EmptyState
import app.meel.core.design.Page
import app.meel.core.design.PandaPose
import app.meel.core.design.PeriodMover
import app.meel.core.model.Span

@Composable
fun ProgressScreen(onOpen: (Long) -> Unit, onHeatmap: () -> Unit, model: ProgressViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    state?.let { ProgressPage(it, onOpen, onHeatmap) }
}

@Composable
internal fun ProgressPage(state: ProgressState, onOpen: (Long) -> Unit, onHeatmap: () -> Unit) {
    var span by rememberSaveable { mutableStateOf(Span.WEEK) }
    var measure by rememberSaveable { mutableStateOf(Measure.DISTANCE) }
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    val back = span.back(state.today, opened)
    Page(stringResource(R.string.progress_title)) {
        if (state.activities.isEmpty()) {
            EmptyState(PandaPose.STAND, stringResource(R.string.progress_empty_title), stringResource(R.string.progress_empty_text))
            return@Page
        }
        Choice(listOf(Span.WEEK to stringResource(R.string.progress_week), Span.MONTH to stringResource(R.string.progress_month), Span.YEAR to stringResource(R.string.progress_year)), span, { span = it; opened = null })
        val slots = span.slots(state.today, back)
        PeriodMover(
            span.title(state.today, back),
            { opened = span.opened(state.today, back + 1) }.takeIf { slots.first().from > state.first },
            { opened = span.opened(state.today, back - 1) }.takeIf { back > 0 },
            Modifier.padding(vertical = 12.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Choice(Measure.entries.map { it to stringResource(it.label) }, measure, { measure = it })
            TrendCard(state, span, back, measure)
            val inside = state.within(slots.first().from, slots.last().until)
            PeriodCard(state, inside)
            LoadCard(state, inside, slots.first().from, slots.last().until)
            Bests(state, onOpen)
            HeatmapCard(onHeatmap)
        }
    }
}
