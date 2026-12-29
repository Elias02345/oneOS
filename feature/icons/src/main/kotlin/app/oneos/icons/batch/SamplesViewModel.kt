package app.oneos.icons.batch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.oneos.data.AppGraph
import app.oneos.data.BatchKind
import app.oneos.data.BatchProgress
import app.oneos.data.BatchState
import app.oneos.data.IconEntity
import app.oneos.data.SamplePicker
import app.oneos.generation.ProviderId
import app.oneos.icons.Backdrop
import app.oneos.icons.backdrop
import app.oneos.model.IconStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SamplesState(
    val icons: List<IconEntity>,
    val style: IconStyle,
    val backdrop: Backdrop,
    /** Offener oder fertiger Probelauf, `null` vor dem Start. */
    val batch: BatchProgress?,
    val provider: ProviderId?,
    val perIconMicros: Long?,
)

class SamplesViewModel(private val graph: AppGraph) : ViewModel() {
    private val round = MutableStateFlow(0)

    val state: StateFlow<SamplesState?> = combine(
        combine(graph.icons.installed, round) { icons, round -> icons to SamplePicker.pick(icons, round) },
        graph.styles.active,
        graph.batches.latest,
        graph.backdrop(),
        graph.settings.settings,
    ) { (all, picked), style, latest, backdrop, settings ->
        val batch = latest?.takeIf {
            it.batch.kind == BatchKind.SAMPLE && !it.batch.acknowledged && it.batch.state != BatchState.CANCELLED
        }
        val shown = batch?.jobs?.mapNotNull { job -> all.firstOrNull { it.id == job.iconId } } ?: picked
        val perIcon = settings.provider?.let { graph.batches.estimatePerIcon() }
        SamplesState(shown, style, backdrop, batch, settings.provider, perIcon)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun shuffle() = round.update { it + 1 }

    /** [onMissingProvider] führt zur Einrichtung, wenn noch kein Anbieter bereit ist. */
    fun draw(icons: List<IconEntity>, onMissingProvider: () -> Unit) = viewModelScope.launch {
        if (!graph.providers.isReady()) {
            onMissingProvider()
            return@launch
        }
        val limit = graph.settings.current().limitMicros
        graph.batches.start(BatchKind.SAMPLE, icons.map { it.id }, limit.takeIf { graph.batches.estimatePerIcon() != null })
    }

    fun resume(batchId: Long) = viewModelScope.launch { graph.batches.resume(batchId) }

    fun retry(batchId: Long) = viewModelScope.launch { graph.batches.retryFailed(batchId) }

    fun approve(progress: BatchProgress, then: () -> Unit) = viewModelScope.launch {
        graph.batches.approveSamples(progress)
        then()
    }

    fun discard(progress: BatchProgress) = viewModelScope.launch {
        if (progress.isOpen) graph.batches.cancel(progress.batch.id)
        graph.batches.discardSamples(progress)
    }
}
