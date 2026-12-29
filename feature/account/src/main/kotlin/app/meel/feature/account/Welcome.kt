package app.meel.feature.account

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.data.BackupResult
import app.meel.core.data.OpenedBackup
import app.meel.core.design.ButtonKind
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.Field
import app.meel.core.design.GoogleButton
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.rememberSecretState
import app.meel.core.model.Format
import app.meel.feature.account.R as AccountR
import java.time.Instant
import java.time.ZoneId

internal const val SHORTEST_PASSWORD = 8
private const val LONGEST_NAME = 40

/** What is wrong with a typed name, or null when it can be used. */
/** The message takes [LONGEST_NAME] as its number. */
@StringRes
internal fun nameProblem(name: CharSequence): Int? = when {
    name.isBlank() -> AccountR.string.account_name_missing
    name.length > LONGEST_NAME -> AccountR.string.account_name_too_long
    else -> null
}

private enum class WelcomeStep { INTRO, SIGN_UP, RESTORE }

/** From first launch to an account. The app moves on by itself once an account exists. */
@Composable
fun WelcomeFlow(startsWithRestore: Boolean = false, model: AccountViewModel = hiltViewModel()) {
    var step by rememberSaveable { mutableStateOf(if (startsWithRestore) WelcomeStep.RESTORE else WelcomeStep.INTRO) }
    fun open(next: WelcomeStep) {
        model.clearMessage()
        step = next
    }
    BackHandler(step != WelcomeStep.INTRO) { open(WelcomeStep.INTRO) }
    when (step) {
        WelcomeStep.INTRO -> Intro({ open(WelcomeStep.SIGN_UP) }, { open(WelcomeStep.RESTORE) })
        WelcomeStep.SIGN_UP -> SignUp(model) { open(WelcomeStep.INTRO) }
        WelcomeStep.RESTORE -> RestorePage(model, stringResource(AccountR.string.account_restore_title)) { open(WelcomeStep.INTRO) }
    }
}

private class IntroPage(val pose: PandaPose, @StringRes val title: Int, @StringRes val text: Int)

private val introPages = listOf(
    IntroPage(PandaPose.RUN, AccountR.string.account_intro_run, AccountR.string.account_intro_run_text),
    IntroPage(PandaPose.WAVE, AccountR.string.account_intro_steps, AccountR.string.account_intro_steps_text),
    IntroPage(PandaPose.CHEER, AccountR.string.account_intro_free, AccountR.string.account_intro_free_text),
)

@Composable
private fun Intro(onSignUp: () -> Unit, onRestore: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pager = rememberPagerState { introPages.size }
    Column(Modifier.fillMaxSize().background(colors.background)) {
        HorizontalPager(pager, Modifier.weight(1f)) { index ->
            val page = introPages[index]
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().background(colors.surfaceContainer).statusBarsPadding(), Alignment.Center) {
                    Panda(page.pose, Modifier.width(280.dp), isMoving = pager.currentPage == index)
                }
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp).height(150.dp)) {
                    Text(stringResource(page.title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(page.text), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Row(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(6.dp)) {
            repeat(introPages.size) { i ->
                val width by animateDpAsState(if (i == pager.currentPage) 24.dp else 8.dp, label = "dot")
                val color by animateColorAsState(if (i == pager.currentPage) colors.primary else colors.surfaceContainerHighest, label = "dot")
                Box(Modifier.size(width, 8.dp).clip(CircleShape).background(color))
            }
        }
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
            MeelButton(stringResource(AccountR.string.account_get_started), onSignUp)
            TextButton(onRestore, Modifier.fillMaxWidth().padding(top = 4.dp)) { Text(stringResource(AccountR.string.account_have_backup), style = MaterialTheme.typography.titleSmall) }
        }
    }
}

@Composable
private fun SignUp(model: AccountViewModel, onBack: () -> Unit) {
    val activity = LocalActivity.current
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val name = rememberTextFieldState()
    val password = rememberSecretState()
    var isTried by rememberSaveable { mutableStateOf(false) }
    val nameProblem = nameProblem(name.text)
    val isPasswordGood = password.text.length >= SHORTEST_PASSWORD
    Page(stringResource(AccountR.string.account_create_title), onBack = onBack, bottom = {
        MeelButton(stringResource(AccountR.string.account_create), {
            isTried = true
            if (nameProblem == null && isPasswordGood) model.signUp(name.text.toString(), password.text.toString())
        }, isBusy = isBusy)
        if (model.hasGoogle && activity != null) {
            GoogleButton({ model.google(activity) }, isEnabled = !isBusy)
        }
    }) {
        Field(name, stringResource(AccountR.string.account_your_name), error = nameProblem?.let { stringResource(it, LONGEST_NAME) }.takeIf { isTried }, keyboard = KeyboardOptions(KeyboardCapitalization.Words), autofill = ContentType.PersonFullName, placeholder = stringResource(AccountR.string.account_name_example))
        Field(
            password, stringResource(AccountR.string.account_password), error = stringResource(AccountR.string.account_use_at_least, SHORTEST_PASSWORD).takeIf { isTried && !isPasswordGood },
            hint = stringResource(AccountR.string.account_at_least, SHORTEST_PASSWORD), isPassword = true, autofill = ContentType.NewPassword,
        placeholder = stringResource(AccountR.string.account_password_choose),
    )
        Problem(message)
        Note(stringResource(AccountR.string.account_lives_here))
    }
}

