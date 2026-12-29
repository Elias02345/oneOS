package app.oneos.pack

import app.oneos.pack.format.XmlAttribute
import app.oneos.pack.format.XmlElement
import app.oneos.pack.format.XmlValue

/** Erzeugt das Manifest mit den Intent-Filtern, an denen Launcher ein Icon-Pack erkennen. */
internal object PackManifest {
    const val MIN_SDK = 26
    private const val TARGET_SDK = 36

    /** Aktionen, nach denen Launcher und Theme Park per `queryIntentActivities` suchen. */
    private val themeActions = listOf(
        "org.adw.launcher.THEMES",
        "com.gau.go.launcherex.theme",
        "com.novalauncher.THEME",
        "ginlemon.smartlauncher.THEMES",
        "ch.deletescape.lawnchair.ICONPACK",
        "com.dlto.atom.launcher.THEME",
        "com.lge.launcher2.THEME",
        "com.sonymobile.home.ICON_PACK",
        "com.motorola.launcher.ACTION_ICON_PACK",
        "com.tsf.shell.themes",
        "home.solo.launcher.free.THEMES",
        "home.solo.launcher.free.ACTION_ICON",
        "com.gridappsinc.launcher.theme.apk_action",
        "com.vivid.launcher.theme",
        "com.zeroteam.zerolauncher.theme",
    )

    /** Kategorien, die Launcher zusammen mit `ACTION_MAIN` abfragen. */
    private val themeCategories = listOf(
        "com.teslacoilsw.launcher.THEME",
        "com.anddoes.launcher.THEME",
        "com.fede.launcher.THEME_ICONPACK",
    )

    fun create(spec: PackSpec, labelId: Int, iconId: Int): XmlElement = XmlElement(
        name = "manifest",
        attributes = listOf(
            XmlAttribute("package", XmlValue.Text(spec.packageName)),
            android("versionCode", 0x0101021B, XmlValue.Number(spec.versionCode)),
            android("versionName", 0x0101021C, XmlValue.Text(spec.versionName)),
        ),
        children = listOf(
            XmlElement(
                name = "uses-sdk",
                attributes = listOf(
                    android("minSdkVersion", 0x0101020C, XmlValue.Number(MIN_SDK)),
                    android("targetSdkVersion", 0x01010270, XmlValue.Number(TARGET_SDK)),
                ),
            ),
            application(labelId, iconId),
        ),
    )

    private fun application(labelId: Int, iconId: Int) = XmlElement(
        name = "application",
        attributes = listOf(
            android("label", 0x01010001, XmlValue.Reference(labelId)),
            android("icon", 0x01010002, XmlValue.Reference(iconId)),
            android("hasCode", 0x0101000C, XmlValue.Flag(false)),
            android("allowBackup", 0x01010280, XmlValue.Flag(false)),
        ),
        children = listOf(
            XmlElement(
                name = "activity",
                attributes = listOf(
                    // Das Pack enthält keinen Code. Die Basisklasse aus dem System reicht, um gefunden zu werden,
                    // und lässt sich auch starten, falls ein Launcher das versucht.
                    name("android.app.Activity"),
                    android("label", 0x01010001, XmlValue.Reference(labelId)),
                    android("exported", 0x01010010, XmlValue.Flag(true)),
                ),
                children = themeActions.map { filter(it, CATEGORY_DEFAULT) } +
                    themeCategories.map { filter(ACTION_MAIN, CATEGORY_DEFAULT, it) },
            ),
        ),
    )

    private fun filter(action: String, vararg categories: String) = XmlElement(
        name = "intent-filter",
        children = listOf(XmlElement("action", listOf(name(action)))) +
            categories.map { XmlElement("category", listOf(name(it))) },
    )

    private fun name(value: String) = android("name", 0x01010003, XmlValue.Text(value))

    private fun android(name: String, id: Int, value: XmlValue) = XmlAttribute(name, value, id)

    private const val ACTION_MAIN = "android.intent.action.MAIN"
    private const val CATEGORY_DEFAULT = "android.intent.category.DEFAULT"
}
