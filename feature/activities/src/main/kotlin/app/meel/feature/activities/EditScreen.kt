package app.meel.feature.activities

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.design.Choice
import app.meel.core.design.Field
import app.meel.core.design.ListRow
import app.meel.core.design.MeelButton
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Units
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

class EditState(val activity: Activity?, val units: Units)

@HiltViewModel(assistedFactory = EditViewModel.Factory::class)
class EditViewModel @AssistedInject constructor(@Assisted id: Long?, private val repository: ActivityRepository, account: Account) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: Long?): EditViewModel
    }

    val state = combine(if (id == null) flowOf(null) else repository.activity(id), account.profile) { activity, profile ->
        if (id != null && activity == null) null else EditState(activity, profile?.units ?: Units.METRIC)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var isSaving = false

    /** Once only: the screen closes afterwards, and a second tap would add the activity again. */
    fun save(activity: Activity, onDone: () -> Unit) {
        if (isSaving) return
        isSaving = true
        viewModelScope.launch {
            repository.save(activity)
            onDone()
        }
    }
}

/** Edits an activity, or adds one by hand when [id] is null. Time and distance can change only without a route. */
@Composable
fun EditScreen(id: Long?, onDone: () -> Unit, model: EditViewModel = hiltViewModel<EditViewModel, EditViewModel.Factory> { it.create(id) }) {
    val state by model.state.collectAsStateWithLifecycle()
    state?.let { Form(it, onDone) { activity -> model.save(activity, onDone) } }
}

private fun TextFieldState.number() = text.toString().trim().replace(',', '.').toDoubleOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Form(state: EditState, onBack: () -> Unit, onSave: (Activity) -> Unit) {
    val old = state.activity
    val units = state.units
    val seconds = (old?.movingMillis ?: 0) / 1_000
    val title = rememberTextFieldState(old?.title.orEmpty())
    val note = rememberTextFieldState(old?.note.orEmpty())
    val shownDistance = old?.let { Format.distance(it.distanceM, units) }.orEmpty()
    val distance = rememberTextFieldState(shownDistance)
    val hours = rememberTextFieldState(if (old == null) "0" else "${seconds / 3_600}")
    val minutes = rememberTextFieldState(if (old == null) "" else "${seconds / 60 % 60}")
    val rest = rememberTextFieldState(if (old == null) "0" else "${seconds % 60}")
    // Just after midnight an hour ago was yesterday.
    val suggested = remember { LocalDateTime.now().minusHours(1).truncatedTo(ChronoUnit.HOURS) }
    val clock = rememberTextFieldState("%02d:%02d".format(suggested.hour, 0))
    var type by rememberSaveable { mutableStateOf(old?.type ?: ActivityType.RUN) }
    var day by rememberSaveable { mutableStateOf(suggested.toLocalDate().toEpochDay()) }
    var isPickingDay by remember { mutableStateOf(false) }
    var isTried by remember { mutableStateOf(false) }

    val hasMeasures = old?.hasRoute != true
    // A recording made standing still has no distance, and editing its title must not require one.
    val meters = distance.number()?.times(units.splitM)?.takeIf { (it > 0 || it == 0.0 && old != null) && it < 1_000_000 }
    val millis = listOf(hours, minutes, rest).map { it.number()?.toLong() ?: 0 }.let { (h, m, s) -> (h * 3_600 + m * 60 + s) * 1_000 }.takeIf { it in 1_000..360_000_000 }
    val start = clock.text.toString().split(':').mapNotNull { it.trim().toIntOrNull() }
        .takeIf { it.size == 2 && it[0] in 0..23 && it[1] in 0..59 }?.let { LocalTime.of(it[0], it[1]) }
    val isAhead = start != null && LocalDate.ofEpochDay(day).atTime(start).isAfter(LocalDateTime.now())

    Page(
        if (old == null) "Add activity" else "Edit activity", onBack = onBack,
        bottom = {
            MeelButton("Save", {
                isTried = true
                val name = title.text.toString().trim().take(80)
                if (hasMeasures && (meters == null || millis == null || old == null && (start == null || isAhead))) return@MeelButton
                val zone = ZoneId.systemDefault()
                // Two activities in the same minute still need different ids.
                val began = old?.id ?: (LocalDate.ofEpochDay(day).atTime(start).atZone(zone).toInstant().toEpochMilli() + System.currentTimeMillis() % 60_000)
                val base = old ?: Activity(began, type, "", endedAtMillis = began + millis!!, zoneId = zone.id, distanceM = meters!!, movingMillis = millis)
                // The fields show rounded numbers, so untouched ones must not be read back.
                val newDistance = if (!hasMeasures || distance.text.toString() == shownDistance) base.distanceM else meters!!
                val newMillis = if (!hasMeasures || old != null && millis!! == old.movingMillis / 1_000 * 1_000) base.movingMillis else millis!!
                onSave(
                    base.copy(
                        type = type, title = name.ifEmpty { ActivityRepository.defaultTitle(type, began) }, note = note.text.toString().trim().take(2_000),
                        distanceM = newDistance, movingMillis = newMillis,
                        endedAtMillis = if (newMillis != base.movingMillis) began + newMillis else base.endedAtMillis,
                    ),
                )
            })
        },
    ) {
        Choice(listOf(ActivityType.RUN to "Run", ActivityType.WALK to "Walk"), type, { type = it }, Modifier.padding(bottom = 20.dp))
        Field(title, "Title", hint = if (old == null) "Leave empty for a name by time of day" else null, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences))
        if (hasMeasures) {
            val number = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            Field(distance, "Distance in ${Format.distanceUnit(units)}", error = "Enter a distance".takeIf { isTried && meters == null }, keyboard = number)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(hours, "Hours", Modifier.weight(1f), keyboard = number)
                Field(minutes, "Minutes", Modifier.weight(1f), error = "Enter a time".takeIf { isTried && millis == null }, keyboard = number)
                Field(rest, "Seconds", Modifier.weight(1f), keyboard = number)
            }
        }
        if (old == null) {
            ListRow("Day", subtitle = Format.day(LocalDate.ofEpochDay(day)), icon = R.drawable.ic_calendar_blank, onClick = { isPickingDay = true })
            Field(clock, "Start time, 24 hours", error = if (!isTried) null else if (start == null) "Use a time like 06:30" else if (isAhead) "This is still to come" else null, keyboard = KeyboardOptions(keyboardType = KeyboardType.Text))
        }
        Field(note, "Note", isSingleLine = false, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences))
    }
    if (isPickingDay) {
        val picker = rememberDatePickerState(LocalDate.ofEpochDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            { isPickingDay = false },
            {
                TextButton({
                    picker.selectedDateMillis?.let { day = minOf(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay(), LocalDate.now().toEpochDay()) }
                    isPickingDay = false
                }) { Text("Choose") }
            },
        ) { DatePicker(picker) }
    }
}
