package app.oneos.generation.codex

import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** Startet die mitgelieferte Codex CLI. Die Umsetzung kennt das Gerät. */
interface CodexRuntime {
    /** Falsch, wenn für den Prozessor dieses Geräts keine Fassung beiliegt. */
    val isAvailable: Boolean

    /** Ordner mit der Anmeldung und dem Stand der CLI. */
    val home: File

    /** Startet die CLI als App-Server über Ein- und Ausgabe. Verbindungen laufen über [proxy]. */
    fun start(proxy: LoopbackProxy): CodexProcess
}

interface CodexProcess : AutoCloseable {
    val input: InputStream
    val output: OutputStream
}

/** Startparameter, die nicht vom Gerät abhängen. */
object CodexArguments {
    /** Werkzeuge, die ein Bildauftrag nicht braucht. */
    private val disabled = listOf(
        "shell_tool", "unified_exec", "shell_snapshot", "apps", "plugins", "hooks", "multi_agent", "goals", "sleep_tool",
        "browser_use", "browser_use_external", "browser_use_full_cdp_access", "in_app_browser", "computer_use",
    )

    private val settings = listOf(
        "analytics.enabled=false",
        "cli_auth_credentials_store=\"file\"",
        "web_search=\"disabled\"",
    )

    fun appServer(scriptHost: String): List<String> =
        listOf("app-server", "--stdio", "--code-mode-host", scriptHost) +
            disabled.flatMap { listOf("--disable", it) } + settings.flatMap { listOf("-c", it) }

    /** Aktuelle Modelle rufen Werkzeuge über kleine Skripte auf, die ein eigener Prozess ausführt. */
    fun scriptHost(): List<String> = listOf("--listen", "grpc://127.0.0.1:0")

    private val address = Regex("http://127\\.0\\.0\\.1:\\d+")

    /** Der Skript-Prozess nennt in der ersten Zeile, unter welcher Adresse er bereitsteht. */
    fun scriptHostAddress(line: String?): String? = line?.trim()?.takeIf(address::matches)
}
