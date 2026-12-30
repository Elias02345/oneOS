package app.oneos.data

import app.oneos.generation.BatchOutcome
import app.oneos.generation.BatchRunner
import app.oneos.generation.GenerationProblem
import app.oneos.generation.GenerationRequest
import app.oneos.generation.ImageProvider
import app.oneos.generation.JobQueue
import app.oneos.generation.ProviderId
import app.oneos.model.IconStyle
import app.oneos.model.PixelImage
import app.oneos.model.PromptTemplate
import app.oneos.model.PromptValues
import app.oneos.render.ColorAnalysis
import app.oneos.render.GlyphInspector
import app.oneos.render.GlyphProblem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlin.math.max
import kotlin.math.roundToLong

/** Ein Batch mit dem Stand aller Aufträge. */
data class BatchProgress(
    val batch: BatchEntity,
    val jobs: List<JobEntity>,
    /** Der Batch läuft, wartet aber auf eine Verbindung. */
    val waitsForNetwork: Boolean = false,
) {
    val done: Int get() = jobs.count { it.state == JobState.DONE }
    val failed: Int get() = jobs.count { it.state == JobState.FAILED }
    val spentMicros: Long get() = jobs.sumOf { it.costMicros ?: 0 }
    val problem: GenerationProblem?
        get() = if (waitsForNetwork) GenerationProblem.OFFLINE else enumOrNull<GenerationProblem>(batch.problem)
    val running: List<JobEntity> get() = if (batch.state == BatchState.RUNNING && !waitsForNetwork) jobs.filter { it.state == JobState.RUNNING } else emptyList()

    /** Geschätzte Restzeit aus den bisherigen Icons. `null`, solange noch keins fertig ist. */
    val remainingMillis: Long?
        get() {
            val times = jobs.filter { it.state == JobState.DONE }.mapNotNull { job ->
                val start = job.startedAt ?: return@mapNotNull null
                job.finishedAt?.minus(start)?.takeIf { it > 0 }
            }
            if (times.isEmpty() || running.isEmpty()) return null
            val left = jobs.count { it.state == JobState.PENDING || it.state == JobState.RUNNING }
            return (times.average() * left / running.size).toLong()
        }
    val isOpen: Boolean get() = batch.state == BatchState.RUNNING || batch.state == BatchState.PAUSED || batch.state == BatchState.STOPPED
}

/** Startet Hintergrundarbeit. Die Umsetzung liegt beim WorkManager. */
fun interface BatchScheduler {
    /** [replace] verdrängt laufende Arbeit. Sonst kommt der neue Lauf erst dran, wenn sie zu Ende ist. */
    fun schedule(batchId: Long, replace: Boolean)
}

