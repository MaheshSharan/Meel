package app.meel.core.data

import java.io.EOFException
import java.io.InputStream

/**
 * Garmin's FIT files, decoded from the published format: only what a run or walk needs, which is positions, heights,
 * timer stops and the sport.
 */
internal object Fit {
    /** FIT counts seconds from the last day of 1989. */
    private const val EPOCH_SECONDS = 631_065_600L

    /** Smaller times count from when the device was switched on. */
    private const val LEAST_TIME = 0x10000000L
    private const val DEGREES_PER_UNIT = 180.0 / 2_147_483_648.0

    private const val FILE_ID = 0
    private const val SPORT = 12
    private const val SESSION = 18
    private const val RECORD = 20
    private const val EVENT = 21

    private const val TIMESTAMP = 253
    private const val ACTIVITY_FILE = 4L
    private const val TIMER = 0L
    private const val START = 0L

    /** Whether these first bytes of a file are a FIT header. */
    fun isFit(head: ByteArray) = head.size >= 12 && head.decodeToString(8, 12) == ".FIT"

    fun read(input: InputStream): FileActivity {
        val track = Collected()
        val source = Source(input)
        // Several files may follow one another in one.
        var first = source.next()
        require(first >= 0) { "Empty file" }
        while (first >= 0) {
            file(source, first, track)
            first = source.next()
        }
        return Gpx.activity(track.stamps, null, track.sport())
    }

    private fun file(source: Source, headerSize: Int, track: Collected) {
        require(headerSize == 12 || headerSize == 14) { "Not a FIT file" }
        val header = source.bytes(headerSize - 1)
        require(header.decodeToString(7, 11) == ".FIT") { "Not a FIT file" }
        val end = source.count + header.number(3, 4, isBig = false)
        val definitions = arrayOfNulls<Definition>(16)
        var time = 0L
        while (source.count < end) {
            val record = source.byte()
            val isCompressed = record and 0x80 != 0
            if (!isCompressed && record and 0x40 != 0) {
                definitions[record and 0x0F] = definition(source, hasDeveloperFields = record and 0x20 != 0)
                continue
            }
            val definition = requireNotNull(definitions[if (isCompressed) record shr 5 and 0x03 else record and 0x0F]) { "Data before its definition" }
            val values = definition.read(source)
            values[TIMESTAMP]?.let { time = it }
            if (isCompressed) {
                // Five bits of the time, counted on from the last one and rolling over every 32 seconds.
                val offset = (record and 0x1F).toLong()
                time += (offset - time) and 0x1F
            }
            track.take(definition.message, values, time)
        }
        require(source.count == end) { "Damaged file" }
        val crc = source.crc
        val stored = source.byte() or (source.byte() shl 8)
        require(stored == crc) { "Damaged file" }
        source.crc = 0
    }

    private fun definition(source: Source, hasDeveloperFields: Boolean): Definition {
        source.byte()
        val isBig = source.byte() == 1
        val message = source.bytes(2).number(0, 2, isBig).toInt()
        val fields = List(source.byte()) {
            val (number, size) = source.byte() to source.byte()
            source.byte()
            Field(number, size)
        }
        // Developer fields are only skipped over.
        var extra = 0
        if (hasDeveloperFields) {
            repeat(source.byte()) {
                source.byte()
                extra += source.byte()
                source.byte()
            }
        }
        return Definition(message, isBig, fields, extra)
    }

    private fun ByteArray.number(from: Int, size: Int, isBig: Boolean): Long =
        (0 until size).fold(0L) { sum, i -> sum or ((this[from + i].toLong() and 0xFF) shl 8 * if (isBig) size - 1 - i else i) }

    private class Field(val number: Int, val size: Int)

