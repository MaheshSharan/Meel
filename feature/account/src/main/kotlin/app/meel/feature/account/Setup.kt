package app.meel.feature.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Choice
import app.meel.core.design.Field
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.model.Format
import app.meel.core.model.Profile
import app.meel.core.model.Units
import kotlin.math.abs

/** Goals, then permissions, once after sign-up. */
@Composable
fun SetupFlow(model: AccountViewModel = hiltViewModel()) {
    val profile by model.profile.collectAsStateWithLifecycle()
    var isOnPermissions by rememberSaveable { mutableStateOf(false) }
    val me = profile ?: return
    BackHandler(isOnPermissions) { isOnPermissions = false }
    if (isOnPermissions) {
        PermissionSetup(model) { model.update { it.copy(isSetUp = true) } }
    } else {
        Page("Set your goals, ${me.name}", bottom = { MeelButton("Continue", { isOnPermissions = true }) }) {
            Note("Step 1 of 2", Modifier.padding(bottom = 16.dp))
            GoalFields(me, model::update)
        }
    }
}

@Composable
internal fun GoalFields(me: Profile, onChange: ((Profile) -> Profile) -> Unit) {
    val title = MaterialTheme.typography.titleSmall
    val weight = rememberTextFieldState(me.weightKg?.let { "%.0f".format(if (me.units == Units.METRIC) it else it * 2.20462f) }.orEmpty())
    Text("Units", Modifier.padding(bottom = 8.dp), style = title)
    val distances = listOf(10, 20, 35, 50)
    val distance = distances.minBy { abs(it * me.units.splitM - me.weeklyGoalM) }
    // The goal keeps its round number in the new unit.
    Choice(
        listOf(Units.METRIC to "Kilometres", Units.IMPERIAL to "Miles"), me.units,
        { units -> onChange { it.copy(units = units, weeklyGoalM = distance * units.splitM) } },
    )
    Text("Steps a day", Modifier.padding(top = 24.dp, bottom = 8.dp), style = title)
    Choice(listOf(5_000, 8_000, 10_000, 12_000).map { it to Format.count(it.toLong()) }, me.stepGoal, { goal -> onChange { it.copy(stepGoal = goal) } })
    val unit = Format.distanceUnit(me.units)
    Text("Distance a week, $unit", Modifier.padding(top = 24.dp, bottom = 8.dp), style = title)
    Choice(
        distances.map { it to "$it" }, distance,
        { goal -> onChange { it.copy(weeklyGoalM = goal * it.units.splitM) } }, Modifier.padding(bottom = 24.dp),
    )
    Field(
        weight, if (me.units == Units.METRIC) "Weight in kg, optional" else "Weight in pounds, optional",
        hint = "Only used to estimate energy", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    androidx.compose.runtime.LaunchedEffect(weight.text) {
        val typed = weight.text.toString().toFloatOrNull()?.let { if (me.units == Units.METRIC) it else it / 2.20462f }
        if (weight.text.isEmpty() || typed in 20f..400f) onChange { it.copy(weightKg = typed) }
    }
}

private operator fun ClosedFloatingPointRange<Float>.contains(value: Float?) = value != null && value >= start && value <= endInclusive
