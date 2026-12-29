package app.meel.feature.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.card
import app.meel.core.design.pressable
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Position
import app.meel.core.model.Units
import kotlin.math.cos
import app.meel.core.design.R
import app.meel.feature.today.R as TodayR

@Composable
internal fun LatestCard(activity: Activity?, route: List<Position>, units: Units, onOpen: (Long) -> Unit, onLog: () -> Unit) {
    if (activity == null) {
        MeelCard {
            CardTitle(stringResource(TodayR.string.today_latest_activity))
            Note(stringResource(TodayR.string.today_latest_empty), Modifier.padding(top = 4.dp))
        }
        return
    }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_timer), null, Modifier.size(24.dp))
            Text(stringResource(TodayR.string.today_latest_activity), Modifier.weight(1f).padding(start = 10.dp).semantics { heading() }, style = type.titleMedium)
            Row(Modifier.pressable(onClick = onLog).padding(vertical = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Text(stringResource(TodayR.string.today_view_all), style = type.titleSmall)
                Icon(painterResource(R.drawable.ic_arrow_right), null, Modifier.size(16.dp))
            }
        }
        val isRun = activity.type == ActivityType.RUN
        Row(
            Modifier.fillMaxWidth().pressable { onOpen(activity.id) }.card().padding(12.dp).semantics(mergeDescendants = true) {},
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            if (route.size > 1) RoutePicture(route, Modifier.size(64.dp, 48.dp).clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerHigh))
            Icon(
                painterResource(if (isRun) R.drawable.ic_person_simple_run else R.drawable.ic_person_simple_walk),
                stringResource(if (isRun) R.string.design_run else R.string.design_walk), Modifier.size(28.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(activity.title, style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Note("${Format.day(activity.date)} · ${Format.duration(activity.movingMillis)}")
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${Format.distance(activity.distanceM, units)} ${Format.distanceUnit(units)}", style = type.titleMedium)
                Note("${Format.pace(activity.movingMillis, activity.distanceM, units)} ${Format.paceUnit(units)}")
            }
        }
    }
}

/** The shape of the way, north up, with a dot at each end. No map, so it costs no download. */
@Composable
private fun RoutePicture(route: List<Position>, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.padding(8.dp)) {
        val squeeze = cos(Math.toRadians(route.first().latitude))
        val xs = route.map { it.longitude * squeeze }
        val ys = route.map { -it.latitude }
        val west = xs.min()
        val north = ys.min()
        val scale = minOf(size.width / (xs.max() - west).coerceAtLeast(1e-6), size.height / (ys.max() - north).coerceAtLeast(1e-6))
        val left = (size.width - (xs.max() - west) * scale) / 2
        val top = (size.height - (ys.max() - north) * scale) / 2
        fun at(i: Int) = Offset((left + (xs[i] - west) * scale).toFloat(), (top + (ys[i] - north) * scale).toFloat())
        val path = Path()
        for (i in route.indices) at(i).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) }
        drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(line, 3.dp.toPx(), at(0))
        drawCircle(line, 3.dp.toPx(), at(route.lastIndex))
    }
}
