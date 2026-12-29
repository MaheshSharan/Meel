package app.meel.core.design

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Steps through days or periods. A null action hides that arrow, at either end of what is known. */
@Composable
fun PeriodMover(title: String, onEarlier: (() -> Unit)?, onLater: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onEarlier != null) RoundIcon(R.drawable.ic_caret_left, stringResource(R.string.design_earlier), onEarlier) else Spacer(Modifier.size(48.dp))
        Text(
            title, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge,
        )
        if (onLater != null) RoundIcon(R.drawable.ic_caret_right, stringResource(R.string.design_later), onLater) else Spacer(Modifier.size(48.dp))
    }
}
