package app.meel.feature.activities

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import app.meel.core.design.is24Hour
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** [day] is an epoch day. Days still to come are not taken. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDialog(day: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val picker = rememberDatePickerState(LocalDate.ofEpochDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismiss,
        {
            TextButton({
                picker.selectedDateMillis?.let { onPick(minOf(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay(), LocalDate.now().toEpochDay())) }
                onDismiss()
            }) { Text("Choose") }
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
            }) { Text("Choose") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        text = { TimePicker(picker) },
    )
}
