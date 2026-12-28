package app.meel.feature.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.meel.core.design.ListRow
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.feature.account.R as AccountR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The notices of everything the app ships, read from the app itself. */
@Composable
internal fun LicensesPage(onBack: () -> Unit) {
    val hasPlayServices = hiltViewModel<BuildViewModel>().hasPlayServices
    val shipped = components.filter { hasPlayServices || !it.isGoogles }
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val component = open?.let(shipped::getOrNull)
    if (component != null) {
        BackHandler { open = null }
        LicenseText(component) { open = null }
        return
    }
    Page(stringResource(AccountR.string.account_licenses), onBack = onBack) {
        shipped.forEachIndexed { i, it ->
            ListRow(it.name, subtitle = it.license, onClick = { open = i }.takeIf { _ -> it.texts.isNotEmpty() })
        }
    }
}

/** Some notices are very long, so they are laid out a paragraph at a time. */
@Composable
private fun LicenseText(component: Component, onBack: () -> Unit) {
    val resources = LocalResources.current
    val paragraphs by produceState(emptyList<String>(), component) {
        value = withContext(Dispatchers.IO) {
            component.texts.flatMap { id -> resources.openRawResource(id).bufferedReader().use { it.readText() }.split("\n\n") }
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        RoundIcon(R.drawable.ic_arrow_left, stringResource(AccountR.string.account_back), onBack, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fill = Color.Transparent)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp)) {
            item { Text(component.name, Modifier.padding(bottom = 16.dp).semantics { heading() }, MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge) }
            items(paragraphs) { Note(it, Modifier.padding(bottom = 12.dp)) }
        }
    }
}
