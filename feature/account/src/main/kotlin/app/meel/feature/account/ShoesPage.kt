package app.meel.feature.account

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.ShoeRepository
import app.meel.core.design.ButtonKind
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.Field
import app.meel.core.design.ListRow
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.design.RoundIcon
import app.meel.core.model.Format
import app.meel.core.model.Shoe
import app.meel.core.model.Units
import app.meel.core.model.distanceByShoe
import app.meel.feature.account.R as AccountR
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [meters] by shoe id. */
internal class ShoesState(val shoes: List<Shoe>, val meters: Map<Long, Double>, val units: Units)

@HiltViewModel
class ShoesViewModel @Inject constructor(
    private val repository: ShoeRepository,
    activities: ActivityRepository,
    account: Account,
) : ViewModel() {
    internal val state = combine(repository.shoes, activities.activities, account.profile) { shoes, all, me ->
        ShoesState(shoes, all.distanceByShoe(), me?.units ?: Units.METRIC)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(name: String) = viewModelScope.launch { repository.add(name) }

    fun delete(id: Long) = viewModelScope.launch { repository.delete(id) }
}

/** Shoes and how far each pair has gone. Which pair was worn is chosen on the page of an activity. */
@Composable
internal fun ShoesPage(onBack: () -> Unit, model: ShoesViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf<Shoe?>(null) }
    val name = rememberTextFieldState()
    Page(stringResource(AccountR.string.account_shoes), onBack = onBack) {
        Note(stringResource(AccountR.string.account_shoes_text))
        state?.let { shown ->
            shown.shoes.forEach { shoe ->
                val distance = "${Format.distance(shown.meters[shoe.id] ?: 0.0, shown.units, 1)} ${Format.distanceUnit(shown.units)}"
                ListRow(shoe.name, subtitle = distance) { RoundIcon(R.drawable.ic_trash, stringResource(AccountR.string.account_delete_named, shoe.name), { leaving = shoe }) }
            }
        }
        Field(name, stringResource(AccountR.string.account_pair_name), Modifier.padding(top = 16.dp), keyboard = KeyboardOptions(KeyboardCapitalization.Words), placeholder = stringResource(AccountR.string.account_pair_example))
        MeelButton(
            stringResource(AccountR.string.account_add_shoes), {
                model.add(name.text.toString())
                name.clearText()
            },
            Modifier.padding(top = 4.dp), ButtonKind.SECONDARY, R.drawable.ic_plus, isEnabled = name.text.isNotBlank(),
        )
    }
    leaving?.let { shoe ->
        ConfirmDialog(stringResource(AccountR.string.account_delete_question, shoe.name), stringResource(AccountR.string.account_activities_stay), stringResource(AccountR.string.account_delete), { model.delete(shoe.id) }, { leaving = null })
    }
}
