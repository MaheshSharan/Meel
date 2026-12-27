package app.meel.core.design

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.meel.core.model.Format

/** The phone's own choice between a 12 and a 24 hour clock. */
@Composable
fun is24Hour(): Boolean = DateFormat.is24HourFormat(LocalContext.current)

/** Labels for 24 places, one every six hours. */
fun hourLabels(is24: Boolean): List<String> = List(24) { if (it % 6 == 0) Format.hour(it, is24) else "" }
