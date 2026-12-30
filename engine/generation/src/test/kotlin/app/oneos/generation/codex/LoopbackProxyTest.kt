package app.oneos.generation.codex

import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.Base64
import kotlin.concurrent.thread

class LoopbackProxyTest {
    private val target = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
    private var requested: String? = null
    private val proxy = LoopbackProxy { host, port ->
        requested = "$host:$port"
        if (host.startsWith("down")) throw IOException("aus")
        Socket("127.0.0.1", target.localPort)
    }
    private val address = URI(proxy.address)

    @After
    fun close() {
        proxy.close()
        target.close()
    }

    private fun send(host: String, credentials: String? = address.userInfo): Pair<Socket, String> {
        val socket = Socket("127.0.0.1", address.port).apply { soTimeout = 5_000 }
        val login = credentials?.let { "Proxy-Authorization: Basic ${Base64.getEncoder().encodeToString(it.toByteArray())}\r\n" }.orEmpty()
        socket.getOutputStream().write("CONNECT $host HTTP/1.1\r\nHost: $host\r\n$login\r\n".toByteArray())
        val header = StringBuilder()
        while (!header.endsWith("\r\n\r\n")) header.append(socket.getInputStream().read().toChar())
        return socket to header.lines().first()
    }

    @Test
    fun `leitet mit Passwort zu OpenAI durch`() {
        thread(isDaemon = true) { target.accept().use { it.getOutputStream().write(it.getInputStream().read() + 1) } }
        val (socket, status) = send("chatgpt.com:443")
        assertThat(status).contains("200")
        assertThat(requested).isEqualTo("chatgpt.com:443")
        socket.getOutputStream().write(7)
        assertThat(socket.getInputStream().read()).isEqualTo(8)
    }

    @Test
    fun `weist andere Apps ohne Passwort ab`() {
        assertThat(send("chatgpt.com:443", credentials = null).second).contains("407")
        assertThat(send("chatgpt.com:443", credentials = "oneos:falsch").second).contains("407")
        assertThat(requested).isNull()
    }

    @Test
    fun `erlaubt nur Server von OpenAI`() {
        for (host in listOf("example.com:443", "evilopenai.com:443", "openai.com.example.com:443", "chatgpt.com:80", "127.0.0.1:443")) {
            assertThat(send(host).second).contains("403")
        }
        assertThat(requested).isNull()
        assertThat(LoopbackProxy.isAllowed("auth.openai.com")).isTrue()
    }

    @Test
    fun `merkt sich fehlende Verbindung`() {
        assertThat(send("down.openai.com:443").second).contains("502")
        assertThat(proxy.isUnreachable).isTrue()
        send("chatgpt.com:443")
        assertThat(proxy.isUnreachable).isFalse()
    }
}
