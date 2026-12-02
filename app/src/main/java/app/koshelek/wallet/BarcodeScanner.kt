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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.google.zxing.ReaderException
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
private fun ScannerPreview(modifier: Modifier, onScanned: (CardFormat, String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val currentOnScanned by rememberUpdatedState(onScanned)
    var cameraError by remember { mutableStateOf(false) }

    AndroidView(factory = { previewView }, modifier = modifier)
    DisposableEffect(lifecycleOwner, previewView) {
        val active = AtomicBoolean(true)
        val delivered = AtomicBoolean(false)
        val cameraExecutor = Executors.newSingleThreadExecutor()
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val reader = MultiFormatReader().apply {
            setHints(mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    ZxingFormat.QR_CODE, ZxingFormat.CODE_128, ZxingFormat.EAN_13,
                    ZxingFormat.UPC_A, ZxingFormat.PDF_417, ZxingFormat.DATA_MATRIX,
                ), DecodeHintType.TRY_HARDER to true,
            ))
        }
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        var boundProvider: ProcessCameraProvider? = null
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            // A dismissed dialog must never bind a camera when initialization finishes later.
            if (!active.get()) return@addListener
            try {
                val provider = providerFuture.get()
                boundProvider = provider
                analysis.setAnalyzer(cameraExecutor) { proxy ->
                    if (!active.get() || delivered.get()) {
                        proxy.close()
                    } else {
                        try {
                            val plane = proxy.planes[0]
                            val packed = packLuminance(plane.buffer, proxy.width, proxy.height, plane.rowStride, plane.pixelStride)
                            val oriented = orientLuminance(
                                packed, proxy.width, proxy.height, proxy.imageInfo.rotationDegrees,
                            )
                            val source: LuminanceSource = PlanarYUVLuminanceSource(
                                oriented.pixels, oriented.width, oriented.height, 0, 0, oriented.width, oriented.height, false,
                            )
                            val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
                            if (delivered.compareAndSet(false, true)) {
                                mainExecutor.execute {
                                    if (active.get()) currentOnScanned(result.cardFormat(), result.text)
                                }
                            }
                        } catch (_: ReaderException) {
                            // Missing, incomplete, or blurred codes are ordinary frames, not camera errors.
                        } catch (failure: Exception) {
                            Log.e("BarcodeScanner", "Failed to decode camera frame", failure)
                            mainExecutor.execute { if (active.get()) cameraError = true }
                        } finally {
                            reader.reset()
                            proxy.close()
                        }
                    }
                }
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (failure: Exception) {
                Log.e("BarcodeScanner", "Failed to bind camera", failure)
                cameraError = true
            }
        }, mainExecutor)
        onDispose {
            active.set(false)
            analysis.clearAnalyzer()
            // Never wait for an unfinished provider future on the UI thread.
            boundProvider?.unbind(preview, analysis)
            cameraExecutor.shutdown()
        }
    }
    if (cameraError) Text("Не удалось получить изображение камеры. Закройте сканер и попробуйте ещё раз.", Modifier.padding(8.dp))
}

private fun Result.cardFormat(): CardFormat = when (barcodeFormat) {
    ZxingFormat.QR_CODE -> CardFormat.QR_CODE
    ZxingFormat.EAN_13 -> CardFormat.EAN_13
    ZxingFormat.UPC_A -> CardFormat.UPC_A
    ZxingFormat.PDF_417 -> CardFormat.PDF_417
    ZxingFormat.DATA_MATRIX -> CardFormat.DATA_MATRIX
    else -> CardFormat.CODE_128
}
