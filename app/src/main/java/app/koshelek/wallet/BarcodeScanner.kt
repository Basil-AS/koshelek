package app.koshelek.wallet

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat as ZxingFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.Result
import com.google.zxing.LuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.DecodeHintType
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun BarcodeScannerDialog(onDismiss: () -> Unit, onScanned: (CardFormat, String) -> Unit) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionDenied by remember { mutableStateOf(false) }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }
    LaunchedEffect(Unit) { if (!hasPermission) requestPermission.launch(Manifest.permission.CAMERA) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Сканировать карту") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    hasPermission -> ScannerPreview(Modifier.fillMaxWidth().height(320.dp), onScanned)
                    permissionDenied -> Text("Для сканирования разрешите доступ к камере в настройках приложения.")
                    else -> Text("Запрашиваем доступ к камере…")
                }
                Text("Наведите камеру на штрихкод или QR-код карты.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
}

@Composable
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun ScannerPreview(modifier: Modifier, onScanned: (CardFormat, String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember {
        MultiFormatReader().apply {
            setHints(mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    ZxingFormat.QR_CODE, ZxingFormat.CODE_128, ZxingFormat.EAN_13,
                    ZxingFormat.UPC_A, ZxingFormat.PDF_417, ZxingFormat.DATA_MATRIX,
                ), DecodeHintType.TRY_HARDER to true,
            ))
        }
    }
    val delivered = remember { AtomicBoolean(false) }
    var cameraError by remember { mutableStateOf(false) }

    AndroidView(factory = { previewView }, modifier = modifier)
    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(cameraExecutor) { proxy ->
                    val image = proxy.image
                    if (image == null || delivered.get()) {
                        proxy.close()
                    } else {
                        try {
                            val plane = image.planes[0]
                            val buffer = plane.buffer
                            val packed = ByteArray(image.width * image.height)
                            for (row in 0 until image.height) {
                                buffer.position(row * plane.rowStride)
                                buffer.get(packed, row * image.width, image.width)
                            }
                            val oriented = orientLuminance(
                                packed, image.width, image.height, proxy.imageInfo.rotationDegrees,
                            )
                            val source: LuminanceSource = PlanarYUVLuminanceSource(
                                oriented.pixels, oriented.width, oriented.height, 0, 0, oriented.width, oriented.height, false,
                            )
                            val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
                            if (delivered.compareAndSet(false, true)) {
                                ContextCompat.getMainExecutor(context).execute { onScanned(result.cardFormat(), result.text) }
                            }
                        } catch (_: com.google.zxing.NotFoundException) {
                            // No barcode in this camera frame; continue scanning.
                        } catch (failure: Exception) {
                            Log.e("BarcodeScanner", "Failed to decode camera frame", failure)
                            ContextCompat.getMainExecutor(context).execute { cameraError = true }
                        } finally {
                            reader.reset()
                            proxy.close()
                        }
                    }
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (failure: Exception) {
                Log.e("BarcodeScanner", "Failed to bind camera", failure)
                cameraError = true
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            cameraExecutor.shutdown()
        }
    }
    if (cameraError) Text("Не удалось запустить камеру. Проверьте разрешение и попробуйте ещё раз.", Modifier.padding(8.dp))
}

private fun Result.cardFormat(): CardFormat = when (barcodeFormat) {
    ZxingFormat.QR_CODE -> CardFormat.QR_CODE
    ZxingFormat.EAN_13 -> CardFormat.EAN_13
    ZxingFormat.UPC_A -> CardFormat.UPC_A
    ZxingFormat.PDF_417 -> CardFormat.PDF_417
    ZxingFormat.DATA_MATRIX -> CardFormat.DATA_MATRIX
    else -> CardFormat.CODE_128
}
