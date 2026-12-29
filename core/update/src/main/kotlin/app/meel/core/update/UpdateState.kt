package app.meel.core.update

enum class CheckResult { NONE, CHECKING, UP_TO_DATE, FAILED }

sealed interface InstallStep {
    data object Offered : InstallStep
    data class Downloading(val share: Float) : InstallStep

    /** Waiting for the person to allow installs from Meel. */
    data object NeedsPermission : InstallStep
    data object Installing : InstallStep

    /** Android's install question is open, or waits for Meel to be in front again. */
    data object Confirming : InstallStep
    data class Failed(val reason: String) : InstallStep
}

data class UpdateState(
    val isAutomatic: Boolean = true,
    val check: CheckResult = CheckResult.NONE,
    /** A version newer than the installed one. */
    val release: Release? = null,
    val step: InstallStep = InstallStep.Offered,
    val isOffering: Boolean = false,
)
