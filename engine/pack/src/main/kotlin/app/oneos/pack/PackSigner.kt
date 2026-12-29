package app.oneos.pack

import com.android.apksig.ApkSigner
import java.io.File
import java.security.PrivateKey
import java.security.cert.X509Certificate

/** Schlüssel, mit dem ein Pack signiert wird. Er muss über die Lebenszeit des Packs gleich bleiben. */
class PackSigningKey(val privateKey: PrivateKey, val certificate: X509Certificate)

/** Signiert ein APK nach den Schemata v2 und v3. */
class PackSigner {
    fun sign(unsigned: File, signed: File, key: PackSigningKey) {
        val signer = ApkSigner.SignerConfig.Builder("oneos", key.privateKey, listOf(key.certificate)).build()
        ApkSigner.Builder(listOf(signer))
            .setInputApk(unsigned)
            .setOutputApk(signed)
            .setMinSdkVersion(PackManifest.MIN_SDK)
            .setV1SigningEnabled(false)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setCreatedBy("oneOS")
            .build()
            .sign()
    }
}
