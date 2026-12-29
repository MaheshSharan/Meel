package app.meel.feature.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.meel.core.design.CardGrid
import app.meel.core.design.GoalRing
import app.meel.core.design.MeelCard
import app.meel.core.design.MetricCard
import app.meel.core.design.Note
import app.meel.core.design.R
import app.meel.core.design.Stepper
import app.meel.core.design.is24Hour
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Goals
import app.meel.feature.today.R as TodayR

private const val STEPS_PER_MINUTE = 100

@Composable
internal fun DaySteps(state: StepsState, measure: StepMeasure, onGoal: (Int) -> Unit) {
    val me = state.profile
    val steps = state.days[state.date] ?: 0
    Goal(state, steps, measure, onGoal)
    HourCard(state, measure)
    SoFarCard(state, measure)
    val meters = Format.stepMeters(steps)
    val is24 = is24Hour()
    val best = state.hours.withIndex().filter { it.value > 0 }.maxByOrNull { it.value }
    // The measure on the ring is not repeated below it.
    CardGrid(
        buildList {
            if (measure != StepMeasure.STEPS) add { MetricCard(R.drawable.ic_footprints, Format.count(steps), stringResource(TodayR.string.today_steps), Modifier.weight(1f)) }
            if (measure != StepMeasure.DISTANCE) {
                add { MetricCard(R.drawable.ic_path, Format.distance(meters, me.units, 1), stringResource(TodayR.string.today_distance_about), Modifier.weight(1f), Format.distanceUnit(me.units)) }
            }
            add { MetricCard(R.drawable.ic_timer, "${steps / STEPS_PER_MINUTE}", stringResource(TodayR.string.today_on_feet_about), Modifier.weight(1f), stringResource(TodayR.string.today_minutes_unit)) }
            me.weightKg?.takeIf { measure != StepMeasure.ENERGY }?.let { weight ->
                add { MetricCard(R.drawable.ic_fire, Format.count(Format.calories(ActivityType.WALK, weight, meters)), stringResource(TodayR.string.today_energy_about), Modifier.weight(1f), stringResource(TodayR.string.today_unit_kcal)) }
            }
            add { MetricCard(R.drawable.ic_trend_up, best?.let { Format.hour(it.index, is24) } ?: Format.EMPTY, stringResource(TodayR.string.today_busiest_hour), Modifier.weight(1f)) }
        },
    )
}

@Composable
private fun Goal(state: StepsState, steps: Long, measure: StepMeasure, onGoal: (Int) -> Unit) = MeelCard {
    val me = state.profile
    val left = me.stepGoal - steps
    GoalRing(steps / me.stepGoal.toFloat(), Modifier.padding(vertical = 8.dp).size(212.dp).align(Alignment.CenterHorizontally)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(measure.text(steps, me), style = MaterialTheme.typography.displaySmall)
            Note(measure.unit(me, LocalResources.current))
            val tone = if (left <= 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
            Text("${steps * 100 / me.stepGoal}%", Modifier.padding(top = 4.dp), tone, style = MaterialTheme.typography.titleMedium)
        }
    }
    val rest = if (left <= 0) {
        stringResource(TodayR.string.today_step_goal_reached)
    } else {
        pluralStringResource(TodayR.plurals.today_steps_to_go, left.toInt(), Format.count(left))
    }
    if (measure != StepMeasure.STEPS) {
        Note(rest, Modifier.align(Alignment.CenterHorizontally))
        return@MeelCard
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            CardTitle(stringResource(TodayR.string.today_daily_goal))
            Note(rest)
        }
        Stepper(
            Format.count(me.stepGoal.toLong()), stringResource(TodayR.string.today_unit_steps), { onGoal(-1) }.takeIf { me.stepGoal > Goals.STEPS.first }, { onGoal(1) }.takeIf { me.stepGoal < Goals.STEPS.last }, isSmall = true,
        )
    }
}
