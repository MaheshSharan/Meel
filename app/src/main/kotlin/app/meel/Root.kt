package app.meel

import android.content.Context
import android.net.Uri
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.RunJournal
import app.meel.core.design.LocalIsDark
import app.meel.core.design.MeelTheme
import app.meel.core.map.KeyedTiles
import app.meel.core.map.LocalMapChoice
import app.meel.core.map.MapChoice
import app.meel.core.model.MapLook
import app.meel.core.model.Profile
import app.meel.core.model.ThemeMode
import app.meel.core.sensors.RecordingService
import app.meel.feature.activities.IncomingFiles
import app.meel.feature.account.AccountPage
import app.meel.feature.account.CodesScreen
import app.meel.feature.account.LoginFlow
import app.meel.feature.account.SetupFlow
import app.meel.feature.account.WelcomeFlow
import app.meel.feature.record.LiveBar
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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

/** Decides what may be shown: welcome, login, setup or the app itself. */
@HiltViewModel
class RootViewModel @Inject constructor(
    private val account: Account,
    private val journal: RunJournal,
    private val activities: ActivityRepository,
    @ApplicationContext context: Context,
) : ViewModel() {
    private val isUnlocked = MutableStateFlow(false)
    val requested = MutableStateFlow<NavKey?>(null)

    /** Files from another app, waiting for the person's answer. */
    val incoming = MutableStateFlow<List<Uri>>(emptyList())

    /** When the app was last left. Kept here because the activity is recreated by a theme or size change. */
    var stoppedAt = 0L

    private var wasInside = false

    val state = combine(account.profile, account.freshCodes, isUnlocked) { profile, codes, unlocked ->
        rootState(profile, codes != null, unlocked, wasInside)
    }.onEach {
        wasInside = it.isInside
        if (it.gate == Gate.OPEN && !it.isCovered) isUnlocked.value = true
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RootState())

    /** Whether the lock screen has to be up. Read from the flag itself, as [state] follows a moment later. */
    fun needsLockScreen() = wasInside && !isUnlocked.value && state.value.profile?.hasAppLock == true

    init {
        viewModelScope.launch { activities.refreshRecordings() }
        val tiles = KeyedTiles(context)
        viewModelScope.launch {
            account.profile.map { listOfNotNull(it?.googleMapsKey, it?.esriKey) }.distinctUntilChanged().collect(tiles::keysAre)
        }
    }

    fun setLook(look: MapLook) = viewModelScope.launch { account.update { it.copy(mapLook = look) } }

    fun setEsriKey(key: String?) = viewModelScope.launch { account.update { it.copy(esriKey = key) } }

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
fun Root(model: RootViewModel, startsWithRestore: Boolean = false) {
    val state by model.state.collectAsStateWithLifecycle()
    val me = state.profile
    val map = rememberMapChoice(me, { model.setLook(it) }, { model.setEsriKey(it) })
    val activity = LocalActivity.current
    LaunchedEffect(me?.hasAppLock) { activity?.keepPrivate(me?.hasAppLock == true) }
    MeelTheme(me?.theme ?: ThemeMode.SYSTEM) {
        SystemBars()
        CompositionLocalProvider(LocalMapChoice provides map) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                // The lock screen is an activity of its own, above even dialogs. Until it is up, nothing shows here.
                Box(Modifier.fillMaxSize().then(if (state.isCovered) Modifier.clearAndSetSemantics {} else Modifier), propagateMinConstraints = true) {
                    when (state.gate) {
                        Gate.LOADING -> Unit
                        Gate.WELCOME -> WelcomeFlow(startsWithRestore)
                        Gate.CODES -> CodesScreen()
                        Gate.LOGIN -> LoginFlow(model::unlocked)
                        Gate.SETUP -> SetupFlow()
                        Gate.OPEN -> Main(model)
                    }
                }
                if (state.isCovered) Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
            }
        }
    }
}

/** The person's map settings, for the screens that draw one. */
@Composable
internal fun rememberMapChoice(me: Profile?, setLook: (MapLook) -> Unit, setEsriKey: (String?) -> Unit) =
    remember(me?.mapSource, me?.mapLook, me?.googleMapsKey, me?.esriKey) {
        if (me == null) MapChoice() else MapChoice(me.mapSource, me.mapLook, me.googleMapsKey, setLook, me.esriKey, setEsriKey)
    }

/** Status bar icons follow the app theme, which can differ from the phone's. */
@Composable
internal fun SystemBars() {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val isDark = LocalIsDark.current
    LaunchedEffect(isDark) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark }
        activity.enableEdgeToEdge(style, style)
    }
}

/** The next screen comes a short way in from its side while the old one leaves the other way. */
private fun slide(direction: Int) =
    (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { direction * it / 5 } + fadeIn(tween(220))) togetherWith
        (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -direction * it / 5 } + fadeOut(tween(140)))

@Composable
private fun Main(model: RootViewModel) {
    val nav = rememberTabNavigation()
    val me = model.state.collectAsStateWithLifecycle().value.profile
    val requested by model.requested.collectAsStateWithLifecycle()
    val finished by RecordingService.finished.collectAsStateWithLifecycle()
    // Once something new is recorded, "Save it" would end that instead.
    var hasStarted by remember { mutableStateOf(false) }
    fun openReady(isWalk: Boolean) = nav.open(if (RecordingService.state.value != null) LiveKey else ReadyKey(isWalk))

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
    Column(Modifier.fillMaxSize()) {
        val hasBar = nav.isAtRoot
        NavDisplay(
            entries = nav.entries(
                appEntries(nav, ::openReady) { hasStarted = true },
            ),
            // The tab bar already keeps clear of the system bar, so the screen above must not do it again.
            modifier = Modifier.weight(1f).then(if (hasBar) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
            onBack = nav::back,
            transitionSpec = { slide(nav.direction) },
            popTransitionSpec = { slide(nav.direction) },
            predictivePopTransitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
        )
        if (hasBar) {
            LiveBar { nav.open(LiveKey) }
            TabBar(nav.tab, me?.avatar ?: 0, me?.name.orEmpty(), nav::openTab)
        }
    }
    UnfinishedPrompt(model, hasStarted) { nav.open(LiveKey) }
    UpdatePrompt()
    val incoming by model.incoming.collectAsStateWithLifecycle()
    if (incoming.isNotEmpty()) IncomingFiles(incoming, { model.incoming.value = emptyList() })
}
