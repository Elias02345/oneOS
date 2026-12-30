package app.oneos.device

import android.content.Context
import app.oneos.generation.codex.CodexArguments
import app.oneos.generation.codex.CodexProcess
import app.oneos.generation.codex.CodexRuntime
import app.oneos.generation.codex.LoopbackProxy
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.security.cert.Certificate
import java.util.Base64

/**
 * Startet die Codex CLI aus der APK. Android führt Programme nur aus dem Ordner der nativen Bibliotheken aus,
 * deshalb tragen sie dort Namen wie Bibliotheken.
 */
class BundledCodex(
    context: Context,
    private val trusted: () -> List<Certificate> = ::systemCertificates,
    private val extraArguments: List<String> = emptyList(),
) : CodexRuntime {
    private val programs = File(context.applicationInfo.nativeLibraryDir)
    private val codex = File(programs, "libcodex.so")
    private val scriptHost = File(programs, "libcodex_host.so")

    override val isAvailable: Boolean get() = codex.canExecute() && scriptHost.canExecute()

    /** Liegt im Bereich, den Android von Sicherungen ausnimmt. */
    override val home: File = File(context.noBackupFilesDir, "codex")

    override fun start(proxy: LoopbackProxy): CodexProcess {
        val temporary = File(home, "tmp").apply { mkdirs() }
        val certificates = File(home, "ca.pem").apply { writeText(trusted().joinToString("", transform = ::pem)) }
        val variables = mapOf(
            "HOME" to home.path,
            "CODEX_HOME" to home.path,
            "TMPDIR" to temporary.path,
            "PATH" to "/system/bin",
            "LANG" to "C.UTF-8",
            "HTTPS_PROXY" to proxy.address,
            "SSL_CERT_FILE" to certificates.path,
        )
        val host = launch(listOf(scriptHost.path) + CodexArguments.scriptHost(), variables - "HTTPS_PROXY")
        try {
            val address = CodexArguments.scriptHostAddress(host.inputStream.bufferedReader().readLine()) ?: throw IOException("Skript-Prozess fehlt")
            return Running(launch(listOf(codex.path) + CodexArguments.appServer(address) + extraArguments, variables), host)
        } catch (error: IOException) {
            host.destroyForcibly()
            throw error
        }
    }

    private fun launch(command: List<String>, variables: Map<String, String>): Process =
        ProcessBuilder(command).directory(home).apply {
            environment().clear()
            environment() += variables
            // Die Ausgabe kann Adressen und Kontodaten enthalten und gehört in kein Protokoll.
            redirectError(File("/dev/null"))
        }.start()

    private class Running(private val codex: Process, private val host: Process) : CodexProcess {
        override val input = codex.inputStream
        override val output = codex.outputStream

        override fun close() {
            listOf(codex, host).forEach { it.destroyForcibly().waitFor() }
        }
    }

    private fun pem(certificate: Certificate) =
        "-----BEGIN CERTIFICATE-----\n${Base64.getMimeEncoder().encodeToString(certificate.encoded)}\n-----END CERTIFICATE-----\n"

    private companion object {
        /** Nur die Stellen, denen Android selbst vertraut. Vom Nutzer installierte könnten die Verbindung mitlesen. */
        fun systemCertificates(): List<Certificate> = KeyStore.getInstance("AndroidCAStore").run {
            load(null)
            aliases().toList().filter { it.startsWith("system:") }.mapNotNull(::getCertificate)
        }
    }
}
