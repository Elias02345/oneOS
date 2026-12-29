package app.oneos.generation

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Führt den Aufruf aus und bricht ihn ab, wenn die Coroutine endet. */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, value, _ -> value.close() }
        }
    })
}

internal fun IOException.toProblem(unreachable: GenerationProblem): GenerationProblem = when (this) {
    is SocketTimeoutException, is InterruptedIOException -> GenerationProblem.TIMEOUT
    is UnknownHostException, is ConnectException, is NoRouteToHostException -> unreachable
    else -> GenerationProblem.SERVER_ERROR
}

/** Wartezeit aus `retry-after-ms` oder `retry-after` in Sekunden. */
internal fun Response.retryAfterMillis(): Long? =
    header("retry-after-ms")?.toDoubleOrNull()?.toLong()
        ?: header("retry-after")?.toDoubleOrNull()?.let { (it * 1000).toLong() }

/** Durchsucht Ursachen und unterdrückte Fehler. */
internal inline fun <reified T : Throwable> Throwable.involves(): Boolean {
    val pending = ArrayDeque(listOf(this))
    val seen = HashSet<Throwable>()
    while (pending.isNotEmpty()) {
        val current = pending.removeFirst()
        if (!seen.add(current)) continue
        if (current is T) return true
        current.cause?.let(pending::add)
        pending.addAll(current.suppressed)
    }
    return false
}
