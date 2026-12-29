package app.oneos.pack.format

/**
 * Baut die `resources.arsc` eines Pakets mit genau einer Konfiguration pro Typ.
 *
 * Alle Einträge verweisen auf Text: entweder den Text selbst oder den Pfad einer Datei im APK.
 */
internal class ResourceTable(private val packageName: String) {
    private class Type(val name: String, val density: Int, val entries: MutableList<Pair<String, String>>)

    private val types = ArrayList<Type>()

    /** Registriert eine Ressource und liefert ihre ID. */
    fun add(type: String, name: String, value: String, density: Int = DENSITY_DEFAULT): Int {
        require(NAME_PATTERN.matches(name)) { "Ungültiger Ressourcenname: $name" }
        var typeIndex = types.indexOfFirst { it.name == type }
        if (typeIndex < 0) {
            types += Type(type, density, ArrayList())
            typeIndex = types.lastIndex
        }
        val target = types[typeIndex]
        require(target.density == density) { "Typ $type hat bereits eine andere Dichte" }
        require(target.entries.none { it.first == name }) { "Ressource $type/$name ist doppelt" }
        require(target.entries.size < MAX_ENTRIES) { "Zu viele Ressourcen vom Typ $type" }
        target.entries += name to value
        return (PACKAGE_ID shl 24) or ((typeIndex + 1) shl 16) or target.entries.lastIndex
    }

    fun encode(): ByteArray {
        val values = StringPool()
        val typeNames = StringPool().apply { types.forEach { addUnshared(it.name) } }
        val keys = StringPool()

        val body = LittleEndianBuffer()
        types.forEachIndexed { index, type -> body.typeChunks(index + 1, type, values, keys) }

        val typeNameBytes = typeNames.encode()
        val keyBytes = keys.encode()
        val packageSize = PACKAGE_HEADER_SIZE + typeNameBytes.size + keyBytes.size + body.size
        val packageChunk = LittleEndianBuffer()
            .u16(ChunkType.TABLE_PACKAGE).u16(PACKAGE_HEADER_SIZE).u32(packageSize)
            .u32(PACKAGE_ID)
            .packageName()
            .u32(PACKAGE_HEADER_SIZE).u32(0)
            .u32(PACKAGE_HEADER_SIZE + typeNameBytes.size).u32(0)
            .u32(0)
            .bytes(typeNameBytes)
            .bytes(keyBytes)
            .bytes(body.toByteArray())

        val valueBytes = values.encode()
        return LittleEndianBuffer()
            .u16(ChunkType.TABLE).u16(TABLE_HEADER_SIZE).u32(TABLE_HEADER_SIZE + valueBytes.size + packageChunk.size)
            .u32(1)
            .bytes(valueBytes)
            .bytes(packageChunk.toByteArray())
            .toByteArray()
    }

    private fun LittleEndianBuffer.packageName() = apply {
        require(packageName.length < PACKAGE_NAME_CHARS) { "Paketname ist zu lang" }
        packageName.forEach { u16(it.code) }
        zeros(2 * (PACKAGE_NAME_CHARS - packageName.length))
    }

    private fun LittleEndianBuffer.typeChunks(id: Int, type: Type, values: StringPool, keys: StringPool) {
        val count = type.entries.size
        u16(ChunkType.TABLE_TYPE_SPEC).u16(16).u32(16 + 4 * count)
        u8(id).u8(0).u16(0).u32(count)
        zeros(4 * count)

        val headerSize = 20 + CONFIG_SIZE
        val entriesStart = headerSize + 4 * count
        u16(ChunkType.TABLE_TYPE).u16(headerSize).u32(entriesStart + ENTRY_SIZE * count)
        u8(id).u8(0).u16(0).u32(count).u32(entriesStart)
        config(type.density)
        repeat(count) { u32(it * ENTRY_SIZE) }
        type.entries.forEach { (name, value) ->
            u16(8).u16(0).u32(keys.indexOf(name))
            typedValue(ValueType.STRING, values.indexOf(value))
        }
    }

    private fun LittleEndianBuffer.config(density: Int) {
        val sdkVersion = if (density == DENSITY_DEFAULT) 0 else SDK_WITH_DENSITY_QUALIFIER
        u32(CONFIG_SIZE).zeros(8).u16(0).u16(density).zeros(8).u16(sdkVersion).u16(0)
        zeros(CONFIG_SIZE - 28)
    }

    companion object {
        const val DENSITY_DEFAULT = 0
        const val DENSITY_NONE = 0xFFFF
        private const val PACKAGE_ID = 0x7F
        private const val TABLE_HEADER_SIZE = 12
        private const val PACKAGE_NAME_CHARS = 128
        private const val PACKAGE_HEADER_SIZE = 288
        private const val CONFIG_SIZE = 64
        private const val ENTRY_SIZE = 16
        private const val MAX_ENTRIES = 0xFFFF
        private const val SDK_WITH_DENSITY_QUALIFIER = 4
        private val NAME_PATTERN = Regex("[a-z][a-z0-9_]*")
    }
}
