package app.koshelek.wallet

import com.google.zxing.BarcodeFormat as ZxingFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix

internal data class OrientedLuminance(val pixels: ByteArray, val width: Int, val height: Int)

internal fun createBarcodeMatrix(format: CardFormat, value: String): BitMatrix {
    val zxingFormat = format.zxingFormat()
    if (format == CardFormat.DATA_MATRIX) {
        val symbol = MultiFormatWriter().encode(value, zxingFormat, 0, 0)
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
    val square = format == CardFormat.QR_CODE || format == CardFormat.DATA_MATRIX
    val width = if (square) 480 else 960
    val height = if (square) 480 else 240
    return MultiFormatWriter().encode(value, zxingFormat, width, height)
}

internal fun CardFormat.zxingFormat(): ZxingFormat = when (this) {
    CardFormat.QR_CODE -> ZxingFormat.QR_CODE
    CardFormat.CODE_128 -> ZxingFormat.CODE_128
    CardFormat.EAN_13 -> ZxingFormat.EAN_13
    CardFormat.UPC_A -> ZxingFormat.UPC_A
    CardFormat.PDF_417 -> ZxingFormat.PDF_417
    CardFormat.DATA_MATRIX -> ZxingFormat.DATA_MATRIX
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
