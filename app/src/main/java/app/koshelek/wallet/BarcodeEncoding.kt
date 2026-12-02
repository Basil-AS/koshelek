package app.koshelek.wallet

import com.google.zxing.BarcodeFormat as ZxingFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import java.nio.ByteBuffer

internal data class OrientedLuminance(val pixels: ByteArray, val width: Int, val height: Int)

internal fun createBarcodeMatrix(format: CardFormat, value: String): BitMatrix {
    // ZXing accepts EAN/UPC without the check digit and appends one. The wallet must
    // display exactly the full number that was saved, including any leading zero.
    when (format) {
        CardFormat.EAN_13 -> require(value.length == 13 && value.all { it in '0'..'9' }) {
            "EAN-13: введите 13 цифр, включая контрольную цифру"
        }
        CardFormat.UPC_A -> require(value.length == 12 && value.all { it in '0'..'9' }) {
            "UPC-A: введите 12 цифр, включая контрольную цифру"
        }
        CardFormat.CODE_128 -> require(value.all { it.code <= 127 }) {
            "Code 128 поддерживает только ASCII-символы"
        }
        else -> Unit
    }
    require(Charsets.UTF_8.newEncoder().canEncode(value)) { "Код содержит некорректный символ" }

    val hints = if (value.any { it.code > 127 }) {
        buildMap<EncodeHintType, Any> {
            put(EncodeHintType.CHARACTER_SET, "UTF-8")
            // DataMatrixWriter only reads the charset hint in compact mode.
            if (format == CardFormat.DATA_MATRIX) put(EncodeHintType.DATA_MATRIX_COMPACT, true)
        }
    } else {
        emptyMap()
    }
    val zxingFormat = format.zxingFormat()
    if (format == CardFormat.DATA_MATRIX) {
        val symbol = MultiFormatWriter().encode(value, zxingFormat, 0, 0, hints)
        val quietZone = 4
        val padded = BitMatrix(symbol.width + quietZone * 2, symbol.height + quietZone * 2)
        for (y in 0 until symbol.height) for (x in 0 until symbol.width) {
            if (symbol[x, y]) padded.set(x + quietZone, y + quietZone)
        }
        val scale = maxOf(1, 480 / maxOf(padded.width, padded.height))
        val scaled = BitMatrix(padded.width * scale, padded.height * scale)
        for (y in 0 until padded.height) for (x in 0 until padded.width) {
            if (padded[x, y]) for (dy in 0 until scale) for (dx in 0 until scale) {
                scaled.set(x * scale + dx, y * scale + dy)
            }
        }
        return scaled
    }
    val square = format == CardFormat.QR_CODE
    val width = if (square) 480 else 960
    val height = if (square) 480 else 240
    return MultiFormatWriter().encode(value, zxingFormat, width, height, hints)
}

internal fun validateBarcodeValue(format: CardFormat, value: String) {
    try {
        createBarcodeMatrix(format, value)
    } catch (failure: IllegalArgumentException) {
        throw IllegalArgumentException(barcodeValidationMessage(format), failure)
    } catch (failure: WriterException) {
        throw IllegalArgumentException(barcodeValidationMessage(format), failure)
    }
}

private fun barcodeValidationMessage(format: CardFormat): String = when (format) {
    CardFormat.EAN_13 -> "EAN-13: нужны 13 цифр с правильной контрольной цифрой"
    CardFormat.UPC_A -> "UPC-A: нужны 12 цифр с правильной контрольной цифрой"
    CardFormat.CODE_128 -> "Code 128: проверьте символы кода; кириллица в этом формате не поддерживается"
    else -> "Значение не помещается в ${format.label} или содержит неподдерживаемые символы. Проверьте код и формат."
}

internal fun CardFormat.zxingFormat(): ZxingFormat = when (this) {
    CardFormat.QR_CODE -> ZxingFormat.QR_CODE
    CardFormat.CODE_128 -> ZxingFormat.CODE_128
    CardFormat.EAN_13 -> ZxingFormat.EAN_13
    CardFormat.UPC_A -> ZxingFormat.UPC_A
    CardFormat.PDF_417 -> ZxingFormat.PDF_417
    CardFormat.DATA_MATRIX -> ZxingFormat.DATA_MATRIX
}

internal fun packLuminance(
    buffer: ByteBuffer,
    width: Int,
    height: Int,
    rowStride: Int,
    pixelStride: Int,
): ByteArray {
    require(width > 0 && height > 0 && pixelStride > 0)
    val rowBytes = (width - 1L) * pixelStride + 1
    val requiredBytes = (height - 1L) * rowStride + rowBytes
    require(rowStride >= rowBytes && requiredBytes <= buffer.remaining()) { "Invalid camera plane dimensions" }
    val source = buffer.duplicate()
    val start = source.position()
    val packed = ByteArray(width * height)
    for (row in 0 until height) {
        val offset = start + row * rowStride
        if (pixelStride == 1) {
            source.position(offset)
            source.get(packed, row * width, width)
        } else {
            for (column in 0 until width) {
                packed[row * width + column] = source.get(offset + column * pixelStride)
            }
        }
    }
    return packed
}

internal fun orientLuminance(data: ByteArray, width: Int, height: Int, degrees: Int): OrientedLuminance {
    if (degrees % 360 == 0) return OrientedLuminance(data, width, height)
    require(degrees in setOf(90, 180, 270)) { "Unsupported camera rotation: $degrees" }
    val rotatedWidth = if (degrees == 180) width else height
    val rotatedHeight = if (degrees == 180) height else width
    val rotated = ByteArray(data.size)
    for (y in 0 until height) for (x in 0 until width) {
        val (targetX, targetY) = when (degrees) {
            90 -> height - 1 - y to x
            180 -> width - 1 - x to height - 1 - y
            else -> y to width - 1 - x
        }
        rotated[targetY * rotatedWidth + targetX] = data[y * width + x]
    }
    return OrientedLuminance(rotated, rotatedWidth, rotatedHeight)
}
