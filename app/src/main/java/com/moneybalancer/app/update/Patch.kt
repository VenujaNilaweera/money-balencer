package com.moneybalancer.app.update

import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

private const val PIECE = 64 * 1024

/**
 * Puts the new version together from the [installed] one and a small [patch] that holds only what changed.
 * tools/make_patch.py writes the patch and describes its format. Throws when the patch is for another
 * file or the result isn't exactly the version that was meant.
 */
internal fun applyPatch(installed: File, patch: File, result: File) {
    DataInputStream(patch.inputStream().buffered(PIECE)).use { file ->
        val magic = ByteArray(4).also(file::readFully)
        if (!magic.contentEquals("MBP1".toByteArray())) throw IOException("Not a patch")
        val oldSum = ByteArray(32).also(file::readFully)
        val newSum = ByteArray(32).also(file::readFully)
        if (!installed.sha256().contentEquals(oldSum)) throw IOException("The patch is for another version")

        val sum = MessageDigest.getInstance("SHA-256")
        val piece = ByteArray(PIECE)
        RandomAccessFile(installed, "r").use { old ->
            result.outputStream().use { out ->
                val steps = DataInputStream(GZIPInputStream(file, PIECE))
                while (true) {
                    when (steps.read()) {
                        0 -> break
                        1 -> {
                            old.seek(steps.readLong())
                            copy(steps.readLong(), piece, out, sum) { most -> old.read(piece, 0, most) }
                        }
                        2 -> copy(steps.readLong(), piece, out, sum) { most -> steps.read(piece, 0, most) }
                        else -> throw IOException("The patch is cut short")
                    }
                }
            }
        }
        if (!sum.digest().contentEquals(newSum)) throw IOException("The patch didn't lead to the new version")
    }
}

private inline fun copy(length: Long, piece: ByteArray, out: OutputStream, sum: MessageDigest, read: (Int) -> Int) {
    var left = length
    while (left > 0) {
        val size = read(minOf(left, piece.size.toLong()).toInt())
        if (size < 0) throw EOFException()
        out.write(piece, 0, size)
        sum.update(piece, 0, size)
        left -= size
    }
}

internal fun File.sha256(): ByteArray = inputStream().use(InputStream::sha256)

private fun InputStream.sha256(): ByteArray {
    val sum = MessageDigest.getInstance("SHA-256")
    val piece = ByteArray(PIECE)
    while (true) {
        val size = read(piece)
        if (size < 0) return sum.digest()
        sum.update(piece, 0, size)
    }
}

internal fun ByteArray.asHex() = joinToString("") { "%02x".format(it) }
