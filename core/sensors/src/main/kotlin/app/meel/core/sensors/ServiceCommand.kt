package app.meel.core.sensors

/** What an intent asks of [RecordingService]. [RESTART] has none: Android brought the service back after a kill. */
internal enum class ServiceCommand(val action: String?) {
    START("app.meel.START"),
    /** Ends the countdown before a start now. */
    GO("app.meel.GO"),
    /** Calls off a start that is still counting down. */
    CANCEL("app.meel.CANCEL"),
    PAUSE("app.meel.PAUSE"),
    RESUME("app.meel.RESUME"),
    LAP("app.meel.LAP"),
    FINISH("app.meel.FINISH"),
    DISCARD("app.meel.DISCARD"),
    RESTART(null);

    companion object {
        fun of(action: String?) = entries.firstOrNull { it.action == action } ?: RESTART
    }
}

/** Where the service's latest run is. [NONE] also covers one that is over while the service still lives. */
internal enum class RunPhase { NONE, RECORDING, ENDING }

/** What the service does with a command. [BEGIN] brings up a new run first, then hands it the command. */
internal enum class ServiceStep { BEGIN, FORWARD, END, IGNORE }

internal fun stepFor(command: ServiceCommand, phase: RunPhase): ServiceStep = when (command) {
    // Saving or deleting also works with no run up, for one left over from before a kill.
    ServiceCommand.FINISH, ServiceCommand.DISCARD -> if (phase == RunPhase.ENDING) ServiceStep.IGNORE else ServiceStep.END
    // These only concern a countdown that is under way.
    ServiceCommand.GO, ServiceCommand.CANCEL -> if (phase == RunPhase.RECORDING) ServiceStep.FORWARD else ServiceStep.IGNORE
    else -> when (phase) {
        // After a kill any command can arrive first, so each one brings the recording up again.
        RunPhase.NONE -> ServiceStep.BEGIN
        RunPhase.RECORDING -> ServiceStep.FORWARD
        // Start means a new run, which waits for the save. The rest were meant for the run that is ending.
        RunPhase.ENDING -> if (command == ServiceCommand.START) ServiceStep.BEGIN else ServiceStep.IGNORE
    }
}
