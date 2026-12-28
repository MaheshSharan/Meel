package app.meel.feature.account

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

@Composable
internal fun SecurityPage(model: AccountViewModel, onBack: () -> Unit, onOpen: (AccountPage) -> Unit) {
    val activity = LocalActivity.current ?: return
    val me = model.profile.collectAsStateWithLifecycle().value ?: return
    Page("Password and app lock", onBack = onBack) {
        MeelCard {
            CardTitle(if (me.hasAppLock) "App lock is on" else "App lock is off")
            // A lock that is on can always be switched off, whatever became of the ways to pass it.
            if (me.hasAppLock || me.passwordHash != null || activity.hasScreenLock()) {
                val asks = if (me.passwordHash != null) "Ask for fingerprint or password when Meel opens" else "Ask for the phone's screen lock when Meel opens"
                SwitchRow("App lock", asks, me.hasAppLock) { on -> model.update { it.copy(hasAppLock = on) } }
                Note("While it is on, screenshots of Meel are blocked.")
            } else {
                Note("To lock the app, set a password below or a screen lock on this phone.")
            }
            if (me.passwordHash != null) ListRow("New recovery codes", subtitle = "The old ones stop working", icon = R.drawable.ic_key, onClick = { onOpen(AccountPage.CODES) })
            if (model.hasGoogle && me.email == null && me.passwordHash != null) {
                ListRow("Link Google", subtitle = "A second way in if you forget your password", icon = R.drawable.ic_google_logo, iconColor = Color.Unspecified, onClick = { onOpen(AccountPage.LINK_GOOGLE) })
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
    CardTitle(if (hasPassword) "Change password" else "Set a password", Modifier.padding(bottom = 12.dp))
    val activity = LocalActivity.current ?: return@MeelCard
    if (hasPassword) {
        Field(old, "Current password", isPassword = true)
    } else {
        Note("You confirm with your fingerprint${if (model.hasGoogle) " or Google" else ""} first.", Modifier.padding(bottom = 12.dp))
    }
    Field(new, "New password", hint = "At least $SHORTEST_PASSWORD characters", isPassword = true)
    Problem(message)
    MeelButton(
        "Save password",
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
    Page("New recovery codes", onBack = onBack) {
        Note("You get ten new codes. The old ones stop working.", Modifier.padding(bottom = 20.dp))
        Field(password, "Current password", isPassword = true)
        Problem(message)
        MeelButton("Make new codes", { model.renewCodes(password.text.toString()) }, isEnabled = password.text.isNotEmpty(), isBusy = isBusy)
    }
}

/** Behind the password, because the linked account can open Meel. */
@Composable
internal fun LinkGooglePage(model: AccountViewModel, onBack: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val password = rememberSecretState()
    Page("Link Google", onBack = onBack) {
        Note("The Google account you choose can then open Meel.", Modifier.padding(bottom = 20.dp))
        Field(password, "Current password", isPassword = true)
        Problem(message)
        MeelButton("Choose Google account", { model.linkGoogle(activity, password.text.toString(), onBack) }, isEnabled = password.text.isNotEmpty(), isBusy = isBusy)
    }
}
