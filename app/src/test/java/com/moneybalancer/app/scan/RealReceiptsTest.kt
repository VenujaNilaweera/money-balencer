package com.moneybalancer.app.scan

import com.moneybalancer.app.logic.findDate
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.logic.named
import com.moneybalancer.app.logic.parseReceipt
import com.moneybalancer.app.logic.plainCategory
import java.io.File
import java.time.LocalDate
import javax.imageio.ImageIO
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Scores the reader on photos and scans of real shop receipts, on this computer. Skipped unless
 * RECEIPTS names a folder laid out like the public SROIE set: img/NAME.jpg and key/NAME.json.
 * PART=0/2 takes every second one, and TODAY is the day to read them on.
 */
class RealReceiptsTest {
    @Test fun readsRealReceipts() {
        val folder = File(System.getenv("RECEIPTS").orEmpty())
        assumeTrue(folder.resolve("img").isDirectory)
        val (part, parts) = (System.getenv("PART") ?: "0/1").split('/').map { it.toInt() }
        val files = folder.resolve("img").listFiles()!!.sorted().filterIndexed { i, _ -> i % parts == part }
        val today = LocalDate.parse(System.getenv("TODAY") ?: "2019-12-31") // SROIE receipts are from the years before
        var totals = 0; var sure = 0; var dates = 0
        val report = StringBuilder()
        BillReader(File("src/main/assets/reader/find.onnx").readBytes(), File("src/main/assets/reader/read.onnx").readBytes()).use { reader ->
            for (file in files) {
                val key = folder.resolve("key/${file.nameWithoutExtension}.json").readText()
                fun answer(name: String) = Regex("\"$name\": \"([^\"]*)\"").find(key)?.groupValues?.get(1).orEmpty()
                val total = parseCents(answer("total").filter { it.isDigit() || it == '.' })
                val date = findDate(answer("date"), today)
                val started = System.nanoTime()
                val bill = parseReceipt(reader.read(pictureOf(file)), today).let { it.named(plainCategory(it)) }
                val ms = (System.nanoTime() - started) / 1_000_000
                if (bill.cents == total) totals++
                if (bill.cents != total && bill.amountIsTotal) sure++
                if (bill.date == date) dates++
                report.appendLine("${file.name} ${ms}ms total ${bill.cents} for $total ${if (bill.cents == total) "ok" else "WRONG (${bill.amountLine})"}, " +
                    "date ${bill.date} for $date ${if (bill.date == date) "ok" else "WRONG"}, ${bill.time} “${bill.title}” ${bill.category}")
                if (bill.cents != total || bill.date != date || System.getenv("ALL") != null) report.appendLine(bill.allText.prependIndent("    | "))
            }
        }
        report.appendLine("of ${files.size}: totals $totals (wrong but sure $sure), dates $dates")
        File("build/receipts-${folder.name}-$part.txt").writeText(report.toString())
    }

    private fun pictureOf(file: File): Picture {
        val image = ImageIO.read(file)
        val scale = minOf(1.0, MAX_SIDE.toDouble() / maxOf(image.width, image.height))
        val width = (image.width * scale).toInt()
        val height = (image.height * scale).toInt()
        val copy = java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB)
        copy.createGraphics().run {
            setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(image, 0, 0, width, height, null)
            dispose()
        }
        return Picture(width, height, copy.getRGB(0, 0, width, height, null, 0, width))
    }
}
