package app.oneos.pack.format

/** Baut einen UTF-8-String-Pool und vergibt dabei feste Indizes. */
internal class StringPool {
    private val strings = ArrayList<String>()
    private val indices = HashMap<String, Int>()

    /** Legt einen Eintrag an, ohne ihn mit gleichlautenden Einträgen zu teilen. */
    fun addUnshared(value: String): Int {
        strings += value
        return strings.lastIndex
    }

    fun indexOf(value: String): Int = indices.getOrPut(value) { addUnshared(value) }

    fun encode(): ByteArray {
        val data = LittleEndianBuffer()
        val offsets = IntArray(strings.size)
        strings.forEachIndexed { index, value ->
            offsets[index] = data.size
            val utf8 = value.toByteArray(Charsets.UTF_8)
            data.length(value.length).length(utf8.size).bytes(utf8).u8(0)
        }
        data.padTo(4)

        val stringsStart = HEADER_SIZE + 4 * strings.size
        val out = LittleEndianBuffer()
            .u16(ChunkType.STRING_POOL).u16(HEADER_SIZE).u32(stringsStart + data.size)
            .u32(strings.size)
            .u32(0)
            .u32(FLAG_UTF8)
            .u32(stringsStart)
            .u32(0)
        offsets.forEach(out::u32)
        return out.bytes(data.toByteArray()).toByteArray()
    }

    private fun LittleEndianBuffer.length(value: Int): LittleEndianBuffer {
        require(value <= MAX_LENGTH) { "Text ist zu lang für den String-Pool: $value" }
        if (value > 0x7F) u8((value ushr 8) or 0x80)
        return u8(value)
    }

    private companion object {
        const val HEADER_SIZE = 28
        const val FLAG_UTF8 = 1 shl 8
        const val MAX_LENGTH = 0x7FFF
    }
}
