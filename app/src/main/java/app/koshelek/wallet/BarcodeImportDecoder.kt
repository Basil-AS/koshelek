package app.koshelek.wallet

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer

/** A decoded, user-reviewed static snapshot. */
internal data class ImportedBarcode(val format: CardFormat, val value: String)

/**
 * Pure ZXing path shared by the Android document picker, share intent, and JVM tests.
 * No sensitive image or decoded payload is logged or written before the user presses Save.
 */
internal fun decodeBarcodePixels(width: Int, height: Int, pixels: IntArray): ImportedBarcode? {
    require(width in 1..4096 && height in 1..4096 && width.toLong() * height == pixels.size.toLong()) {
        "Некорректный размер изображения"
    }
    val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to CardFormat.entries.map(CardFormat::zxingFormat),
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.CHARACTER_SET to "UTF-8",
            ),
        )
    }
    val source = RGBLuminanceSource(width, height, pixels)
    for (candidate in listOf(source, source.invert())) {
        try {
            val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(candidate)))
            val format = result.barcodeFormat.toCardFormatOrNull() ?: return null
            if (result.text.isEmpty() || result.text.length > 4096) {
                throw IllegalArgumentException("Код на изображении пустой или слишком длинный")
            }
            return ImportedBarcode(format, result.text)
        } catch (_: ReaderException) {
            // No valid barcode in this polarity; negative/white-on-black screenshots are common.
        } finally {
            reader.reset()
        }
    }
    return null
}
