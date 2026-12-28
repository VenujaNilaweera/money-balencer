package com.moneybalancer.app.sorter

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.moneybalancer.app.model.Category
import kotlin.math.sqrt

/** A note whose category is known, and what the note means as a list of numbers. */
class Example(val note: String, val category: Category, val meaning: FloatArray)

/**
 * A small language model that runs on the phone. It turns a note into numbers, so that notes with a
 * similar meaning ("bus fare", "train to Matara") get similar numbers, even for words never seen here.
 * tools/sorter/build_sorter.py makes the files it reads.
 */
class MeaningModel private constructor(
    private val session: OrtSession,
    val pieces: WordPieces,
    val examples: List<Example>,
) {
    fun meaningOf(text: String): FloatArray {
        val ids = pieces.idsOf(text)
        val environment = OrtEnvironment.getEnvironment()
        fun input(values: LongArray) = OnnxTensor.createTensor(environment, arrayOf(values))
        input(ids).use { words ->
            input(LongArray(ids.size) { 1 }).use { mask ->
                input(LongArray(ids.size)).use { types ->
                    val inputs = mapOf("input_ids" to words, "attention_mask" to mask, "token_type_ids" to types)
                    session.run(inputs).use { result ->
                        @Suppress("UNCHECKED_CAST")
                        val perPiece = (result[0].value as Array<Array<FloatArray>>)[0]
                        return FloatArray(SIZE) { i -> perPiece.sumOf { it[i].toDouble() }.toFloat() }.toUnitLength()
                    }
                }
            }
        }
    }

    companion object {
        private const val SIZE = 384

        private var loaded: MeaningModel? = null

        /**
         * Takes about a second on a phone the first time, so call it away from the main thread. After
         * that, everyone in the process shares the one model.
         */
        @Synchronized
        fun load(context: Context): MeaningModel = loaded ?: read(context).also { loaded = it }

        private fun read(context: Context): MeaningModel {
            fun read(name: String) = context.assets.open("sorter/$name").use { it.readBytes() }
            val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
            val session = OrtEnvironment.getEnvironment().createSession(read("model.onnx"), options)
            val numbers = read("examples.bin")
            val examples = read("examples.txt").decodeToString().lines().mapIndexed { i, line ->
                val (category, note) = line.split('\t')
                val meaning = FloatArray(SIZE) { numbers[i * SIZE + it].toFloat() }.toUnitLength()
                Example(note, Category.valueOf(category), meaning)
            }
            return MeaningModel(session, WordPieces(read("vocab.txt").decodeToString().trimEnd().lines()), examples)
        }

        private fun FloatArray.toUnitLength(): FloatArray {
            val length = sqrt(sumOf { (it * it).toDouble() }).toFloat()
            return if (length == 0f) this else FloatArray(size) { this[it] / length }
        }
    }
}

/** How close two meanings are: 1 is the same, 0 is unrelated. */
fun closeness(a: FloatArray, b: FloatArray): Float {
    var sum = 0f
    for (i in a.indices) sum += a[i] * b[i]
    return sum
}
