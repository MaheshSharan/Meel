package app.meel.feature.account

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Choice
import app.meel.core.design.Field
import app.meel.core.design.ListRow
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.rememberPermission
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
        Permissions { model.update { it.copy(isSetUp = true) } }
    } else {
        Page("Set your goals, ${me.name}", bottom = { MeelButton("Continue", { isOnPermissions = true }) }) {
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

@Composable
private fun Permissions(onDone: () -> Unit) {
    val steps = rememberPermission(listOf(Manifest.permission.ACTIVITY_RECOGNITION))
    val location = rememberPermission(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    val notices = if (Build.VERSION.SDK_INT >= 33) rememberPermission(listOf(Manifest.permission.POST_NOTIFICATIONS)) else null
    Page("Let Meelo help", bottom = { MeelButton(if (steps.isGranted && location.isGranted) "Start using Meel" else "Not now", onDone) }) {
        Panda(PandaPose.CHEER, Modifier.width(150.dp).align(Alignment.CenterHorizontally))
        Ask("Physical activity", "Counts your steps all day", R.drawable.ic_footprints, steps.isGranted, steps::ask)
        Ask("Precise location", "Measures distance, only while you record", R.drawable.ic_map_pin, location.isGranted, location::ask)
        if (notices != null) Ask("Notifications", "Shows your run on the lock screen", R.drawable.ic_timer, notices.isGranted, notices::ask)
        Note("You can change these at any time in Android settings.", Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun Ask(title: String, text: String, icon: Int, isGranted: Boolean, onAsk: () -> Unit) = ListRow(title, subtitle = text, icon = icon) {
    if (isGranted) {
        Icon(painterResource(R.drawable.ic_check), "Allowed", Modifier.size(24.dp), MaterialTheme.colorScheme.tertiary)
    } else {
        TextButton(onAsk) { Text("Allow", style = MaterialTheme.typography.titleSmall) }
    }
}
