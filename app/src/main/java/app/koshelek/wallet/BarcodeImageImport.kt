package app.koshelek.wallet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Import a still image selected through ACTION_OPEN_DOCUMENT. Avoid keeping a full-resolution
 * screenshot in memory; no broad photo or storage permissions are required.
 */
internal suspend fun readBarcodeFromImage(context: Context, uri: Uri): ImportedBarcode = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    (resolver.openInputStream(uri) ?: throw IllegalArgumentException("Не удалось открыть выбранное изображение")).use {
        // inJustDecodeBounds returns null by design: dimensions are in bounds.outWidth/outHeight.
        BitmapFactory.decodeStream(it, null, bounds)
    }
    require(bounds.outWidth in 1..16_384 && bounds.outHeight in 1..16_384) {
        "Изображение повреждено или имеет неподдерживаемый размер"
    }

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 2048 || bounds.outHeight / sampleSize > 2048 ||
        (bounds.outWidth / sampleSize).toLong() * (bounds.outHeight / sampleSize) > 4_000_000L
    ) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inScaled = false
    }
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw IllegalArgumentException("Не удалось прочитать изображение. Выберите PNG или JPEG")
    try {
        val width = bitmap.width
        val height = bitmap.height
        require(width in 1..4096 && height in 1..4096) { "Размер изображения не поддерживается" }
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        decodeBarcodePixels(width, height, pixels)
            ?: throw IllegalArgumentException("Код не распознан. Используйте чёткий скриншот с целым QR/штрихкодом")
    } finally {
        bitmap.recycle()
    }
}
