package com.moneybalancer.app.scan

import kotlin.math.abs
import kotlin.math.hypot

/** Where a line of text is: a box that may be tilted. ([alongX], [alongY]) points along the line. */
internal class LineBox(
    val centreX: Float, val centreY: Float,
    val alongX: Float, val alongY: Float,
    val length: Float, val thickness: Float,
)

/** A pixel belongs to text when the model is at least this sure of it. */
private const val TEXT_PIXEL = 0.3f
/** A whole box needs this much on average, or it is a smudge. */
private const val TEXT_BOX = 0.5f
/** The model marks only the core of a line. This puts back the edges it leaves out. */
private const val GROW = 1.6f
private const val FEWEST_PIXELS = 12

/** Turns the model's map of how text-like each pixel is into boxes, one per line of text. */
internal fun findLines(map: FloatArray, width: Int, height: Int): List<LineBox> {
    val seen = BooleanArray(map.size)
    val queue = IntArray(map.size)
    val found = mutableListOf<LineBox>()
    val firstX = IntArray(height)
    val lastX = IntArray(height)
    for (start in map.indices) {
        if (seen[start] || map[start] < TEXT_PIXEL) continue
        var head = 0
        var tail = 0
        var sum = 0.0
        var top = height
        var bottom = -1
        queue[tail++] = start
        seen[start] = true
        while (head < tail) {
            val at = queue[head++]
            val x = at % width
            val y = at / width
            sum += map[at]
            // The search spreads outwards, so new rows appear at the top or the bottom edge only.
            if (y < top || y > bottom) {
                firstX[y] = x
                lastX[y] = x
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
            } else {
                if (x < firstX[y]) firstX[y] = x
                if (x > lastX[y]) lastX[y] = x
            }
            for (ny in maxOf(0, y - 1)..minOf(height - 1, y + 1)) for (nx in maxOf(0, x - 1)..minOf(width - 1, x + 1)) {
                val next = ny * width + nx
                if (!seen[next] && map[next] >= TEXT_PIXEL) {
                    seen[next] = true
                    queue[tail++] = next
                }
            }
        }
        if (tail < FEWEST_PIXELS || sum / tail < TEXT_BOX) continue
        val outline = (top..bottom).flatMap { y ->
            listOf(
                Point(firstX[y].toFloat(), y.toFloat()), Point(lastX[y] + 1f, y.toFloat()),
                Point(firstX[y].toFloat(), y + 1f), Point(lastX[y] + 1f, y + 1f),
            )
        }
        found += tightestBox(outline).grown()
    }
    return found
}

private fun LineBox.grown(): LineBox {
    val edge = length * thickness * GROW / (2 * (length + thickness))
    return LineBox(centreX, centreY, alongX, alongY, length + 2 * edge, thickness + 2 * edge)
}

private class Point(val x: Float, val y: Float)

/** The smallest box around the points, at whatever angle that is. One of its sides lies on the hull. */
private fun tightestBox(points: List<Point>): LineBox {
    val hull = hullOf(points)
    var best: LineBox? = null
    for (i in hull.indices) {
        val a = hull[i]
        val b = hull[(i + 1) % hull.size]
        val size = hypot(b.x - a.x, b.y - a.y)
        if (size < 1e-3f) continue
        var ux = (b.x - a.x) / size
        var uy = (b.y - a.y) / size
        // Along the line means left to right: the direction closest to level.
        if (abs(uy) > abs(ux)) { val t = ux; ux = -uy; uy = t }
        if (ux < 0) { ux = -ux; uy = -uy }
        var lowU = Float.MAX_VALUE; var highU = -Float.MAX_VALUE
        var lowV = Float.MAX_VALUE; var highV = -Float.MAX_VALUE
        for (p in hull) {
            val u = p.x * ux + p.y * uy
            val v = -p.x * uy + p.y * ux
            lowU = minOf(lowU, u); highU = maxOf(highU, u)
            lowV = minOf(lowV, v); highV = maxOf(highV, v)
        }
        val length = highU - lowU
        val thickness = highV - lowV
        if (best == null || length * thickness < best.length * best.thickness) {
            val u = (lowU + highU) / 2
            val v = (lowV + highV) / 2
            best = LineBox(u * ux - v * uy, u * uy + v * ux, ux, uy, length, thickness)
        }
    }
    return best!! // the points always enclose at least one pixel
}

private fun hullOf(points: List<Point>): List<Point> {
    val sorted = points.sortedWith(compareBy({ it.x }, { it.y }))
    fun half(from: List<Point>): List<Point> {
        val chain = ArrayList<Point>()
        for (p in from) {
            while (chain.size >= 2) {
                val a = chain[chain.size - 2]
                val b = chain[chain.size - 1]
                if ((b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x) > 0) break
                chain.removeAt(chain.size - 1)
            }
            chain += p
        }
        return chain.dropLast(1)
    }
    return half(sorted) + half(sorted.asReversed())
}
