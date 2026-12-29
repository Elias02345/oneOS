package app.oneos.settings

import app.oneos.generation.BridgePairing
import com.google.common.truth.Truth.assertThat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Test

class QrReaderTest {
    private val link = "oneos-bridge://pair?address=https://192.168.178.20:8787&token=${"aB3_-".repeat(9)}&fingerprint=${"0f".repeat(32)}"

    /** Kamerabild mit [padding] ungenutzten Bytes je Zeile, wie es viele Geräte liefern. */
    private fun frame(content: String, padding: Int): Triple<ByteArray, Int, Int> {
        val code = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 420, 420, mapOf(EncodeHintType.MARGIN to 2))
        val width = 640
        val height = 480
        val stride = width + padding
        val image = ByteArray(stride * height) { 0x70 }
        for (y in 0 until code.height) for (x in 0 until code.width) {
            image[(y + 30) * stride + x + 110] = if (code.get(x, y)) 0x18 else 0xE8.toByte()
        }
        return Triple(image, stride, height)
    }

    @Test
    fun `liest die Kopplung aus einem Kamerabild`() {
        for (padding in listOf(0, 64)) {
            val (image, stride, height) = frame(link, padding)
            val text = QrReader().read(image, stride, stride - padding, height)
            val pairing = checkNotNull(BridgePairing.parse(checkNotNull(text)))
            assertThat(pairing.address).isEqualTo("https://192.168.178.20:8787")
            assertThat(pairing.fingerprint).isEqualTo("0f".repeat(32))
        }
    }

    @Test
    fun `Bild ohne Code ergibt nichts`() {
        assertThat(QrReader().read(ByteArray(640 * 480), 640, 640, 480)).isNull()
    }
}
