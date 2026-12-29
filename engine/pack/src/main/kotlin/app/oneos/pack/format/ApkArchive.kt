package app.oneos.pack.format

import java.io.Closeable
import java.io.FilterOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Schreibt ein APK-Zip. Unkomprimierte Einträge beginnen auf einer 4-Byte-Grenze,
 * weil Android die Ressourcentabelle direkt aus der Datei einblendet.
 */
internal class ApkArchive(output: OutputStream) : Closeable {
    private class Counting(target: OutputStream) : FilterOutputStream(target) {
        var count = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }

    private val counter = Counting(output)
    private val zip = ZipOutputStream(counter)

    fun compressed(name: String, data: ByteArray) {
        zip.putNextEntry(ZipEntry(name).apply { time = FIXED_TIME })
        zip.write(data)
        zip.closeEntry()
    }

    fun stored(name: String, data: ByteArray) {
        zip.flush()
        val entry = ZipEntry(name).apply {
            time = FIXED_TIME
            method = ZipEntry.STORED
            size = data.size.toLong()
            compressedSize = data.size.toLong()
            crc = CRC32().apply { update(data) }.value
            extra = alignmentExtra(counter.count + LOCAL_HEADER_SIZE + name.toByteArray().size)
        }
        zip.putNextEntry(entry)
        zip.write(data)
        zip.closeEntry()
    }

    override fun close() = zip.close()

    private fun alignmentExtra(offsetBeforeExtra: Long): ByteArray {
        val unpadded = offsetBeforeExtra + EXTRA_HEADER_SIZE
        val padding = ((ALIGNMENT - unpadded % ALIGNMENT) % ALIGNMENT).toInt()
        return LittleEndianBuffer()
            .u16(ALIGNMENT_EXTRA_ID).u16(2 + padding)
            .u16(ALIGNMENT)
            .zeros(padding)
            .toByteArray()
    }

    private companion object {
        const val ALIGNMENT = 4
        const val ALIGNMENT_EXTRA_ID = 0xD935
        const val EXTRA_HEADER_SIZE = 6
        const val LOCAL_HEADER_SIZE = 30

        /** 1. Januar 2020, 12 Uhr UTC. Gleicher Inhalt ergibt damit die gleiche Datei. */
        const val FIXED_TIME = 1_577_880_000_000L
    }
}
