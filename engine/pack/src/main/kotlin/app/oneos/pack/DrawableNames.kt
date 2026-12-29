package app.oneos.pack

import app.oneos.model.LauncherKey

/** Vergibt lesbare, gültige und eindeutige Ressourcennamen. */
internal object DrawableNames {
    private const val MAX_LENGTH = 80

    fun assign(keys: List<LauncherKey>): Map<LauncherKey, String> {
        val used = HashSet<String>()
        // Sortiert vergeben, damit der Name nicht von der Reihenfolge der App-Liste abhängt.
        return keys.sortedBy { it.id }.associateWith { key ->
            val base = sanitize("${key.packageName}_${key.activityName.substringAfterLast('.')}")
            var name = base
            var suffix = 2
            while (!used.add(name)) name = "${base}_${suffix++}"
            name
        }
    }

    private fun sanitize(raw: String): String {
        val clean = raw.lowercase().map { if (it in 'a'..'z' || it in '0'..'9') it else '_' }.joinToString("")
        return "i_$clean".take(MAX_LENGTH)
    }
}
