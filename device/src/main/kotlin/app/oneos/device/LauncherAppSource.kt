package app.oneos.device

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.util.DisplayMetrics
import androidx.core.graphics.createBitmap
import app.oneos.model.LauncherKey
import app.oneos.model.PixelImage

data class LauncherApp(val key: LauncherKey, val label: String, val updatedAt: Long)

/** Originalicon und seine Ebenen. Ebenen gibt es nur bei adaptiven Icons. */
class AppIconImages(
    val original: PixelImage,
    val foreground: PixelImage?,
    val background: PixelImage?,
    val monochrome: PixelImage?,
)

/** Liest die startbaren Apps des aktuellen Profils. Sichtbar sind sie über die `queries` im Manifest. */
class LauncherAppSource(private val context: Context) {
    private val launcherApps = checkNotNull(context.getSystemService(LauncherApps::class.java))

    fun apps(): List<LauncherApp> = activities()
        .filter { it.componentName.packageName != context.packageName }
        .map { info ->
            LauncherApp(
                key = info.key(),
                label = info.label?.toString()?.trim().orEmpty().ifEmpty { info.componentName.packageName },
                updatedAt = updatedAt(info),
            )
        }
        .distinctBy { it.key }

    /** Liefert `null`, wenn die App inzwischen entfernt wurde oder kein Icon hat. */
    fun icon(key: LauncherKey): AppIconImages? {
        val info = activities(key.packageName).firstOrNull { it.key() == key } ?: return null
        val drawable = originalIcon(info) ?: return null
        val adaptive = drawable as? AdaptiveIconDrawable
        return AppIconImages(
            original = drawable.render(),
            foreground = adaptive?.foreground?.renderLayer(),
            background = adaptive?.background?.renderLayer(),
            monochrome = adaptive?.monochromeLayer()?.renderLayer(),
        )
    }

    private fun activities(packageName: String? = null): List<LauncherActivityInfo> =
        launcherApps.getActivityList(packageName, Process.myUserHandle())

    private fun LauncherActivityInfo.key() = LauncherKey(componentName.packageName, componentName.className)

    private fun updatedAt(info: LauncherActivityInfo): Long = try {
        context.packageManager.getPackageInfo(info.componentName.packageName, 0).lastUpdateTime
    } catch (_: PackageManager.NameNotFoundException) {
        0
    }

    /**
     * Liest das Icon direkt aus der App. One UI liefert über die übliche Schnittstelle sonst das Icon
     * des aktiven Designs, und dann würde das eigene Pack zur Vorlage.
     */
    private fun originalIcon(info: LauncherActivityInfo): Drawable? {
        val application = info.applicationInfo
        val iconId = context.packageManager.activityIcon(info)
        if (iconId != 0) {
            try {
                val resources = context.packageManager.getResourcesForApplication(application)
                resources.getDrawableForDensity(iconId, DisplayMetrics.DENSITY_XXXHIGH, null)?.let { return it }
            } catch (_: PackageManager.NameNotFoundException) {
                // Die App wurde gerade entfernt, der Rückfall unten klärt das.
            } catch (_: Resources.NotFoundException) {
                // Manche Apps verweisen auf Icons in einem Split, der hier fehlt.
            }
        }
        return info.getIcon(DisplayMetrics.DENSITY_XXXHIGH)
    }

    private fun PackageManager.activityIcon(info: LauncherActivityInfo): Int = try {
        getActivityInfo(info.componentName, 0).iconResource
    } catch (_: PackageManager.NameNotFoundException) {
        info.applicationInfo.icon
    }

    private fun AdaptiveIconDrawable.monochromeLayer(): Drawable? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) monochrome else null

    private fun Drawable.render(): PixelImage = draw(0, 0, SIZE, SIZE)

    /** Ebenen sind 108 dp groß, sichtbar sind davon die mittleren 72 dp. */
    private fun Drawable.renderLayer(): PixelImage = draw(-SIZE / 4, -SIZE / 4, SIZE + SIZE / 4, SIZE + SIZE / 4)

    private fun Drawable.draw(left: Int, top: Int, right: Int, bottom: Int): PixelImage {
        val bitmap = createBitmap(SIZE, SIZE)
        val previous = copyBounds()
        setBounds(left, top, right, bottom)
        draw(Canvas(bitmap))
        bounds = previous
        return bitmap.toPixelImage()
    }

    private companion object {
        const val SIZE = 512
    }
}

fun Bitmap.toPixelImage(): PixelImage {
    val image = PixelImage(width, height)
    val readable = if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
    readable.getPixels(image.pixels, 0, width, 0, 0, width, height)
    return image
}

fun PixelImage.toBitmap(): Bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
