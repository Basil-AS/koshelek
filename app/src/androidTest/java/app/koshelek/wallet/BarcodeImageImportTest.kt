package app.koshelek.wallet

import android.graphics.Bitmap
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BarcodeImageImportTest {
    @Test
    fun decodesPngThroughAndroidContentResolverWithoutNetworkOrStoragePermission() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val content = "Карта 000123"
        val width = 512
        val height = 512
        val matrix = MultiFormatWriter().encode(
            content, BarcodeFormat.QR_CODE, width, height,
            mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"),
        )
        val pixels = IntArray(width * height) { index ->
            if (matrix[index % width, index / width]) -0x1000000 else -0x1
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val file = File(context.cacheDir, "koshelek-test-image-qr.png")
        try {
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
            FileOutputStream(file).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
            val decoded = readBarcodeFromImage(context, Uri.fromFile(file))
            assertEquals(ImportedBarcode(CardFormat.QR_CODE, content), decoded)
        } finally {
            bitmap.recycle()
            file.delete()
        }
    }
}
