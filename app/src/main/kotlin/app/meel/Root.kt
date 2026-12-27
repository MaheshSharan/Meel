package app.meel

import android.Manifest
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.RunJournal
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.LocalIsDark
import app.meel.core.design.MeelTheme
import app.meel.core.design.rememberPermission
import app.meel.core.map.LocalMapChoice
import app.meel.core.map.MapChoice
import app.meel.core.model.MapLook
import app.meel.core.model.Profile
import app.meel.core.model.ThemeMode
import app.meel.core.sensors.RecordingService
import app.meel.feature.account.AccountPage
import app.meel.feature.account.AccountPageScreen
import app.meel.feature.account.AccountScreen
import app.meel.feature.account.CodesScreen
import app.meel.feature.account.LoginFlow
import app.meel.feature.account.SetupFlow
import app.meel.feature.account.WelcomeFlow
import app.meel.feature.activities.ActivityScreen
import app.meel.feature.activities.EditScreen
import app.meel.feature.activities.HeatmapScreen
import app.meel.feature.activities.LogScreen
import app.meel.feature.activities.RouteScreen
import app.meel.feature.activities.ShareScreen
import app.meel.feature.progress.ProgressScreen
import app.meel.feature.record.LiveBar
import app.meel.feature.record.LiveScreen
import app.meel.feature.record.ReadyScreen
import app.meel.feature.today.HomeActions
import app.meel.feature.today.HomeScreen
import app.meel.feature.today.StepsScreen
import app.meel.feature.today.StreakScreen
import app.meel.feature.today.WeekScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable data object HomeKey : NavKey

@Serializable data object LogKey : NavKey

@Serializable data object ProgressKey : NavKey

@Serializable data object AccountKey : NavKey

@Serializable data object LiveKey : NavKey

@Serializable data object StepsKey : NavKey

@Serializable data object WeekKey : NavKey

@Serializable data object StreakKey : NavKey

@Serializable data object HeatmapKey : NavKey

@Serializable data class ReadyKey(val isWalk: Boolean) : NavKey

@Serializable data class ActivityKey(val id: Long, val isFresh: Boolean = false) : NavKey

@Serializable data class RouteKey(val id: Long) : NavKey

@Serializable data class EditKey(val id: Long?) : NavKey

@Serializable data class ShareKey(val id: Long) : NavKey

@Serializable data class AccountPageKey(val page: AccountPage) : NavKey

enum class Gate { LOADING, WELCOME, CODES, LOGIN, SETUP, OPEN }

data class RootState(val gate: Gate = Gate.LOADING, val profile: Profile? = null)

/** Decides what may be shown: welcome, login, setup or the app itself. */
@HiltViewModel
class RootViewModel @Inject constructor(
    private val account: Account,
    private val journal: RunJournal,
    private val activities: ActivityRepository,
) : ViewModel() {
    private val isUnlocked = MutableStateFlow(false)
    val requested = MutableStateFlow<NavKey?>(null)

    /** When the app was last left. Kept here because the activity is recreated by a theme or size change. */
    var stoppedAt = 0L

    val state = combine(account.profile, account.freshCodes, isUnlocked) { profile, codes, unlocked ->
        val gate = when {
            profile == null -> Gate.WELCOME
            !profile.isSignedIn || profile.hasAppLock && !unlocked -> Gate.LOGIN
            codes != null -> Gate.CODES
            !profile.isSetUp -> Gate.SETUP
            else -> Gate.OPEN
        }
        RootState(gate, profile)
    }.onEach { if (it.gate == Gate.OPEN) isUnlocked.value = true }.stateIn(viewModelScope, SharingStarted.Eagerly, RootState())

    init {
        viewModelScope.launch { activities.refreshRecordings() }
    }

    fun setLook(look: MapLook) = viewModelScope.launch { account.update { it.copy(mapLook = look) } }

    fun unlocked() {
        isUnlocked.value = true
    }

    fun lock() {
        isUnlocked.value = false
    }

    fun open(key: NavKey) {
        requested.value = key
    }

    suspend fun hasUnfinished() = journal.unfinished() != null
}

@Composable
fun Root(model: RootViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val me = state.profile
    val map = remember(me?.mapSource, me?.mapLook, me?.googleMapsKey) {
        if (me == null) MapChoice() else MapChoice(me.mapSource, me.mapLook, me.googleMapsKey, onLook = { model.setLook(it) })
    }
    MeelTheme(me?.theme ?: ThemeMode.SYSTEM) {
        SystemBars()
        CompositionLocalProvider(LocalMapChoice provides map) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                when (state.gate) {
                    Gate.LOADING -> Unit
                    Gate.WELCOME -> WelcomeFlow()
                    Gate.CODES -> CodesScreen()
                    Gate.LOGIN -> LoginFlow(model::unlocked)
                    Gate.SETUP -> SetupFlow()
                    Gate.OPEN -> Main(model)
                }
            }
        }
    }
}

/** Status bar icons follow the app theme, which can differ from the phone's. */
@Composable
private fun SystemBars() {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val isDark = LocalIsDark.current
    LaunchedEffect(isDark) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark }
        activity.enableEdgeToEdge(style, style)
    }
}

