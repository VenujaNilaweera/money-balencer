package com.moneybalancer.app.scan

import com.moneybalancer.app.logic.KokoShot
import com.moneybalancer.app.logic.readKoko
import com.moneybalancer.app.logic.showsKoko
import java.io.File
import java.time.LocalDate
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** From the pixels of a phone screen to three dated payments. The two screens are made up, not Koko's own. */
class KokoPictureTest {
    private val today = LocalDate.of(2026, 12, 28)

    private fun read(name: String): KokoShot {
        val image = ImageIO.read(javaClass.getResource("/$name"))
        val picture = Picture(image.width, image.height, image.getRGB(0, 0, image.width, image.height, null, 0, image.width))
        val pieces = BillReader(File("src/main/assets/reader/find.onnx").readBytes(), File("src/main/assets/reader/read.onnx").readBytes())
            .use { it.read(picture) }
        assertTrue(pieces.joinToString("\n") { it.text }, showsKoko(pieces, today))
        return readKoko(pieces, today)
    }

    @Test fun `a list of payments`() = assertEquals(
        KokoShot("Harbour Clothing", 8_970_00, listOf("2026-12-28", "2027-01-27", "2027-02-26").map(LocalDate::parse)), read("koko-a.png"),
    )

    @Test fun `payments side by side on a dark screen`() = assertEquals(
        KokoShot("Lotus Electronics", 5_000_00, listOf("2026-12-10", "2027-01-09", "2027-02-08").map(LocalDate::parse)), read("koko-b.png"),
    )
}
