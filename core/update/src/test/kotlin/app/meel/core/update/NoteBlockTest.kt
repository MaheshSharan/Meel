package app.meel.core.update

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteBlockTest {
    @Test
    fun `turns notes into lines`() {
        val expected = listOf(
            NoteBlock("Added", NoteBlock.Kind.HEADING),
            NoteBlock("Maps by OpenFreeMap", NoteBlock.Kind.BULLET),
            NoteBlock("Plain", NoteBlock.Kind.TEXT),
        )
        assertEquals(expected, noteBlocks("### Added\n\n- **Maps** by [OpenFreeMap](https://x.test)\nPlain"))
    }
}
