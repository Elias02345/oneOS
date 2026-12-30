package app.oneos

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.oneos.data.AppGraph
import app.oneos.data.AppSettings
import app.oneos.data.PackRepository
import app.oneos.design.GlassStage
import app.oneos.icons.batch.SamplesActions
import app.oneos.icons.batch.SamplesScreen
import app.oneos.icons.batch.SamplesViewModel
import app.oneos.icons.detail.DetailActions
import app.oneos.icons.detail.DetailScreen
import app.oneos.icons.detail.DetailViewModel
import app.oneos.icons.displayName
import app.oneos.icons.pack.PackActions
import app.oneos.icons.pack.PackScreen
import app.oneos.icons.pack.PackViewModel
import app.oneos.icons.set.BatchPlan
import app.oneos.icons.set.BatchProgressSheet
import app.oneos.icons.set.BatchStartSheet
import app.oneos.icons.set.ProgressActions
import app.oneos.icons.set.ScenerySheet
import app.oneos.icons.set.SetActions
import app.oneos.icons.set.SetScreen
import app.oneos.icons.set.SetViewModel
import app.oneos.icons.styles.EditorActions
import app.oneos.icons.styles.StyleEditorScreen
import app.oneos.icons.styles.StyleEditorViewModel
import app.oneos.icons.styles.StylesScreen
import app.oneos.icons.styles.StylesViewModel
import app.oneos.model.StyleFile
import app.oneos.settings.LicensesScreen
import app.oneos.settings.PairingScanner
import app.oneos.settings.ProviderActions
import app.oneos.settings.ProviderScreen
import app.oneos.settings.ProviderViewModel
import app.oneos.settings.SettingsActions
import app.oneos.settings.SettingsScreen
import app.oneos.settings.SignInService
import app.oneos.settings.openInBrowser
import kotlinx.coroutines.launch
import app.oneos.icons.R as IconsR

/** Verbindet die Ansichten mit ihren ViewModels, der Navigation und den Dialogen des Systems. */
internal class Screens(private val graph: AppGraph, private val backStack: NavBackStack<NavKey>) {
    private fun open(destination: Destination) {
        if (backStack.lastOrNull() != destination) backStack.add(destination)
    }

    private fun back() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    private fun home() {
        backStack.clear()
        backStack.add(Destination.Set)
    }

    @Composable
    fun Onboarding() {
        val model = viewModel { OnboardingViewModel(graph) }
        val providers = viewModel { ProviderViewModel(graph) }
        val state by model.state.collectAsStateWithLifecycle()
        val provider by providers.state.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { model.prepare() }
        OnboardingScreen(
            state = state ?: return,
            provider = provider ?: return,
            providerActions = providerActions(providers),
            onConsent = { providers.consent() },
            onSelectStyle = model::selectStyle,
            onFinish = {
                model.finish {
                    home()
                    open(Destination.Samples)
                }
            },
        )
    }

