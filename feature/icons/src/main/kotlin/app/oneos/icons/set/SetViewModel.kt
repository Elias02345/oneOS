package app.oneos.icons.set

import android.graphics.ImageDecoder
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.oneos.data.AppGraph
import app.oneos.data.AppSettings
import app.oneos.data.BatchKind
import app.oneos.data.BatchProgress
import app.oneos.data.IconEntity
import app.oneos.data.SceneryKind
import app.oneos.device.InstalledPackState
import app.oneos.icons.Backdrop
import app.oneos.icons.backdrop
import app.oneos.model.IconStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

data class SetState(
    /** `null`, solange die Apps noch gelesen werden. */
    val icons: List<IconEntity>?,
    val style: IconStyle,
    val batch: BatchProgress?,
    val settings: AppSettings,
    val backdrop: Backdrop,
) {
    val drawn: Int get() = icons.orEmpty().count { it.activeVersion != null }
    val open: List<IconEntity> get() = icons.orEmpty().filter { it.included && it.activeVersion == null }
}

/** Angaben für den Start eines Batches. */
data class BatchPlan(val iconIds: List<String>, val perIconMicros: Long?, val limitMicros: Long)

class SetViewModel(private val graph: AppGraph) : ViewModel() {
    private val synced = MutableStateFlow(false)

    val state: StateFlow<SetState?> = combine(
        combine(graph.icons.installed, synced) { icons, synced -> icons.takeIf { it.isNotEmpty() || synced } },
        graph.styles.active,
        graph.batches.latest,
        graph.settings.settings,
        graph.backdrop(),
    ) { icons, style, batch, settings, backdrop ->
        SetState(icons, style, batch, settings, backdrop)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Der Stil braucht erst eine Freigabe über Proben. */
    val needsSamples = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val plan = MutableSharedFlow<BatchPlan>(extraBufferCapacity = 1)

    /** Beim Öffnen der App aufgerufen, damit neue und entfernte Apps auffallen. */
    fun sync() = viewModelScope.launch {
        graph.styles.addMissingBuiltIns()
        graph.icons.sync()
        synced.value = true
    }

    /** Ohne eingerichteten Anbieter geht es zuerst dorthin. */
    val needsProvider = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Führt zu den Proben oder zur Kostenübersicht, je nachdem, ob der Stil schon freigegeben ist. */
    fun prepare(iconIds: List<String>) = viewModelScope.launch {
        if (!graph.providers.isReady()) {
            needsProvider.emit(Unit)
            return@launch
        }
        if (!graph.batches.isApproved(graph.styles.current())) {
            needsSamples.emit(Unit)
            return@launch
        }
        val settings = graph.settings.current()
        plan.emit(BatchPlan(iconIds, graph.batches.estimatePerIcon(), settings.limitMicros))
    }

    fun start(plan: BatchPlan) = viewModelScope.launch {
        graph.settings.update { it.copy(limitMicros = plan.limitMicros) }
        graph.batches.start(BatchKind.SET, plan.iconIds, plan.limitMicros.takeIf { plan.perIconMicros != null })
    }

    fun pause(batchId: Long) = viewModelScope.launch { graph.batches.pause(batchId) }

    fun resume(batchId: Long, limitMicros: Long? = null) = viewModelScope.launch {
        graph.batches.resume(batchId, limitMicros)
    }

    fun cancel(batchId: Long) = viewModelScope.launch { graph.batches.cancel(batchId) }

    fun retryFailed(batchId: Long) = viewModelScope.launch { graph.batches.retryFailed(batchId) }

    fun dismiss(batchId: Long) = viewModelScope.launch { graph.batches.acknowledge(batchId) }

    fun setIncluded(iconIds: Collection<String>, included: Boolean) = viewModelScope.launch {
        iconIds.forEach { graph.icons.setIncluded(it, included) }
    }

    fun selectScenery(kind: SceneryKind) = viewModelScope.launch { graph.settings.update { it.copy(scenery = kind) } }

    fun usePicture(uri: Uri, resolver: android.content.ContentResolver) = viewModelScope.launch {
        val saved = withContext(Dispatchers.IO) {
            try {
                val image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val factor = maxOf(info.size.width, info.size.height) / MAX_PICTURE_EDGE
                    if (factor > 1) decoder.setTargetSampleSize(factor)
                }
                graph.files.saveScenery(image)
                true
            } catch (_: IOException) {
                false
            }
        }
        if (saved) {
            graph.settings.update { it.copy(scenery = SceneryKind.PICTURE, sceneryStamp = System.currentTimeMillis()) }
        }
    }

    fun packState(): InstalledPackState = graph.packs.installedState()

    private companion object {
        const val MAX_PICTURE_EDGE = 2400
    }
}
