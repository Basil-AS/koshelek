package app.koshelek.wallet

import com.google.zxing.BarcodeFormat as ZxingFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Result
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.datamatrix.DataMatrixReader
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BarcodeEncodingTest {
    @Test
    fun allElevenSupportedFormatsCanBeRenderedAndDecoded() {
        val cards = listOf(
            CardFormat.QR_CODE to "LOYALTY-QR-123",
            CardFormat.CODE_128 to "LOYALTY-CODE128-123",
            CardFormat.EAN_13 to "4006381333931",
            CardFormat.EAN_8 to "96385074",
            CardFormat.UPC_A to "036000291452",
            CardFormat.CODE_39 to "KOSHELEK-39",
            CardFormat.ITF to "0012345678",
            CardFormat.PDF_417 to "LOYALTY-PDF417-123",
            CardFormat.DATA_MATRIX to "LOYALTY-DM-123",
            CardFormat.AZTEC to "LOYALTY-AZTEC-123",
            CardFormat.CODABAR to "12345678",
        )

        cards.forEach { (format, value) ->
            val decoded = decode(format, value)
            assertEquals(value, decoded.text, "Unexpected payload for $format")
            assertEquals(format.zxingFormat(), decoded.barcodeFormat, "Unexpected symbology for $format")
        }
    }

    @Test
    fun twoDimensionalCodesPreserveCyrillicInsteadOfReplacingItWithQuestionMarks() {
        val value = "Карта 000123: Москва — €\nстрока 2"
        listOf(CardFormat.QR_CODE, CardFormat.PDF_417, CardFormat.DATA_MATRIX, CardFormat.AZTEC).forEach { format ->
            assertEquals(value, decode(format, value).text, "Changed non-ASCII payload for $format")
        }
    }

    @Test
    fun qrPreservesSupplementaryUnicodeAndLeadingWhitespace() {
        val value = " 00042 😀\n"
        assertEquals(value, decode(CardFormat.QR_CODE, value).text)
    }

    @Test
    fun numericBarcodesRejectMissingOrIncorrectCheckDigits() {
        listOf(
            CardFormat.EAN_13 to "400638133393",
            CardFormat.EAN_13 to "4006381333932",
            CardFormat.EAN_8 to "9638507",
            CardFormat.EAN_8 to "96385075",
            CardFormat.UPC_A to "03600029145",
            CardFormat.UPC_A to "036000291453",
        ).forEach { (format, value) ->
            assertFailsWith<IllegalArgumentException>("Accepted invalid $format: $value") {
                validateBarcodeValue(format, value)
            }
            assertNotNull(barcodeValidationError(format, value))
        }
    }

    @Test
    fun newOneDimensionalFormatsRejectInvalidPayloads() {
        listOf(
            CardFormat.CODE_39 to "lowercase",
            CardFormat.ITF to "123",
            CardFormat.ITF to "12AB",
            CardFormat.CODABAR to "123!@#",
        ).forEach { (format, value) ->
            assertFailsWith<IllegalArgumentException>("Accepted invalid $format: $value") {
                validateBarcodeValue(format, value)
            }
        }
    }

    @Test
    fun unknownZxingFormatIsNeverCoercedToCode128() {
        assertNull(ZxingFormat.RSS_14.toCardFormatOrNull())
        assertNull(ZxingFormat.MAXICODE.toCardFormatOrNull())
        CardFormat.entries.forEach { format ->
            assertEquals(format, format.zxingFormat().toCardFormatOrNull())
        }
    }

    @Test
    fun code128RejectsUnsupportedTextAndFunctionEscapeCharacters() {
        listOf("Карта123", "CAÑON", "123\u00f1456").forEach { value ->
            assertFailsWith<IllegalArgumentException> { validateBarcodeValue(CardFormat.CODE_128, value) }
        }
    }

    @Test
    fun unencodablePayloadIsRejectedBeforeItCanBeSaved() {
        assertFailsWith<IllegalArgumentException> { validateBarcodeValue(CardFormat.QR_CODE, "A".repeat(8192)) }
        assertFailsWith<IllegalArgumentException> { validateBarcodeValue(CardFormat.QR_CODE, "\uD800") }
    }

    @Test
    fun cameraPlanePackingHonorsPaddingAndBufferPositionWithoutChangingTheSource() {
        val buffer = ByteBuffer.wrap(byteArrayOf(99, 1, 2, 0, 0, 3, 4))
        buffer.position(1)

        val packed = packLuminance(buffer, width = 2, height = 2, rowStride = 4, pixelStride = 1)

        assertEquals(listOf<Byte>(1, 2, 3, 4), packed.toList())
        assertEquals(1, buffer.position())
    }

    @Test
    fun cameraPlanePackingHonorsPixelStride() {
        val buffer = ByteBuffer.wrap(byteArrayOf(1, 99, 2, 99, 3, 99, 4))
        val packed = packLuminance(buffer, width = 2, height = 2, rowStride = 4, pixelStride = 2)

        assertEquals(listOf<Byte>(1, 2, 3, 4), packed.toList())
    }

    @Test
    fun cameraPlanePackingRejectsTruncatedFrames() {
        assertFailsWith<IllegalArgumentException> {
            packLuminance(ByteBuffer.wrap(byteArrayOf(1, 2, 3)), width = 2, height = 2, rowStride = 2, pixelStride = 1)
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

    private fun decode(format: CardFormat, value: String): Result {
        val matrix = createBarcodeMatrix(format, value)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val source = RGBLuminanceSource(matrix.width, matrix.height, pixels)
        val hints = if (format.isTwoDimensional || format == CardFormat.PDF_417) {
            mapOf(DecodeHintType.CHARACTER_SET to "UTF-8")
        } else {
            emptyMap()
        }
        return runCatching {
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            if (format == CardFormat.DATA_MATRIX) DataMatrixReader().decode(bitmap, hints)
            else MultiFormatReader().decode(bitmap, hints)
        }.getOrElse { throw AssertionError("Could not decode rendered $format", it) }
    }
}