    private class Definition(val message: Int, val isBig: Boolean, val fields: List<Field>, val extra: Int) {
        /** The fields that are single numbers, as unsigned values by field number. A field without a value is left out. */
        fun read(source: Source): Map<Int, Long> {
            val values = HashMap<Int, Long>()
            fields.forEach { field ->
                val bytes = source.bytes(field.size)
                if (field.size != 1 && field.size != 2 && field.size != 4) return@forEach
                val value = bytes.number(0, field.size, isBig)
                if (value != (1L shl 8 * field.size) - 1) values[field.number] = value
            }
            source.bytes(extra)
            return values
        }
    }

    /** What the messages of a file add up to. */
    private class Collected {
        val stamps = mutableListOf<Gpx.Stamp>()
        private val sessions = mutableListOf<Sport>()
        private var named: Sport? = null
        private var part = 0
        private var isStopped = false

        /** A file of several sports is taken only when every one of them is a run or walk. */
        fun sport(): Sport? = sessions.firstOrNull { it == Sport.FOREIGN } ?: sessions.firstOrNull() ?: named

        fun take(message: Int, values: Map<Int, Long>, time: Long) {
            when (message) {
                // A course or a workout also has positions, but nobody moved them.
                FILE_ID -> values[0]?.let { require(it == ACTIVITY_FILE) { "Not an activity" } }
                SPORT -> values[0]?.let { named = sportOf(it) }
                SESSION -> values[5]?.let { sessions += sportOf(it) }
                EVENT -> if (values[0] == TIMER) {
                    val starts = values[1] == START
                    // What follows a stop or a new start is not joined to what came before.
                    if (starts == isStopped) part++
                    isStopped = !starts
                }
                RECORD -> record(values, time)
            }
        }

        private fun record(values: Map<Int, Long>, time: Long) {
            if (isStopped || time < LEAST_TIME) return
            // Positions are signed, and their one unused value is the largest.
            val latitude = values[0]?.takeIf { it != 0x7FFFFFFFL }?.toInt() ?: return
            val longitude = values[1]?.takeIf { it != 0x7FFFFFFFL }?.toInt() ?: return
            val north = latitude * DEGREES_PER_UNIT
            require(north in -90.0..90.0) { "Bad position" }
            require(stamps.size < Gpx.MAX_POINTS) { "File too large" }
            // The wider height field wins where both are given.
            val altitude = (values[78] ?: values[2])?.let { it / 5f - 500f }
            stamps += Gpx.Stamp((time + EPOCH_SECONDS) * 1_000, north, longitude * DEGREES_PER_UNIT, altitude, part)
        }

        private fun sportOf(number: Long) = when (number.toInt()) {
            0 -> Sport.UNNAMED
            1 -> Sport.RUN
            11, 17 -> Sport.WALK
            else -> Sport.FOREIGN
        }
    }

    /** Reads bytes while counting them and keeping the checksum that closes a file. */
    private class Source(input: InputStream) {
        private val input = input.buffered()
        var count = 0L
            private set
        var crc = 0

        /** The first byte of another file, or -1 at the end. */
        fun next(): Int = input.read().also { if (it >= 0) add(it) }

        fun byte(): Int = next().also { if (it < 0) throw EOFException("File cut off") }

        fun bytes(size: Int) = ByteArray(size) { byte().toByte() }

        private fun add(byte: Int) {
            count++
            crc = fitCrc(crc, byte)
        }
    }
}

private val CRC_TABLE = intArrayOf(
    0x0000, 0xCC01, 0xD801, 0x1400, 0xF001, 0x3C00, 0x2800, 0xE401, 0xA001, 0x6C00, 0x7800, 0xB401, 0x5000, 0x9C01, 0x8801, 0x4400,
)

/** The checksum of the FIT format, four bits at a time. */
internal fun fitCrc(before: Int, byte: Int): Int {
    var crc = before
    for (nibble in intArrayOf(byte and 0x0F, byte shr 4 and 0x0F)) {
        crc = (crc shr 4) xor CRC_TABLE[crc and 0x0F] xor CRC_TABLE[nibble]
    }
    return crc
}
