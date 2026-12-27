package app.meel.feature.today

import android.Manifest
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.IconNote
import app.meel.core.design.Note
import app.meel.core.design.Panda
import app.meel.core.design.PandaBanner
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.card
import app.meel.core.design.pressable
import app.meel.core.design.rememberPermission
import app.meel.core.model.Activity
import app.meel.core.model.Format
import app.meel.core.model.Units
import java.time.LocalTime

/** Where Home can take the person. */
class HomeActions(
    val onStart: (isWalk: Boolean) -> Unit,
    val onSteps: () -> Unit,
    val onWeek: () -> Unit,
    val onStreak: () -> Unit,
    val onOpen: (Long) -> Unit,
    val onLog: () -> Unit,
)

@Composable
fun HomeScreen(actions: HomeActions, model: HomeViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val home = state ?: return
    val steps = rememberPermission(listOf(Manifest.permission.ACTIVITY_RECOGNITION))
    HomePage(home, model.hasStepSensor, model.hasStepSensor && !steps.isGranted, steps::ask, actions)
}

@Composable
internal fun HomePage(home: HomeState, hasStepSensor: Boolean, needsSteps: Boolean, onAllow: () -> Unit, actions: HomeActions) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Header(home.profile.name)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val units = home.profile.units
            StartTile("Run", lastOf(home.lastRun, units, "Start your first"), R.drawable.ic_path, PandaPose.RUN, Modifier.weight(1f)) { actions.onStart(false) }
            StartTile("Walk", lastOf(home.lastWalk, units, "Start your first"), R.drawable.ic_footprints, PandaPose.WALK, Modifier.weight(1f)) { actions.onStart(true) }
        }
        if (needsSteps) PandaBanner("Count my steps", "Tap to allow physical activity. Meel counts all day, even when closed.", PandaPose.WAVE, onClick = onAllow)
        StepsCard(home, hasStepSensor, actions.onSteps)
        WeekCard(home, actions.onWeek)
        StreakCard(home, actions.onStreak)
        LatestCard(home.latest, home.profile.units, actions.onOpen, actions.onLog)
        Spacer(Modifier.height(10.dp))
    }
}

private fun lastOf(activity: Activity?, units: Units, none: String) =
    activity?.let { "Last ${Format.distance(it.distanceM, units, 1)} ${Format.distanceUnit(units)}" } ?: none

@Composable
private fun Header(name: String) {
    val (greeting, line) = when (LocalTime.now().hour) {
        in 4..11 -> "Good morning" to "Ready for a morning run?"
        in 12..16 -> "Good afternoon" to "Time to stretch your legs?"
        in 17..20 -> "Good evening" to "Ready for an evening run?"
        else -> "Good evening" to "A short walk before bed?"
    }
    Column(Modifier.padding(top = 18.dp, bottom = 4.dp)) {
        Text("$greeting, $name", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        Note(line)
    }
}

/** The one way to start: a tap on the kind of outing. */
@Composable
private fun StartTile(title: String, text: String, @DrawableRes icon: Int, pose: PandaPose, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.pressable(onClick = onClick).card()) {
        Panda(pose, Modifier.align(Alignment.BottomEnd).padding(top = 30.dp, end = 4.dp, bottom = 6.dp).width(92.dp), isMoving = false)
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            IconNote(icon, text, Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(56.dp))
        }
    }
}
