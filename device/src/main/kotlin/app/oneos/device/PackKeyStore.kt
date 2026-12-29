package app.oneos.device

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.oneos.pack.PackSigningKey
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Calendar
import javax.security.auth.x500.X500Principal

/**
 * Hält den Signaturschlüssel des Icon-Packs im Android Keystore.
 *
 * Der Schlüssel lässt sich nicht auslesen und verschwindet mit der App. Ein danach gebautes Pack
 * kann ein älteres nicht aktualisieren, siehe [InstalledPacks.state].
 */
class PackKeyStore(private val alias: String = "icon-pack-signing") {
    private val keyStore: KeyStore by lazy { KeyStore.getInstance(PROVIDER).apply { load(null) } }

    fun load(): PackSigningKey? {
        val privateKey = keyStore.getKey(alias, null) as? PrivateKey ?: return null
        val encoded = keyStore.getCertificate(alias)?.encoded ?: return null
        // Neu eingelesen, damit die Prüfung der Signatur nicht über den Keystore läuft.
        val certificate = CertificateFactory.getInstance("X.509").generateCertificate(encoded.inputStream())
        return PackSigningKey(privateKey, certificate as X509Certificate)
    }

    @Synchronized
    fun loadOrCreate(): PackSigningKey = load() ?: run {
        create()
        checkNotNull(load()) { "Der Android Keystore hat keinen Schlüssel angelegt" }
    }

    private fun create() {
        val start = Calendar.getInstance()
        val end = Calendar.getInstance().apply { add(Calendar.YEAR, VALID_YEARS) }
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
            .setKeySize(2048)
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
            .setCertificateSubject(X500Principal("CN=oneOS Icon Pack"))
            .setCertificateSerialNumber(BigInteger.ONE)
            .setCertificateNotBefore(start.time)
            .setCertificateNotAfter(end.time)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, PROVIDER).run {
            initialize(spec)
            generateKeyPair()
        }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val VALID_YEARS = 40
    }
}
