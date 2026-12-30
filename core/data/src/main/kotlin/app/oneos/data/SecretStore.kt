package app.oneos.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.util.AtomicFile
import app.oneos.generation.Secret
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Speichert Zugangsdaten verschlüsselt. Der Schlüssel dazu liegt im Android Keystore und verlässt das Gerät nicht.
 * Die Dateien liegen im Bereich, den Android von Sicherungen ausnimmt.
 */
class SecretStore(context: Context) {
    private val directory = File(context.noBackupFilesDir, "secrets").apply { mkdirs() }

    private val changes = MutableStateFlow(0)

    /** Zählt hoch, sobald sich Zugangsdaten ändern. Die Daten selbst gelangen nie in einen beobachteten Zustand. */
    val revision: StateFlow<Int> = changes

    fun write(name: String, secret: Secret?) {
        if (secret == null) file(name).delete() else encrypt(file(name), secret)
        changes.update { it + 1 }
    }

    private fun encrypt(file: File, secret: Secret) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val content = cipher.iv + cipher.doFinal(secret.reveal().toByteArray())
        val target = AtomicFile(file)
        val stream = target.startWrite()
        try {
            stream.write(content)
            target.finishWrite(stream)
        } catch (error: IOException) {
            target.failWrite(stream)
            throw error
        }
    }

    /** Liefert `null`, wenn nichts gespeichert ist oder der Schlüssel des Geräts nicht mehr passt. */
    fun read(name: String): Secret? {
        val file = file(name)
        if (!file.exists()) return null
        return try {
            val content = file.readBytes()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, content, 0, IV_BYTES))
            Secret(String(cipher.doFinal(content, IV_BYTES, content.size - IV_BYTES)))
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun file(name: String) = File(directory, name)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(spec)
            generateKey()
        }
    }

    companion object {
        const val OPENAI_KEY = "openai"
        const val BRIDGE = "bridge"
        const val CODEX = "codex"
        private const val PROVIDER = "AndroidKeyStore"
        private const val ALIAS = "credentials"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
        private const val IV_BYTES = 12
    }
}
