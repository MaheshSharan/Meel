package app.meel.core.data

import java.io.FilterInputStream
import java.io.InputStream

/** How much of a step is done, from 0 to 1. */
internal typealias OnShare = (Float) -> Unit

/** Tells how much of [total] bytes has been read. Says nothing when the total is not known. */
internal class CountedStream(input: InputStream, private val total: Long, private val onShare: OnShare) : FilterInputStream(input) {
    private var count = 0L

    override fun read(): Int = super.read().also { if (it >= 0) add(1) }

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int = super.read(bytes, offset, length).also { if (it > 0) add(it) }

    private fun add(bytes: Int) {
        count += bytes
        if (total > 0) onShare((count.toFloat() / total).coerceAtMost(1f))
    }
}
