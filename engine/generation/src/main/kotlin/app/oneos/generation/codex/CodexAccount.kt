package app.oneos.generation.codex

import app.oneos.generation.Secret
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Angemeldetes ChatGPT-Konto. [login] ist die Datei, in der Codex seine Anmeldung ablegt. */
class CodexAccount(val email: String?, val plan: String?, val login: Secret) {
    @Serializable
    private class Stored(val email: String?, val plan: String?, val login: String)

    fun toSecret() = Secret(Json.encodeToString(Stored.serializer(), Stored(email, plan, login.reveal())))

    companion object {
        fun parse(secret: Secret): CodexAccount? = try {
            Json.decodeFromString(Stored.serializer(), secret.reveal()).let { CodexAccount(it.email, it.plan, Secret(it.login)) }
        } catch (_: SerializationException) {
            null
        }
    }
}

/** Verschlüsselte Ablage der Anmeldung. */
interface CodexAccountStore {
    fun read(): CodexAccount?

    fun write(account: CodexAccount?)
}
