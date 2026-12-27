package app.meel.feature.today

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.R

@Composable
internal fun CardTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** The title of a card that opens a screen of its own. */
@Composable
internal fun OpenTitle(text: String, modifier: Modifier = Modifier) = Row(modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
    CardTitle(text, Modifier.weight(1f))
    Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
}
