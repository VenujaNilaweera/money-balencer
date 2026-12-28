package com.moneybalancer.app.scan

import kotlin.math.roundToInt

/** A photo as plain colour numbers, one per pixel, row by row. */
class Picture(val width: Int, val height: Int, val pixels: IntArray) {

    /** Turned clockwise by [quarters] quarter turns. */
    fun turned(quarters: Int): Picture = when (quarters.mod(4)) {
        0 -> this
        2 -> Picture(width, height, IntArray(pixels.size) { pixels[pixels.size - 1 - it] })
        else -> {
            val clockwise = quarters.mod(4) == 1
            val out = IntArray(pixels.size)
            for (y in 0 until height) for (x in 0 until width) {
                val toX = if (clockwise) height - 1 - y else y
                val toY = if (clockwise) x else width - 1 - x
                out[toY * height + toX] = pixels[y * width + x]
            }
            Picture(height, width, out)
        }
    }

    /**
     * Fills [out] with this picture's colours at [toWidth] by [toHeight], as the models want them: blue,
     * green and red one after the other, each from -1 to 1. [placeX] and [placeY] say where in the
     * picture a point of the result comes from; [step] is how far apart those places are.
     */
    inline fun sample(
        out: java.nio.FloatBuffer, toWidth: Int, toHeight: Int, step: Float,
        placeX: (Float, Float) -> Float, placeY: (Float, Float) -> Float,
    ) {
        // When shrinking, a few places are averaged, so thin strokes don't fall between them.
        val grid = step.roundToInt().coerceIn(1, 4)
        val all = toWidth * toHeight
        for (y in 0 until toHeight) for (x in 0 until toWidth) {
            var red = 0f
            var green = 0f
            var blue = 0f
            for (i in 0 until grid) for (j in 0 until grid) {
                val atX = x + (i + 0.5f) / grid
                val atY = y + (j + 0.5f) / grid
                val fromX = (placeX(atX, atY) - 0.5f).coerceIn(0f, width - 1f)
                val fromY = (placeY(atX, atY) - 0.5f).coerceIn(0f, height - 1f)
                val left = fromX.toInt()
                val top = fromY.toInt()
                val right = if (left + 1 < width) left + 1 else left
                val bottom = if (top + 1 < height) top + 1 else top
                val dx = fromX - left
                val dy = fromY - top
                val a = pixels[top * width + left]
                val b = pixels[top * width + right]
                val c = pixels[bottom * width + left]
                val d = pixels[bottom * width + right]
                val wa = (1 - dx) * (1 - dy)
                val wb = dx * (1 - dy)
                val wc = (1 - dx) * dy
                val wd = dx * dy
                red += (a shr 16 and 255) * wa + (b shr 16 and 255) * wb + (c shr 16 and 255) * wc + (d shr 16 and 255) * wd
                green += (a shr 8 and 255) * wa + (b shr 8 and 255) * wb + (c shr 8 and 255) * wc + (d shr 8 and 255) * wd
                blue += (a and 255) * wa + (b and 255) * wb + (c and 255) * wc + (d and 255) * wd
            }
            val share = 1f / (grid * grid * 127.5f)
            val at = y * toWidth + x
            out.put(at, blue * share - 1f)
            out.put(all + at, green * share - 1f)
            out.put(2 * all + at, red * share - 1f)
        }
    }
}
