package app.oneos.generation

import java.net.URI
import java.net.URISyntaxException

/** Verbindungsdaten einer Codex-Bridge, wie sie der QR-Code enthält. */
class BridgePairing(
    /** Adresse ohne abschließenden Schrägstrich, immer mit `https`. */
    val address: String,
    val token: Secret,
    /** SHA-256 des Serverzertifikats als Hex. `null`, wenn die Bridge hinter einem öffentlichen Zertifikat liegt. */
    val fingerprint: String?,
) {
    fun toUri(): String = buildString {
        append(SCHEME).append("://pair?address=").append(address).append("&token=").append(token.reveal())
        fingerprint?.let { append("&fingerprint=").append(it) }
    }

    override fun toString(): String = "BridgePairing($address)"

    companion object {
        const val SCHEME = "oneos-bridge"
        private val tokenPattern = Regex("[A-Za-z0-9_-]{32,128}")
        private val fingerprintPattern = Regex("[0-9a-f]{64}")

        /** Liefert `null`, wenn der Text keine gültige Kopplung beschreibt. */
        fun parse(text: String): BridgePairing? {
            val trimmed = text.trim()
            if (!trimmed.startsWith("$SCHEME://pair?")) return null
            val values = trimmed.substringAfter('?').split('&').associate {
                it.substringBefore('=') to it.substringAfter('=', "")
            }
            return create(values["address"].orEmpty(), values["token"].orEmpty(), values["fingerprint"].orEmpty())
        }

        /** Für die Eingabe von Hand. */
        fun create(address: String, token: String, fingerprint: String): BridgePairing? {
            val cleanAddress = address.trim().trimEnd('/')
            val cleanFingerprint = fingerprint.filter { it != ':' && !it.isWhitespace() }.lowercase()
            val uri = try {
                URI(cleanAddress)
            } catch (_: URISyntaxException) {
                return null
            }
            val validAddress = uri.scheme == "https" && !uri.host.isNullOrEmpty() && uri.userInfo == null
            if (!validAddress || !tokenPattern.matches(token.trim())) return null
            if (cleanFingerprint.isNotEmpty() && !fingerprintPattern.matches(cleanFingerprint)) return null
            return BridgePairing(cleanAddress, Secret(token.trim()), cleanFingerprint.ifEmpty { null })
        }
    }
}
