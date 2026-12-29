package app.oneos.pack.format

/** Wert eines XML-Attributs im kompilierten Format. */
internal sealed interface XmlValue {
    data class Text(val value: String) : XmlValue
    data class Number(val value: Int) : XmlValue
    data class Flag(val value: Boolean) : XmlValue
    data class Reference(val resourceId: Int) : XmlValue
}

/** Attribut ohne [resourceId] steht ohne Namensraum, eines mit ID gehört zum Android-Namensraum. */
internal data class XmlAttribute(val name: String, val value: XmlValue, val resourceId: Int? = null)

internal data class XmlElement(
    val name: String,
    val attributes: List<XmlAttribute> = emptyList(),
    val children: List<XmlElement> = emptyList(),
)

/** Kompiliert einen Elementbaum in das binäre XML, das `Resources.getXml` und der Paketmanager lesen. */
internal object BinaryXml {
    private const val ANDROID_URI = "http://schemas.android.com/apk/res/android"
    private const val ANDROID_PREFIX = "android"
    private const val NODE_HEADER_SIZE = 16
    private const val ATTRIBUTE_SIZE = 20

    fun encode(root: XmlElement): ByteArray {
        val pool = StringPool()
        // Die ersten Pool-Einträge müssen zur Ressourcen-Map passen, darum kommen sie zuerst und ungeteilt.
        val attributeIds = root.androidAttributes().distinctBy { it.second }.sortedBy { it.second }
        val attributeNames = attributeIds.associate { (name, id) -> id to pool.addUnshared(name) }

        val body = LittleEndianBuffer()
        val usesNamespace = attributeIds.isNotEmpty()
        if (usesNamespace) body.namespace(ChunkType.XML_START_NAMESPACE, pool)
        body.element(root, pool, attributeNames)
        if (usesNamespace) body.namespace(ChunkType.XML_END_NAMESPACE, pool)

        val poolBytes = pool.encode()
        val map = LittleEndianBuffer()
        if (usesNamespace) {
            map.u16(ChunkType.XML_RESOURCE_MAP).u16(8).u32(8 + 4 * attributeIds.size)
            attributeIds.forEach { map.u32(it.second) }
        }
        return LittleEndianBuffer()
            .u16(ChunkType.XML).u16(8).u32(8 + poolBytes.size + map.size + body.size)
            .bytes(poolBytes)
            .bytes(map.toByteArray())
            .bytes(body.toByteArray())
            .toByteArray()
    }

    private fun XmlElement.androidAttributes(): List<Pair<String, Int>> =
        attributes.mapNotNull { attribute -> attribute.resourceId?.let { attribute.name to it } } +
            children.flatMap { it.androidAttributes() }

    private fun LittleEndianBuffer.nodeHeader(type: Int, size: Int) =
        u16(type).u16(NODE_HEADER_SIZE).u32(size).u32(1).u32(NO_INDEX)

    private fun LittleEndianBuffer.namespace(type: Int, pool: StringPool) =
        nodeHeader(type, NODE_HEADER_SIZE + 8).u32(pool.indexOf(ANDROID_PREFIX)).u32(pool.indexOf(ANDROID_URI))

    private fun LittleEndianBuffer.element(element: XmlElement, pool: StringPool, attributeNames: Map<Int, Int>) {
        val name = pool.indexOf(element.name)
        // Der Paketmanager sucht Attribute binär nach ihrer ID, Attribute ohne ID stehen am Ende.
        val attributes = element.attributes.sortedBy { it.resourceId ?: Int.MAX_VALUE }
        nodeHeader(ChunkType.XML_START_ELEMENT, NODE_HEADER_SIZE + 20 + ATTRIBUTE_SIZE * attributes.size)
        u32(NO_INDEX).u32(name)
        u16(20).u16(ATTRIBUTE_SIZE).u16(attributes.size)
        u16(0).u16(0).u16(0)
        attributes.forEach { attribute(it, pool, attributeNames) }
        element.children.forEach { element(it, pool, attributeNames) }
        nodeHeader(ChunkType.XML_END_ELEMENT, NODE_HEADER_SIZE + 8).u32(NO_INDEX).u32(name)
    }

    private fun LittleEndianBuffer.attribute(attribute: XmlAttribute, pool: StringPool, attributeNames: Map<Int, Int>) {
        val id = attribute.resourceId
        u32(if (id != null) pool.indexOf(ANDROID_URI) else NO_INDEX)
        u32(if (id != null) attributeNames.getValue(id) else pool.indexOf(attribute.name))
        when (val value = attribute.value) {
            is XmlValue.Text -> pool.indexOf(value.value).let { u32(it).typedValue(ValueType.STRING, it) }
            is XmlValue.Number -> u32(NO_INDEX).typedValue(ValueType.INT_DEC, value.value)
            is XmlValue.Flag -> u32(NO_INDEX).typedValue(ValueType.INT_BOOLEAN, if (value.value) -1 else 0)
            is XmlValue.Reference -> u32(NO_INDEX).typedValue(ValueType.REFERENCE, value.resourceId)
        }
    }
}

internal fun LittleEndianBuffer.typedValue(type: Int, data: Int) = u16(8).u8(0).u8(type).u32(data)
