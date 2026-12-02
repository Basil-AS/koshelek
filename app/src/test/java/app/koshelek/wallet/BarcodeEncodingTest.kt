package app.koshelek.wallet

import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.datamatrix.DataMatrixReader
import com.google.zxing.common.HybridBinarizer
import kotlin.test.Test
import kotlin.test.assertEquals

class BarcodeEncodingTest {
    @Test
    fun allSupportedFormatsCanBeRenderedAndDecoded() {
        val cards = listOf(
            CardFormat.QR_CODE to "LOYALTY-QR-123",
            CardFormat.CODE_128 to "LOYALTY-CODE128-123",
            CardFormat.EAN_13 to "4006381333931",
            CardFormat.UPC_A to "036000291452",
            CardFormat.PDF_417 to "LOYALTY-PDF417-123",
            CardFormat.DATA_MATRIX to "LOYALTY-DM-123",
        )

        cards.forEach { (format, value) ->
            val matrix = createBarcodeMatrix(format, value)
            val pixels = IntArray(matrix.width * matrix.height) { index ->
                if (matrix[index % matrix.width, index / matrix.width]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
            val source = RGBLuminanceSource(matrix.width, matrix.height, pixels)
            val decoded = runCatching {
                val bitmap = BinaryBitmap(HybridBinarizer(source))
                if (format == CardFormat.DATA_MATRIX) DataMatrixReader().decode(bitmap)
                else MultiFormatReader().decode(bitmap)
            }.getOrElse { throw AssertionError("Could not decode rendered $format", it) }

            assertEquals(value, decoded.text, "Unexpected payload for $format")
            assertEquals(format.zxingFormat(), decoded.barcodeFormat, "Unexpected symbology for $format")
        }
    }

    @Test
    fun cameraRotationKeepsPixelsInCorrectOrientation() {
        val source = byteArrayOf(1, 2, 3, 4, 5, 6)
        val rotated = orientLuminance(source, width = 2, height = 3, degrees = 90)

        assertEquals(3, rotated.width)
        assertEquals(2, rotated.height)
        assertEquals(listOf<Byte>(5, 3, 1, 6, 4, 2), rotated.pixels.toList())
    }
}
