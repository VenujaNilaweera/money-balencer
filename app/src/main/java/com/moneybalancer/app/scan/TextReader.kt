package com.moneybalancer.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.moneybalancer.app.logic.TextPiece
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Long enough for small print, small enough for a phone with little memory. */
private const val MAX_SIDE = 2400

/** Finds the printed text in a photo. Runs on the phone, with no connection. */
suspend fun readText(context: Context, photo: Uri): List<TextPiece> {
    val bitmap = withContext(Dispatchers.IO) { loadPhoto(context, photo) }
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    val text = try {
        suspendCancellableCoroutine { done ->
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { done.resume(it) }
                .addOnFailureListener { done.resumeWithException(it) }
        }
    } finally {
        recognizer.close()
    }
    return straighten(text.textBlocks.flatMap { it.lines })
}

private fun loadPhoto(context: Context, uri: Uri): Bitmap {
    fun open() = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open photo")

    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, size) }
    val options = BitmapFactory.Options()
    options.inSampleSize = 1
    while (maxOf(size.outWidth, size.outHeight) / options.inSampleSize > MAX_SIDE) options.inSampleSize *= 2
    val bitmap = open().use { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("Not a photo")

    val turn = open().use {
        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
    }
    val matrix = Matrix().apply { postRotate(turn) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

/** Undoes the tilt of a hand-held photo, so words printed on one line share one height. */
private fun straighten(lines: List<Text.Line>): List<TextPiece> {
    if (lines.isEmpty()) return emptyList()
    val tilt = Math.toRadians(-lines.map { it.angle.toDouble() }.sorted()[lines.size / 2])
    return lines.mapNotNull { line ->
        val corners = line.cornerPoints ?: return@mapNotNull null
        val xs = corners.map { (it.x * cos(tilt) - it.y * sin(tilt)).toFloat() }
        val ys = corners.map { (it.x * sin(tilt) + it.y * cos(tilt)).toFloat() }
        TextPiece(line.text, xs.min(), ys.min(), xs.max(), ys.max())
    }
}
