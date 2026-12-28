package com.moneybalancer.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import com.moneybalancer.app.logic.TextPiece
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Enough for small print, and still small enough for a phone with little memory. */
internal const val MAX_SIDE = 2600

/** Finds the printed text in a photo. Runs on the phone; the models are let go again afterwards. */
suspend fun readText(context: Context, photo: Uri): List<TextPiece> = withContext(Dispatchers.Default) {
    val picture = loadPhoto(context, photo)
    fun model(name: String) = context.assets.open("reader/$name").use { it.readBytes() }
    BillReader(model("find.onnx"), model("read.onnx")).use { it.read(picture) }
}

private fun loadPhoto(context: Context, uri: Uri): Picture {
    fun open() = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open the photo")

    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, size) }
    val longest = maxOf(size.outWidth, size.outHeight)
    if (longest <= 0) throw IOException("Not a photo")
    val options = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        // Halved as often as possible first, then brought down to exactly the size wanted.
        inSampleSize = Integer.highestOneBit((longest / MAX_SIDE).coerceAtLeast(1))
        if (longest / inSampleSize > MAX_SIDE) {
            inScaled = true
            inDensity = longest / inSampleSize
            inTargetDensity = MAX_SIDE
        }
    }
    val bitmap = open().use { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("Not a photo")
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val picture = Picture(bitmap.width, bitmap.height, pixels)
    bitmap.recycle()

    val turn = open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) }
    return picture.turned(
        when (turn) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 1
            ExifInterface.ORIENTATION_ROTATE_180 -> 2
            ExifInterface.ORIENTATION_ROTATE_270 -> 3
            else -> 0
        },
    )
}
