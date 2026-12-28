package app.meel.feature.activities

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import app.meel.core.design.is24Hour
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** The picker counts in UTC: [utcMillis] is the start of a day there, whatever the zone of the phone. */
private fun utcDay(utcMillis: Long) = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
internal class UpTo(private val today: LocalDate) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long) = !utcDay(utcTimeMillis).isAfter(today)

    override fun isSelectableYear(year: Int) = year <= today.year
}

/** [day] is an epoch day. Days still to come cannot be picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDialog(day: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val picker = rememberDatePickerState(
        LocalDate.ofEpochDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = remember { UpTo(LocalDate.now()) },
    )
    DatePickerDialog(
        onDismiss,
        {
            TextButton({
                picker.selectedDateMillis?.let { onPick(utcDay(it).toEpochDay()) }
                onDismiss()
            }) { Text(stringResource(R.string.pick_choose)) }
        },
    ) { DatePicker(picker) }
}

/** [minute] counts from midnight. The clock is the phone's 12 or 24 hour one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDialog(minute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val picker = rememberTimePickerState(minute / 60, minute % 60, is24Hour())
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                onPick(picker.hour * 60 + picker.minute)
                onDismiss()
            }) { Text(stringResource(R.string.pick_choose)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.pick_cancel)) } },
        text = { TimePicker(picker) },
    )
}
