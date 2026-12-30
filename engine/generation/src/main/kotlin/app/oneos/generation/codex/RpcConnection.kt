package app.oneos.generation.codex

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

internal class RpcEvent(val method: String, val params: JsonObject)

/** Codex hat die Anfrage beantwortet, aber abgelehnt. Der Text der Gegenstelle bleibt draußen. */
internal class RpcRejected(val code: Long?) : IOException("Anfrage abgelehnt")

internal class RpcClosed : IOException("Codex wurde beendet")

/** Spricht das Zeilenprotokoll des Codex App-Servers: je Zeile eine Nachricht im JSON-RPC-Format. */
internal class RpcConnection(input: InputStream, private val output: OutputStream) {
    private val ids = AtomicLong()
    private val waiting = ConcurrentHashMap<Long, CompletableDeferred<JsonElement>>()
    private val listeners = CopyOnWriteArraySet<Channel<RpcEvent>>()

    @Volatile
    var isOpen = true
        private set

    init {
        thread(isDaemon = true, name = "codex-reader") {
            try {
                input.bufferedReader().forEachLine(::receive)
            } catch (_: IOException) {
                // Der Prozess ist weg, das meldet close an alle Wartenden.
            } finally {
                close()
            }
        }
    }

    suspend fun call(method: String, params: JsonObject = JsonObject(emptyMap())): JsonObject {
        val id = ids.incrementAndGet()
        val answer = CompletableDeferred<JsonElement>()
        waiting[id] = answer
        try {
            send(
                buildJsonObject {
                    put("id", id)
                    put("method", method)
                    put("params", params)
                },
            )
            // close könnte vor dem Eintragen gelaufen sein.
            if (!isOpen) throw RpcClosed()
            return answer.await() as? JsonObject ?: JsonObject(emptyMap())
        } finally {
            waiting.remove(id)
        }
    }

    suspend fun notify(method: String) = send(buildJsonObject { put("method", method) })

    /** Sammelt alle Meldungen ab jetzt, damit zwischen Auftrag und erster Meldung nichts verloren geht. */
    suspend fun <T> listen(block: suspend (ReceiveChannel<RpcEvent>) -> T): T {
        val channel = Channel<RpcEvent>(Channel.UNLIMITED)
        listeners += channel
        try {
            if (!isOpen) throw RpcClosed()
            return block(channel)
        } finally {
            listeners -= channel
            channel.cancel()
        }
    }

    private suspend fun send(message: JsonObject) = withContext(Dispatchers.IO) { write(message) }

    private fun write(message: JsonObject) {
        val line = (message.toString() + "\n").toByteArray()
        synchronized(output) {
            output.write(line)
            output.flush()
        }
    }

    private fun receive(line: String) {
        val message = try {
            Json.parseToJsonElement(line) as? JsonObject
        } catch (_: SerializationException) {
            null
        } ?: return
        val method = (message["method"] as? JsonPrimitive)?.contentOrNull
        val id = message["id"]
        when {
            method != null && id != null && id !is JsonNull -> refuse(id)
            method != null -> {
                val event = RpcEvent(method, message["params"] as? JsonObject ?: JsonObject(emptyMap()))
                listeners.forEach { it.trySend(event) }
            }
            else -> {
                val answer = (id as? JsonPrimitive)?.longOrNull?.let(waiting::get) ?: return
                val error = message["error"] as? JsonObject
                if (error == null) {
                    answer.complete(message["result"] ?: JsonNull)
                } else {
                    answer.completeExceptionally(RpcRejected((error["code"] as? JsonPrimitive)?.longOrNull))
                }
            }
        }
    }

    /** Codex fragt nach Freigaben für Befehle und Dateien. Ein Bildauftrag braucht keine davon. */
    private fun refuse(id: JsonElement) = try {
        write(
            buildJsonObject {
                put("id", id)
                putJsonObject("error") {
                    put("code", METHOD_NOT_FOUND)
                    put("message", "not supported")
                }
            },
        )
    } catch (_: IOException) {
        close()
    }

    private fun close() {
        isOpen = false
        waiting.values.forEach { it.completeExceptionally(RpcClosed()) }
        listeners.forEach { it.close(RpcClosed()) }
    }

    private companion object {
        const val METHOD_NOT_FOUND = -32601
    }
}
