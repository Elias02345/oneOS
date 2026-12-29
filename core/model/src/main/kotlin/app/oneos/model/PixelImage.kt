package app.oneos.model

/** Bild im Format von `Bitmap.getPixels`: ARGB, 8 Bit pro Kanal, Alpha nicht eingerechnet. */
class PixelImage(val width: Int, val height: Int, val pixels: IntArray = IntArray(width * height)) {
    init {
        require(width > 0 && height > 0) { "Bild ohne Fläche" }
        require(pixels.size == width * height) { "Pixelzahl passt nicht zur Größe" }
    }

    fun alphaAt(x: Int, y: Int): Int = pixels[y * width + x] ushr 24
}