class BatchRepository(
    private val batches: BatchDao,
    private val versions: VersionDao,
    private val icons: IconRepository,
    private val styles: StyleRepository,
    private val settings: SettingsRepository,
    private val providers: ProviderFactory,
    private val files: ImageFiles,
    private val references: ReferenceRepository,
    private val scheduler: BatchScheduler,
    private val online: Flow<Boolean> = flowOf(true),
    private val now: () -> Long = System::currentTimeMillis,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    val latest: Flow<BatchProgress?> = batches.latest().flatMapLatest { batch ->
        if (batch == null) return@flatMapLatest flowOf(null)
        val needsNetwork = batch.state == BatchState.RUNNING && batch.provider != ProviderId.TEST.name
        combine(batches.observeJobs(batch.id), if (needsNetwork) online else flowOf(true)) { jobs, online ->
            BatchProgress(batch, jobs, waitsForNetwork = !online)
        }
    }

    /** Legt einen Batch an und startet ihn. Ein noch offener Batch wird dadurch beendet. */
    suspend fun start(kind: BatchKind, iconIds: List<String>, limitMicros: Long?): Long {
        require(iconIds.isNotEmpty()) { "Ein Batch braucht mindestens ein Icon" }
        check(providers.isReady()) { "Kein Anbieter eingerichtet" }
        batches.open()?.let { batches.setState(it.id, BatchState.CANCELLED, null) }
        val current = settings.current()
        val batch = BatchEntity(
            kind = kind,
            state = BatchState.RUNNING,
            provider = checkNotNull(current.provider).name,
            styleId = styles.current().id,
            limitMicros = limitMicros,
            createdAt = now(),
        )
        return batches.create(batch, iconIds.distinct()).also { scheduler.schedule(it, replace = true) }
    }

    /** Laufende Aufträge werden noch fertig, neue beginnen nicht. */
    suspend fun pause(batchId: Long) = batches.setState(batchId, BatchState.PAUSED, null)

    suspend fun resume(batchId: Long, limitMicros: Long? = null) {
        if (limitMicros != null) batches.setLimit(batchId, limitMicros)
        batches.setState(batchId, BatchState.RUNNING, null)
        // Aufträge aus der Zeit vor der Pause sind bezahlt und dürfen fertig werden.
        scheduler.schedule(batchId, replace = false)
    }

    suspend fun cancel(batchId: Long) = batches.setState(batchId, BatchState.CANCELLED, null)

    /** Wiederholt nur die fehlgeschlagenen Icons. */
    suspend fun retryFailed(batchId: Long) {
        batches.retryFailed(batchId)
        resume(batchId)
    }

    suspend fun acknowledge(batchId: Long) = batches.acknowledge(batchId)

    /** Übernimmt die Proben ins Set und merkt sich, dass der Stil freigegeben ist. */
    suspend fun approveSamples(progress: BatchProgress) {
        progress.jobs.forEach { job -> job.versionId?.let { icons.activate(job.iconId, it) } }
        styles.find(progress.batch.styleId)?.let { style ->
            val fingerprint = fingerprint(style)
            settings.update { it.copy(approvedStyle = fingerprint) }
        }
        batches.acknowledge(progress.batch.id)
    }

    /** Wahr, solange sich seit der Freigabe weder Prompt noch Referenzbilder geändert haben. */
    suspend fun isApproved(style: IconStyle): Boolean = settings.current().approvedStyle == fingerprint(style)

    /** Das Material fehlt hier absichtlich, es ändert die gezeichneten Symbole nicht. */
    private suspend fun fingerprint(style: IconStyle): String =
        listOf(style.id, style.prompt, style.notes, style.referenceNotes, references.ids(style.id)).hashCode().toString()

    /** Verwirft die Proben. Bereits aktive Versionen bleiben unberührt. */
    suspend fun discardSamples(progress: BatchProgress) {
        progress.jobs.mapNotNull { it.versionId }.forEach { versionId ->
            versions.delete(versionId)
            files.deleteVersion(versionId)
        }
        batches.acknowledge(progress.batch.id)
    }

    /** Voraussichtliche Kosten je Icon in Millionstel US-Dollar, `null` ohne Abrechnung pro Bild. */
    suspend fun estimatePerIcon(): Long? {
        val provider = providers.create(settings.current().provider ?: return null)
        return estimate(provider, styles.current().id)
    }

    private suspend fun estimate(provider: ImageProvider, styleId: String): Long? {
        val listed = provider.estimatedCost?.value ?: return null
        val expected = listed + references.count(styleId) * provider.costPerReference.value
        // Der gemessene Schnitt stammt vielleicht aus Bildern ohne Referenzen, darum gilt der höhere Wert.
        return max(versions.averageCost(provider.model)?.roundToLong() ?: 0, expected)
    }

    /** Fertiger Prompt für ein Icon, so wie er an den Anbieter geht. */
    suspend fun prompt(icon: IconEntity, style: IconStyle): String {
        val hasReferences = references.count(style.id) + references.count(icon.id) > 0
        return PromptTemplate.render(
            style.prompt,
            PromptValues(
                appName = icon.label,
                primaryColor = ColorAnalysis.hex(icon.brandColor),
                styleNotes = style.notes,
                appNotes = icon.note,
                referenceNotes = if (hasReferences) style.referenceNotes else "",
            ),
        )
    }

    /** Arbeitet den Batch ab, bis nichts mehr offen ist. Aufgerufen aus dem Hintergrunddienst. */
    suspend fun run(batchId: Long): BatchOutcome {
        batches.releaseRunning(batchId)
        val batch = batches.find(batchId) ?: return BatchOutcome.Drained
        if (batch.state != BatchState.RUNNING) return BatchOutcome.Drained
        batches.setState(batchId, BatchState.RUNNING, null)
        val provider = providers.create(ProviderId.valueOf(batch.provider))
        val style = styles.find(batch.styleId) ?: styles.current()
        val runner = BatchRunner(
            provider = provider,
            queue = RoomQueue(batch, provider, style),
            decode = ImageFiles::decode,
            inspect = { image ->
                when (GlyphInspector.inspect(image)) {
                    GlyphProblem.EMPTY -> GenerationProblem.EMPTY_IMAGE
                    GlyphProblem.NO_TRANSPARENCY -> GenerationProblem.NO_TRANSPARENCY
                    GlyphProblem.CLIPPED -> GenerationProblem.CLIPPED_SYMBOL
                    null -> null
                }
            },
            limitMicros = batch.limitMicros,
            estimateMicros = estimate(provider, style.id) ?: 0,
        )
        val outcome = runner.run()
        settle(batchId, outcome)
        return outcome
    }

    private suspend fun settle(batchId: Long, outcome: BatchOutcome) {
        // Pause oder Abbruch durch den Nutzer haben Vorrang vor dem Ergebnis des Laufs.
        if (batches.find(batchId)?.state != BatchState.RUNNING) return
        when {
            outcome is BatchOutcome.Stopped && outcome.problem == GenerationProblem.OFFLINE ->
                // Der WorkManager setzt den Batch fort, sobald wieder eine Verbindung besteht.
                batches.setState(batchId, BatchState.RUNNING, outcome.problem.name)
            outcome is BatchOutcome.Stopped -> batches.setState(batchId, BatchState.STOPPED, outcome.problem.name)
            // Kurz nach einer Pause fortgesetzt: Der nächste Lauf übernimmt den Rest.
            batches.nextPending(batchId) != null -> Unit
            else -> batches.setState(batchId, BatchState.FINISHED, null)
        }
    }

    private inner class RoomQueue(
        private val batch: BatchEntity,
        private val provider: ImageProvider,
        private val style: IconStyle,
    ) : JobQueue<JobEntity> {
        override suspend fun take(): JobEntity? = batches.take(batch.id, now())

        override suspend fun request(job: JobEntity): GenerationRequest {
            val icon = checkNotNull(icons.find(job.iconId)) { "Icon fehlt" }
            return GenerationRequest(
                prompt = prompt(icon, style),
                original = files.sourceBytes(icon.id) ?: ByteArray(0),
                references = references.forIcon(icon.id, style.id),
                localLayer = if (provider.id == ProviderId.TEST) icons.localLayer(icon) else null,
            )
        }

        override suspend fun succeed(job: JobEntity, image: PixelImage, costMicros: Long?) {
            val icon = icons.find(job.iconId) ?: return
            val versionId = versions.insert(
                VersionEntity(
                    iconId = icon.id,
                    createdAt = now(),
                    provider = provider.id.name,
                    model = provider.model,
                    styleId = style.id,
                    prompt = prompt(icon, style),
                    costMicros = costMicros,
                ),
            )
            files.saveVersion(versionId, image)
            // Proben gelten erst nach der Freigabe.
            if (batch.kind != BatchKind.SAMPLE) icons.activate(icon.id, versionId)
            batches.setJob(batch.id, job.iconId, JobState.DONE, null, versionId, total(job, costMicros))
            batches.setTimes(batch.id, job.iconId, job.startedAt, now())
        }

        override suspend fun fail(job: JobEntity, problem: GenerationProblem, costMicros: Long?) {
            batches.setJob(batch.id, job.iconId, JobState.FAILED, problem.name, job.versionId, total(job, costMicros))
            batches.setTimes(batch.id, job.iconId, job.startedAt, now())
        }

        override suspend fun release(job: JobEntity) {
            batches.setJob(batch.id, job.iconId, JobState.PENDING, null, job.versionId, job.costMicros)
            batches.setTimes(batch.id, job.iconId, null, null)
        }

        override suspend fun spentMicros(): Long = batches.spent(batch.id)

        /** Bei einer Wiederholung zählen die Kosten früherer Versuche weiter. */
        private fun total(job: JobEntity, costMicros: Long?): Long? =
            if (job.costMicros == null && costMicros == null) null else (job.costMicros ?: 0) + (costMicros ?: 0)
    }
}
