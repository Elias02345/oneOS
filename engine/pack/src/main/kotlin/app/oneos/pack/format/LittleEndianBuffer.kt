package app.oneos.pack.format

import java.io.ByteArrayOutputStream

/** Wachsender Puffer für die Little-Endian-Strukturen des Android-Ressourcenformats. */
internal class LittleEndianBuffer {
    private val out = ByteArrayOutputStream()

    val size: Int get() = out.size()

    fun u8(value: Int) = apply { out.write(value and 0xFF) }

    fun u16(value: Int) = u8(value).u8(value ushr 8)

    fun u32(value: Int) = u16(value).u16(value ushr 16)

    fun bytes(value: ByteArray) = apply { out.write(value, 0, value.size) }

    fun zeros(count: Int) = apply { repeat(count) { out.write(0) } }

    fun padTo(alignment: Int) = apply { while (size % alignment != 0) out.write(0) }

    fun toByteArray(): ByteArray = out.toByteArray()
}

/** Chunk-Typen aus `ResourceTypes.h`. */
internal object ChunkType {
    const val STRING_POOL = 0x0001
    const val TABLE = 0x0002
    const val XML = 0x0003
    const val XML_START_NAMESPACE = 0x0100
    const val XML_END_NAMESPACE = 0x0101
    const val XML_START_ELEMENT = 0x0102
    const val XML_END_ELEMENT = 0x0103
    const val XML_RESOURCE_MAP = 0x0180
    const val TABLE_PACKAGE = 0x0200
    const val TABLE_TYPE = 0x0201
    const val TABLE_TYPE_SPEC = 0x0202
}

internal object ValueType {
    const val REFERENCE = 0x01
    const val STRING = 0x03
    const val INT_DEC = 0x10
    const val INT_BOOLEAN = 0x12
}

internal const val NO_INDEX = -1
