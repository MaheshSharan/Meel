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
        if (draft.old == null) "Add activity" else "Edit activity", onBack = leave,
        bottom = {
            MeelButton("Save", {
                isTried = true
                if (draft.isValid) onSave(draft.activity())
            })
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NameCard(draft)
            if (draft.hasMeasures) MeasuresCard(draft, isTried)
            if (draft.old == null) WhenCard(draft, isTried)
            MeelCard { Field(draft.note, "Note", isSingleLine = false, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences)) }
        }
    }
    if (isLeaving) {
        ConfirmDialog("Discard changes?", "What you typed here is not saved.", "Discard", onBack, { isLeaving = false }, dismiss = "Keep editing")
    }
}

@Composable
private fun NameCard(draft: EditDraft) = MeelCard {
    Choice(listOf(ActivityType.RUN to "Run", ActivityType.WALK to "Walk"), draft.type, { draft.type = it }, Modifier.padding(bottom = 20.dp))
    Field(
        draft.title, "Title", hint = if (draft.old == null) "Leave empty for a name by time of day" else null,
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
    )
}

@Composable
private fun MeasuresCard(draft: EditDraft, isTried: Boolean) = MeelCard {
    val number = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    Field(draft.distance, "Distance in ${Format.distanceUnit(draft.units)}", error = "Enter a distance".takeIf { isTried && draft.meters == null }, keyboard = number)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Field(draft.hours, "Hours", Modifier.weight(1f), keyboard = number)
        Field(draft.minutes, "Minutes", Modifier.weight(1f), error = timeError(draft).takeIf { isTried }, keyboard = number)
        Field(draft.seconds, "Seconds", Modifier.weight(1f), keyboard = number)
    }
}

/** What is wrong with the time as typed, told under the middle field. */
private fun timeError(draft: EditDraft): String? = when {
    draft.millis != null -> null
    listOf(draft.hours, draft.minutes, draft.seconds).any { timePart(it.text.toString()) == null } -> "Whole numbers only"
    else -> "Enter a time"
}

/** Day and start time, asked only when adding by hand. */
@Composable
private fun WhenCard(draft: EditDraft, isTried: Boolean) = MeelCard {
    var isPickingDay by rememberSaveable { mutableStateOf(false) }
    var isPickingTime by rememberSaveable { mutableStateOf(false) }
    val time = draft.start.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    ListRow("Day", subtitle = Format.day(LocalDate.ofEpochDay(draft.day)), icon = R.drawable.ic_calendar_blank, onClick = { isPickingDay = true })
    ListRow("Start time", subtitle = time, icon = R.drawable.ic_timer, onClick = { isPickingTime = true })
    if (isTried && draft.isAhead) Note("This is still to come. Choose an earlier time.")
    if (isPickingDay) DayDialog(draft.day, { isPickingDay = false }) { draft.day = it }
    if (isPickingTime) TimeDialog(draft.startMinute, { isPickingTime = false }) { draft.startMinute = it }
}
