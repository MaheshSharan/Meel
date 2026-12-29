package app.meel.feature.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.meel.core.design.Choice
import app.meel.core.design.Field
import app.meel.core.design.MeelCard
import app.meel.core.design.Stepper
import app.meel.core.model.Format
import app.meel.core.model.Goals
import app.meel.core.model.Profile
import app.meel.core.model.Units

private const val POUNDS_PER_KG = 2.20462f
private val WEIGHT_KG = 20f..400f

/** What the weight field says. */
internal sealed interface WeightEntry {
    /** [kg] is null when the field is left empty. */
    data class Accepted(val kg: Float?) : WeightEntry

    data object Rejected : WeightEntry
}

internal fun weightEntry(text: String, units: Units): WeightEntry {
    if (text.isBlank()) return WeightEntry.Accepted(null)
    val number = text.trim().replace(',', '.').toFloatOrNull() ?: return WeightEntry.Rejected
    val kg = if (units == Units.METRIC) number else number / POUNDS_PER_KG
    return if (kg in WEIGHT_KG) WeightEntry.Accepted(kg) else WeightEntry.Rejected
}

@Composable
internal fun GoalFields(me: Profile, onChange: ((Profile) -> Profile) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        MeelCard {
            Heading(stringResource(R.string.account_units))
            // The weekly goal keeps its round number in the new unit.
            Choice(
                listOf(Units.METRIC to stringResource(R.string.account_kilometres), Units.IMPERIAL to stringResource(R.string.account_miles)), me.units,
                { units -> onChange { it.copy(units = units, weeklyGoalM = Goals.weekly(it) * units.splitM) } },
            )
        }
        GoalSteppers(me, onChange)
        MeelCard { WeightField(me, onChange) }
    }
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }.padding(bottom = 8.dp), style = MaterialTheme.typography.titleSmall)

@Composable
private fun GoalSteppers(me: Profile, onChange: ((Profile) -> Profile) -> Unit) = MeelCard {
    Heading(stringResource(R.string.account_steps_a_day))
    Stepper(
        Format.count(me.stepGoal.toLong()), stringResource(R.string.account_steps_a_day_name),
        { onChange { Goals.changeSteps(it, -1) } }.takeIf { me.stepGoal > Goals.STEPS.first },
        { onChange { Goals.changeSteps(it, 1) } }.takeIf { me.stepGoal < Goals.STEPS.last },
    )
    Heading(stringResource(R.string.account_distance_a_week), Modifier.padding(top = 20.dp))
    val weekly = Goals.weekly(me)
    Stepper(
        "$weekly ${Format.distanceUnit(me.units)}", stringResource(R.string.account_distance_a_week_name),
        { onChange { Goals.changeWeekly(it, -1) } }.takeIf { weekly > Goals.WEEKLY.first },
        { onChange { Goals.changeWeekly(it, 1) } }.takeIf { weekly < Goals.WEEKLY.last },
    )
}

@Composable
private fun WeightField(me: Profile, onChange: ((Profile) -> Profile) -> Unit) {
    // Starts again in the other unit, so the number always fits its label.
    val shown = remember(me.units) { me.weightKg?.let { "%.0f".format(if (me.units == Units.METRIC) it else it * POUNDS_PER_KG) }.orEmpty() }
    val weight = key(me.units) { rememberTextFieldState(shown) }
    var isTyped by remember(me.units) { mutableStateOf(false) }
    // Typing "450" passes through "45", so what cannot be read puts back what was there before.
    val before = remember(me.units) { me.weightKg }
    val isRejected = weightEntry(weight.text.toString(), me.units) == WeightEntry.Rejected
    Field(
        weight, stringResource(if (me.units == Units.METRIC) R.string.account_weight_kg else R.string.account_weight_pounds),
        error = stringResource(if (me.units == Units.METRIC) R.string.account_weight_range_kg else R.string.account_weight_range_pounds).takeIf { isRejected },
        hint = stringResource(R.string.account_weight_hint), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
        placeholder = stringResource(if (me.units == Units.METRIC) R.string.account_weight_example_kg else R.string.account_weight_example_pounds),
    )
    LaunchedEffect(weight.text) {
        // Saving the rounded number just for opening the page would change the weight.
        if (weight.text.toString() != shown) isTyped = true
        if (!isTyped) return@LaunchedEffect
        val kg = when (val entry = weightEntry(weight.text.toString(), me.units)) {
            is WeightEntry.Accepted -> entry.kg
            WeightEntry.Rejected -> before
        }
        onChange { it.copy(weightKg = kg) }
    }
}
