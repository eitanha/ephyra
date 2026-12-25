package ephyra.shared.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.ParserException
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.ExtractorInput
import ephyra.shared.core.Log
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.extractor.AssMatroskaExtractor
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory

// The parts of an MKV that this needs. Media3 has the same numbers, but keeps them to itself
private const val TRACK = 0xAE
private const val COMPRESSION = 0x5034
private const val COMPRESSION_KIND = 0x4254
private const val BLOCK = 0xA1
private const val SIMPLE_BLOCK = 0xA3

private const val ZLIB = 0L

/**
 * Reads an MKV, also one with subtitles that are compressed with zlib, which Media3 1.11 refuses. It unpacks them and hands them on
 * as if they had never been compressed. A subclass, since Media3 has no other way to change what its reader gets.
 *
 * The first Media3 that reads such files itself makes this unnecessary
 */
@OptIn(UnstableApi::class)
internal class CompressedSubtitles(
    parsers: AssSubtitleParserFactory,
    libass: AssHandler,
    private val unpacker: BlockUnpacker,
) : AssMatroskaExtractor(parsers, libass, 0) {
    private val compressed = mutableSetOf<Int>()
    private var isCompressed = false

    /** After a lost connection, ExoPlayer goes on in the middle of the block it was in. There is no track number to read there */
    private var isInBlock = false

    private val number = ByteArray(Long.SIZE_BYTES)
    private var packed = ByteArray(0)
    private val unpacked = DefaultExtractorInput(DataReader(unpacker::read), 0, C.LENGTH_UNSET.toLong())

    override fun seek(position: Long, timeUs: Long) {
        isInBlock = false
        super.seek(position, timeUs)
    }

    /** One that does not say how it is compressed, is so with zlib */
    override fun startMasterElement(id: Int, contentPosition: Long, contentSize: Long) {
        if (id == TRACK) isCompressed = false
        if (id == COMPRESSION) isCompressed = true
        super.startMasterElement(id, contentPosition, contentSize)
    }

    override fun integerElement(id: Int, value: Long) {
        if (id != COMPRESSION_KIND) return super.integerElement(id, value)

        isCompressed = value == ZLIB
        if (!isCompressed) super.integerElement(id, value)
    }

    override fun endMasterElement(id: Int) {
        if (id == TRACK && isCompressed) {
            val track = getCurrentTrack(id)
            if (track.type != C.TRACK_TYPE_TEXT) throw ParserException.createForUnsupportedContainerFeature("zlib in track ${track.number}")
            compressed += track.number
        }
        super.endMasterElement(id)
    }

    override fun binaryElement(id: Int, contentSize: Int, input: ExtractorInput) {
        val isBlock = id == BLOCK || id == SIMPLE_BLOCK
        if (!isBlock || compressed.isEmpty()) return super.binaryElement(id, contentSize, input)

        if (isInBlock || trackOf(input) !in compressed) {
            isInBlock = true
            super.binaryElement(id, contentSize, input)
            isInBlock = false
            return
        }
        val size = unpack(input, contentSize) ?: return Log.warn("subtitles", "skipped a block of $contentSize bytes")
        super.binaryElement(id, size, unpacked)
    }

    /** How big the next block is once it is [unpacked]. Null when it cannot be */
    private fun unpack(input: ExtractorInput, size: Int): Int? {
        if (size > LARGEST_BLOCK) {
            input.skipFully(size)
            return null
        }
        if (size > packed.size) packed = ByteArray(size)
        input.readFully(packed, 0, size)
        return unpacker.unpack(packed, size)
    }

    /** Which track the next block is of. It stays unread */
    private fun trackOf(input: ExtractorInput): Int {
        input.peekFully(number, 0, 1)
        val length = numberLength(number[0])
        input.peekFully(number, 1, length - 1)
        input.resetPeekPosition()
        return trackNumber(number)
    }
}
