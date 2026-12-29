package app.oneos.pack

import app.oneos.model.LauncherKey
import app.oneos.pack.format.XmlAttribute
import app.oneos.pack.format.XmlElement
import app.oneos.pack.format.XmlValue

/** Erzeugt `appfilter.xml` und `drawable.xml` als kompilierte Ressource und als Klartext-Asset. */
internal object PackIndex {
    fun appFilter(icons: List<PackIcon>, names: Map<LauncherKey, String>) = XmlElement(
        name = "resources",
        children = icons.map { icon ->
            item(
                "component" to "ComponentInfo{${icon.key.id}}",
                "drawable" to names.getValue(icon.key),
            )
        },
    )

    fun drawables(title: String, icons: List<PackIcon>, names: Map<LauncherKey, String>) = XmlElement(
        name = "resources",
        children = listOf(XmlElement("category", listOf(text("title", title)))) +
            icons.map { item("drawable" to names.getValue(it.key), "name" to it.appName) },
    )

    /** Nur für Bäume aus Text-Attributen gedacht. */
    fun toPlainText(root: XmlElement): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        appendElement(root, indent = "")
    }

    private fun StringBuilder.appendElement(element: XmlElement, indent: String) {
        append(indent).append('<').append(element.name)
        element.attributes.forEach { attribute ->
            val value = (attribute.value as XmlValue.Text).value
            append(' ').append(attribute.name).append("=\"").append(escape(value)).append('"')
        }
        if (element.children.isEmpty()) {
            append("/>\n")
            return
        }
        append(">\n")
        element.children.forEach { appendElement(it, "$indent    ") }
        append(indent).append("</").append(element.name).append(">\n")
    }

    private fun escape(value: String): String = buildString {
        value.forEach { char ->
            when {
                char == '&' -> append("&amp;")
                char == '<' -> append("&lt;")
                char == '>' -> append("&gt;")
                char == '"' -> append("&quot;")
                char < ' ' -> append(' ')
                else -> append(char)
            }
        }
    }

    private fun item(vararg attributes: Pair<String, String>) =
        XmlElement("item", attributes.map { (name, value) -> text(name, value) })

    private fun text(name: String, value: String) = XmlAttribute(name, XmlValue.Text(value))
}
