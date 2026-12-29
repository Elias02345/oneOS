package app.oneos

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.oneos.data.SecretStore
import app.oneos.generation.Secret
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SecretStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = SecretStore(context)
    private val name = "test"

    @After
    fun clean() = store.write(name, null)

    @Test
    fun secretIsReadableOnlyThroughKeystore() {
        store.write(name, Secret("sk-geheim-123"))

        assertThat(store.read(name)?.reveal()).isEqualTo("sk-geheim-123")
        val file = File(context.noBackupFilesDir, "secrets/$name")
        assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).doesNotContain("geheim")
    }

    @Test
    fun removedAndDamagedSecretsReadAsMissing() {
        store.write(name, Secret("sk-geheim-123"))
        File(context.noBackupFilesDir, "secrets/$name").writeBytes(ByteArray(40) { 7 })
        assertThat(store.read(name)).isNull()

        store.write(name, null)
        assertThat(store.read(name)).isNull()
    }
}