@Composable
private fun Main(model: RootViewModel) {
    val context = LocalContext.current
    val nav = rememberTabNavigation()
    val requested by model.requested.collectAsStateWithLifecycle()
    val finished by RecordingService.finished.collectAsStateWithLifecycle()
    val live by RecordingService.state.collectAsStateWithLifecycle()
    var isUnfinished by remember { mutableStateOf(false) }
    // Once something new is recorded, "Save it" would end that instead.
    var hasStarted by remember { mutableStateOf(false) }
    fun openReady(isWalk: Boolean) = nav.open(if (RecordingService.state.value != null) LiveKey else ReadyKey(isWalk))

    fun carryOn() {
        isUnfinished = false
        RecordingService.resume(context)
        nav.open(LiveKey)
    }
    val location = rememberPermission(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) {
        if (it) carryOn()
    }

    LaunchedEffect(requested) {
        val key = requested ?: return@LaunchedEffect
        model.requested.value = null
        nav.goHome()
        when (key) {
            is ReadyKey -> openReady(key.isWalk)
            LiveKey -> if (RecordingService.state.value != null) nav.open(key)
            else -> nav.open(key)
        }
    }
    LaunchedEffect(finished) {
        val id = finished ?: return@LaunchedEffect
        RecordingService.finishedSeen()
        // An interrupted activity was saved while the next one is about to start. Do not pull that screen away.
        if (nav.top is ReadyKey) return@LaunchedEffect
        nav.goHome()
        nav.open(ActivityKey(id, isFresh = true))
    }
    // Recording again, so there is nothing left to ask.
    LaunchedEffect(live != null) { if (live != null) isUnfinished = false }
    LaunchedEffect(Unit) {
        delay(2_000) // Android may be restarting the recorder by itself
        isUnfinished = RecordingService.state.value == null && model.hasUnfinished()
    }

    Column(Modifier.fillMaxSize()) {
        val hasBar = nav.isAtRoot
        NavDisplay(
            entries = nav.entries(
                entryProvider {
                    entry<HomeKey> {
                        HomeScreen(
                            HomeActions(
                                ::openReady, { nav.open(StepsKey) }, { nav.open(WeekKey) }, { nav.open(StreakKey) },
                                { nav.open(ActivityKey(it)) }, { nav.openTab(LogKey) },
                            ),
                        )
                    }
                    entry<LogKey> { LogScreen({ nav.open(ActivityKey(it)) }, { nav.open(EditKey(null)) }, ::openReady) }
                    entry<ProgressKey> { ProgressScreen({ nav.open(ActivityKey(it)) }, { nav.open(StepsKey) }, { nav.open(HeatmapKey) }) }
                    entry<AccountKey> { AccountScreen({ nav.open(AccountPageKey(it)) }) }
                    entry<ReadyKey> { key ->
                        ReadyScreen(key.isWalk, nav::back, {
                            hasStarted = true
                            nav.goHome()
                            nav.open(LiveKey)
                        })
                    }
                    entry<LiveKey> { LiveScreen(nav::back, { nav.remove(LiveKey) }) }
                    entry<StepsKey> { StepsScreen(nav::back) }
                    entry<WeekKey> { WeekScreen(nav::back, { nav.open(ActivityKey(it)) }, ::openReady) }
                    entry<StreakKey> { StreakScreen(nav::back, { nav.open(ActivityKey(it)) }) }
                    entry<HeatmapKey> { HeatmapScreen(nav::back) }
                    entry<ActivityKey> { key ->
                        ActivityScreen(
                            key.id, key.isFresh, nav::back, { nav.open(EditKey(key.id)) }, { nav.open(ShareKey(key.id)) },
                            { nav.open(RouteKey(key.id)) }, { nav.open(ActivityKey(it)) },
                        )
                    }
                    entry<RouteKey> { key -> RouteScreen(key.id, nav::back) }
                    entry<EditKey> { key -> EditScreen(key.id, nav::back) }
                    entry<ShareKey> { key -> ShareScreen(key.id, nav::back) }
                    entry<AccountPageKey> { key -> AccountPageScreen(key.page, nav::back, { nav.open(AccountPageKey(it)) }) }
                },
            ),
            // The tab bar already keeps clear of the system bar, so the screen above must not do it again.
            modifier = Modifier.weight(1f).then(if (hasBar) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
            onBack = nav::back,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            popTransitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
        )
        if (hasBar) {
            LiveBar { nav.open(LiveKey) }
            TabBar(nav.tab, nav::openTab)
        }
    }
    if (isUnfinished && !hasStarted && live == null) {
        ConfirmDialog(
            "Unfinished activity", "Meel was closed while recording. Everything up to then is saved.", "Carry on",
            onConfirm = {
                if (location.isGranted) {
                    carryOn()
                } else {
                    isUnfinished = true // stays open, so "Save it" is still there after a refusal
                    location.ask()
                }
            },
            onDismiss = { isUnfinished = false }, dismiss = "Save it", onDeny = { RecordingService.finish(context) }, isDanger = false,
        )
    }
}
