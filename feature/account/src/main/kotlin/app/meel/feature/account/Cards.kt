package app.meel.feature.account

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun CardTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }.padding(bottom = 4.dp), style = MaterialTheme.typography.titleMedium)

/** Says that something worked. Errors use [Problem]. */
@Composable
internal fun Done(message: String?) {
    if (message != null) Text(message, Modifier.padding(bottom = 16.dp), MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.titleSmall)
}
