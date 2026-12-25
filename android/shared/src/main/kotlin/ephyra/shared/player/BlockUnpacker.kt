package ephyra.shared.player

import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** The biggest block that is unpacked, in bytes. Provisional */
internal const val LARGEST_BLOCK = 1024 * 1024

/** What most blocks need, in bytes */
private const val USUAL_BLOCK = 32 * 1024

/** The bits that are set in a block with several pieces. Subtitles come one by one */
private const val PIECES = 0b110

private const val END = -1

/** Unpacks blocks of an MKV that are compressed with zlib, one after the other in the same memory */
internal class BlockUnpacker {
    private val zlib = Inflater()
    private var block = ByteArray(USUAL_BLOCK)
    private var size = 0
    private var place = 0

    /** Makes a block ready to [read], and says how big it is now. Null when it is broken, or too big */
    fun unpack(packed: ByteArray, packedSize: Int): Int? {
        val start = headerLength(packed)
        if (packedSize <= start || packed[start - 1].toInt() and PIECES != 0) return null

        packed.copyInto(block, endIndex = start)
        zlib.reset()
        zlib.setInput(packed, start, packedSize - start)
        size = try {
            inflate(start) ?: return null
        } catch (_: DataFormatException) {
            return null
        }
        place = 0
        return size
    }

    /** Copies what comes next into [target], as much as there is and at most [length] bytes */
    fun read(target: ByteArray, offset: Int, length: Int): Int {
        val count = minOf(length, size - place)
        if (count == 0) return END

        block.copyInto(target, offset, place, place + count)
        place += count
        return count
    }

    /** Fills the block from [start] on, and says where it ends */
    private fun inflate(start: Int): Int? {
        var end = start
        while (!zlib.finished()) {
            if (end == LARGEST_BLOCK) return null
            if (end == block.size) block = block.copyOf(minOf(2 * end, LARGEST_BLOCK))

            val more = zlib.inflate(block, end, block.size - end)
            if (more == 0 && !zlib.finished()) return null // It was cut off
            end += more
        }
        return end
    }
}

/** Before its content, a block has the number of its track, two bytes for its time and one with bits. None of that is compressed */
private fun headerLength(block: ByteArray) = numberLength(block[0]) + 3

/** A number in an MKV begins with as many zeros as bytes follow the first one */
internal fun numberLength(first: Byte) = (first.countLeadingZeroBits() + 1).coerceAtMost(Long.SIZE_BYTES)

/** The number at the start of a [block]. Its first 1 only ends the zeros */
internal fun trackNumber(block: ByteArray): Int {
    val length = numberLength(block[0])
    val first = block[0].toInt() and (0xFF shr length)
    return (1 until length).fold(first) { number, at -> (number shl 8) or (block[at].toInt() and 0xFF) }
}
