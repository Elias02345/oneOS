package app.oneos.data

import android.content.Context
import androidx.room.Room
import app.oneos.device.BundledCodex
import app.oneos.device.Connectivity
import app.oneos.device.LauncherAppSource
import app.oneos.device.PackInstaller
import app.oneos.device.PackKeyStore
import app.oneos.device.ThemePark
import app.oneos.device.WallpaperSource
import app.oneos.generation.codex.CodexClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Alle langlebigen Objekte der App. Es gibt genau eine Instanz, sie gehört der Application. */
class AppGraph(context: Context, scheduler: BatchScheduler, version: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val database = Room.databaseBuilder(context, OneOsDatabase::class.java, "oneos.db").build()

    val files = ImageFiles(context)
    val secrets = SecretStore(context)
    val settings = SettingsRepository(context)
    val references = ReferenceRepository(database.references(), files, context.contentResolver)
    val styles = StyleRepository(database.styles(), settings, references)
    val icons = IconRepository(database.icons(), database.versions(), files, LauncherAppSource(context))
    private val codex = CodexClient(BundledCodex(context), CodexAccounts(secrets), scope, version)
    val chatGpt = ChatGptSignIn(codex, scope)
    val providers = ProviderFactory(settings, secrets, codex)
    val batches = BatchRepository(
        batches = database.batches(),
        versions = database.versions(),
        icons = icons,
        styles = styles,
        settings = settings,
        providers = providers,
        files = files,
        references = references,
        scheduler = scheduler,
        online = Connectivity(context).online,
    )
    val packs = PackRepository(context, icons, PackKeyStore())
    val installer = PackInstaller(context)
    val themePark = ThemePark(context)
    val wallpaper = WallpaperSource(context)
}

/** Umgesetzt von der Application, damit Hintergrundarbeit an den Graphen kommt. */
interface GraphOwner {
    val graph: AppGraph
}
