package app.meel.feature.account

import app.meel.core.model.Units
import org.junit.Assert.assertEquals
import org.junit.Test

class WeightEntryTest {
    @Test
    fun `a weight out of range or not a number is rejected, not cut short`() {
        for (text in listOf("450", "4", "7o", "1.2.3", "NaN")) assertEquals(WeightEntry.Rejected, weightEntry(text, Units.METRIC))
        assertEquals(WeightEntry.Accepted(72.5f), weightEntry("72,5", Units.METRIC))
        assertEquals(WeightEntry.Accepted(null), weightEntry("", Units.METRIC))
    }

    @Test
    fun `pounds are read as pounds`() {
        assertEquals(68.04f, (weightEntry("150", Units.IMPERIAL) as WeightEntry.Accepted).kg!!, 0.01f)
        assertEquals(WeightEntry.Rejected, weightEntry("900", Units.IMPERIAL))
    }
}
