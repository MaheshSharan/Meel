package app.meel.feature.record

import android.Manifest
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.design.Choice
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.has
import app.meel.core.design.pressable
import app.meel.core.design.rememberPermission
import app.meel.core.map.MeelMap
import app.meel.core.map.Position
import app.meel.core.model.ActivityType
import app.meel.core.model.Fix
import app.meel.core.model.Format
import app.meel.core.model.Units
import app.meel.core.sensors.LocationSource
import app.meel.core.sensors.RecordingService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

private const val GOOD_ACCURACY_M = 12f

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReadyViewModel @Inject constructor(location: LocationSource, private val account: Account) : ViewModel() {
    private val isAllowed = MutableStateFlow(false)

    val here = isAllowed.flatMapLatest { if (it) location.positions else emptyFlow() }
        .map { it.toReadyFix() }
        .catch { }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), null)

    val units = account.profile.map { it?.units ?: Units.METRIC }.stateIn(viewModelScope, SharingStarted.Eagerly, Units.METRIC)
    val hasVoice = account.profile.map { it?.hasVoice == true }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun switchVoice() = viewModelScope.launch { account.update { it.copy(hasVoice = !it.hasVoice) } }

    fun onPermission(isGranted: Boolean) {
        isAllowed.value = isGranted
    }

    private fun android.location.Location.toReadyFix() = Fix(
        time, elapsedRealtimeNanos, latitude, longitude, accuracy, null, null, null, null, null, null, null,
    )
}

/** Map, activity type and target, then one big start button. */
@Composable
fun ReadyScreen(startsAsWalk: Boolean, onBack: () -> Unit, onStarted: () -> Unit, model: ReadyViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val here by model.here.collectAsStateWithLifecycle()
    val units by model.units.collectAsStateWithLifecycle()
    var type by rememberSaveable { mutableStateOf(if (startsAsWalk) ActivityType.WALK else ActivityType.RUN) }
    var target by rememberSaveable { mutableStateOf(0) }
    var isCounting by rememberSaveable { mutableStateOf(false) }
    var isLocationOn by remember { mutableStateOf(true) }
    val location = rememberPermission(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) {
        model.onPermission(it)
    }
    // Asked on the first start. Recording works without them, only steps and the lock screen card need them.
    val extras = rememberPermission(
        buildList {
            add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        },
        opensSettings = false,
    ) { isCounting = true }

    LifecycleResumeEffect(Unit) {
        isLocationOn = context.getSystemService(LocationManager::class.java).isLocationEnabled
        model.onPermission(context.has(Manifest.permission.ACCESS_FINE_LOCATION))
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { if (!location.isGranted) location.ask() }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (location.isGranted) {
                    MeelMap(emptyList(), Modifier.fillMaxSize(), here?.let { Position(it.latitude, it.longitude) })
                }
                RoundIcon(
                    R.drawable.ic_arrow_left, "Back", onBack, Modifier.statusBarsPadding().padding(12.dp).align(Alignment.TopStart),
                    fill = MaterialTheme.colorScheme.background,
                )
                if (!location.isGranted) Panda(PandaPose.STAND, Modifier.width(200.dp).align(Alignment.Center))
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding().padding(horizontal = 20.dp, vertical = 20.dp),
                Arrangement.spacedBy(14.dp),
            ) {
                when {
                    !location.isGranted -> {
                        Text("Let Meel see your route", style = MaterialTheme.typography.headlineSmall)
                        Note("Precise location measures distance and pace, only while you record. It never leaves this phone.")
                        MeelButton("Allow location", location::ask)
                    }
                    !isLocationOn -> {
                        Text("Location is switched off", style = MaterialTheme.typography.headlineSmall)
                        Note("Turn it on so Meel can measure your distance.")
                        MeelButton("Open location settings", { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) })
                    }
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GpsLine(here?.accuracyM, Modifier.weight(1f))
                            val hasVoice by model.hasVoice.collectAsStateWithLifecycle()
                            RoundIcon(
                                if (hasVoice) R.drawable.ic_speaker_high else R.drawable.ic_speaker_slash,
                                if (hasVoice) "Turn voice coach off" else "Turn voice coach on", { model.switchVoice() },
                            )
                        }
                        Choice(listOf(ActivityType.RUN to "Run", ActivityType.WALK to "Walk"), type, { type = it })
                        Text("Target", style = MaterialTheme.typography.titleSmall)
                        val unit = Format.distanceUnit(units)
                        Choice(listOf(0 to "None", 3 to "3 $unit", 5 to "5 $unit", 10 to "10 $unit"), target, { target = it })
                        MeelButton(
                            if (type == ActivityType.RUN) "Start run" else "Start walk",
                            { if (extras.isGranted) isCounting = true else extras.ask() },
                            icon = R.drawable.ic_play_fill,
                        )
                    }
                }
            }
        }
        if (isCounting) {
            Countdown {
                isCounting = false
                RecordingService.start(context, type, (target * units.splitM).takeIf { it > 0 })
                onStarted()
            }
        }
    }
}

@Composable
private fun GpsLine(accuracyM: Float?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val isGood = accuracyM != null && accuracyM <= GOOD_ACCURACY_M
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (isGood) colors.tertiary else colors.outline))
        Text(
            when {
                accuracyM == null -> "Finding GPS"
                isGood -> "GPS ready, within ${accuracyM.roundToInt()} m"
                else -> "Weak GPS, within ${accuracyM.roundToInt()} m. Open sky helps."
            },
            Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleSmall,
        )
    }
}

/** Three seconds to put the phone away. A tap skips the wait. */
@Composable
private fun Countdown(onDone: () -> Unit) {
    var left by remember { mutableStateOf(3) }
    LaunchedEffect(Unit) {
        while (left > 0) {
            delay(1_000)
            left--
        }
        onDone()
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pressable { left = 0 },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Panda(PandaPose.RUN, Modifier.width(240.dp))
        AnimatedContent(left.coerceAtLeast(1), transitionSpec = { (fadeIn() + scaleIn(initialScale = 1.4f)) togetherWith fadeOut() }, label = "count") {
            Text("$it", style = MaterialTheme.typography.displayLarge)
        }
        Note("Tap to start now")
    }
}
