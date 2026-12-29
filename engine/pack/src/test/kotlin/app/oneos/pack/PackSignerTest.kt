package app.oneos.pack

import app.oneos.model.LauncherKey
import com.android.apksig.ApkVerifier
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

class PackSignerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var key: PackSigningKey

    @Before
    fun loadDevelopmentKey() {
        val store = KeyStore.getInstance(File("../../signing/development.jks"), "development".toCharArray())
        key = PackSigningKey(
            store.getKey("development", "development".toCharArray()) as PrivateKey,
            store.getCertificate("development") as X509Certificate,
        )
    }

    @Test
    fun `signiertes Pack besteht die Prüfung nach v2 und v3`() {
        val signed = sign(build("a.apk"), "a-signed.apk")

        val result = ApkVerifier.Builder(signed).setMinCheckedPlatformVersion(PackManifest.MIN_SDK).build().verify()

        assertThat(result.errors).isEmpty()
        assertThat(result.isVerified).isTrue()
        assertThat(result.isVerifiedUsingV2Scheme).isTrue()
        assertThat(result.isVerifiedUsingV3Scheme).isTrue()
        assertThat(result.signerCertificates).containsExactly(key.certificate)
    }

    @Test
    fun `gleicher Inhalt ergibt die gleiche unsignierte Datei`() {
        assertThat(build("a.apk").readBytes()).isEqualTo(build("b.apk").readBytes())
    }

    private fun build(name: String): File = folder.newFile(name).also { file ->
        val spec = PackSpec(
            packageName = "app.oneos.test",
            label = "Test",
            versionCode = 1,
            versionName = "1",
            icons = listOf(PackIcon(LauncherKey("com.example", "com.example.Main"), "Beispiel") { ByteArray(64) }),
            packIcon = ByteArray(32),
        )
        PackBuilder().build(spec, file)
    }

    private fun sign(unsigned: File, name: String): File =
        File(folder.root, name).also { PackSigner().sign(unsigned, it, key) }
}
