package ephyra.shared

/** How much memory or storage something takes */
@JvmInline
value class ByteSize(val inWholeBytes: Long) {
    val inWholeMebibytes: Long get() = inWholeBytes / MEBIBYTE

    companion object {
        private const val MEBIBYTE = 1024L * 1024

        val Int.mebibytes get() = ByteSize(this * MEBIBYTE)
    }
}
