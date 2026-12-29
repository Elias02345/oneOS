package app.oneos.pack

import app.oneos.pack.format.ApkArchive
import app.oneos.pack.format.BinaryXml
import app.oneos.pack.format.ResourceTable
import java.io.File

/** Baut aus einer [PackSpec] ein unsigniertes APK. */
class PackBuilder {
    /** [onIcon] meldet, wie viele Icons bereits geschrieben sind. */
    fun build(spec: PackSpec, output: File, onIcon: (Int) -> Unit = {}) {
        val names = DrawableNames.assign(spec.icons.map { it.key })
        val table = ResourceTable(spec.packageName)

        val iconId = table.add("drawable", PACK_ICON, drawablePath(PACK_ICON), ResourceTable.DENSITY_NONE)
        spec.icons.forEach { icon ->
            val name = names.getValue(icon.key)
            table.add("drawable", name, drawablePath(name), ResourceTable.DENSITY_NONE)
        }
        table.add("xml", APP_FILTER, xmlPath(APP_FILTER))
        table.add("xml", DRAWABLE_LIST, xmlPath(DRAWABLE_LIST))
        val labelId = table.add("string", "app_name", spec.label)

        val appFilter = PackIndex.appFilter(spec.icons, names)
        val drawables = PackIndex.drawables(spec.label, spec.icons, names)

        ApkArchive(output.outputStream().buffered()).use { apk ->
            apk.compressed("AndroidManifest.xml", BinaryXml.encode(PackManifest.create(spec, labelId, iconId)))
            apk.stored("resources.arsc", table.encode())
            apk.compressed(xmlPath(APP_FILTER), BinaryXml.encode(appFilter))
            apk.compressed(xmlPath(DRAWABLE_LIST), BinaryXml.encode(drawables))
            apk.compressed("assets/$APP_FILTER.xml", PackIndex.toPlainText(appFilter).toByteArray())
            apk.compressed("assets/$DRAWABLE_LIST.xml", PackIndex.toPlainText(drawables).toByteArray())
            apk.stored(drawablePath(PACK_ICON), spec.packIcon)
            spec.icons.forEachIndexed { index, icon ->
                apk.stored(drawablePath(names.getValue(icon.key)), icon.png())
                onIcon(index + 1)
            }
        }
    }

    private fun drawablePath(name: String) = "res/drawable-nodpi-v4/$name.png"

    private fun xmlPath(name: String) = "res/xml/$name.xml"

    private companion object {
        const val PACK_ICON = "pack_icon"
        const val APP_FILTER = "appfilter"
        const val DRAWABLE_LIST = "drawable"
    }
}
