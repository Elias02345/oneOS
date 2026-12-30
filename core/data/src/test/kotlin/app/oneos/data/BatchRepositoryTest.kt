package app.oneos.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.oneos.device.LauncherAppSource
import app.oneos.generation.BatchOutcome
import app.oneos.generation.GenerationProblem
import app.oneos.generation.ProviderId
import app.oneos.generation.codex.CodexClient
import app.oneos.generation.codex.CodexProcess
import app.oneos.generation.codex.CodexRuntime
import app.oneos.generation.codex.LoopbackProxy
import app.oneos.model.BuiltInStyle
import app.oneos.model.PixelImage
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BatchRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, OneOsDatabase::class.java).allowMainThreadQueries().build()
    private val files = ImageFiles(context)
    private val settings = SettingsRepository(context)
    private val references = ReferenceRepository(database.references(), files, context.contentResolver)
    private val styles = StyleRepository(database.styles(), settings, references)
    private val icons = IconRepository(database.icons(), database.versions(), files, LauncherAppSource(context))
    private val secrets = SecretStore(context)
    private val scheduled = ArrayList<Long>()
    private val online = MutableStateFlow(true)
    private val batches = BatchRepository(
        database.batches(), database.versions(), icons, styles, settings,
        ProviderFactory(settings, secrets, CodexClient(NoCodex, CodexAccounts(secrets), CoroutineScope(Dispatchers.Default), "test")), files, references, { id, _ -> scheduled += id }, online,
    )
    private val ids = List(4) { "com.example.app$it/com.example.app$it.Main" }

    @Before
    fun prepare() = runBlocking {
        styles.addMissingBuiltIns()
        settings.update { AppSettings(provider = ProviderId.TEST) }
        ids.forEachIndexed { index, id ->
            database.icons().upsert(IconEntity(id, "App $index", brandColor = GREEN, sourceUpdatedAt = 1))
            files.saveSource(id, SourceLayer.ORIGINAL, icon(size = 40 + 8 * index))
        }
    }

    @After
    fun close() = database.close()

    /** Grüne Platte mit weißem Quadrat. */
    private fun icon(size: Int) = PixelImage(256, 256, IntArray(256 * 256) { index ->
        val x = index % 256
        val y = index / 256
        if (x in 128 - size..128 + size && y in 128 - size..128 + size) -1 else GREEN
    })

    private suspend fun progress() = checkNotNull(batches.latest.first())

    private suspend fun activeVersions() = ids.map { icons.find(it)?.activeVersion }

    @Test
    fun `Batch zeichnet alle Icons und macht sie aktiv`() = runBlocking<Unit> {
        val id = batches.start(BatchKind.SET, ids, limitMicros = null)
        assertThat(scheduled).containsExactly(id)

        assertThat(batches.run(id)).isEqualTo(BatchOutcome.Drained)

        assertThat(progress().batch.state).isEqualTo(BatchState.FINISHED)
        assertThat(progress().done).isEqualTo(4)
        assertThat(activeVersions()).doesNotContain(null)
        ids.forEach { assertThat(files.version(checkNotNull(icons.find(it)?.activeVersion))).isNotNull() }
    }

    @Test
    fun `Proben gelten erst nach der Freigabe`() = runBlocking<Unit> {
        val style = styles.current()
        assertThat(batches.isApproved(style)).isFalse()
        val id = batches.start(BatchKind.SAMPLE, ids.take(3), limitMicros = null)
        batches.run(id)
        assertThat(activeVersions()).containsExactly(null, null, null, null)

        batches.approveSamples(progress())

        assertThat(activeVersions().count { it != null }).isEqualTo(3)
        assertThat(batches.isApproved(style)).isTrue()
        // Anderes Material braucht keine neuen Proben, ein anderer Prompt schon.
        assertThat(batches.isApproved(style.copy(material = style.material.copy(glass = 0f)))).isTrue()
        assertThat(batches.isApproved(style.copy(prompt = "Anders"))).isFalse()
    }

    @Test
    fun `verworfene Proben verschwinden samt Bildern`() = runBlocking<Unit> {
        batches.run(batches.start(BatchKind.SAMPLE, ids.take(3), limitMicros = null))
        val versions = progress().jobs.mapNotNull { it.versionId }

        batches.discardSamples(progress())

        assertThat(database.versions().ids()).isEmpty()
        versions.forEach { assertThat(files.version(it)).isNull() }
        assertThat(progress().batch.acknowledged).isTrue()
    }

    @Test
    fun `pausierter Batch macht später an derselben Stelle weiter`() = runBlocking<Unit> {
        val id = batches.start(BatchKind.SET, ids, limitMicros = null)
        batches.pause(id)
        batches.run(id)
        assertThat(progress().done).isEqualTo(0)
        assertThat(progress().batch.state).isEqualTo(BatchState.PAUSED)

        batches.resume(id)
        batches.run(id)

        assertThat(progress().done).isEqualTo(4)
        assertThat(scheduled).containsExactly(id, id)
    }

    @Test
    fun `ohne Verbindung sagt ein laufender Batch, worauf er wartet`() = runBlocking<Unit> {
        val batch = BatchEntity(
            kind = BatchKind.SET, state = BatchState.RUNNING, provider = ProviderId.OPENAI.name,
            styleId = styles.current().id, limitMicros = null, createdAt = 0,
        )
        val id = database.batches().create(batch, ids)
        online.value = false
        assertThat(progress().problem).isEqualTo(GenerationProblem.OFFLINE)
        online.value = true
        assertThat(progress().problem).isNull()
        online.value = false
        batches.pause(id)
        assertThat(progress().problem).isNull()
    }

    @Test
    fun `nach einem Absturz gehen halbe Aufträge nicht verloren`() = runBlocking<Unit> {
        val id = batches.start(BatchKind.SET, ids, limitMicros = null)
        checkNotNull(database.batches().take(id, 0))
        checkNotNull(database.batches().take(id, 0))

        batches.run(id)

        assertThat(progress().done).isEqualTo(4)
    }

    @Test
    fun `Wiederholung zeichnet nur die fehlgeschlagenen Icons`() = runBlocking<Unit> {
        val broken = ids[2]
        files.saveSource(broken, SourceLayer.ORIGINAL, null)
        val id = batches.start(BatchKind.SET, ids, limitMicros = null)
        batches.run(id)
        assertThat(progress().failed).isEqualTo(1)
        val before = activeVersions()

        files.saveSource(broken, SourceLayer.ORIGINAL, icon(size = 50))
        batches.retryFailed(id)
        batches.run(id)

        assertThat(progress().failed).isEqualTo(0)
        assertThat(database.versions().ids()).hasSize(4)
        assertThat(activeVersions() - before.toSet()).hasSize(1)
    }

    @Test
    fun `jede Zeichnung bleibt als Version und lässt sich zurückholen`() = runBlocking<Unit> {
        repeat(2) { batches.run(batches.start(BatchKind.SINGLE, ids.take(1), limitMicros = null)) }
        val versions = icons.versions(ids[0]).first()
        assertThat(versions).hasSize(2)
        assertThat(icons.find(ids[0])?.activeVersion).isEqualTo(versions.first().id)

        icons.activate(ids[0], versions.last().id)
        assertThat(icons.find(ids[0])?.activeVersion).isEqualTo(versions.last().id)
        icons.activate(ids[0], null)
        assertThat(icons.find(ids[0])?.activeVersion).isNull()
        assertThat(icons.versions(ids[0]).first()).hasSize(2)
    }

    @Test
    fun `neuer Batch beendet einen offenen`() = runBlocking<Unit> {
        val first = batches.start(BatchKind.SET, ids, limitMicros = null)
        batches.start(BatchKind.SINGLE, ids.take(1), limitMicros = null)
        assertThat(database.batches().find(first)?.state).isEqualTo(BatchState.CANCELLED)
    }

    @Test
    fun `Prompt nennt App, Farbe und Zusatz, Referenzen nur wenn es welche gibt`() = runBlocking<Unit> {
        val style = styles.current()
        icons.setNote(ids[0], "Behalte den Stern.")
        val icon = checkNotNull(icons.find(ids[0]))

        assertThat(batches.prompt(icon, style)).contains("\"App 0\"")
        assertThat(batches.prompt(icon, style)).contains("#1FA45A")
        assertThat(batches.prompt(icon, style)).contains("Behalte den Stern.")
        assertThat(batches.prompt(icon, style)).doesNotContain("other images")

        references.addEncoded(style.id, listOf(ImageFiles.encode(icon(30))))
        assertThat(batches.prompt(icon, style)).contains("The other images only show the look I want.")
        assertThat(references.forIcon(ids[0], style.id)).hasSize(1)
        // Neue Referenzbilder ändern die Symbole, darum braucht der Stil neue Proben.
        settings.update { it.copy(approvedStyle = null) }
        assertThat(batches.isApproved(style)).isFalse()
    }

    @Test
    fun `Stile lassen sich kopieren, austauschen, zurücksetzen und löschen`() = runBlocking<Unit> {
        val soft = checkNotNull(styles.find(BuiltInStyle.SOFT.create().id))
        references.addEncoded(soft.id, listOf(ImageFiles.encode(icon(30))))
        val copy = styles.duplicate(soft, "Meins")
        assertThat(references.count(copy.id)).isEqualTo(1)

        val imported = checkNotNull(styles.import(styles.export(copy, "Meins")))
        assertThat(imported.name).isEqualTo("Meins")
        assertThat(references.count(imported.id)).isEqualTo(1)

        styles.save(soft.copy(prompt = "Anders"))
        assertThat(styles.reset(soft.copy(prompt = "Anders"))).isEqualTo(BuiltInStyle.SOFT.create())
        assertThat(references.count(soft.id)).isEqualTo(0)

        styles.activate(copy.id)
        styles.delete(copy)
        assertThat(styles.current().builtIn).isEqualTo(BuiltInStyle.ORIGINAL)
        styles.delete(soft)
        assertThat(styles.find(soft.id)).isNotNull()
    }

    @Test
    fun `Proben mischen verschiedene Farben`() {
        val colors = listOf(GREEN, 0xFF22A85C.toInt(), 0xFFE0352F.toInt(), 0xFF2F6BD8.toInt(), 0xFF20A35A.toInt())
        val all = colors.mapIndexed { index, color -> IconEntity("$index", "$index", color, sourceUpdatedAt = 0) }
        val picked = SamplePicker.pick(all).map { it.brandColor }
        assertThat(picked).containsAtLeast(0xFFE0352F.toInt(), 0xFF2F6BD8.toInt())
        assertThat(SamplePicker.pick(all.take(2))).hasSize(2)
    }

    private object NoCodex : CodexRuntime {
        override val isAvailable = false
        override val home = File("codex")

        override fun start(proxy: LoopbackProxy): CodexProcess = error("Codex fehlt")
    }

    private companion object {
        const val GREEN = 0xFF1FA45A.toInt()
    }

    @Test
    fun `Restzeit folgt aus den fertigen Icons`() {
        val batch = BatchEntity(1, BatchKind.SET, BatchState.RUNNING, null, "TEST", "stil", null, 0)
        val jobs = listOf(
            JobEntity(1, "a", 0, JobState.DONE, startedAt = 0, finishedAt = 10_000),
            JobEntity(1, "b", 1, JobState.DONE, startedAt = 0, finishedAt = 20_000),
            JobEntity(1, "c", 2, JobState.RUNNING, startedAt = 20_000),
            JobEntity(1, "d", 3, JobState.RUNNING, startedAt = 20_000),
            JobEntity(1, "e", 4),
            JobEntity(1, "f", 5),
        )
        assertThat(BatchProgress(batch, jobs).remainingMillis).isEqualTo(30_000)
        assertThat(BatchProgress(batch, jobs.drop(2)).remainingMillis).isNull()
        assertThat(BatchProgress(batch.copy(state = BatchState.PAUSED), jobs).remainingMillis).isNull()
    }
}
