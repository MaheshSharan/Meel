package app.meel.feature.activities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.model.Activity
import app.meel.core.model.Units
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class EditState(val activity: Activity?, val units: Units)

@HiltViewModel(assistedFactory = EditViewModel.Factory::class)
class EditViewModel @AssistedInject constructor(@Assisted id: Long?, private val repository: ActivityRepository, account: Account) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: Long?): EditViewModel
    }

    val state = combine(if (id == null) flowOf(null) else repository.activity(id), account.profile) { activity, profile ->
        if (id != null && activity == null) null else EditState(activity, profile?.units ?: Units.METRIC)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var isSaving = false

    /** Once only: the screen closes afterwards, and a second tap would add the activity again. */
    fun save(activity: Activity, onDone: () -> Unit) {
        if (isSaving) return
        isSaving = true
        viewModelScope.launch {
            repository.save(activity)
            onDone()
        }
    }
}
