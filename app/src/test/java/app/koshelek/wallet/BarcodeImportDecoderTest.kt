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
        val pixels = render(BarcodeFormat.QR_CODE, content, 512, 512,
            mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"))
        assertEquals(ImportedBarcode(CardFormat.QR_CODE, content),
            decodeBarcodePixels(512, 512, pixels))
    }

    @Test
    fun importsCode128WithLeadingZeros() {
        val code = "0001200456AbC"
        val pixels = render(BarcodeFormat.CODE_128, code, 960, 240)
        assertEquals(ImportedBarcode(CardFormat.CODE_128, code),
            decodeBarcodePixels(960, 240, pixels))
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
