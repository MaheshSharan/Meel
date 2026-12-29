package app.meel.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.ActivityRepository
import app.meel.core.design.Choice
import app.meel.core.design.EmptyState
import app.meel.core.design.Fades
import app.meel.core.design.Note
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.card
import app.meel.core.map.MapContent
import app.meel.core.map.MeelMap
import app.meel.core.model.ActivityType
import app.meel.feature.activities.R as Strings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import javax.inject.Inject

/** [content] is null while the tracks are still being read. */
class HeatmapState(val type: ActivityType?, val content: MapContent?)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HeatmapViewModel @Inject constructor(repository: ActivityRepository) : ViewModel() {
    /** Null shows runs and walks together. */
    val type = MutableStateFlow<ActivityType?>(null)

    val state = type.transformLatest { type ->
        emit(HeatmapState(type, null))
        emit(HeatmapState(type, MapContent(heat = repository.tracks(type))))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HeatmapState(null, null))
}

/** Every recorded way on one map. The more often a street was used, the stronger it glows. */
@Composable
fun HeatmapScreen(onBack: () -> Unit, model: HeatmapViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    HeatmapPage(state, onBack) { model.type.value = it }
}

@Composable
internal fun HeatmapPage(state: HeatmapState, onBack: () -> Unit, onType: (ActivityType?) -> Unit) {
    val content = state.content
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when {
            content == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            content.heat.isEmpty() -> EmptyState(PandaPose.WALK, stringResource(Strings.string.empty_title), stringResource(Strings.string.heatmap_empty), Modifier.align(Alignment.Center))
            else -> MeelMap(content, Modifier.fillMaxSize(), topInset = 80.dp, bottomInset = 150.dp)
        }
        Row(Modifier.fillMaxWidth().background(Fades.veil).statusBarsPadding().padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            RoundIcon(R.drawable.ic_arrow_left, stringResource(Strings.string.back), onBack, fill = MaterialTheme.colorScheme.surfaceContainerLow)
            Text(stringResource(Strings.string.heatmap_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth().card().padding(14.dp), Arrangement.spacedBy(10.dp),
        ) {
            val kinds = listOf(null to Strings.string.filter_all, ActivityType.RUN to Strings.string.filter_runs, ActivityType.WALK to Strings.string.filter_walks)
            Choice(kinds.map { (kind, name) -> kind to stringResource(name) }, state.type, onType)
            val ways = content?.heat?.size
            Note(if (ways == null) stringResource(Strings.string.heatmap_reading) else pluralStringResource(Strings.plurals.heatmap_ways, ways, ways))
        }
    }
}
