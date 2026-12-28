package app.meel.core.data

import app.meel.core.model.ActivityType
import app.meel.core.model.ClimbSource
import app.meel.core.tracking.Geo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

/** The files are built here from the published format. */
class FitTest {
    private val body = ByteArrayOutputStream()

    private fun byte(vararg values: Int) = values.forEach { body.write(it) }

    private fun number(value: Long, size: Int, isBig: Boolean = false) =
        repeat(size) { byte((value shr 8 * if (isBig) size - 1 - it else it).toInt() and 0xFF) }

    /** [fields] are pairs of field number and size. */
    private fun define(local: Int, message: Int, vararg fields: Pair<Int, Int>, isBig: Boolean = false) {
        byte(0x40 or local, 0, if (isBig) 1 else 0)
        number(message.toLong(), 2, isBig)
        byte(fields.size)
        fields.forEach { byte(it.first, it.second, 0) }
    }

    private fun semicircles(degrees: Double) = (degrees * 2_147_483_648.0 / 180.0).toLong()

    private fun file(): ByteArray {
        val data = body.toByteArray()
        val whole = ByteArrayOutputStream()
        whole.write(byteArrayOf(14, 0x10, 0, 0))
        repeat(4) { whole.write(data.size shr 8 * it and 0xFF) }
        whole.write(".FIT".encodeToByteArray())
        whole.write(byteArrayOf(0, 0))
        whole.write(data)
        val crc = whole.toByteArray().fold(0) { crc, it -> fitCrc(crc, it.toInt() and 0xFF) }
        whole.write(crc and 0xFF)
        whole.write(crc shr 8)
        return whole.toByteArray()
    }

    /** A minute north at [mps], with a height of 900 m. Every other point has its time in the record header. */
    private fun activity(sport: Int, mps: Double = 3.0, isBig: Boolean = false): ByteArray {
        define(0, 0, 0 to 1)
        byte(0, 4)
        define(1, 20, 253 to 4, 0 to 4, 1 to 4, 2 to 2, isBig = isBig)
        define(2, 20, 0 to 4, 1 to 4, 2 to 2, isBig = isBig)
        for (second in 0..60) {
            val time = START + second
            val isShort = second % 2 == 1
            byte(if (isShort) 0x80 or (2 shl 5) or (time.toInt() and 0x1F) else 1)
            if (!isShort) number(time, 4, isBig)
            number(semicircles(12.9 + second * mps / Geo.METERS_PER_DEGREE), 4, isBig)
            number(semicircles(77.6), 4, isBig)
            number((900 + 500) * 5L, 2, isBig)
        }
        define(3, 18, 5 to 1)
        byte(3, sport)
        return file()
    }

    private fun read(bytes: ByteArray) = ActivityFile.read(bytes.inputStream()).single()

    @Test
    fun `reads a run, in either byte order`() {
        for (isBig in listOf(false, true)) {
            body.reset()
            val found = read(activity(sport = 1, isBig = isBig)) as FileActivity.Found
            assertEquals(ActivityType.RUN, found.activity.type)
            assertEquals((START + 631_065_600) * 1_000, found.activity.id)
            assertEquals(61, found.points.size)
            assertEquals(180.0, found.activity.distanceM, 1.0)
            assertEquals(60_000L, found.activity.movingMillis)
            assertEquals(900f, found.points.last().altitudeM!!, 0.1f)
            assertEquals(ClimbSource.FILE, found.activity.climbSource)
        }
    }

    @Test
    fun `refuses cycling and takes a walk`() {
        assertEquals(FileActivity.OtherSport, read(activity(sport = 2, mps = 6.0)))
        body.reset()
        assertEquals(ActivityType.WALK, (read(activity(sport = 11, mps = 1.3)) as FileActivity.Found).activity.type)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `refuses a damaged file`() {
        val bytes = activity(sport = 1)
        bytes[60] = (bytes[60] + 1).toByte()
        read(bytes)
    }

    @Test
    fun `the checksum is the common CRC-16`() {
        val crc = "123456789".fold(0) { crc, it -> fitCrc(crc, it.code) }
        assertEquals(0xBB3D, crc)
    }

    private companion object {
        const val START = 1_000_000_000L
    }
}
