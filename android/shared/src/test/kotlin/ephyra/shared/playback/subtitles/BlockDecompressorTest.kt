package ephyra.shared.playback.subtitles

import java.util.zip.Deflater
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BlockDecompressorTest {
    private val unpacker = BlockDecompressor()

    @Test
    fun `a block comes out as it was before it was compressed`() {
        for (size in listOf(1, 40, 32 * 1024 - 4, 300_000)) assertArrayEquals(HEADER + content(size), unpack(HEADER, content(size)))
    }

    @Test
    fun `a short block after a long one has nothing left of it`() {
        unpack(HEADER, content(300_000))

        assertArrayEquals(HEADER + content(5), unpack(HEADER, content(5)))
    }

    @Test
    fun `a track with a big number keeps it`() {
        val header = byteArrayOf(0x41, 0x2C) + HEADER.drop(1)

        assertEquals(300, trackNumber(header))
        assertArrayEquals(header + content(40), unpack(header, content(40)))
        assertEquals(3, trackNumber(HEADER))
    }

    @Test
    fun `one that is broken, cut off, in pieces or too big is left out, and the next one is not`() {
        val whole = HEADER + zlib(content(40))
        val broken = listOf(
            HEADER + content(40),
            whole.copyOf(whole.size - 8),
            HEADER,
            byteArrayOf(0),
            byteArrayOf(HEADER[0], 0, 0, 0b010) + zlib(content(40)),
            HEADER + zlib(content(MAX_BLOCK_BYTES + 1)),
        )

        for (block in broken) assertNull(unpacker.decompress(block, block.size))
        assertArrayEquals(HEADER + content(40), unpack(HEADER, content(40)))
    }

    /** In parts, as ExoPlayer reads it */
    private fun unpack(header: ByteArray, content: ByteArray): ByteArray {
        val packed = header + zlib(content)
        val block = ByteArray(unpacker.decompress(packed + content(9), packed.size)!!)
        val parts = generateSequence(0) { read -> unpacker.read(block, read, minOf(1000, block.size - read)).takeIf { it > 0 }?.plus(read) }

        assertEquals(block.size, parts.last())
        assertEquals(-1, unpacker.read(ByteArray(1), 0, 1))
        return block
    }

    private companion object {
        /** Track 3, a time of 258 and no bits */
        val HEADER = byteArrayOf(0x83.toByte(), 1, 2, 0)

        fun content(size: Int) = ByteArray(size) { (it * it % 251).toByte() }

        fun zlib(content: ByteArray): ByteArray {
            val deflater = Deflater().apply { setInput(content); finish() }
            val packed = ByteArray(content.size + 100)
            return packed.copyOf(deflater.deflate(packed))
        }
    }
}
