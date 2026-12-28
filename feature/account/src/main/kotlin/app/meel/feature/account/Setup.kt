package app.meel.feature.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page

/** Goals, then permissions, once after sign-up. */
@Composable
fun SetupFlow(model: AccountViewModel = hiltViewModel()) {
    val profile by model.profile.collectAsStateWithLifecycle()
    var isOnPermissions by rememberSaveable { mutableStateOf(false) }
    val me = profile ?: return
    BackHandler(isOnPermissions) { isOnPermissions = false }
    if (isOnPermissions) {
        PermissionSetup(model) { model.update { it.copy(isSetUp = true) } }
    } else {
        Page(stringResource(R.string.account_set_goals, me.name), bottom = { MeelButton(stringResource(R.string.account_continue), { isOnPermissions = true }) }) {
            Note(stringResource(R.string.account_step_one), Modifier.padding(bottom = 16.dp))
            GoalFields(me, model::update)
        }
    }
}
