package app.meel.feature.record

import android.Manifest
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Choice
import app.meel.core.design.Fades
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.glow
import app.meel.core.design.has
import app.meel.core.design.pressable
import app.meel.core.design.rememberPermission
import app.meel.core.map.MapContent
import app.meel.core.map.MeelMap
import app.meel.core.model.ActivityType
import app.meel.core.model.Position
import app.meel.core.sensors.RecordingService
import app.meel.feature.record.R as RecordR
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val GOOD_ACCURACY_M = 12f
private const val COUNTDOWN_MILLIS = 3_000L
private const val SHEET_SHARE = 0.68f
private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** Map, activity type and plan, then one big start button. */
@Composable
fun ReadyScreen(startsAsWalk: Boolean, onBack: () -> Unit, onStarted: () -> Unit, model: ReadyViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val here by model.here.collectAsStateWithLifecycle()
    val way by model.way.collectAsStateWithLifecycle()
    val isGpsLost by model.isGpsLost.collectAsStateWithLifecycle()
    var type by rememberSaveable { mutableStateOf(if (startsAsWalk) ActivityType.WALK else ActivityType.RUN) }
    // When the countdown ends, in time since boot. Zero while there is none.
    var beginsAt by rememberSaveable { mutableLongStateOf(0L) }
    var isLocationOn by remember { mutableStateOf(true) }
    var isSavingPower by remember { mutableStateOf(false) }
    var isOnlyRough by remember { mutableStateOf(false) }
    val location = rememberPermission(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) {
        model.onPermission(it)
        isOnlyRough = !it && context.has(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    // The service starts with the countdown, so locking the phone during it does not stop the start.
    fun countDown() {
        beginsAt = SystemClock.elapsedRealtime() + COUNTDOWN_MILLIS
        RecordingService.start(context, type, model.draft.value.toPlan(model.units.value), beginsAt)
    }
    // Asked on the first start. Recording works without them, only steps and the lock screen card need them.
    val extras = rememberPermission(
        buildList {
            add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        },
        opensSettings = false,
    ) { countDown() }

    LifecycleResumeEffect(Unit) {
        isLocationOn = context.getSystemService(LocationManager::class.java).isLocationEnabled
        val isPrecise = context.has(Manifest.permission.ACCESS_FINE_LOCATION)
        model.onPermission(isPrecise)
        isOnlyRough = !isPrecise && context.has(Manifest.permission.ACCESS_COARSE_LOCATION)
        isSavingPower = context.getSystemService(PowerManager::class.java).isPowerSaveMode
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { if (!location.isGranted && model.takeFirstAsk()) location.ask() }

    ReadyLayout(location.isGranted, here?.let { Position(it.latitude, it.longitude) }, way, onBack) {
        when {
            !location.isGranted -> LocationHint(isOnlyRough, model.hasPlayServices, location::ask)
            !isLocationOn -> Hint(stringResource(RecordR.string.record_location_off), stringResource(RecordR.string.record_location_off_text), stringResource(RecordR.string.record_open_location_settings)) {
                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            else -> {
                if (isSavingPower) PowerWarning()
                StartForm(model, here?.accuracyM, isGpsLost, type, { type = it }) { if (extras.isGranted) countDown() else extras.ask() }
            }
        }
    }
    if (beginsAt > 0) {
        BackHandler {
            // Once the countdown is over there is nothing to call off, and the live screen is about to open.
            if (SystemClock.elapsedRealtime() < beginsAt) {
                RecordingService.cancelStart(context)
                beginsAt = 0
            }
        }
        Countdown(type, beginsAt, onSkip = { RecordingService.startNow(context) }) {
            beginsAt = 0
            onStarted()
        }
    }
}

@Composable
private fun ReadyLayout(hasMap: Boolean, here: Position?, way: List<Position>, onBack: () -> Unit, sheet: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    var sheetHeight by remember { mutableIntStateOf(0) }
    val content = remember(way) { MapContent(route = way) }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        if (hasMap) {
            MeelMap(content, Modifier.fillMaxSize(), here, bottomInset = with(density) { sheetHeight.toDp() })
        } else {
            Panda(PandaPose.WAVE, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 80.dp).width(220.dp).glow())
        }
        RoundIcon(R.drawable.ic_arrow_left, stringResource(RecordR.string.record_back), onBack, Modifier.statusBarsPadding().padding(12.dp), fill = colors.surfaceContainerLow)
        Column(
            Modifier.align(Alignment.BottomCenter).onSizeChanged { sheetHeight = it.height }.fillMaxWidth().heightIn(max = maxHeight * SHEET_SHARE)
                .clip(SheetShape).background(colors.surfaceContainer).background(Fades.surface).border(1.dp, colors.outlineVariant, SheetShape)
                .navigationBarsPadding().padding(20.dp).animateContentSize(),
            Arrangement.spacedBy(14.dp), content = sheet,
        )
    }
}

@Composable
private fun Hint(title: String, text: String, action: String, onAction: () -> Unit) {
    Text(title, style = MaterialTheme.typography.headlineSmall)
    Note(text)
    MeelButton(action, onAction)
}

@Composable
private fun LocationHint(isOnlyRough: Boolean, hasPlayServices: Boolean, onAsk: () -> Unit) {
    if (isOnlyRough) {
        Hint(stringResource(RecordR.string.record_precise_title), stringResource(RecordR.string.record_precise_text), stringResource(RecordR.string.record_use_precise), onAsk)
    } else {
        Hint(stringResource(RecordR.string.record_location_title), stringResource(if (hasPlayServices) RecordR.string.record_location_text else RecordR.string.record_location_text_no_google), stringResource(RecordR.string.record_allow_location), onAsk)
    }
}

@Composable
private fun PowerWarning() {
    val context = LocalContext.current
    Column {
        Note(stringResource(RecordR.string.record_battery_saver))
        TextButton({ context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }) { Text(stringResource(RecordR.string.record_battery_saver_settings)) }
    }
}

@Composable
private fun ColumnScope.StartForm(model: ReadyViewModel, accuracyM: Float?, isGpsLost: Boolean, type: ActivityType, onType: (ActivityType) -> Unit, onStart: () -> Unit) {
    val draft by model.draft.collectAsStateWithLifecycle()
    val units by model.units.collectAsStateWithLifecycle()
    val routes by model.routes.collectAsStateWithLifecycle()
    val hasVoice by model.hasVoice.collectAsStateWithLifecycle()
    Row(verticalAlignment = Alignment.CenterVertically) {
        GpsLine(accuracyM, isGpsLost, Modifier.weight(1f))
        RoundIcon(
            if (hasVoice) R.drawable.ic_speaker_high else R.drawable.ic_speaker_slash,
            stringResource(if (hasVoice) RecordR.string.record_voice_off else RecordR.string.record_voice_on), { model.switchVoice() }, fill = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Choice(listOf(ActivityType.RUN to stringResource(RecordR.string.record_run), ActivityType.WALK to stringResource(RecordR.string.record_walk)), type, onType)
        PlanPicker(draft, units, routes, { model.change(it) }, model::deleteRoute)
    }
    MeelButton(stringResource(if (type == ActivityType.RUN) RecordR.string.record_start_run else RecordR.string.record_start_walk), onStart, icon = R.drawable.ic_play_fill)
}

@Composable
private fun GpsLine(accuracyM: Float?, isLost: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val isGood = !isLost && accuracyM != null && accuracyM <= GOOD_ACCURACY_M
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (isGood) colors.tertiary else colors.outline))
        Text(
            when {
                accuracyM == null -> stringResource(RecordR.string.record_finding_gps)
                isLost -> stringResource(RecordR.string.record_gps_lost_hint)
                isGood -> stringResource(RecordR.string.record_gps_ready, accuracyM.roundToInt().toString())
                else -> stringResource(RecordR.string.record_gps_weak_hint, accuracyM.roundToInt().toString())
            },
            Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleSmall,
        )
    }
}

/** Three seconds to put the phone away. A tap skips the wait. */
@Composable
private fun Countdown(type: ActivityType, endsAtElapsed: Long, onSkip: () -> Unit, onDone: () -> Unit) {
    fun millisLeft() = endsAtElapsed - SystemClock.elapsedRealtime()
    var left by remember { mutableIntStateOf(ceil(millisLeft() / 1_000.0).toInt()) }
    var isSkipped by remember { mutableStateOf(false) }
    LaunchedEffect(isSkipped) {
        while (!isSkipped && millisLeft() > 0) {
            left = ceil(millisLeft() / 1_000.0).toInt()
            delay((millisLeft() - 1) % 1_000 + 1)
        }
        onDone()
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pressable {
            onSkip()
            isSkipped = true
        },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Panda(if (type == ActivityType.RUN) PandaPose.RUN else PandaPose.WALK, Modifier.width(240.dp).glow())
        AnimatedContent(left.coerceAtLeast(1), transitionSpec = { (fadeIn() + scaleIn(initialScale = 1.4f)) togetherWith fadeOut() }, label = "count") {
            Text("$it", style = MaterialTheme.typography.displayLarge)
        }
        Note(stringResource(RecordR.string.record_tap_to_start))
    }
}
