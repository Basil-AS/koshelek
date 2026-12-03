package app.koshelek.wallet

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

@Composable
fun CardBarcode(format: CardFormat, value: String, modifier: Modifier = Modifier, expanded: Boolean = false) {
    val bitmap = remember(format, value) { runCatching { createBarcode(format, value) }.getOrNull() }
    if (bitmap != null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = androidx.compose.ui.graphics.Color.White,
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Штрихкод карты",
                filterQuality = FilterQuality.None,
                contentScale = ContentScale.Fit,
                modifier = if (expanded) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxWidth().padding(20.dp).then(
                        if (format == CardFormat.QR_CODE || format == CardFormat.DATA_MATRIX) Modifier.aspectRatio(1f)
                        else Modifier.height(140.dp),
                    )
                },
            )
        }
    } else {
        androidx.compose.material3.Text(
            "Не удалось построить штрихкод для этого значения. Проверьте формат и код карты.",
            modifier = Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.error,
        )
    }
}

private fun createBarcode(format: CardFormat, value: String): Bitmap {
    val matrix = createBarcodeMatrix(format, value)
    val pixels = IntArray(matrix.width * matrix.height) { index ->
        if (matrix[index % matrix.width, index / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}
