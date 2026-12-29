package app.oneos.data

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

internal object ByteArrayPng {
    fun encode(bitmap: Bitmap): ByteArray = ByteArrayOutputStream().use {
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        it.toByteArray()
    }
}
