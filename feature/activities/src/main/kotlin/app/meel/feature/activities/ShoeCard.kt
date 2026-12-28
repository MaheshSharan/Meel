package app.meel.feature.activities

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.ShoeRepository
import app.meel.core.design.ListRow
import app.meel.core.design.MeelCard
import app.meel.core.design.R
import app.meel.feature.activities.R as Strings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ShoeCardViewModel @Inject constructor(private val repository: ShoeRepository) : ViewModel() {
    val shoes = repository.shoes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun wear(activityId: Long, shoeId: Long?) = viewModelScope.launch { repository.wear(activityId, shoeId) }
}

/** Which shoes were worn. Not shown until shoes were added on the account page. */
@Composable
internal fun ShoeCard(activityId: Long, shoeId: Long?) {
    if (LocalInspectionMode.current) return
    val model: ShoeCardViewModel = hiltViewModel()
    val shoes by model.shoes.collectAsStateWithLifecycle()
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    if (shoes.isEmpty()) return
    MeelCard {
        ListRow(stringResource(Strings.string.shoes_title), subtitle = shoes.firstOrNull { it.id == shoeId }?.name ?: stringResource(Strings.string.shoes_none_chosen), icon = R.drawable.ic_footprints, onClick = { isChoosing = !isChoosing })
        if (!isChoosing) return@MeelCard
        (listOf(null) + shoes).forEach { shoe ->
            val isWorn = shoe?.id == shoeId
            ListRow(
                shoe?.name ?: stringResource(Strings.string.shoes_none), Modifier.semantics { selected = isWorn },
                onClick = {
                    model.wear(activityId, shoe?.id)
                    isChoosing = false
                },
                trailing = { if (isWorn) Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.secondary) },
            )
        }
    }
}
