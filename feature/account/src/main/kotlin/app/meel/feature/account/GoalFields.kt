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

@Composable
internal fun GoalFields(me: Profile, onChange: ((Profile) -> Profile) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        MeelCard {
            Heading("Units")
            // The weekly goal keeps its round number in the new unit.
            Choice(
                listOf(Units.METRIC to "Kilometres", Units.IMPERIAL to "Miles"), me.units,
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
    Heading("Steps a day")
    Stepper(
        Format.count(me.stepGoal.toLong()), "steps a day",
        { onChange { Goals.changeSteps(it, -1) } }.takeIf { me.stepGoal > Goals.STEPS.first },
        { onChange { Goals.changeSteps(it, 1) } }.takeIf { me.stepGoal < Goals.STEPS.last },
    )
    Heading("Distance a week", Modifier.padding(top = 20.dp))
    val weekly = Goals.weekly(me)
    Stepper(
        "$weekly ${Format.distanceUnit(me.units)}", "distance a week",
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
    Field(
        weight, if (me.units == Units.METRIC) "Weight in kg, optional" else "Weight in pounds, optional",
        hint = "Only used to estimate energy", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    LaunchedEffect(weight.text) {
        // Saving the rounded number just for opening the page would change the weight.
        if (weight.text.toString() != shown) isTyped = true
        if (!isTyped) return@LaunchedEffect
        val typed = weight.text.toString().toFloatOrNull()?.let { if (me.units == Units.METRIC) it else it / POUNDS_PER_KG }
        if (weight.text.isEmpty() || typed in 20f..400f) onChange { it.copy(weightKg = typed) }
    }
}

private operator fun ClosedFloatingPointRange<Float>.contains(value: Float?) = value != null && value >= start && value <= endInclusive
