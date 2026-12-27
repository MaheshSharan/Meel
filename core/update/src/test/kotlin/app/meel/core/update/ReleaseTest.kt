package app.meel.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseTest {
    private val sha = "a".repeat(64)

    private fun answer(
        url: String = "https://example.test/meel.apk",
        digest: String = "\"sha256:$sha\"",
        name: String = "meel-v1.2.0.apk",
        size: Long = 10,
        body: String = "### Added\\n\\n- A thing\\n\\n**Full Changelog**: https://example.test",
    ) = """{"tag_name":"v1.2.0","body":"$body","extra":1,"assets":[
        {"name":"SHA256SUMS","size":1,"digest":null,"browser_download_url":"https://example.test/s"},
        {"name":"$name","size":$size,"digest":$digest,"browser_download_url":"$url"}]}"""

    @Test
    fun `reads the apk and drops the commit list`() {
        val expected = Release("1.2.0", "### Added\n\n- A thing", "https://example.test/meel.apk", 10, sha)
        assertEquals(expected, parseRelease(answer()))
    }

    @Test
    fun `offers nothing that cannot be checked`() {
        assertNull(parseRelease(answer(digest = "null")))
        assertNull(parseRelease(answer(digest = "\"md5:abc\"")))
        assertNull(parseRelease(answer(url = "http://example.test/meel.apk")))
        assertNull(parseRelease(answer(name = "meel.aab")))
        assertNull(parseRelease(answer(size = 0)))
        assertNull(parseRelease(answer(size = MAX_APK_BYTES + 1)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects an answer that is not a release`() {
        parseRelease("<html>")
    }

    @Test
    fun `offers only higher versions`() {
        assertEquals(true, isNewer("0.10.0", "0.9.9"))
        assertEquals(true, isNewer("1.0.0", "0.99.99"))
        assertEquals(false, isNewer("0.3.0", "0.3.0"))
        assertEquals(false, isNewer("0.2.9", "0.3.0"))
        assertEquals(false, isNewer("0.4.0-rc1", "0.3.0"))
        assertEquals(false, isNewer("99999999999.0.0", "0.3.0"))
    }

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
