package app.oneos.data

import android.content.Context
import app.oneos.device.InstalledPackState
import app.oneos.device.InstalledPacks
import app.oneos.device.PackKeyStore
import app.oneos.model.IconStyle
import app.oneos.model.LauncherKey
import app.oneos.pack.PackBuilder
import app.oneos.pack.PackIcon
import app.oneos.pack.PackSigner
import app.oneos.pack.PackSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

class BuiltPack(val file: File, val versionCode: Int, val iconCount: Int)

/** Baut aus dem aktuellen Set ein signiertes Icon-Pack. */
class PackRepository(
    private val context: Context,
    private val icons: IconRepository,
    private val keys: PackKeyStore,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val installed = InstalledPacks(context, keys)

    fun installedState(): InstalledPackState = installed.state(PACKAGE_NAME)

    /** [entries] sind die Icons mit aktiver Version. [onProgress] meldet fertige Icons. */
    suspend fun build(
        entries: List<IconEntity>,
        style: IconStyle,
        wallpaperColor: Int,
        packLabel: String,
        onProgress: (Int) -> Unit,
    ): BuiltPack = withContext(Dispatchers.Default) {
        val usable = entries.filter { it.installed && it.included && it.activeVersion != null }
        val directory = File(context.cacheDir, "pack").apply { mkdirs() }
        val unsigned = File(directory, "unsigned.apk")
        val signed = File(directory, "oneOS-Icons.apk")
        // Minuten seit 1970 steigen immer weiter, auch wenn nach einer Neuinstallation kein Zähler mehr da ist.
        val versionCode = (now() / 60_000).toInt()

        fun png(icon: IconEntity): ByteArray = runBlocking {
            val version = checkNotNull(icon.activeVersion)
            val bitmap = checkNotNull(icons.render(icon, version, style, wallpaperColor, ICON_SIZE)) {
                "Symbol fehlt"
            }
            ByteArrayPng.encode(bitmap)
        }

        val spec = PackSpec(
            packageName = PACKAGE_NAME,
            label = packLabel,
            versionCode = versionCode,
            versionName = versionCode.toString(),
            icons = usable.map { icon -> PackIcon(LauncherKey.parse(icon.id), icon.label) { png(icon) } },
            packIcon = png(usable.first()),
        )
        val scope = coroutineContext
        try {
            PackBuilder().build(spec, unsigned) { count ->
                scope.ensureActive()
                onProgress(count)
            }
            PackSigner().sign(unsigned, signed, keys.loadOrCreate())
        } finally {
            unsigned.delete()
        }
        BuiltPack(signed, versionCode, usable.size)
    }

    companion object {
        const val PACKAGE_NAME = "app.oneos.iconpack"

        /** Reicht für die größte Icon-Darstellung von One UI auf Displays mit hoher Auflösung. */
        const val ICON_SIZE = 288
    }
}
