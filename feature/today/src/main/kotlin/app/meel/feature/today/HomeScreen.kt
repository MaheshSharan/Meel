package app.meel.feature.today

import app.meel.core.design.RoundIcon
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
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
import app.meel.core.design.Note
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
    val onImport: () -> Unit,
    val onAdd: () -> Unit,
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
        Arrangement.spacedBy(12.dp),
    ) {
        Header(home, actions.onImport, actions.onAdd)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val units = home.profile.units
            StartTile(stringResource(TodayR.string.today_run), lastOf(home.lastRun, units, stringResource(TodayR.string.today_no_runs)), R.drawable.ic_sneaker, Modifier.weight(1f)) { actions.onStart(false) }
            StartTile(stringResource(TodayR.string.today_walk), lastOf(home.lastWalk, units, stringResource(TodayR.string.today_no_walks)), R.drawable.ic_person_simple_walk, Modifier.weight(1f)) { actions.onStart(true) }
        }
        if (needsSteps) PandaBanner(stringResource(TodayR.string.today_count_steps), stringResource(TodayR.string.today_count_steps_text), PandaPose.WAVE, onClick = onAllow)
        StepsCard(home, hasStepSensor, actions.onSteps)
        WeekCard(home, actions.onWeek)
        StreakCard(home, actions.onStreak)
        LatestCard(home.latest, home.latestRoute, home.latestPaces, home.profile.units, actions.onOpen, actions.onLog)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun lastOf(activity: Activity?, units: Units, none: String) =
    activity?.let { stringResource(TodayR.string.today_last_distance, Format.distance(it.distanceM, units, 1), Format.distanceUnit(units)) } ?: none

/** The greeting, with Meelo on the run beside it. */
@Composable
private fun Header(home: HomeState, onImport: () -> Unit, onAdd: () -> Unit) {
    val (greeting, line) = when (LocalTime.now().hour) {
        in 4..11 -> TodayR.string.today_good_morning to TodayR.string.today_line_morning
        in 12..16 -> TodayR.string.today_good_afternoon to TodayR.string.today_line_afternoon
        in 17..20 -> TodayR.string.today_good_evening to TodayR.string.today_line_evening
        else -> TodayR.string.today_good_evening to TodayR.string.today_line_night
    }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Box(Modifier.fillMaxWidth().heightIn(min = 164.dp)) {
        HeroArt(Modifier.align(Alignment.BottomEnd).size(220.dp, 160.dp))
        Row(Modifier.align(Alignment.TopEnd).padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
            RoundIcon(R.drawable.ic_download_simple, stringResource(TodayR.string.today_import), onImport, size = 40)
            RoundIcon(R.drawable.ic_plus, stringResource(TodayR.string.today_add), onAdd, size = 40)
        }
        Column(Modifier.padding(top = 36.dp, end = 96.dp, bottom = 6.dp)) {
            Text(stringResource(TodayR.string.today_greeting_first, stringResource(greeting)), color = colors.onSurfaceVariant, style = type.titleLarge)
            Text(stringResource(TodayR.string.today_name_wave, home.profile.name), Modifier.semantics { heading() }, style = type.displaySmall, maxLines = 2)
            Note(stringResource(line), Modifier.padding(top = 4.dp))        }
    }
}

/** The one way to start: a tap on the kind of outing. */
@Composable
private fun StartTile(title: String, text: String, @DrawableRes icon: Int, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.pressable(onClick = onClick).card().padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(30.dp), colors.onSurface)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(16.dp), colors.onSurfaceVariant)
    }
}