    @Composable
    fun Set() {
        val model = viewModel { SetViewModel(graph) }
        val state by model.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        var plan by remember { mutableStateOf<BatchPlan?>(null) }
        var progress by rememberSaveable { mutableStateOf(false) }
        var scenery by rememberSaveable { mutableStateOf(false) }
        val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) model.usePicture(uri, context.contentResolver)
        }
        val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        LifecycleResumeEffect(Unit) {
            model.sync()
            onPauseOrDispose {}
        }
        LaunchedEffect(model) { model.needsSamples.collect { open(Destination.Samples) } }
        LaunchedEffect(model) { model.needsProvider.collect { open(Destination.Provider) } }
        LaunchedEffect(model) { model.plan.collect { plan = it } }

        val current = state ?: return
        // Ein beendeter Batch hat nichts mehr zu steuern.
        LaunchedEffect(current.batch?.isOpen) { if (current.batch?.isOpen != true) progress = false }
        GlassStage(
            content = {
                SetScreen(
                    current,
                    SetActions(
                        openIcon = { open(Destination.Icon(it.id)) },
                        draw = { model.prepare(it) },
                        buildPack = { open(Destination.Pack) },
                        openSamples = { open(Destination.Samples) },
                        openProgress = { progress = true },
                        pause = { model.pause(it) },
                        resume = { model.resume(it) },
                        retryFailed = { model.retryFailed(it) },
                        dismissBatch = { model.dismiss(it) },
                        setIncluded = { ids, included -> model.setIncluded(ids, included) },
                        chooseScenery = { scenery = true },
                    ),
                )
            },
            overlay = {
                BatchStartSheet(
                    plan,
                    current.settings,
                    onStart = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        model.start(it)
                        plan = null
                    },
                    onDismiss = { plan = null },
                )
                val batch = current.batch
                BatchProgressSheet(
                    visible = progress && batch != null,
                    progress = batch,
                    icons = current.icons.orEmpty(),
                    actions = ProgressActions(
                        dismiss = { progress = false },
                        pause = { batch?.let { model.pause(it.batch.id) } },
                        resume = { limit -> batch?.let { model.resume(it.batch.id, limit) } },
                        cancel = {
                            batch?.let { model.cancel(it.batch.id) }
                            progress = false
                        },
                        openProvider = {
                            progress = false
                            open(Destination.Provider)
                        },
                    ),
                )
                ScenerySheet(
                    scenery,
                    current.settings.scenery,
                    onSelect = { model.selectScenery(it) },
                    onPick = { pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onDismiss = { scenery = false },
                )
            },
        )
    }

    @Composable
    fun Icon(id: String) {
        val model = viewModel(key = id) { DetailViewModel(graph, id) }
        val state by model.state.collectAsStateWithLifecycle()
        val note by model.note.collectAsStateWithLifecycle()
        val current = state ?: return
        DetailScreen(
            current,
            note,
            DetailActions(
                back = ::back,
                redraw = { model.redraw(onMissingProvider = { open(Destination.Provider) }) },
                activate = { model.activate(it) },
                setNote = model::setNote,
                setIncluded = { model.setIncluded(it) },
                addReferences = { model.addReferences(it) },
                removeReference = { model.removeReference(it) },
                openProvider = { open(Destination.Provider) },
            ),
        )
    }

    @Composable
    fun Samples() {
        val model = viewModel { SamplesViewModel(graph) }
        val state by model.state.collectAsStateWithLifecycle()
        val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        val current = state ?: return
        SamplesScreen(
            current,
            SamplesActions(
                back = ::back,
                shuffle = model::shuffle,
                draw = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    model.draw(current.icons, onMissingProvider = { open(Destination.Provider) })
                },
                approve = { current.batch?.let { model.approve(it, ::home) } },
                discard = { current.batch?.let(model::discard) },
                editStyle = { open(Destination.Style(current.style.id)) },
                resume = { current.batch?.let { model.resume(it.batch.id) } },
                retry = { current.batch?.let { model.retry(it.batch.id) } },
                openProvider = { open(Destination.Provider) },
            ),
        )
    }

    @Composable
    fun Styles() {
        val model = viewModel { StylesViewModel(graph) }
        val state by model.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) model.import(uri, context.contentResolver) { open(Destination.Style(it.id)) }
        }
        var failed by remember { mutableStateOf(false) }
        LaunchedEffect(model) { model.importFailed.collect { failed = true } }
        val current = state ?: return
        StylesScreen(
            current,
            onOpen = { open(Destination.Style(it.id)) },
            onImport = {
                failed = false
                // Manche Dateimanager melden JSON als Text oder als unbekannten Typ.
                import.launch(arrayOf(StyleFile.MIME_TYPE, "text/*", "application/octet-stream"))
            },
            importFailed = failed,
        )
    }

    @Composable
    fun Style(id: String) {
        val model = viewModel(key = id) { StyleEditorViewModel(graph, id) }
        val state by model.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val resources = LocalResources.current
        val current = state ?: return
        val name = current.style.displayName
        val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(StyleFile.MIME_TYPE)) { uri ->
            if (uri != null) model.export(uri, name, context.contentResolver)
        }
        StyleEditorScreen(
            current,
            EditorActions(
                back = ::back,
                edit = model::edit,
                save = { model.save() },
                activate = { model.activate() },
                rename = { value -> model.editAndSave { it.copy(name = value) } },
                duplicate = {
                    model.duplicate(resources.getString(IconsR.string.style_copy_name, name)) { copy ->
                        back()
                        open(Destination.Style(copy.id))
                    }
                },
                reset = { model.reset() },
                export = { export.launch("$name.json") },
                delete = { model.delete(::back) },
                addReferences = { model.addReferences(it) },
                removeReference = { model.removeReference(it) },
                prompt = model::prompt,
            ),
        )
    }

    @Composable
    fun Pack() {
        val model = viewModel { PackViewModel(graph) }
        val state by model.state.collectAsStateWithLifecycle()
        val activity: Activity? = LocalActivity.current
        val context = LocalContext.current
        val label = LocalResources.current.getString(IconsR.string.pack_label)
        LifecycleResumeEffect(Unit) {
            model.refresh()
            onPauseOrDispose {}
        }
        val export = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/vnd.android.package-archive"),
        ) { uri -> if (uri != null) model.export(uri, label, context.contentResolver) }
        val current = state ?: return
        PackScreen(
            current,
            PackActions(
                back = ::back,
                install = { model.buildAndInstall(label) { activity?.startActivity(it) } },
                export = { export.launch("oneOS-Icons.apk") },
                allowInstall = {
                    activity?.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()),
                    )
                },
                removeOldPack = {
                    activity?.startActivity(Intent(Intent.ACTION_DELETE, "package:${PackRepository.PACKAGE_NAME}".toUri()))
                },
                openThemePark = { model.openThemePark() },
                openStore = { model.openStore() },
            ),
        )
    }

    @Composable
    fun Settings() {
        val settings by graph.settings.settings.collectAsStateWithLifecycle(null)
        val scope = rememberCoroutineScope()
        SettingsScreen(
            settings ?: return,
            BuildConfig.VERSION_NAME,
            SettingsActions(
                openProvider = { open(Destination.Provider) },
                openLicenses = { open(Destination.Licenses) },
                update = { change: (AppSettings) -> AppSettings -> scope.launch { graph.settings.update(change) } },
            ),
        )
    }

    @Composable
    fun Provider() {
        val model = viewModel { ProviderViewModel(graph) }
        val state by model.state.collectAsStateWithLifecycle()
        ProviderScreen(state ?: return, providerActions(model), onConsent = { model.consent() }, onBack = ::back)
    }

    @Composable
    fun Scanner() {
        val model = viewModel { ProviderViewModel(graph) }
        val scope = rememberCoroutineScope()
        PairingScanner(
            onPaired = { pairing ->
                scope.launch {
                    model.pair(pairing).join()
                    back()
                }
            },
            onBack = ::back,
        )
    }

    @Composable
    fun Licenses() = LicensesScreen(onBack = ::back)

    @Composable
    private fun providerActions(model: ProviderViewModel): ProviderActions {
        val context = LocalContext.current
        return ProviderActions(
            select = model::select,
            saveKey = { model.saveKey(it) },
            removeKey = { model.removeKey() },
            selectModel = { model.selectModel(it) },
            selectQuality = { model.selectQuality(it) },
            scan = { open(Destination.Scanner) },
            pair = { model.pair(it) },
            removeBridge = { model.removeBridge() },
            check = model::check,
            signIn = {
                model.signIn()
                SignInService.start(context)
            },
            cancelSignIn = model::cancelSignIn,
            openSignIn = { it.openInBrowser(context) },
            signOut = model::signOut,
        )
    }
}
