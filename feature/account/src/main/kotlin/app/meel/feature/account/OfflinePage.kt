package app.meel.feature.account

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.ButtonKind
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.EmptyState
import app.meel.core.design.Fades
import app.meel.core.design.Field
import app.meel.core.design.ListRow
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.PandaPose
import app.meel.core.design.ProgressTrack
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.design.card
import app.meel.core.design.has
import app.meel.core.map.LocalMapChoice
import app.meel.core.map.MapArea
import app.meel.core.map.MapChoice
import app.meel.core.map.MapContent
import app.meel.core.map.MeelMap
import app.meel.core.map.OfflineArea
import app.meel.core.model.Format
import app.meel.core.model.Position
import app.meel.feature.account.R as AccountR

private const val NAME_LENGTH = 40

/** Street maps kept on the phone for places without a signal. */
@Composable
internal fun OfflinePage(onBack: () -> Unit, model: OfflineViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by model.state.collectAsStateWithLifecycle()
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { model.onLocation(context.has(Manifest.permission.ACCESS_FINE_LOCATION)) }
    if (isChoosing) {
        val here by model.here.collectAsStateWithLifecycle()
        BackHandler { isChoosing = false }
        AreaChooser(here, { isChoosing = false }) { name, area ->
            isChoosing = false
            model.save(name, area)
        }
    } else {
        SavedAreas(state, onBack, { isChoosing = true }, model::cancel, model::resume) { model.delete(it) }
    }
}

@Composable
internal fun SavedAreas(
    state: OfflineState, onBack: () -> Unit, onAdd: () -> Unit, onCancel: () -> Unit, onResume: (OfflineArea) -> Unit, onDelete: (OfflineArea) -> Unit,
) {
    var leaving by remember { mutableStateOf<OfflineArea?>(null) }
    val areas = state.listed ?: return
    Page(stringResource(AccountR.string.account_offline_maps), onBack = onBack, bottom = {
        MeelButton(stringResource(AccountR.string.account_add_area), onAdd, icon = R.drawable.ic_plus, isEnabled = state.progress == null)
    }) {
        Note(stringResource(AccountR.string.account_offline_text))
        state.message?.let { Text(it, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleSmall) }
        state.progress?.let { share ->
            MeelCard(Modifier.padding(top = 16.dp)) {
                Text(stringResource(AccountR.string.account_saving_percent, (share * 100).toInt()), style = MaterialTheme.typography.titleMedium)
                ProgressTrack(share, Modifier.padding(vertical = 12.dp))
                Note(stringResource(AccountR.string.account_keep_open))
                MeelButton(stringResource(AccountR.string.account_cancel), onCancel, Modifier.padding(top = 12.dp), ButtonKind.SECONDARY)
            }
        }
        if (areas.isEmpty() && state.progress == null) {
            EmptyState(PandaPose.SLEEP, stringResource(AccountR.string.account_no_areas), stringResource(AccountR.string.account_no_areas_text))
        }
        areas.forEach { area ->
            val size = Format.megabytes(area.bytes)
            ListRow(area.name, subtitle = if (area.isComplete) size else stringResource(AccountR.string.account_not_complete, size), icon = R.drawable.ic_map_trifold) {
                // Nothing is changed beside a running download.
                if (state.active == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!area.isComplete) RoundIcon(R.drawable.ic_download_simple, stringResource(AccountR.string.account_resume_named, area.name), { onResume(area) })
                        RoundIcon(R.drawable.ic_trash, stringResource(AccountR.string.account_delete_named, area.name), { leaving = area })
                    }
                }
            }
        }
    }
    leaving?.let { area ->
        ConfirmDialog(stringResource(AccountR.string.account_delete_question, area.name), stringResource(AccountR.string.account_delete_area_text), stringResource(AccountR.string.account_delete), { onDelete(area) }, { leaving = null })
    }
}

/** What the map shows is what gets saved. */
@Composable
internal fun AreaChooser(here: Position?, onBack: () -> Unit, onSave: (String, MapArea) -> Unit) {
    val name = rememberTextFieldState(stringResource(AccountR.string.account_my_area))
    var area by remember { mutableStateOf<MapArea?>(null) }
    val density = LocalDensity.current
    var formHeight by remember { mutableIntStateOf(0) }
    val fits = area?.isSmallEnough == true
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Only this map can be saved, whatever is chosen for the rest of the app.
        CompositionLocalProvider(LocalMapChoice provides remember { MapChoice() }) {
            MeelMap(remember { MapContent() }, Modifier.fillMaxSize(), here, bottomInset = with(density) { formHeight.toDp() }, onArea = { area = it })
        }
        Row(Modifier.fillMaxWidth().background(Fades.veil).statusBarsPadding().padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            RoundIcon(R.drawable.ic_arrow_left, stringResource(AccountR.string.account_back), onBack, fill = MaterialTheme.colorScheme.surfaceContainerLow)
            Text(stringResource(AccountR.string.account_choose_area), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { formHeight = it.height }.navigationBarsPadding().imePadding().padding(12.dp).fillMaxWidth().card().padding(16.dp)) {
            Note(stringResource(if (fits) AccountR.string.account_area_fits else AccountR.string.account_area_zoom), Modifier.padding(bottom = 12.dp))
            Field(name, stringResource(AccountR.string.account_name), keyboard = KeyboardOptions(KeyboardCapitalization.Words), placeholder = stringResource(AccountR.string.account_place_example))
            val unnamed = stringResource(AccountR.string.account_area)
            MeelButton(
                stringResource(AccountR.string.account_save_area), { area?.let { onSave(name.text.toString().trim().ifEmpty { unnamed }.take(NAME_LENGTH), it) } },
                icon = R.drawable.ic_download_simple, isEnabled = fits,
            )
        }
    }
}
