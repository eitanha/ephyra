package ephyra.shared.playback.subtitles

import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** The biggest block that is unpacked, in bytes. Provisional */
internal const val MAX_BLOCK_BYTES = 1024 * 1024

/** What most blocks need, in bytes */
private const val INITIAL_BLOCK_BYTES = 32 * 1024

/** The bits that are set in a block with several pieces. Subtitles come one by one */
private const val LACING_FLAGS = 0b110

private const val END_OF_INPUT = -1

/** Unpacks blocks of an MKV that are compressed with zlib, one after the other in the same memory */
internal class BlockDecompressor {
    private val inflater = Inflater()
    private var block = ByteArray(INITIAL_BLOCK_BYTES)
    private var size = 0
    private var position = 0

    /** Makes a block ready to [read], and says how big it is now. Null when it is broken, or too big */
    fun decompress(compressed: ByteArray, compressedSize: Int): Int? {
        val start = headerLength(compressed)
        if (compressedSize <= start || compressed[start - 1].toInt() and LACING_FLAGS != 0) return null

        compressed.copyInto(block, endIndex = start)
        inflater.reset()
        inflater.setInput(compressed, start, compressedSize - start)
        size = try {
            inflate(start) ?: return null
        } catch (_: DataFormatException) {
            return null
        }
        position = 0
        return size
    }

    /** Copies what comes next into [target], as much as there is and at most [length] bytes */
    fun read(target: ByteArray, offset: Int, length: Int): Int {
        val count = minOf(length, size - position)
        if (count == 0) return END_OF_INPUT

        block.copyInto(target, offset, position, position + count)
        position += count
        return count
    }

    /** Fills the block from [start] on, and says where it ends */
    private fun inflate(start: Int): Int? {
        var end = start
        while (!inflater.finished()) {
            if (end == MAX_BLOCK_BYTES) return null
            if (end == block.size) block = block.copyOf(minOf(2 * end, MAX_BLOCK_BYTES))

            val more = inflater.inflate(block, end, block.size - end)
            if (more == 0 && !inflater.finished()) return null // It was cut off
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
