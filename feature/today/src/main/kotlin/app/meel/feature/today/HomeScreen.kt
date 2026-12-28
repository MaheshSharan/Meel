package app.meel.feature.today

import android.Manifest
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.res.stringResource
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
import app.meel.feature.today.R as TodayR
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
            StartTile(stringResource(TodayR.string.today_run), lastOf(home.lastRun, units, stringResource(TodayR.string.today_no_runs)), R.drawable.ic_path, PandaPose.RUN, Modifier.weight(1f)) { actions.onStart(false) }
            StartTile(stringResource(TodayR.string.today_walk), lastOf(home.lastWalk, units, stringResource(TodayR.string.today_no_walks)), R.drawable.ic_footprints, PandaPose.WALK, Modifier.weight(1f)) { actions.onStart(true) }
        }
        if (needsSteps) PandaBanner(stringResource(TodayR.string.today_count_steps), stringResource(TodayR.string.today_count_steps_text), PandaPose.WAVE, onClick = onAllow)
        StepsCard(home, hasStepSensor, actions.onSteps)
        WeekCard(home, actions.onWeek)
        StreakCard(home, actions.onStreak)
        LatestCard(home.latest, home.profile.units, actions.onOpen, actions.onLog)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun lastOf(activity: Activity?, units: Units, none: String) =
    activity?.let { stringResource(TodayR.string.today_last_distance, Format.distance(it.distanceM, units, 1), Format.distanceUnit(units)) } ?: none

@Composable
private fun Header(name: String) {
    val (greeting, line) = when (LocalTime.now().hour) {
        in 4..11 -> TodayR.string.today_good_morning to TodayR.string.today_line_morning
        in 12..16 -> TodayR.string.today_good_afternoon to TodayR.string.today_line_afternoon
        in 17..20 -> TodayR.string.today_good_evening to TodayR.string.today_line_evening
        else -> TodayR.string.today_good_evening to TodayR.string.today_line_night
    }
    Column(Modifier.padding(top = 18.dp, bottom = 4.dp)) {
        Text(stringResource(TodayR.string.today_greeting, stringResource(greeting), name), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        Note(stringResource(line))
    }
}

/** The one way to start: a tap on the kind of outing. */
@Composable
private fun StartTile(title: String, text: String, @DrawableRes icon: Int, pose: PandaPose, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.pressable(onClick = onClick).card().padding(14.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        IconNote(icon, text, Modifier.padding(top = 4.dp))
        // Below the text, never over it, however narrow the tile is.
        Panda(pose, Modifier.align(Alignment.End).padding(top = 4.dp).width(84.dp), isMoving = false)
    }
}
