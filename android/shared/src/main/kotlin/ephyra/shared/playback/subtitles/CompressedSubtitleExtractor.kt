package ephyra.shared.playback.subtitles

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
private const val ID_TRACK_ENTRY = 0xAE
private const val ID_COMPRESSION = 0x5034
private const val ID_COMPRESSION_ALGORITHM = 0x4254
private const val ID_BLOCK = 0xA1
private const val ID_SIMPLE_BLOCK = 0xA3

private const val ALGORITHM_ZLIB = 0L

/**
 * Reads an MKV, also one with subtitles that are compressed with zlib, which Media3 1.11 refuses. It unpacks them and hands them on
 * as if they had never been compressed. A subclass, since Media3 has no other way to change what its reader gets.
 *
 * The first Media3 that reads such files itself makes this unnecessary
 */
@OptIn(UnstableApi::class)
internal class CompressedSubtitleExtractor(
    parsers: AssSubtitleParserFactory,
    libass: AssHandler,
    private val decompressor: BlockDecompressor,
) : AssMatroskaExtractor(parsers, libass, 0) {
    private val compressedTracks = mutableSetOf<Int>()
    private var isCompressed = false

    /** After a lost connection, ExoPlayer goes on in the middle of the block it was in. There is no track number to read there */
    private var isInBlock = false

    private val trackNumberBuffer = ByteArray(Long.SIZE_BYTES)
    private var compressedBlock = ByteArray(0)
    private val decompressedInput = DefaultExtractorInput(DataReader(decompressor::read), 0, C.LENGTH_UNSET.toLong())

    override fun seek(position: Long, timeUs: Long) {
        isInBlock = false
        super.seek(position, timeUs)
    }

    /** One that does not say how it is compressed, is so with zlib */
    override fun startMasterElement(id: Int, contentPosition: Long, contentSize: Long) {
        if (id == ID_TRACK_ENTRY) isCompressed = false
        if (id == ID_COMPRESSION) isCompressed = true
        super.startMasterElement(id, contentPosition, contentSize)
    }

    override fun integerElement(id: Int, value: Long) {
        if (id != ID_COMPRESSION_ALGORITHM) return super.integerElement(id, value)

        isCompressed = value == ALGORITHM_ZLIB
        if (!isCompressed) super.integerElement(id, value)
    }

    override fun endMasterElement(id: Int) {
        if (id == ID_TRACK_ENTRY && isCompressed) {
            val track = getCurrentTrack(id)
            if (track.type != C.TRACK_TYPE_TEXT) throw ParserException.createForUnsupportedContainerFeature("zlib in track ${track.number}")
            compressedTracks += track.number
        }
        super.endMasterElement(id)
    }

    override fun binaryElement(id: Int, contentSize: Int, input: ExtractorInput) {
        val isBlock = id == ID_BLOCK || id == ID_SIMPLE_BLOCK
        if (!isBlock || compressedTracks.isEmpty()) return super.binaryElement(id, contentSize, input)

        if (isInBlock || peekTrackNumber(input) !in compressedTracks) {
            isInBlock = true
            super.binaryElement(id, contentSize, input)
            isInBlock = false
            return
        }
        val size = decompress(input, contentSize) ?: return Log.warn("subtitles", "skipped a block of $contentSize bytes")
        super.binaryElement(id, size, decompressedInput)
    }

    /** How big the next block is once it is decompressed. Null when it cannot be */
    private fun decompress(input: ExtractorInput, size: Int): Int? {
        if (size > MAX_BLOCK_SIZE) {
            input.skipFully(size)
            return null
        }
        if (size > compressedBlock.size) compressedBlock = ByteArray(size)
        input.readFully(compressedBlock, 0, size)
        return decompressor.decompress(compressedBlock, size)
    }

    /** Which track the next block is of. It stays unread */
    private fun peekTrackNumber(input: ExtractorInput): Int {
        input.peekFully(trackNumberBuffer, 0, 1)
        val length = numberLength(trackNumberBuffer[0])
        input.peekFully(trackNumberBuffer, 1, length - 1)
        input.resetPeekPosition()
        return trackNumber(trackNumberBuffer)
    }
}
