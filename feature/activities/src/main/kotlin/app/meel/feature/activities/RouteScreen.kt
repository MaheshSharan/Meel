package app.meel.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Line
import app.meel.core.design.LineGraph
import app.meel.core.design.Scale
import app.meel.core.design.Fades
import app.meel.core.design.Metric
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.map.MeelMap
import app.meel.core.map.PaceLegend
import app.meel.core.model.Format
import app.meel.feature.activities.R as Strings

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** One finished route on a map that fills the screen and can be moved and zoomed. */
@Composable
fun RouteScreen(id: Long, onBack: () -> Unit, model: ActivityViewModel = hiltViewModel<ActivityViewModel, ActivityViewModel.Factory> { it.create(id) }) {
    val state by model.state.collectAsStateWithLifecycle()
    val isMissing by model.isMissing.collectAsStateWithLifecycle()
    LaunchedEffect(isMissing) { if (isMissing) onBack() }
    state?.let { RoutePage(it, onBack) } ?: Loading(onBack)
}

@Composable
private fun Loading(onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CircularProgressIndicator(Modifier.align(Alignment.Center))
        Back(onBack)
    }
}

@Composable
private fun Back(onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Fades.veil).statusBarsPadding().padding(12.dp)) {
        RoundIcon(R.drawable.ic_arrow_left, stringResource(Strings.string.back), onBack, fill = MaterialTheme.colorScheme.surfaceContainerLow)
    }
}

@Composable
internal fun RoutePage(state: ActivityState, onBack: () -> Unit) {
    val density = LocalDensity.current
    var sheetHeight by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        MeelMap(state.map, Modifier.fillMaxSize(), topInset = 80.dp, bottomInset = with(density) { sheetHeight.toDp() })
        Back(onBack)
        Summary(state, Modifier.align(Alignment.BottomCenter).onSizeChanged { sheetHeight = it.height })
    }
}

@Composable
private fun Summary(state: ActivityState, modifier: Modifier) {
    val activity = state.activity
    val units = state.profile.units
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.titleLarge
    Column(
        modifier.fillMaxWidth().clip(SheetShape).background(Fades.surface).border(1.dp, colors.outlineVariant, SheetShape).navigationBarsPadding().padding(20.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(activity.title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (state.map.paces.isNotEmpty()) PaceLegend()
        }
        Row {
            Metric(Format.distance(activity.distanceM, units), stringResource(Strings.string.route_distance), Modifier.weight(1f), Format.distanceUnit(units), style)
            Metric(Format.duration(activity.movingMillis), stringResource(Strings.string.route_time), Modifier.weight(1f), style = style)
            Metric(Format.pace(activity.movingMillis, activity.distanceM, units), stringResource(Strings.string.route_pace), Modifier.weight(1f), Format.paceUnit(units), style)
        }
        Profile(state.trace.heights, colors.onSurfaceVariant)
    }
}

/** The shape of the height along the way, without numbers. */
@Composable
private fun Profile(heights: List<Float>, color: Color) {
    if (heights.size <= 2) return
    val line = Line(stringResource(Strings.string.route_height), heights, color, isFilled = true)
    LineGraph(listOf(line), heights.size, Scale(heights.min(), heights.max()) { "" }, stringResource(Strings.string.route_height_description), height = 56.dp)
}
