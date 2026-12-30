package app.oneos.icons.detail

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.oneos.data.AppGraph
import app.oneos.data.BatchKind
import app.oneos.data.IconEntity
import app.oneos.data.JobState
import app.oneos.data.ReferenceEntity
import app.oneos.data.VersionEntity
import app.oneos.data.BatchProgress
import app.oneos.generation.GenerationProblem
import app.oneos.icons.Backdrop
import app.oneos.icons.backdrop
import app.oneos.model.IconStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DetailState(
    val icon: IconEntity,
    val versions: List<VersionEntity>,
    val references: List<ReferenceEntity>,
    val style: IconStyle,
    val backdrop: Backdrop,
    val working: Boolean,
    val problem: GenerationProblem?,
    /** Ein anderer Batch läuft gerade, ein einzelnes Icon muss warten. */
    val busy: Boolean,
    val prompt: String,
    /** Beginn der laufenden Zeichnung. */
    val startedAt: Long? = null,
)

class DetailViewModel(private val graph: AppGraph, private val iconId: String) : ViewModel() {
    private val source = combine(
        graph.icons.observe(iconId).filterNotNull(),
        graph.icons.versions(iconId),
        graph.references.observe(iconId),
        graph.styles.active,
        ::Source,
    )

    val state: StateFlow<DetailState?> = combine(source, graph.batches.latest, graph.backdrop()) { source, batch, backdrop ->
        val job = batch?.jobs?.firstOrNull { it.iconId == iconId }
        val open = batch?.isOpen == true
        DetailState(
            icon = source.icon,
            versions = source.versions,
            references = source.references,
            style = source.style,
            backdrop = backdrop,
            working = open && (job?.state == JobState.RUNNING || job?.state == JobState.PENDING) && batch.problem == null,
            problem = batch?.problemFor(job?.problem, job != null),
            busy = open && batch.batch.kind != BatchKind.SINGLE,
            prompt = graph.batches.prompt(source.icon, source.style),
            startedAt = job?.takeIf { open && it.state == JobState.RUNNING }?.startedAt,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Text im Eingabefeld. Läuft der Datenbank voraus, damit die Schreibmarke nicht springt. */
    val note = MutableStateFlow("")

    init {
        viewModelScope.launch { note.value = graph.icons.observe(iconId).filterNotNull().first().note }
    }

    fun setNote(text: String) {
        note.value = text
        viewModelScope.launch { graph.icons.setNote(iconId, text) }
    }

    /** [onMissingProvider] führt zur Einrichtung, wenn noch kein Anbieter bereit ist. */
    fun redraw(onMissingProvider: () -> Unit) = viewModelScope.launch {
        if (!graph.providers.isReady()) {
            onMissingProvider()
            return@launch
        }
        val limit = graph.settings.current().limitMicros
        graph.batches.start(BatchKind.SINGLE, listOf(iconId), limit.takeIf { graph.batches.estimatePerIcon() != null })
    }

    fun activate(versionId: Long?) = viewModelScope.launch { graph.icons.activate(iconId, versionId) }

    fun setIncluded(included: Boolean) = viewModelScope.launch { graph.icons.setIncluded(iconId, included) }

    fun addReferences(images: List<Uri>) = viewModelScope.launch { graph.references.add(iconId, images) }

    fun removeReference(reference: ReferenceEntity) = viewModelScope.launch { graph.references.remove(reference) }

    private fun BatchProgress.problemFor(jobProblem: String?, involved: Boolean): GenerationProblem? = when {
        !involved || batch.kind != BatchKind.SINGLE -> null
        jobProblem != null -> GenerationProblem.entries.firstOrNull { it.name == jobProblem }
        else -> problem
    }

    private class Source(
        val icon: IconEntity,
        val versions: List<VersionEntity>,
        val references: List<ReferenceEntity>,
        val style: IconStyle,
    )
}
