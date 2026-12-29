package app.oneos.icons.pack

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.oneos.data.AppGraph
import app.oneos.data.BuiltPack
import app.oneos.data.IconEntity
import app.oneos.data.PackRepository
import app.oneos.device.InstallResult
import app.oneos.device.InstalledPackState
import app.oneos.device.ThemePark
import app.oneos.icons.Backdrop
import app.oneos.icons.backdrop
import app.oneos.model.IconStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface PackStep {
    data object Idle : PackStep
    data class Building(val done: Int, val total: Int) : PackStep

    /** Der Systemdialog wartet auf die Bestätigung. */
    data object Confirming : PackStep

    /** Das Pack ist auf dem Gerät. Ob es angewendet ist, weiß die App nicht. */
    data object Installed : PackStep
    data class Failed(val problem: PackProblem) : PackStep
}

enum class PackProblem { CANCELLED, BLOCKED, OTHER_KEY, NO_SPACE, BUILD, UNKNOWN }

data class PackState(
    val icons: List<IconEntity>,
    val total: Int,
    val style: IconStyle,
    val backdrop: Backdrop,
    val step: PackStep,
    val installed: InstalledPackState,
    val mayInstall: Boolean,
    val themePark: ThemePark.Availability,
    val exported: Boolean,
)

class PackViewModel(private val graph: AppGraph) : ViewModel() {
    private data class Device(
        val installed: InstalledPackState,
        val mayInstall: Boolean,
        val themePark: ThemePark.Availability,
        val exported: Boolean = false,
    )

    private val step = MutableStateFlow<PackStep>(PackStep.Idle)
    private val device = MutableStateFlow(readDevice())
    private var job: Job? = null

    val state: StateFlow<PackState?> = combine(
        graph.icons.installed,
        graph.styles.active,
        graph.backdrop(),
        step,
        device,
    ) { icons, style, backdrop, step, device ->
        PackState(
            icons = icons.filter { it.included && it.activeVersion != null },
            total = icons.size,
            style = style,
            backdrop = backdrop,
            step = step,
            installed = device.installed,
            mayInstall = device.mayInstall,
            themePark = device.themePark,
            exported = device.exported,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Nach der Rückkehr aus Systemdialogen kann sich alles geändert haben. */
    fun refresh() = device.update { readDevice().copy(exported = it.exported) }

    /** [confirm] startet den Systemdialog aus der sichtbaren Activity. */
    fun buildAndInstall(label: String, confirm: (Intent) -> Unit) = run {
        val pack = build(label) ?: return@run
        step.value = PackStep.Confirming
        step.value = when (graph.installer.install(pack.file, PackRepository.PACKAGE_NAME, confirm)) {
            InstallResult.Installed -> PackStep.Installed
            InstallResult.Cancelled -> PackStep.Failed(PackProblem.CANCELLED)
            InstallResult.Blocked -> PackStep.Failed(PackProblem.BLOCKED)
            InstallResult.SignatureConflict -> PackStep.Failed(PackProblem.OTHER_KEY)
            InstallResult.NoSpace -> PackStep.Failed(PackProblem.NO_SPACE)
            is InstallResult.Failed -> PackStep.Failed(PackProblem.UNKNOWN)
        }
        refresh()
    }

    fun export(target: Uri, label: String, resolver: ContentResolver) = run {
        val pack = build(label) ?: return@run
        val written = withContext(Dispatchers.IO) {
            try {
                resolver.openOutputStream(target, "wt")?.use { output -> pack.file.inputStream().use { it.copyTo(output) } } != null
            } catch (_: IOException) {
                false
            }
        }
        step.value = if (written) PackStep.Idle else PackStep.Failed(PackProblem.NO_SPACE)
        device.update { it.copy(exported = written) }
    }

    fun openThemePark() = graph.themePark.open()

    fun openStore() = graph.themePark.openStore()

    private fun run(block: suspend () -> Unit) {
        if (job?.isActive == true) return
        job = viewModelScope.launch { block() }
    }

    private suspend fun build(label: String): BuiltPack? {
        val icons = graph.icons.installed.first().filter { it.included && it.activeVersion != null }
        step.value = PackStep.Building(0, icons.size)
        return try {
            graph.packs.build(icons, graph.styles.current(), graph.wallpaper.tones.first().primary, label) { done ->
                step.value = PackStep.Building(done, icons.size)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: IOException) {
            step.value = PackStep.Failed(PackProblem.NO_SPACE)
            null
        } catch (_: Exception) {
            step.value = PackStep.Failed(PackProblem.BUILD)
            null
        }
    }

    private fun readDevice() = Device(graph.packs.installedState(), graph.installer.isAllowed(), graph.themePark.availability())
}
