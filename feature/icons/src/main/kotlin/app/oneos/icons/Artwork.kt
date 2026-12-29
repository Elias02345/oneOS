package app.oneos.icons

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.oneos.data.IconEntity
import app.oneos.data.IconRepository
import app.oneos.data.ReferenceRepository
import app.oneos.model.IconStyle

/** Liefert Bilder für die Oberfläche. Getrennt vom Repository, damit Ansichten ohne Gerät darstellbar sind. */
@Stable
interface Artwork {
    suspend fun original(icon: IconEntity): ImageBitmap?

    /** Icon im [style]. Ohne [versionId] als Vorschau aus dem Original. */
    suspend fun styled(icon: IconEntity, versionId: Long?, style: IconStyle, wallpaperColor: Int, size: Int): ImageBitmap?

    suspend fun reference(id: Long): ImageBitmap?
}

class RepositoryArtwork(private val icons: IconRepository, private val references: ReferenceRepository) : Artwork {
    override suspend fun original(icon: IconEntity) = icons.original(icon.id)?.asImageBitmap()

    override suspend fun styled(icon: IconEntity, versionId: Long?, style: IconStyle, wallpaperColor: Int, size: Int) =
        if (versionId != null) {
            icons.render(icon, versionId, style, wallpaperColor, size)?.asImageBitmap()
        } else {
            icons.preview(icon, style, wallpaperColor, size)?.asImageBitmap()
        }

    override suspend fun reference(id: Long) = references.preview(id)?.asImageBitmap()
}

val LocalArtwork = staticCompositionLocalOf<Artwork> { error("Artwork fehlt") }

@Composable
fun rememberOriginal(icon: IconEntity): ImageBitmap? {
    val artwork = LocalArtwork.current
    val image by produceState<ImageBitmap?>(null, icon.id, icon.sourceUpdatedAt) { value = artwork.original(icon) }
    return image
}

/** Beim Ändern des Stils bleibt das alte Bild stehen, bis das neue fertig ist. */
@Composable
fun rememberStyled(
    icon: IconEntity,
    style: IconStyle,
    wallpaperColor: Int,
    size: Int,
    versionId: Long? = icon.activeVersion,
): ImageBitmap? {
    val artwork = LocalArtwork.current
    val image by produceState<ImageBitmap?>(null, icon.id, versionId, style.finish, style.material, wallpaperColor, size) {
        value = artwork.styled(icon, versionId, style, wallpaperColor, size) ?: value
    }
    return image
}
