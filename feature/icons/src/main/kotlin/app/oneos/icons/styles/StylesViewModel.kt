package app.oneos.icons.styles

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.oneos.data.AppGraph
import app.oneos.data.IconEntity
import app.oneos.data.ReferenceEntity
import app.oneos.data.SamplePicker
import app.oneos.icons.Backdrop
import app.oneos.icons.backdrop
import app.oneos.model.IconStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

data class StylesState(val styles: List<IconStyle>, val activeId: String, val icons: List<IconEntity>, val backdrop: Backdrop)

/** Icons, an denen Stile gezeigt werden: gezeichnete zuerst, farblich gemischt. */
private fun List<IconEntity>.showcase(count: Int): List<IconEntity> {
    val drawn = filter { it.activeVersion != null }
    val pool = if (drawn.size >= count) drawn else this
    val first = SamplePicker.pick(pool)
    return (first + pool).distinct().take(count)
}

class StylesViewModel(private val graph: AppGraph) : ViewModel() {
    val state: StateFlow<StylesState?> = combine(
        graph.styles.styles,
        graph.styles.active,
        graph.icons.installed,
        graph.backdrop(),
    ) { styles, active, icons, backdrop ->
        StylesState(styles, active.id, icons.showcase(4), backdrop)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val importFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    fun import(uri: Uri, resolver: ContentResolver, onImported: (IconStyle) -> Unit) = viewModelScope.launch {
        val text = withContext(Dispatchers.IO) {
            try {
                resolver.openInputStream(uri)?.use(::readLimited)?.decodeToString()
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }
        val style = text?.let { graph.styles.import(it) }
        if (style == null) importFailed.emit(Unit) else onImported(style)
    }

    /** Bricht bei zu großen Dateien ab, bevor sie den Speicher füllen. */
    private fun readLimited(input: InputStream): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return output.toByteArray()
            output.write(buffer, 0, count)
            if (output.size() > MAX_FILE_BYTES) return null
        }
    }

    private companion object {
        const val MAX_FILE_BYTES = 12 * 1024 * 1024
    }
}

data class EditorState(
    val style: IconStyle,
    val isActive: Boolean,
    val references: List<ReferenceEntity>,
    val icons: List<IconEntity>,
    val backdrop: Backdrop,
)

class StyleEditorViewModel(private val graph: AppGraph, private val styleId: String) : ViewModel() {
    /** Läuft der Datenbank voraus, damit Regler und Eingabe sofort reagieren. */
    private val draft = MutableStateFlow<IconStyle?>(null)

    val state: StateFlow<EditorState?> = combine(
        draft.filterNotNull(),
        graph.styles.active,
        graph.references.observe(styleId),
        graph.icons.installed,
        graph.backdrop(),
    ) { style, active, references, icons, backdrop ->
        EditorState(style, active.id == styleId, references, icons.showcase(6), backdrop)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { draft.value = graph.styles.find(styleId) }
    }

    /** Ändert nur die Anzeige. Gespeichert wird mit [save], sobald der Finger den Regler loslässt. */
    fun edit(change: (IconStyle) -> IconStyle) = draft.update { it?.let(change) }

    fun save() = viewModelScope.launch { draft.value?.let { graph.styles.save(it) } }

    fun editAndSave(change: (IconStyle) -> IconStyle) {
        edit(change)
        save()
    }

    fun activate() = viewModelScope.launch { graph.styles.activate(styleId) }

    fun reset() = viewModelScope.launch { draft.value?.let { draft.value = graph.styles.reset(it) } }

    fun duplicate(name: String, then: (IconStyle) -> Unit) = viewModelScope.launch {
        draft.value?.let { then(graph.styles.duplicate(it, name)) }
    }

    fun delete(then: () -> Unit) = viewModelScope.launch {
        draft.value?.let { graph.styles.delete(it) }
        then()
    }

    fun export(uri: Uri, name: String, resolver: ContentResolver) = viewModelScope.launch {
        val style = draft.value ?: return@launch
        val text = graph.styles.export(style, name)
        withContext(Dispatchers.IO) {
            try {
                resolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
            } catch (_: IOException) {
                // Der Dateidialog meldet unzugängliche Ziele selbst.
            }
        }
    }

    fun addReferences(images: List<Uri>) = viewModelScope.launch { graph.references.add(styleId, images) }

    fun removeReference(reference: ReferenceEntity) = viewModelScope.launch { graph.references.remove(reference) }

    suspend fun prompt(icon: IconEntity): String = graph.batches.prompt(icon, checkNotNull(draft.first()))
}
