import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ArchiveOperations
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import javax.inject.Inject

/**
 * Holt die Programme der Codex CLI aus dem offiziellen npm-Paket und legt sie als native Bibliotheken ab.
 *
 * Es gibt sie nur für ARM mit 64 Bit. Die Fassung für x86 nutzt Systemaufrufe, die Android Apps verbietet.
 */
@DisableCachingByDefault(because = "Entpacken ist schneller als ein Cache mit Hunderten Megabyte")
abstract class ExtractCodex : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val archive: ConfigurableFileCollection

    @get:Input
    abstract val version: Property<String>

    /** App und Bridge nutzen dieselbe Fassung, die Prüfsummen stehen in der Lock-Datei der Bridge. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val lockFile: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    @get:Inject
    abstract val packages: ArchiveOperations

    @TaskAction
    fun extract() {
        files.delete { delete(output) }
        output.get().asFile.mkdirs()
        val file = archive.singleOrNull() ?: return
        verify(file)
        files.copy {
            from(packages.tarTree(packages.gzip(file))) {
                include("package/vendor/*/bin/codex", "package/vendor/*/bin/codex-code-mode-host")
                eachFile { path = "arm64-v8a/${PROGRAMS.getValue(name)}" }
                includeEmptyDirs = false
            }
            into(output)
        }
    }

    private fun checksum(): String {
        val entry = Regex("${Regex.escape("codex-${version.get()}-$PLATFORM.tgz")}\",\\s+\"integrity\": \"sha512-([^\"]+)")
        return entry.find(lockFile.get().asFile.readText())?.groupValues?.get(1)
            ?: throw GradleException("bridge/package-lock.json enthält Codex ${version.get()} für $PLATFORM nicht")
    }

    private fun verify(file: File) {
        val digest = MessageDigest.getInstance("SHA-512")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        if (Base64.getEncoder().encodeToString(digest.digest()) != checksum()) {
            throw GradleException("Die Prüfsumme von ${file.name} passt nicht")
        }
    }

    companion object {
        const val PLATFORM = "linux-arm64"

        private val PROGRAMS = mapOf("codex" to "libcodex.so", "codex-code-mode-host" to "libcodex_host.so")
    }
}