@Composable
internal fun Problem(message: String?) {
    if (message != null) Text(message, Modifier.padding(bottom = 16.dp), MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
}

@Composable
internal fun RestorePage(model: AccountViewModel, title: String, onBack: () -> Unit) {
    val isBusy by model.isBusy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val password = rememberSecretState()
    val work by model.backupWork.collectAsStateWithLifecycle()
    var isAsked by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    DisposableEffect(Unit) {
        // A turned or re-themed screen comes right back, anything else has left the page.
        onDispose { if (activity?.isChangingConfigurations != true) model.leaveRestore() }
    }
    // The backup page says it worked, so this one only has to close.
    LaunchedEffect(work.result) { if (isAsked && work.result == BackupResult.RESTORED) onBack() }
    val opened by model.opened.collectAsStateWithLifecycle()
    val hasAppLock = model.profile.collectAsStateWithLifecycle().value?.hasAppLock == true
    val picker = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) model.openBackup(it, password.text.toString()) }
    Page(title, onBack = onBack, bottom = {
        MeelButton(stringResource(AccountR.string.account_choose_file), { picker.launch(arrayOf("*/*")) }, isEnabled = password.text.isNotEmpty(), isBusy = isBusy || work.isRunning)
    }) {
        Panda(PandaPose.WAVE, Modifier.width(150.dp).align(Alignment.CenterHorizontally))
        Note(stringResource(AccountR.string.account_restore_text), Modifier.padding(vertical = 20.dp))
        Field(password, stringResource(AccountR.string.account_backup_password), isPassword = true, autofill = ContentType.Password, placeholder = stringResource(AccountR.string.account_password_enter))
        BackupProgress(work)
        Problem(message ?: work.result?.takeIf { isAsked }?.problem?.let { stringResource(it) })
    }
    opened?.let { backup ->
        ConfirmDialog(
            stringResource(AccountR.string.account_restore_question), summary(backup, hasAppLock), stringResource(AccountR.string.account_replace_everything),
            onConfirm = {
                isAsked = true
                model.restore(backup)
            }, onDismiss = model::dropBackup, onDeny = model::discardBackup, onLeave = model::discardBackup,
        )
    }
}

@Composable
private fun summary(backup: OpenedBackup, hasAppLock: Boolean): String {
    @Composable
    fun count(@PluralsRes words: Int, number: Int) = pluralStringResource(words, number, Format.count(number.toLong()))
    val made = backup.createdAtMillis?.let { stringResource(AccountR.string.account_made_on, Format.date(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate())) }
        ?: stringResource(AccountR.string.account_date_unknown)
    val holds = stringResource(
        AccountR.string.account_holds, count(AccountR.plurals.account_activities, backup.activities), count(AccountR.plurals.account_routes, backup.routes),
        count(AccountR.plurals.account_step_days, backup.stepDays), count(AccountR.plurals.account_zones, backup.zones),
    )
    val replaced = stringResource(if (hasAppLock || backup.hasAppLock) AccountR.string.account_replaced_lock_off else AccountR.string.account_replaced)
    return "$made $holds\n\n$replaced"
}

/** Shown until confirmed. Only hashes are kept, so after the app has ended new codes take their place. */
@Composable
fun CodesScreen(model: AccountViewModel = hiltViewModel()) {
    val codes by model.codes.collectAsStateWithLifecycle()
    LaunchedEffect(codes == null) { if (codes == null) model.reissueCodes() }
    val shown = codes ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    Page(stringResource(AccountR.string.account_save_codes), bottom = {
        MeelButton(stringResource(AccountR.string.account_saved_them), model::codesSaved)
        MeelButton(stringResource(AccountR.string.account_send_copy), {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_TEXT, resources.getString(AccountR.string.account_codes_copy, shown.joinToString("\n")))
            context.startActivity(android.content.Intent.createChooser(send, null))
        }, kind = ButtonKind.SECONDARY, icon = R.drawable.ic_share_network)
    }) {
        Note(stringResource(AccountR.string.account_codes_text))
        Column(
            Modifier.padding(top = 24.dp).fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer).padding(vertical = 20.dp),
            Arrangement.spacedBy(18.dp),
        ) {
            shown.chunked(2).forEach { pair ->
                Row { pair.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium) } }
            }
        }
    }
}
