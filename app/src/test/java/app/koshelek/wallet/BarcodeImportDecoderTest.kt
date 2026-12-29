package app.koshelek.wallet

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class BarcodeImportDecoderTest {
    @Test
    fun importsUnicodeQrFromScreenshotWithoutChangingText() {
        val content = "Карта 000123 — проверка QR"
        val pixels = render(
            BarcodeFormat.QR_CODE,
            content,
            512,
            512,
            mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"),
        )
        assertEquals(
            ImportedBarcode(CardFormat.QR_CODE, content),
            decodeBarcodePixels(512, 512, pixels),
        )
    }

    @Test
    fun importsInvertedQrFromDarkModeScreenshot() {
        val content = "DARK-MODE-00042"
        val pixels = render(BarcodeFormat.QR_CODE, content, 512, 512)
            .map { color -> if (color == -0x1000000) -0x1 else -0x1000000 }
            .toIntArray()
        assertEquals(
            ImportedBarcode(CardFormat.QR_CODE, content),
            decodeBarcodePixels(512, 512, pixels),
        )
    }

    @Test
    fun importsNewFormatsIncludingAztecEan8Code39AndItf() {
        val cases = listOf(
            Triple(CardFormat.AZTEC, "AZTEC-0009", 480 to 480),
            Triple(CardFormat.EAN_8, "96385074", 640 to 240),
            Triple(CardFormat.CODE_39, "MEMBER-42", 960 to 240),
            Triple(CardFormat.ITF, "0012345678", 960 to 240),
            Triple(CardFormat.CODE_128, "0001200456AbC", 960 to 240),
        )
        cases.forEach { (format, value, size) ->
            val matrix = createBarcodeMatrix(format, value)
            val pixels = IntArray(matrix.width * matrix.height) { index ->
                if (matrix[index % matrix.width, index / matrix.width]) -0x1000000 else -0x1
            }
            assertEquals(
                ImportedBarcode(format, value),
                decodeBarcodePixels(matrix.width, matrix.height, pixels),
                "Failed importing $format ($size)",
            )
        }
    }

    @Test
    fun neverInventsBarcodeInPlainImage() {
        assertNull(decodeBarcodePixels(100, 100, IntArray(10_000) { -1 }))
    }

    @Test
    fun rejectsMalformedPixelArrayBeforeDecoding() {
        assertFailsWith<IllegalArgumentException> {
            decodeBarcodePixels(512, 512, IntArray(100))
        }
        assertFailsWith<IllegalArgumentException> {
            decodeBarcodePixels(0, 5, IntArray(0))
        }
    }

    private fun render(
        format: BarcodeFormat,
        content: String,
        width: Int,
        height: Int,
        hints: Map<EncodeHintType, Any> = emptyMap(),
    ): IntArray {
        val matrix = MultiFormatWriter().encode(content, format, width, height, hints)
        return IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            if (matrix[x, y]) -0x1000000 else -0x1
        }
    }
}
