package app.meel.feature.activities

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.meel.core.data.ActivityRepository
import app.meel.core.model.Activity
import app.meel.core.model.takeWhole
import app.meel.core.model.ActivityType
import app.meel.core.model.Format
import app.meel.core.model.Units
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private fun TextFieldState.number() = text.toString().trim().replace(',', '.').toDoubleOrNull()

/** A part of a time as typed, where empty is none. Null for anything but a whole number, so that "1.5" is not read as 1. */
internal fun timePart(text: String): Long? = text.trim().let { if (it.isEmpty()) 0 else it.toLongOrNull()?.takeIf { part -> part in 0..100_000 } }

internal fun durationMillis(hours: String, minutes: String, seconds: String, least: Long = 1_000): Long? {
    val h = timePart(hours) ?: return null
    val m = timePart(minutes) ?: return null
    val s = timePart(seconds) ?: return null
    return ((h * 3_600 + m * 60 + s) * 1_000).takeIf { it in least..360_000_000 }
}

/** What the form holds, and the activity it makes. */
internal class EditDraft(
    val old: Activity?,
    val units: Units,
    val title: TextFieldState,
    val note: TextFieldState,
    val distance: TextFieldState,
    val hours: TextFieldState,
    val minutes: TextFieldState,
    val seconds: TextFieldState,
    private val typeState: MutableState<ActivityType>,
    dayState: MutableState<Long>,
    minuteState: MutableState<Int>,
    private val before: List<Any>,
) {
    var type by typeState
    var day by dayState
    /** Start time as minutes since midnight. */
    var startMinute by minuteState

    val hasMeasures = old?.hasRoute != true

    // A recording made standing still has no distance, and editing its title must not require one.
    val meters get() = distance.number()?.times(units.splitM)?.takeIf { (it > 0 || it == 0.0 && old != null) && it < 1_000_000 }
    // A recording of under a second shows as no time at all, and editing its title must not require one.
    val millis
        get() = durationMillis(
            hours.text.toString(), minutes.text.toString(), seconds.text.toString(),
            least = if (old != null && old.movingMillis < 1_000) 0 else 1_000,
        )
    val start: LocalTime get() = LocalTime.of(startMinute / 60, startMinute % 60)
    val isAhead get() = old == null && LocalDate.ofEpochDay(day).atTime(start).isAfter(LocalDateTime.now())
    val isValid get() = (!hasMeasures || meters != null && millis != null) && !isAhead
    val isChanged get() = snapshot() != before

    private fun snapshot() = listOf(
        type, day, startMinute, title.text.toString(), note.text.toString(), distance.text.toString(),
        hours.text.toString(), minutes.text.toString(), seconds.text.toString(),
    )

    fun activity(): Activity {
        val zone = ZoneId.systemDefault()
        // Two activities in the same minute still need different ids.
        val began = old?.id ?: (LocalDate.ofEpochDay(day).atTime(start).atZone(zone).toInstant().toEpochMilli() + System.currentTimeMillis() % 60_000)
        val base = old ?: Activity(began, type, "", endedAtMillis = began + millis!!, zoneId = zone.id, distanceM = meters!!, movingMillis = millis!!)
        // The fields show rounded numbers, so untouched ones must not be read back.
        val newDistance = if (!hasMeasures || old != null && distance.text.toString() == Format.distance(old.distanceM, units)) base.distanceM else meters!!
        val newMillis = if (!hasMeasures || old != null && millis == old.movingMillis / 1_000 * 1_000) base.movingMillis else millis!!
        return base.copy(
            type = type, title = title.text.toString().trim().takeWhole(Activity.MOST_TITLE).ifEmpty { ActivityRepository.defaultTitle(type, began) },
            note = note.text.toString().trim().takeWhole(2_000), distanceM = newDistance, movingMillis = newMillis,
            endedAtMillis = if (newMillis != base.movingMillis) began + newMillis else base.endedAtMillis,
            hasEnteredMeasures = base.hasEnteredMeasures ||
                hasMeasures && (old == null || newDistance != old.distanceM || newMillis != old.movingMillis),
        )
    }
}

@Composable
internal fun rememberEditDraft(state: EditState): EditDraft {
    val old = state.activity
    val units = state.units
    val moved = (old?.movingMillis ?: 0) / 1_000
    val texts = listOf(
        old?.title.orEmpty(), old?.note.orEmpty(), old?.let { Format.distance(it.distanceM, units) }.orEmpty(),
        if (old == null) "0" else "${moved / 3_600}", if (old == null) "" else "${moved / 60 % 60}", if (old == null) "0" else "${moved % 60}",
    )
    val (title, note, distance) = texts.take(3).map { rememberTextFieldState(it) }
    val (hours, minutes, seconds) = texts.drop(3).map { rememberTextFieldState(it) }
    // Just after midnight an hour ago was yesterday.
    val suggested = remember { LocalDateTime.now().minusHours(1).truncatedTo(ChronoUnit.HOURS) }
    val type = rememberSaveable { mutableStateOf(old?.type ?: ActivityType.RUN) }
    val day = rememberSaveable { mutableLongStateOf(suggested.toLocalDate().toEpochDay()) }
    val minute = rememberSaveable { mutableIntStateOf(suggested.hour * 60) }
    val before = rememberSaveable {
        arrayListOf<Any>(type.value, day.longValue, minute.intValue, texts[0], texts[1], texts[2], texts[3], texts[4], texts[5])
    }
    return EditDraft(old, units, title, note, distance, hours, minutes, seconds, type, day, minute, before)
}
