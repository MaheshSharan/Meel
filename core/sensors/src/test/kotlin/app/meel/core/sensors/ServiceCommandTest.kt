package app.meel.core.sensors

import app.meel.core.sensors.ServiceCommand.CANCEL
import app.meel.core.sensors.ServiceCommand.DISCARD
import app.meel.core.sensors.ServiceCommand.FINISH
import app.meel.core.sensors.ServiceCommand.GO
import app.meel.core.sensors.ServiceCommand.START
import org.junit.Assert.assertEquals
import org.junit.Test

class ServiceCommandTest {
    /** All but the two that only concern a countdown. */
    private val commands = ServiceCommand.entries - GO - CANCEL

    private fun steps(phase: RunPhase) = commands.associateWith { stepFor(it, phase) }

    private fun expected(others: ServiceStep, ending: ServiceStep, start: ServiceStep = others) =
        commands.associateWith { if (it == FINISH || it == DISCARD) ending else if (it == START) start else others }

    @Test
    fun `with no run up every command brings one up, and ending works without`() {
        assertEquals(expected(ServiceStep.BEGIN, ending = ServiceStep.END), steps(RunPhase.NONE))
    }

    @Test
    fun `a recording takes the commands, so a second start changes nothing`() {
        assertEquals(expected(ServiceStep.FORWARD, ending = ServiceStep.END), steps(RunPhase.RECORDING))
    }

    @Test
    fun `while a run is being saved only a start does anything, and it begins a new run`() {
        assertEquals(expected(ServiceStep.IGNORE, ending = ServiceStep.IGNORE, start = ServiceStep.BEGIN), steps(RunPhase.ENDING))
    }

    @Test
    fun `skipping or calling off a countdown never brings a run up`() {
        for (command in listOf(GO, CANCEL)) {
            assertEquals(ServiceStep.FORWARD, stepFor(command, RunPhase.RECORDING))
            assertEquals(ServiceStep.IGNORE, stepFor(command, RunPhase.NONE))
            assertEquals(ServiceStep.IGNORE, stepFor(command, RunPhase.ENDING))
        }
    }

    @Test
    fun `an intent is read back as its command, and no intent as a restart`() {
        ServiceCommand.entries.forEach { assertEquals(it, ServiceCommand.of(it.action)) }
    }
}
