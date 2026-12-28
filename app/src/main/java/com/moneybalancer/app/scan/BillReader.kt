package com.moneybalancer.app.scan

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.moneybalancer.app.logic.TextPiece
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Finds and reads the printed text in a picture, on the phone, with two small models: one marks where
 * lines of text are, the other reads one line at a time. They are PP-OCRv6 by the PaddleOCR authors;
 * tools/reader/build_reader.py prepares them.
 *
 * Both take memory only while this is open, so close it as soon as the bill has been read.
 */
class BillReader(finder: ByteArray, reader: ByteArray) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        // Two cores stay free for the screen, or a slow phone would stop answering while it reads.
        setIntraOpNumThreads((Runtime.getRuntime().availableProcessors() - 2).coerceIn(1, 4))
        addConfigEntry("session.intra_op.allow_spinning", "0") // threads sleep while they wait, which saves battery
        setCPUArenaAllocator(false) // gives memory back after each step instead of holding on to it
        setMemoryPatternOptimization(false)
    }
    private val find = environment.createSession(finder, options)
    private val read = environment.createSession(reader, options)

    override fun close() {
        read.close()
        find.close()
        options.close()
    }

    fun read(photo: Picture): List<TextPiece> {
        var picture = photo
        var boxes = linesIn(picture)
        if (boxes.isEmpty()) return emptyList()
        // Lines that run up the picture mean that the phone was held sideways.
        if (boxes.sumOf { if (it.thickness > it.length) it.thickness.toDouble() else -it.length.toDouble() } > 0) {
            picture = picture.turned(1)
            boxes = linesIn(picture)
        }
        if (isUpsideDown(picture, boxes)) {
            picture = picture.turned(2)
            boxes = linesIn(picture)
        }
        val lines = boxes.filter { it.thickness < it.length * TALLEST }
            .map { it to textIn(picture, it) }
            .filter { (_, line) -> line.text.isNotBlank() && line.confidence >= LEAST_SURE }
        return straighten(lines.map { (box, line) -> box to line.text })
    }

    private class Line(val text: String, val confidence: Float)

    /** Looks for text in a shrunk copy, which is enough to see where lines are. */
    private fun linesIn(picture: Picture): List<LineBox> {
        val scale = minOf(1f, FIND_SIDE.toFloat() / maxOf(picture.width, picture.height))
            .coerceAtLeast(minOf(2f, SHORTEST_SIDE.toFloat() / minOf(picture.width, picture.height)))
        // The model works in blocks of 32 pixels.
        val width = (picture.width * scale / 32).roundToInt().coerceAtLeast(1) * 32
        val height = (picture.height * scale / 32).roundToInt().coerceAtLeast(1) * 32
        val stepX = picture.width.toFloat() / width
        val stepY = picture.height.toFloat() / height
        val input = floats(3 * width * height)
        picture.sample(input, width, height, maxOf(stepX, stepY), { x, _ -> x * stepX }, { _, y -> y * stepY })
        val map = FloatArray(width * height)
        run(find, input, width, height) { it.floatBuffer.get(map) }
        // Both directions shrink by almost the same amount; the average keeps boxes simple.
        return findLines(map, width, height).map {
            LineBox(
                it.centreX * stepX, it.centreY * stepY, it.alongX, it.alongY, it.length * stepX, it.thickness * stepY,
            )
        }
    }

    private fun isUpsideDown(picture: Picture, boxes: List<LineBox>): Boolean {
        val longest = boxes.filter { it.length > it.thickness * 3 }.sortedByDescending { it.length }.take(LINES_TO_TRY)
        if (longest.isEmpty()) return false
        val asItIs = longest.sumOf { textIn(picture, it).confidence.toDouble() } / longest.size
        if (asItIs > CLEARLY_READABLE) return false
        val turned = longest.sumOf { textIn(picture, it, turned = true).confidence.toDouble() } / longest.size
        return turned > asItIs + 0.05
    }

    private fun textIn(picture: Picture, box: LineBox, turned: Boolean = false): Line {
        val step = box.thickness / LINE_HEIGHT
        val width = (box.length / step).roundToInt().coerceIn(LINE_HEIGHT / 3, LONGEST_LINE)
        val stepX = box.length / width
        val input = floats(3 * width * LINE_HEIGHT)
        val sign = if (turned) -1 else 1
        fun along(x: Float) = (x - width / 2f) * stepX * sign
        fun down(y: Float) = (y - LINE_HEIGHT / 2f) * step * sign
        picture.sample(
            input, width, LINE_HEIGHT, maxOf(step, stepX),
            { x, y -> box.centreX + along(x) * box.alongX - down(y) * box.alongY },
            { x, y -> box.centreY + along(x) * box.alongY + down(y) * box.alongX },
        )
        return run(read, input, width, LINE_HEIGHT) { result ->
            val (_, places, letters) = result.info.shape.map { it.toInt() }
            lettersFrom(result.floatBuffer, places, letters)
        }
    }

    /** At each place along the line, the model gives a chance for every letter, or for "none". */
    private fun lettersFrom(chances: FloatBuffer, places: Int, letters: Int): Line {
        val text = StringBuilder()
        var sum = 0f
        var before = 0
        for (place in 0 until places) {
            var best = 0
            for (i in 1 until letters) if (chances[place * letters + i] > chances[place * letters + best]) best = i
            // The same letter in a row is one letter seen twice.
            if (best != 0 && best != before) {
                text.append(if (best == letters - 1) ' ' else FIRST_LETTER + best - 1)
                sum += chances[place * letters + best]
            }
            before = best
        }
        return Line(text.toString().trim(), if (text.isEmpty()) 0f else sum / text.length)
    }

    private inline fun <T> run(model: OrtSession, input: FloatBuffer, width: Int, height: Int, use: (OnnxTensor) -> T): T =
        OnnxTensor.createTensor(environment, input, longArrayOf(1, 3, height.toLong(), width.toLong())).use { tensor ->
            model.run(mapOf("x" to tensor)).use { use(it[0] as OnnxTensor) }
        }

    private fun floats(count: Int): FloatBuffer =
        ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private companion object {
        /** The longest side of the copy that is searched for lines. */
        const val FIND_SIDE = 1280
        const val SHORTEST_SIDE = 480
        /** The height the reading model was made for. */
        const val LINE_HEIGHT = 48
        const val LONGEST_LINE = 2400
        const val TALLEST = 2.5f
        const val LEAST_SURE = 0.5f
        const val LINES_TO_TRY = 5
        const val CLEARLY_READABLE = 0.85
        /** The model's letters are the plain keyboard ones, in the usual computer order. */
        const val FIRST_LETTER = '!'
    }
}

/** Undoes the tilt of a hand-held photo, so words printed on one line share one height. */
private fun straighten(lines: List<Pair<LineBox, String>>): List<TextPiece> {
    if (lines.isEmpty()) return emptyList()
    // Long lines show the tilt best.
    val byLength = lines.map { it.first }.sortedByDescending { it.length }.take((lines.size + 1) / 2)
    val tilt = -byLength.map { kotlin.math.atan2(it.alongY, it.alongX) }.sorted()[byLength.size / 2]
    return lines.map { (box, text) ->
        val x = box.centreX * cos(tilt) - box.centreY * sin(tilt)
        val y = box.centreX * sin(tilt) + box.centreY * cos(tilt)
        TextPiece(text, x - box.length / 2, y - box.thickness / 2, x + box.length / 2, y + box.thickness / 2)
    }
}
