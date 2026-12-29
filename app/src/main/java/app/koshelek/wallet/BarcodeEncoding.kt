package app.koshelek.wallet

import com.google.zxing.BarcodeFormat as ZxingFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import java.nio.ByteBuffer

internal data class OrientedLuminance(val pixels: ByteArray, val width: Int, val height: Int)

private val CODE_39_REGEX = Regex("^[0-9A-Z \\-.$\\/+%]{1,80}$")
private val ITF_REGEX = Regex("^(?:[0-9]{2}){1,40}$")
private val CODABAR_REGEX = Regex("^(?:[A-Da-d][0-9\\-$:/.+]+[A-Da-d]|[0-9\\-$:/.+]+)$")

internal fun expectedGs1CheckDigit(digitsWithoutCheck: String): Char {
    var sum = 0
    for (index in digitsWithoutCheck.indices) {
        val digit = digitsWithoutCheck[digitsWithoutCheck.lastIndex - index] - '0'
        val weight = if (index % 2 == 0) 3 else 1
        sum += digit * weight
    }
    return ('0' + ((10 - (sum % 10)) % 10))
}

internal fun createBarcodeMatrix(format: CardFormat, value: String): BitMatrix {
    require(value.isNotEmpty()) { "Введите значение кода" }
    // ZXing accepts EAN/UPC without the check digit or recalculates it. The wallet must
    // preserve and display exactly the full number that was saved, including leading zeros.
    when (format) {
        CardFormat.EAN_13 -> {
            require(value.length == 13 && value.all { it in '0'..'9' }) {
                "EAN-13: введите 13 цифр, включая контрольную цифру"
            }
            val expected = expectedGs1CheckDigit(value.substring(0, 12))
            require(value[12] == expected) {
                "EAN-13: неверная контрольная цифра (ожидается $expected)"
            }
        }
        CardFormat.EAN_8 -> {
            require(value.length == 8 && value.all { it in '0'..'9' }) {
                "EAN-8: введите 8 цифр, включая контрольную цифру"
            }
            val expected = expectedGs1CheckDigit(value.substring(0, 7))
            require(value[7] == expected) {
                "EAN-8: неверная контрольная цифра (ожидается $expected)"
            }
        }
        CardFormat.UPC_A -> {
            require(value.length == 12 && value.all { it in '0'..'9' }) {
                "UPC-A: введите 12 цифр, включая контрольную цифру"
            }
            val expected = expectedGs1CheckDigit(value.substring(0, 11))
            require(value[11] == expected) {
                "UPC-A: неверная контрольная цифра (ожидается $expected)"
            }
        }
        CardFormat.CODE_128 -> require(value.all { it.code <= 127 }) {
            "Code 128 поддерживает только ASCII-символы"
        }
        CardFormat.CODE_39 -> require(CODE_39_REGEX.matches(value)) {
            "Code 39: используйте 0–9, заглавные A–Z, пробел и - . \$ / + % (до 80 символов)"
        }
        CardFormat.ITF -> require(ITF_REGEX.matches(value)) {
            "ITF: введите чётное количество цифр (от 2 до 80)"
        }
        CardFormat.CODABAR -> require(value.length <= 80 && CODABAR_REGEX.matches(value)) {
            "Codabar: допустимы цифры и - \$ : / . + (с необязательными границами A–D)"
        }
        CardFormat.QR_CODE,
        CardFormat.PDF_417,
        CardFormat.DATA_MATRIX,
        CardFormat.AZTEC,
        -> Unit
    }
    require(Charsets.UTF_8.newEncoder().canEncode(value)) { "Код содержит некорректный символ" }

    val hasNonAscii = value.any { it.code > 127 }
    val hints = if (hasNonAscii) {
        buildMap<EncodeHintType, Any> {
            put(EncodeHintType.CHARACTER_SET, "UTF-8")
            // DataMatrixWriter only reads the charset hint in compact mode.
            if (format == CardFormat.DATA_MATRIX) put(EncodeHintType.DATA_MATRIX_COMPACT, true)
        }
    } else {
        emptyMap()
    }
    val zxingFormat = format.zxingFormat()
    if (format == CardFormat.DATA_MATRIX || format == CardFormat.AZTEC) {
        val symbol = MultiFormatWriter().encode(value, zxingFormat, 0, 0, hints)
        return padAndScale(symbol, quietZone = 4, targetMaxDimension = 480)
    }
    val square = format == CardFormat.QR_CODE
    val width = if (square) 480 else 960
    val height = if (square) 480 else 240
    return MultiFormatWriter().encode(value, zxingFormat, width, height, hints)
}

