package app.meel.feature.account

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.design.GoogleButton
import app.meel.core.design.ButtonKind
import app.meel.core.design.Field
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.rememberSecretState

/** After logging out, and as the app lock. */
@Composable
fun LoginFlow(onUnlocked: () -> Unit, model: AccountViewModel = hiltViewModel()) {
    var isResetting by rememberSaveable { mutableStateOf(false) }
    fun show(reset: Boolean) {
        model.clearMessage()
        isResetting = reset
    }
    BackHandler(isResetting) { show(false) }
    if (isResetting) Reset(model, onUnlocked) { show(false) } else Login(model, onUnlocked) { show(true) }
}

@Composable
private fun Login(model: AccountViewModel, onUnlocked: () -> Unit, onForgot: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val profile by model.profile.collectAsStateWithLifecycle()
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val password = rememberSecretState()
    val me = profile ?: return
    // The phone's checks only stand in for the app lock. After logging out the password or Google is needed.
    val check = activity.lockCheck(me.passwordHash != null).takeIf { me.hasAppLock && me.isSignedIn && it != LockCheck.PASSWORD }
    LaunchedEffect(check) { if (check != null) model.unlock(activity, onUnlocked) }
    Page("Welcome back, ${me.name}", bottom = {
        if (me.passwordHash != null) MeelButton("Log in", { model.logIn(password.text.toString(), onUnlocked) }, isEnabled = password.text.isNotEmpty(), isBusy = isBusy)
        if (check == LockCheck.FINGERPRINT) MeelButton("Use fingerprint", { model.unlock(activity, onUnlocked) }, kind = ButtonKind.SECONDARY, icon = R.drawable.ic_fingerprint)
        if (check == LockCheck.SCREEN_LOCK) MeelButton("Unlock", { model.unlock(activity, onUnlocked) }, icon = R.drawable.ic_lock)
        if (model.hasGoogle && me.email != null) {
            GoogleButton({ model.google(activity, onUnlocked) }, isEnabled = !isBusy)
        }
    }) {
        Panda(PandaPose.WAVE, Modifier.width(170.dp).align(Alignment.CenterHorizontally).padding(bottom = 20.dp))
        if (me.passwordHash != null) {
            Field(password, "Password", isPassword = true)
            Problem(message)
            TextButton(onForgot, Modifier.fillMaxWidth()) { Text("Forgot password?", style = MaterialTheme.typography.titleSmall) }
        } else {
            Problem(message)
        }
    }
}

@Composable
private fun Reset(model: AccountViewModel, onDone: () -> Unit, onBack: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val code = rememberSecretState()
    val password = rememberSecretState()
    val isPasswordGood = password.text.length >= SHORTEST_PASSWORD
    Page("Reset your password", onBack = onBack, bottom = {
        MeelButton("Set new password", { model.reset(code.text.toString(), password.text.toString(), onDone) }, isEnabled = code.text.isNotBlank() && isPasswordGood, isBusy = isBusy)
    }) {
        Note("Use one of the ten recovery codes you saved when you signed up.", Modifier.padding(bottom = 20.dp))
        Field(code, "Recovery code", hint = "Like ABCDE-23456", keyboard = KeyboardOptions(KeyboardCapitalization.Characters))
        Field(password, "New password", hint = "At least $SHORTEST_PASSWORD characters", isPassword = true)
        Problem(message)
    }
}
