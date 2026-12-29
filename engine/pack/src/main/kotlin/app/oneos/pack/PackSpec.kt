package app.oneos.pack

import app.oneos.model.LauncherKey

/** Beschreibt ein Icon-Pack vollständig. */
data class PackSpec(
    val packageName: String,
    val label: String,
    val versionCode: Int,
    val versionName: String,
    val icons: List<PackIcon>,
    /** PNG für den Eintrag des Packs in der App-Übersicht. */
    val packIcon: ByteArray,
) {
    init {
        require(PACKAGE_PATTERN.matches(packageName)) { "Ungültiger Paketname: $packageName" }
        require(versionCode > 0) { "Versionscode muss positiv sein" }
        require(icons.isNotEmpty()) { "Ein Pack braucht mindestens ein Icon" }
        require(icons.distinctBy { it.key }.size == icons.size) { "Ein Launcher-Eintrag ist doppelt" }
    }

    private companion object {
        val PACKAGE_PATTERN = Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")
    }
}

/** [png] wird erst beim Schreiben geladen, damit große Sets nicht komplett im Speicher liegen. */
class PackIcon(val key: LauncherKey, val appName: String, val png: () -> ByteArray)
