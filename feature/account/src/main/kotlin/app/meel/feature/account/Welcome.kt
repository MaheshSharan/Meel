package app.meel.feature.account

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.meel.core.data.BackupResult
import app.meel.core.data.OpenedBackup
import app.meel.core.design.GoogleButton
import app.meel.core.design.ButtonKind
import app.meel.core.design.ConfirmDialog
import app.meel.core.design.Field
import app.meel.core.design.MeelButton
import app.meel.core.design.Note
import app.meel.core.design.Page
import app.meel.core.design.Panda
import app.meel.core.design.PandaPose
import app.meel.core.design.R
import app.meel.core.design.rememberSecretState
import app.meel.core.model.Format
import java.time.Instant
import java.time.ZoneId

internal const val SHORTEST_PASSWORD = 8
private const val LONGEST_NAME = 40

/** What is wrong with a typed name, or null when it can be used. */
internal fun nameProblem(name: CharSequence) = when {
    name.isBlank() -> "Enter your name"
    name.length > LONGEST_NAME -> "Use $LONGEST_NAME characters or fewer"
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
        WelcomeStep.RESTORE -> RestorePage(model, "Restore a backup") { open(WelcomeStep.INTRO) }
    }
}

private class IntroPage(val pose: PandaPose, val title: String, val text: String)

private val introPages = listOf(
    IntroPage(PandaPose.RUN, "Run with Meelo", "Live map, distance, pace and climb. Start with one tap."),
    IntroPage(PandaPose.WAVE, "Every step counts", "Daily steps, goals and streaks, without a watch or band."),
    IntroPage(PandaPose.CHEER, "Free, and yours alone", "No ads and no subscription. Your runs stay on this phone, encrypted."),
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
                    Text(page.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(10.dp))
                    Text(page.text, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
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
            MeelButton("Get started", onSignUp)
            TextButton(onRestore, Modifier.fillMaxWidth().padding(top = 4.dp)) { Text("I have a backup", style = MaterialTheme.typography.titleSmall) }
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
    Page("Create your account", onBack = onBack, bottom = {
        MeelButton("Create account", {
            isTried = true
            if (nameProblem == null && isPasswordGood) model.signUp(name.text.toString(), password.text.toString())
        }, isBusy = isBusy)
        if (model.hasGoogle && activity != null) {
            GoogleButton({ model.google(activity) }, isEnabled = !isBusy)
        }
    }) {
        Field(name, "Your name", error = nameProblem.takeIf { isTried }, keyboard = KeyboardOptions(KeyboardCapitalization.Words), autofill = ContentType.PersonFullName)
        Field(
            password, "Password", error = "Use at least $SHORTEST_PASSWORD characters".takeIf { isTried && !isPasswordGood },
            hint = "At least $SHORTEST_PASSWORD characters", isPassword = true, autofill = ContentType.NewPassword,
        )
        Problem(message)
        Note("The account lives on this phone. No email, no server, nothing to confirm.")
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
        MeelButton("Choose backup file", { picker.launch(arrayOf("*/*")) }, isEnabled = password.text.isNotEmpty(), isBusy = isBusy || work.isRunning)
    }) {
        Panda(PandaPose.WAVE, Modifier.width(150.dp).align(Alignment.CenterHorizontally))
        Note("Enter the password you chose for the backup, then pick the file. You see what it holds before anything is replaced.", Modifier.padding(vertical = 20.dp))
        Field(password, "Backup password", isPassword = true, autofill = ContentType.Password)
        BackupProgress(work)
        Problem(message ?: work.result?.takeIf { isAsked }?.problem)
    }
    opened?.let { backup ->
        ConfirmDialog(
            "Restore this backup?", summary(backup, hasAppLock), "Replace everything",
            onConfirm = {
                isAsked = true
                model.restore(backup)
            }, onDismiss = model::dropBackup, onDeny = model::discardBackup, onLeave = model::discardBackup,
        )
    }
}

private fun summary(backup: OpenedBackup, hasAppLock: Boolean): String {
    fun count(number: Int, one: String, many: String) = "${Format.count(number.toLong())} ${if (number == 1) one else many}"
    val made = backup.createdAtMillis?.let { "Made on ${Format.date(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate())}." }
        ?: "Its date was not saved."
    val holds = "It holds ${count(backup.activities, "activity", "activities")}, ${count(backup.routes, "saved route", "saved routes")}, " +
        "${count(backup.stepDays, "day", "days")} of steps and ${count(backup.zones, "privacy zone", "privacy zones")}."
    val lock = " App lock will be off afterwards.".takeIf { hasAppLock || backup.hasAppLock }.orEmpty()
    return "$made $holds\n\nEverything on this phone is replaced.$lock"
}

/** Shown until confirmed. Only hashes are kept, so after the app has ended new codes take their place. */
@Composable
fun CodesScreen(model: AccountViewModel = hiltViewModel()) {
    val codes by model.codes.collectAsStateWithLifecycle()
    LaunchedEffect(codes == null) { if (codes == null) model.reissueCodes() }
    val shown = codes ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    Page("Save your recovery codes", bottom = {
        MeelButton("I saved them", model::codesSaved)
        MeelButton("Save or send a copy", {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_TEXT, "Meel recovery codes. Each works once.\n\n" + shown.joinToString("\n"))
            context.startActivity(android.content.Intent.createChooser(send, null))
        }, kind = ButtonKind.SECONDARY, icon = R.drawable.ic_share_network)
    }) {
        Note("If you forget your password, one of these lets you in. Each works once, and only the ones shown here. There is no server, so nobody else can reset it for you.")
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
