package app.meel.feature.account

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.Field
import app.meel.core.design.ListRow
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.R
import app.meel.core.design.SwitchRow
import app.meel.core.design.rememberSecretState
import app.meel.feature.account.R as AccountR

@Composable
internal fun SecurityPage(model: AccountViewModel, onBack: () -> Unit, onOpen: (AccountPage) -> Unit) {
    val activity = LocalActivity.current ?: return
    val me = model.profile.collectAsStateWithLifecycle().value ?: return
    Page(stringResource(AccountR.string.account_password_lock), onBack = onBack) {
        MeelCard {
            CardTitle(stringResource(if (me.hasAppLock) AccountR.string.account_lock_on else AccountR.string.account_lock_off))
            // A lock that is on can always be switched off, whatever became of the ways to pass it.
            if (me.hasAppLock || me.passwordHash != null || activity.hasScreenLock()) {
                val asks = stringResource(if (me.passwordHash != null) AccountR.string.account_ask_password else AccountR.string.account_ask_screen_lock)
                SwitchRow(stringResource(AccountR.string.account_app_lock), asks, me.hasAppLock) { on -> model.update { it.copy(hasAppLock = on) } }
                Note(stringResource(AccountR.string.account_screenshots_blocked))
            } else {
                Note(stringResource(AccountR.string.account_how_to_lock))
            }
            if (me.passwordHash != null) ListRow(stringResource(AccountR.string.account_new_codes), subtitle = stringResource(AccountR.string.account_old_codes_stop), icon = R.drawable.ic_key, onClick = { onOpen(AccountPage.CODES) })
            if (model.hasGoogle && me.email == null && me.passwordHash != null) {
                ListRow(stringResource(AccountR.string.account_link_google), subtitle = stringResource(AccountR.string.account_second_way), icon = R.drawable.ic_google_logo, iconColor = Color.Unspecified, onClick = { onOpen(AccountPage.LINK_GOOGLE) })
            }
        }
        PasswordCard(model, me.passwordHash != null, onBack)
    }
}

@Composable
private fun PasswordCard(model: AccountViewModel, hasPassword: Boolean, onDone: () -> Unit) = MeelCard(Modifier.padding(top = 14.dp)) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val old = rememberSecretState()
    val new = rememberSecretState()
    CardTitle(stringResource(if (hasPassword) AccountR.string.account_change_password else AccountR.string.account_set_password), Modifier.padding(bottom = 12.dp))
    val activity = LocalActivity.current ?: return@MeelCard
    if (hasPassword) {
        Field(old, stringResource(AccountR.string.account_current_password), isPassword = true, placeholder = stringResource(AccountR.string.account_password_enter))
    } else {
        Note(stringResource(if (model.hasGoogle) AccountR.string.account_confirm_first_google else AccountR.string.account_confirm_first), Modifier.padding(bottom = 12.dp))
    }
    Field(new, stringResource(AccountR.string.account_new_password), hint = stringResource(AccountR.string.account_at_least, SHORTEST_PASSWORD), isPassword = true, placeholder = stringResource(AccountR.string.account_password_choose))
    Problem(message)
    MeelButton(
        stringResource(AccountR.string.account_save_password),
        {
            if (hasPassword) {
                model.changePassword(old.text.toString(), new.text.toString(), onDone)
            } else {
                model.setFirstPassword(activity, new.text.toString(), onDone)
            }
        },
        isEnabled = new.text.length >= SHORTEST_PASSWORD && (!hasPassword || old.text.isNotEmpty()), isBusy = isBusy,
    )
}

/** Behind the password, because new codes can reset it. */
@Composable
internal fun NewCodesPage(model: AccountViewModel, onBack: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val password = rememberSecretState()
    Page(stringResource(AccountR.string.account_new_codes), onBack = onBack) {
        Note(stringResource(AccountR.string.account_ten_codes), Modifier.padding(bottom = 20.dp))
        Field(password, stringResource(AccountR.string.account_current_password), isPassword = true, placeholder = stringResource(AccountR.string.account_password_enter))
        Problem(message)
        MeelButton(stringResource(AccountR.string.account_make_codes), { model.renewCodes(password.text.toString()) }, isEnabled = password.text.isNotEmpty(), isBusy = isBusy)
    }
}

/** Behind the password, because the linked account can open Meel. */
@Composable
internal fun LinkGooglePage(model: AccountViewModel, onBack: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val password = rememberSecretState()
    Page(stringResource(AccountR.string.account_link_google), onBack = onBack) {
        Note(stringResource(AccountR.string.account_google_opens), Modifier.padding(bottom = 20.dp))
        Field(password, stringResource(AccountR.string.account_current_password), isPassword = true, placeholder = stringResource(AccountR.string.account_password_enter))
        Problem(message)
        MeelButton(stringResource(AccountR.string.account_choose_google), { model.linkGoogle(activity, password.text.toString(), onBack) }, isEnabled = password.text.isNotEmpty(), isBusy = isBusy)
    }
}
