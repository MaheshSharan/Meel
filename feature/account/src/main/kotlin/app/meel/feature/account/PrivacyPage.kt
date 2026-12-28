package app.meel.feature.account

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.meel.core.design.ButtonKind
import app.meel.core.design.MeelButton
import app.meel.core.design.MeelCard
import app.meel.core.design.Note
import app.meel.core.design.Page

/**
 * Also shown on its own when Health Connect asks how Meel uses health data, so it needs no account.
 * There it has no way to the licenses, so [onLicenses] is null.
 */
@Composable
fun PrivacyPage(onBack: () -> Unit, onLicenses: (() -> Unit)? = null) {
    val build = hiltViewModel<BuildViewModel>()
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Page(stringResource(R.string.account_privacy_credits), onBack = onBack) {
        Note(stringResource(R.string.account_version, version.toString()))
        AboutCard(stringResource(R.string.account_stays_title), stringResource(R.string.account_stays_text))
        AboutCard(
            stringResource(R.string.account_goes_title),
            listOfNotNull(
                stringResource(R.string.account_goes_maps),
                stringResource(if (build.hasPlayServices) R.string.account_goes_position_play else R.string.account_goes_position_phone),
                stringResource(R.string.account_goes_esri),
                stringResource(R.string.account_goes_google_maps),
                if (build.hasGoogle) stringResource(R.string.account_goes_google_sign_in) else null,
                stringResource(if (build.updatesItself) R.string.account_goes_updates else R.string.account_goes_no_updates),
            ).joinToString("\n\n"),
        )
        AboutCard(stringResource(R.string.account_health_title), stringResource(R.string.account_health_text))
        AboutCard(stringResource(R.string.account_limits_title), stringResource(R.string.account_limits_text))
        AboutCard(stringResource(R.string.account_thanks_title), stringResource(R.string.account_thanks_text))
        if (onLicenses != null) MeelButton(stringResource(R.string.account_licenses), onLicenses, Modifier.padding(top = 14.dp), ButtonKind.SECONDARY)
    }
}

@Composable
private fun AboutCard(title: String, text: String) = MeelCard(Modifier.padding(top = 14.dp)) {
    CardTitle(title)
    Note(text)
}
