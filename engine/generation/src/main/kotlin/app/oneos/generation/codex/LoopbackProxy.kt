package app.oneos.generation.codex

import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * Verbindet Codex mit OpenAI. Die CLI ist statisch gebunden und findet auf Android keinen Nameserver,
 * deshalb löst die App die Adressen auf. Der Inhalt bleibt Ende zu Ende verschlüsselt.
 *
 * Andere Apps erreichen den Port ebenfalls. Ohne das Passwort dieser Sitzung kommen sie nicht durch,
 * und erlaubt sind nur die Server von OpenAI.
 */
class LoopbackProxy(
    private val connect: (host: String, port: Int) -> Socket = { host, port ->
        Socket().apply { connect(InetSocketAddress(InetAddress.getByName(host), port), CONNECT_MILLIS) }
    },
) : AutoCloseable {
    private val password = ByteArray(24).also(SecureRandom()::nextBytes).let(Base64.getUrlEncoder().withoutPadding()::encodeToString)
    private val expected = "Basic " + Base64.getEncoder().encodeToString("$USER:$password".toByteArray())
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val open: MutableSet<Socket> = ConcurrentHashMap.newKeySet()

    val address: String = "http://$USER:$password@127.0.0.1:${server.localPort}"

    /** Wahr, wenn der letzte Versuch keinen Server erreicht hat. */
    @Volatile
    var isUnreachable = false
        private set

    init {
        thread(isDaemon = true, name = "codex-proxy") {
            while (!server.isClosed) {
                val client = try {
                    server.accept()
                } catch (_: SocketException) {
                    break
                }
                thread(isDaemon = true, name = "codex-proxy-client") { client.guarded(::serve) }
            }
        }
    }

    private fun serve(client: Socket) {
        client.soTimeout = HEADER_MILLIS
        val lines = readHeader(client.getInputStream()) ?: return
        val (method, target) = lines.first().split(' ').takeIf { it.size == 3 } ?: return client.answer("400 Bad Request")
        val authorized = lines.drop(1).any { line ->
            line.substringBefore(':').trim().equals("Proxy-Authorization", ignoreCase = true) && line.substringAfter(':').trim() == expected
        }
        if (!authorized) return client.answer("407 Proxy Authentication Required", "Proxy-Authenticate: Basic realm=\"oneOS\"\r\n")
        val host = target.substringBeforeLast(':').lowercase()
        val port = target.substringAfterLast(':').toIntOrNull()
        if (method != "CONNECT" || port != HTTPS || !isAllowed(host)) return client.answer("403 Forbidden")

        val remote = try {
            connect(host, port)
        } catch (_: IOException) {
            isUnreachable = true
            return client.answer("502 Bad Gateway")
        }
        isUnreachable = false
        remote.guarded {
            client.soTimeout = 0
            client.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
            val back = thread(isDaemon = true, name = "codex-proxy-back") { forward(remote, client) }
            forward(client, remote)
            back.join()
        }
    }

    private fun forward(from: Socket, to: Socket) {
        try {
            from.getInputStream().copyTo(to.getOutputStream())
            to.shutdownOutput()
        } catch (_: IOException) {
            // Eine Seite hat aufgelegt, dann endet auch die andere.
            from.closeQuietly()
            to.closeQuietly()
        }
    }

    private fun Socket.guarded(block: (Socket) -> Unit) {
        open += this
        try {
            if (!server.isClosed) block(this)
        } catch (_: IOException) {
            // Verbindungsabbrüche behandelt Codex selbst.
        } finally {
            open -= this
            closeQuietly()
        }
    }

    private fun Socket.answer(status: String, header: String = "") =
        getOutputStream().write("HTTP/1.1 $status\r\n${header}Content-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())

    private fun Socket.closeQuietly() = try {
        close()
    } catch (_: IOException) {
        // Schon zu.
    }

    /** Liest genau bis zur Leerzeile, denn danach beginnt bereits die verschlüsselte Verbindung. */
    private fun readHeader(input: InputStream): List<String>? {
        val header = StringBuilder()
        while (!header.endsWith("\r\n\r\n")) {
            val next = input.read()
            if (next < 0 || header.length > MAX_HEADER) return null
            header.append(next.toChar())
        }
        return header.trimEnd().split("\r\n")
    }

    override fun close() {
        server.close()
        open.forEach { it.closeQuietly() }
    }

    internal companion object {
        private const val USER = "oneos"
        private const val HTTPS = 443
        private const val MAX_HEADER = 8_192
        private const val CONNECT_MILLIS = 15_000
        private const val HEADER_MILLIS = 15_000
        private val DOMAINS = listOf("openai.com", "chatgpt.com")

        fun isAllowed(host: String): Boolean = DOMAINS.any { host == it || host.endsWith(".$it") }
    }
}
