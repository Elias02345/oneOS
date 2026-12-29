package app.oneos.icons

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.oneos.data.ReferenceEntity
import app.oneos.data.ReferenceRepository
import app.oneos.design.CapsuleShape
import app.oneos.design.Glyph
import app.oneos.design.Glyphs
import app.oneos.design.Text
import app.oneos.design.Theme

/** Reihe mit Referenzbildern. Solange Platz ist, endet sie mit einem Feld zum Hinzufügen. */
@Composable
fun ReferenceStrip(
    references: List<ReferenceEntity>,
    hint: String,
    onAdd: (List<Uri>) -> Unit,
    onRemove: (ReferenceEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(ReferenceRepository.MAX_PER_OWNER),
    ) { images -> if (images.isNotEmpty()) onAdd(images) }

    Column(modifier) {
        Text(stringResource(R.string.references_title), style = Theme.type.label)
        Text(hint, style = Theme.type.caption, color = Theme.colors.inkSoft)
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
            references.forEach { reference -> ReferenceTile(reference, onRemove = { onRemove(reference) }) }
            if (references.size < ReferenceRepository.MAX_PER_OWNER) {
                Box(
                    Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Theme.colors.well)
                        .clickable(role = Role.Button) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    Alignment.Center,
                ) { Glyph(Glyphs.Plus, label = stringResource(R.string.references_add), color = Theme.colors.accent) }
            }
        }
    }
}

@Composable
private fun ReferenceTile(reference: ReferenceEntity, onRemove: () -> Unit) {
    val artwork = LocalArtwork.current
    val image by produceState<ImageBitmap?>(null, reference.id) { value = artwork.reference(reference.id) }
    Box(Modifier.size(68.dp)) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Theme.colors.well)) {
            image?.let {
                Image(it, contentDescription = stringResource(R.string.references_image), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(40.dp).clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onRemove,
            ),
            Alignment.TopEnd,
        ) {
            Box(
                Modifier.padding(4.dp).size(22.dp).clip(CapsuleShape).background(Theme.colors.surface),
                Alignment.Center,
            ) { Glyph(Glyphs.Close, label = stringResource(R.string.references_remove), size = 13.dp) }
        }
    }
}