private fun padAndScale(symbol: BitMatrix, quietZone: Int, targetMaxDimension: Int): BitMatrix {
    val padded = BitMatrix(symbol.width + quietZone * 2, symbol.height + quietZone * 2)
    for (y in 0 until symbol.height) for (x in 0 until symbol.width) {
        if (symbol[x, y]) padded.set(x + quietZone, y + quietZone)
    }
    val scale = maxOf(1, targetMaxDimension / maxOf(padded.width, padded.height))
    val scaled = BitMatrix(padded.width * scale, padded.height * scale)
    for (y in 0 until padded.height) for (x in 0 until padded.width) {
        if (padded[x, y]) for (dy in 0 until scale) for (dx in 0 until scale) {
            scaled.set(x * scale + dx, y * scale + dy)
        }
    }
    return scaled
}

internal fun barcodeValidationError(format: CardFormat, value: String): String? {
    if (value.isEmpty()) return null
    return try {
        createBarcodeMatrix(format, value)
        null
    } catch (failure: IllegalArgumentException) {
        failure.message ?: barcodeValidationMessage(format)
    } catch (_: WriterException) {
        barcodeValidationMessage(format)
    }
}

internal fun validateBarcodeValue(format: CardFormat, value: String) {
    try {
        createBarcodeMatrix(format, value)
    } catch (failure: IllegalArgumentException) {
        throw IllegalArgumentException(failure.message ?: barcodeValidationMessage(format), failure)
    } catch (failure: WriterException) {
        throw IllegalArgumentException(barcodeValidationMessage(format), failure)
    }
}

private fun barcodeValidationMessage(format: CardFormat): String = when (format) {
    CardFormat.EAN_13 -> "EAN-13: нужны 13 цифр с правильной контрольной цифрой"
    CardFormat.EAN_8 -> "EAN-8: нужны 8 цифр с правильной контрольной цифрой"
    CardFormat.UPC_A -> "UPC-A: нужны 12 цифр с правильной контрольной цифрой"
    CardFormat.CODE_128 -> "Code 128: проверьте символы кода; кириллица в этом формате не поддерживается"
    CardFormat.CODE_39 -> "Code 39: используйте 0–9, заглавные A–Z, пробел и - . \$ / + %"
    CardFormat.ITF -> "ITF: нужно чётное количество цифр (от 2 до 80)"
    CardFormat.CODABAR -> "Codabar: допустимы цифры и - \$ : / . + (границы A–D)"
    else -> "Значение не помещается в ${format.label} или содержит неподдерживаемые символы. Проверьте код и формат."
}

internal fun CardFormat.zxingFormat(): ZxingFormat = when (this) {
    CardFormat.QR_CODE -> ZxingFormat.QR_CODE
    CardFormat.CODE_128 -> ZxingFormat.CODE_128
    CardFormat.EAN_13 -> ZxingFormat.EAN_13
    CardFormat.EAN_8 -> ZxingFormat.EAN_8
    CardFormat.UPC_A -> ZxingFormat.UPC_A
    CardFormat.CODE_39 -> ZxingFormat.CODE_39
    CardFormat.ITF -> ZxingFormat.ITF
    CardFormat.PDF_417 -> ZxingFormat.PDF_417
    CardFormat.DATA_MATRIX -> ZxingFormat.DATA_MATRIX
    CardFormat.AZTEC -> ZxingFormat.AZTEC
    CardFormat.CODABAR -> ZxingFormat.CODABAR
}

internal fun ZxingFormat.toCardFormatOrNull(): CardFormat? = when (this) {
    ZxingFormat.QR_CODE -> CardFormat.QR_CODE
    ZxingFormat.CODE_128 -> CardFormat.CODE_128
    ZxingFormat.EAN_13 -> CardFormat.EAN_13
    ZxingFormat.EAN_8 -> CardFormat.EAN_8
    ZxingFormat.UPC_A -> CardFormat.UPC_A
    ZxingFormat.CODE_39 -> CardFormat.CODE_39
    ZxingFormat.ITF -> CardFormat.ITF
    ZxingFormat.PDF_417 -> CardFormat.PDF_417
    ZxingFormat.DATA_MATRIX -> CardFormat.DATA_MATRIX
    ZxingFormat.AZTEC -> CardFormat.AZTEC
    ZxingFormat.CODABAR -> CardFormat.CODABAR
    else -> null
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
