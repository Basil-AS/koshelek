package app.koshelek.wallet

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface BarcodeRenderState {
    data object Loading : BarcodeRenderState
    data class Ready(val bitmap: Bitmap) : BarcodeRenderState
    data object Failed : BarcodeRenderState
}

@Composable
fun CardBarcode(
    format: CardFormat,
    value: String,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
) {
    val renderState by produceState<BarcodeRenderState>(
        initialValue = BarcodeRenderState.Loading,
        key1 = format,
        key2 = value,
    ) {
        value.takeIf(String::isNotEmpty) ?: run {
            this.value = BarcodeRenderState.Failed
            return@produceState
        }
        val rendered = withContext(Dispatchers.Default) {
            runCatching { createBarcode(format, value) }.getOrNull()
        }
        this.value = if (rendered != null) {
            BarcodeRenderState.Ready(rendered)
        } else {
            BarcodeRenderState.Failed
        }
    }

    val contentModifier = if (expanded) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .then(
                if (format.isTwoDimensional) Modifier.aspectRatio(1f)
                else Modifier.height(140.dp),
            )
    }

    when (val state = renderState) {
        BarcodeRenderState.Loading -> Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
        ) {
            Box(modifier = contentModifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp,
                    color = Color(0xFF17634F),
                )
            }
        }

        is BarcodeRenderState.Ready -> Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
        ) {
            Image(
                bitmap = state.bitmap.asImageBitmap(),
                contentDescription = "Штрихкод карты",
                filterQuality = FilterQuality.None,
                contentScale = ContentScale.Fit,
                modifier = contentModifier,
            )
        }

        BarcodeRenderState.Failed -> Text(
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
