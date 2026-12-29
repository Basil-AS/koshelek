package app.koshelek.wallet

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.koshelek.design.KoshelekIcons
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@Composable
fun BarcodeScannerDialog(
    onDismiss: () -> Unit,
    onScanned: (CardFormat, String) -> Unit,
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) requestPermission.launch(Manifest.permission.CAMERA)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            when {
                hasPermission -> ScannerPreview(
                    modifier = Modifier.fillMaxSize(),
                    onDismiss = onDismiss,
                    onScanned = onScanned,
                )

                permissionDenied -> PermissionDeniedView(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(24.dp),
                    onOpenSettings = {
                        runCatching {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            context.startActivity(intent)
                        }
                    },
                    onRetry = { requestPermission.launch(Manifest.permission.CAMERA) },
                    onDismiss = onDismiss,
                )

                else -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Запрашиваем доступ к камере…",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionDeniedView(
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = KoshelekIcons.Camera,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(48.dp),
        )
        Text(
            "Нужен доступ к камере",
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            "Чтобы сканировать карты, разрешите доступ к камере в настройках приложения или введите номер вручную.",
            color = Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Открыть настройки")
        }
        OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
            Text("Запросить снова", color = Color.White)
        }
        TextButton(onClick = onDismiss) {
            Text("Ввести вручную", color = Color.White.copy(alpha = 0.9f))
        }
    }
}

@Composable
private fun ScannerPreview(
    modifier: Modifier,
    onDismiss: () -> Unit,
    onScanned: (CardFormat, String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val previewView = remember(context) {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val currentOnScanned by rememberUpdatedState(onScanned)
    var cameraError by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var hasFlash by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(cameraRef) {
                    detectTapGestures { offset ->
                        val activeCamera = cameraRef ?: return@detectTapGestures
                        val point = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                        val action = FocusMeteringAction.Builder(point).build()
                        runCatching { activeCamera.cameraControl.startFocusAndMetering(action) }
                    }
                },
        )

        ScannerViewfinderOverlay(Modifier.fillMaxSize())

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
            ) {
                Icon(
                    imageVector = KoshelekIcons.Close,
                    contentDescription = "Закрыть сканер",
                    tint = Color.White,
                )
            }
            if (hasFlash) {
                IconButton(
                    onClick = {
                        val next = !torchEnabled
                        val result = runCatching { cameraRef?.cameraControl?.enableTorch(next) }
                        if (result.isSuccess) torchEnabled = next
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            if (torchEnabled) Color.White.copy(alpha = 0.9f)
                            else Color.Black.copy(alpha = 0.45f),
                            CircleShape,
                        ),
                ) {
                    Icon(
                        imageVector = KoshelekIcons.Torch,
                        contentDescription = if (torchEnabled) "Выключить фонарик" else "Включить фонарик",
                        tint = if (torchEnabled) Color.Black else Color.White,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp)
                .align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (cameraError) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(
                        "Не удалось получить изображение камеры. Закройте сканер и попробуйте ещё раз.",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text(
                        "Наведите на штрихкод или QR-код · коснитесь экрана для фокуса",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val active = AtomicBoolean(true)
        val delivered = AtomicBoolean(false)
        val frameCounter = AtomicInteger(0)
        val cameraExecutor = Executors.newSingleThreadExecutor()
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val reader = MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to CardFormat.entries.map(CardFormat::zxingFormat),
                    DecodeHintType.TRY_HARDER to true,
                    DecodeHintType.CHARACTER_SET to "UTF-8",
                ),
            )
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
                                packed,
                                proxy.width,
                                proxy.height,
                                proxy.imageInfo.rotationDegrees,
                            )
                            val baseSource: LuminanceSource = PlanarYUVLuminanceSource(
                                oriented.pixels,
                                oriented.width,
                                oriented.height,
                                0,
                                0,
                                oriented.width,
                                oriented.height,
                                false,
                            )
                            // Alternate polarity so light-on-dark screen codes scan reliably too.
                            val candidate = if (frameCounter.getAndIncrement() % 2 == 0) baseSource else baseSource.invert()
                            val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(candidate)))
                            val mappedFormat = result.barcodeFormat.toCardFormatOrNull()
                            if (mappedFormat != null && delivered.compareAndSet(false, true)) {
                                mainExecutor.execute {
                                    if (active.get()) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        currentOnScanned(mappedFormat, result.text)
                                    }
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
                val camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
                cameraRef = camera
                hasFlash = camera.cameraInfo.hasFlashUnit()
            } catch (failure: Exception) {
                Log.e("BarcodeScanner", "Failed to bind camera", failure)
                cameraError = true
            }
        }, mainExecutor)
        onDispose {
            active.set(false)
            analysis.clearAnalyzer()
            cameraRef?.let { cam -> runCatching { cam.cameraControl.enableTorch(false) } }
            cameraRef = null
            // Never wait for an unfinished provider future on the UI thread.
            boundProvider?.unbind(preview, analysis)
            cameraExecutor.shutdown()
        }
    }
}

@Composable
private fun ScannerViewfinderOverlay(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        },
    ) {
        drawRect(color = Color.Black.copy(alpha = 0.48f))
        val boxWidth = size.width * 0.78f
        val boxHeight = minOf(size.height * 0.34f, boxWidth * 0.72f)
        val left = (size.width - boxWidth) / 2f
        val top = (size.height - boxHeight) / 2f
        val cutout = Rect(Offset(left, top), Size(boxWidth, boxHeight))
        val radius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
        drawRoundRect(
            color = Color.Transparent,
            topLeft = cutout.topLeft,
            size = cutout.size,
            cornerRadius = radius,
            blendMode = BlendMode.Clear,
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.92f),
            topLeft = cutout.topLeft,
            size = cutout.size,
            cornerRadius = radius,
            style = Stroke(width = 2.5.dp.toPx()),
        )
    }
}
