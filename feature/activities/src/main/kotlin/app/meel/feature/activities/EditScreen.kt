package app.meel.feature.activities

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Choice
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.Field
import app.meel.core.design.ListRow
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import app.meel.feature.activities.R as Strings

/** Edits an activity, or adds one by hand when [id] is null. Time and distance can change only without a route. */
@Composable
fun EditScreen(id: Long?, onDone: () -> Unit, model: EditViewModel = hiltViewModel<EditViewModel, EditViewModel.Factory> { it.create(id) }) {
    val state by model.state.collectAsStateWithLifecycle()
    state?.let { EditPage(it, onDone) { activity -> model.save(activity, onDone) } }
}

@Composable
internal fun EditPage(state: EditState, onBack: () -> Unit, onSave: (Activity) -> Unit) {
    val draft = rememberEditDraft(state)
    var isTried by remember { mutableStateOf(false) }
    var isLeaving by remember { mutableStateOf(false) }
    val leave = { if (draft.isChanged) isLeaving = true else onBack() }
    BackHandler(draft.isChanged) { isLeaving = true }
    Page(
        stringResource(if (draft.old == null) Strings.string.edit_add_title else Strings.string.edit_title), onBack = leave,
        bottom = {
            MeelButton(stringResource(Strings.string.edit_save), {
                isTried = true
                if (draft.isValid) onSave(draft.activity())
            })
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NameCard(draft)
            if (draft.hasMeasures) MeasuresCard(draft, isTried)
            if (draft.old == null) WhenCard(draft, isTried)
            MeelCard { Field(draft.note, stringResource(Strings.string.edit_note), isSingleLine = false, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences), placeholder = stringResource(Strings.string.edit_note_example)) }
        }
    }
    if (isLeaving) {
        ConfirmDialog(
            stringResource(Strings.string.edit_discard_title), stringResource(Strings.string.edit_discard_text), stringResource(Strings.string.edit_discard),
            onBack, { isLeaving = false }, dismiss = stringResource(Strings.string.edit_keep),
        )
    }
}

@Composable
private fun NameCard(draft: EditDraft) = MeelCard {
    Choice(listOf(ActivityType.RUN to stringResource(Strings.string.edit_run), ActivityType.WALK to stringResource(Strings.string.edit_walk)), draft.type, { draft.type = it }, Modifier.padding(bottom = 20.dp))
    Field(
        draft.title, stringResource(Strings.string.edit_name), hint = if (draft.old == null) stringResource(Strings.string.edit_name_hint) else null,
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        placeholder = stringResource(Strings.string.edit_title_example),
    )
}

@Composable
private fun MeasuresCard(draft: EditDraft, isTried: Boolean) = MeelCard {
    val number = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    val missing = stringResource(Strings.string.edit_distance_missing)
    Field(
        draft.distance, stringResource(Strings.string.edit_distance, Format.distanceUnit(draft.units)),
        error = missing.takeIf { isTried && draft.meters == null }, keyboard = number,
        placeholder = stringResource(Strings.string.edit_distance_example),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Field(draft.hours, stringResource(Strings.string.edit_hours), Modifier.weight(1f), keyboard = number, placeholder = stringResource(Strings.string.edit_zero))
        Field(draft.minutes, stringResource(Strings.string.edit_minutes), Modifier.weight(1f), error = timeError(draft)?.takeIf { isTried }?.let { stringResource(it) }, keyboard = number, placeholder = stringResource(Strings.string.edit_zero))
        Field(draft.seconds, stringResource(Strings.string.edit_seconds), Modifier.weight(1f), keyboard = number, placeholder = stringResource(Strings.string.edit_zero))
    }
}

/** What is wrong with the time as typed, told under the middle field. */
private fun timeError(draft: EditDraft): Int? = when {
    draft.millis != null -> null
    listOf(draft.hours, draft.minutes, draft.seconds).any { timePart(it.text.toString()) == null } -> Strings.string.edit_whole_numbers
    else -> Strings.string.edit_time_missing
}

/** Day and start time, asked only when adding by hand. */
@Composable
private fun WhenCard(draft: EditDraft, isTried: Boolean) = MeelCard {
    var isPickingDay by rememberSaveable { mutableStateOf(false) }
    var isPickingTime by rememberSaveable { mutableStateOf(false) }
    val time = draft.start.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    ListRow(stringResource(Strings.string.edit_day), subtitle = Format.day(LocalDate.ofEpochDay(draft.day)), icon = R.drawable.ic_calendar_blank, onClick = { isPickingDay = true })
    ListRow(stringResource(Strings.string.edit_start_time), subtitle = time, icon = R.drawable.ic_timer, onClick = { isPickingTime = true })
    if (isTried && draft.isAhead) Note(stringResource(Strings.string.edit_ahead))
    if (isPickingDay) DayDialog(draft.day, { isPickingDay = false }) { draft.day = it }
    if (isPickingTime) TimeDialog(draft.startMinute, { isPickingTime = false }) { draft.startMinute = it }
}
