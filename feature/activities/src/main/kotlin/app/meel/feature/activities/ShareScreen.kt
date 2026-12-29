package app.meel.feature.activities

import android.graphics.Bitmap
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.design.Choice
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.model.Activity
import app.meel.core.model.Format
import app.meel.core.model.Units
import app.meel.feature.activities.R as Strings
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.cos

internal class ShareState(val activity: Activity, val units: Units, val route: SharedRoute)

@HiltViewModel(assistedFactory = ShareViewModel.Factory::class)
class ShareViewModel @AssistedInject constructor(@Assisted id: Long, repository: ActivityRepository, account: Account) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: Long): ShareViewModel
    }

    internal val state = combine(repository.activity(id), account.profile, account.zones) { activity, profile, zones ->
        activity?.let { ShareState(it, profile?.units ?: Units.METRIC, sharedRoute(repository.points(id), zones)) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

private enum class Look(val label: Int, val ground: Color, val ink: Color, val line: Color) {
    BLACK(Strings.string.share_look_black, Color.Black, Color.White, Color.White),
    WHITE(Strings.string.share_look_white, Color.White, Color.Black, Color.Black),
    BLUE(Strings.string.share_look_blue, Color(0xFF276EF1), Color.White, Color.White),
}

/** A picture with the route shape and numbers. It holds no map, so it gives no place away. */
@Composable
fun ShareScreen(id: Long, onBack: () -> Unit, model: ShareViewModel = hiltViewModel<ShareViewModel, ShareViewModel.Factory> { it.create(id) }) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val state by model.state.collectAsStateWithLifecycle()
    var look by rememberSaveable { mutableStateOf(Look.BLACK) }
    var isRendering by remember { mutableStateOf(false) }
    Page(stringResource(Strings.string.share_title), onBack = onBack, bottom = {
        MeelButton(stringResource(Strings.string.share_picture), {
            isRendering = true
            scope.launch {
                try {
                    val bitmap = layer.toImageBitmap().asAndroidBitmap()
                    val file = withContext(Dispatchers.IO) {
                        sharedFile(context, "meel.png").apply {
                            outputStream().use { if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException() }
                        }
                    }
                    context.share(file, "image/png")
                } catch (e: IOException) {
                    Log.w("ShareScreen", "Picture not written: ${e.javaClass.simpleName}")
                    Toast.makeText(context, Strings.string.share_failed, Toast.LENGTH_LONG).show()
                } finally {
                    isRendering = false
                }
            }
        }, icon = R.drawable.ic_share_network, isEnabled = state != null, isBusy = isRendering)
    }) {
        state?.let {
            // A picture has a fixed shape, so its lettering does not follow the text size of the phone.
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
                val spoken = describe(it)
                Card(it, look, Modifier.clearAndSetSemantics { contentDescription = spoken }.clip(MaterialTheme.shapes.large).drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                })
            }
        }
        Text(stringResource(Strings.string.share_look), Modifier.padding(top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
        Choice(Look.entries.map { it to stringResource(it.label) }, look, { look = it }, Modifier.padding(bottom = 16.dp))
        state?.route?.privacy?.let { privacy ->
            val colors = MaterialTheme.colorScheme
            privacy.note?.let { Text(stringResource(it), color = if (privacy.isWarning) colors.onSurface else colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** What the picture shows, for a screen reader. */
@Composable
private fun describe(state: ShareState): String {
    val activity = state.activity
    val units = state.units
    return stringResource(
        Strings.string.share_spoken,
        Format.date(activity.date), Format.distance(activity.distanceM, units), Format.distanceUnit(units),
        Format.duration(activity.movingMillis), Format.pace(activity.movingMillis, activity.distanceM, units), Format.paceUnit(units),
        stringResource(if (state.route.isDrawn) Strings.string.share_spoken_with_route else Strings.string.share_spoken_without_route),
    )
}

@Composable
private fun Card(state: ShareState, look: Look, modifier: Modifier) {
    val activity = state.activity
    val units = state.units
    val type = MaterialTheme.typography
    Column(modifier.fillMaxWidth().aspectRatio(4 / 5f).background(look.ground).padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Meel", Modifier.weight(1f), look.ink, style = type.headlineMedium)
            Text(Format.date(activity.date), color = look.ink, style = type.titleSmall)
        }
        if (state.route.isDrawn) {
            Route(state.route, look, Modifier.weight(1f).fillMaxWidth().padding(vertical = 20.dp))
        } else {
            Panda(PandaPose.CHEER, Modifier.weight(1f).padding(12.dp).align(Alignment.CenterHorizontally), isMoving = false)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Strings.string.value_unit, Format.distance(activity.distanceM, units), Format.distanceUnit(units)), color = look.ink, style = type.displaySmall)
                Text(
                    "${Format.duration(activity.movingMillis)}   ${Format.pace(activity.movingMillis, activity.distanceM, units)} ${Format.paceUnit(units)}",
                    color = look.ink, style = type.titleMedium,
                )
            }
            if (state.route.isDrawn) Panda(PandaPose.RUN, Modifier.width(76.dp), isMoving = false)
        }
    }
}

@Composable
private fun Route(shared: SharedRoute, look: Look, modifier: Modifier) = Canvas(modifier) {
    val route = shared.pieces.flatten()
    val squeeze = cos(Math.toRadians(route[0].latitude))
    val xs = route.map { it.longitude * squeeze }
    val ys = route.map { -it.latitude }
    val scale = minOf(size.width / (xs.max() - xs.min()).coerceAtLeast(1e-6), size.height / (ys.max() - ys.min()).coerceAtLeast(1e-6))
    val left = (size.width - (xs.max() - xs.min()) * scale) / 2
    val top = (size.height - (ys.max() - ys.min()) * scale) / 2
    val west = xs.min()
    val north = ys.min()
    fun at(i: Int) = Offset((left + (xs[i] - west) * scale).toFloat(), (top + (ys[i] - north) * scale).toFloat())
    val path = Path()
    var i = 0
    shared.pieces.forEach { piece ->
        piece.indices.forEach { step ->
            val spot = at(i++)
            if (step == 0) path.moveTo(spot.x, spot.y) else path.lineTo(spot.x, spot.y)
        }
    }
    drawPath(path, look.line, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(look.line, 7.dp.toPx(), at(0))
    drawCircle(look.ground, 3.5.dp.toPx(), at(0))
}
