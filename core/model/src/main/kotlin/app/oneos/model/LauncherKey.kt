package app.oneos.model

import kotlinx.serialization.Serializable

/** Ein Launcher-Eintrag. Eine App kann mehrere haben, darum gehört die Activity zum Schlüssel. */
@Serializable
data class LauncherKey(val packageName: String, val activityName: String) {
    /** Stabile Textform für Datenbank und Dateinamen. */
    val id: String get() = "$packageName/$activityName"

    companion object {
        fun parse(id: String): LauncherKey {
            val separator = id.indexOf('/')
            require(separator > 0 && separator < id.lastIndex) { "Kein Launcher-Eintrag: $id" }
            return LauncherKey(id.substring(0, separator), id.substring(separator + 1))
        }
    }
}
