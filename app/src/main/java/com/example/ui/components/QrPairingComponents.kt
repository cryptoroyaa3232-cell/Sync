package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Generates a crisp offline QR Code Bitmap using ZXing pure-Java core.
 * Reads actual BitMatrix dimensions so non-square or resized outputs never crash or distort.
 */
fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
    val trimmed = content.trim()
    if (trimmed.isBlank() || sizePx <= 0) return null
    return runCatching {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(trimmed, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }.onFailure { err ->
        Log.e("QrPairing", "Failed to encode QR code for payload length=${trimmed.length}", err)
    }.getOrNull()
}

private sealed interface QrRenderState {
    data object Loading : QrRenderState
    data class Ready(val bitmap: Bitmap) : QrRenderState
    data object Error : QrRenderState
}

@Composable
fun QrCodeCard(
    payload: String,
    size: Dp = 200.dp,
    isLoadingExternal: Boolean = false,
    errorMessage: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    var retryTick by remember { mutableStateOf(0) }
    val renderState by androidx.compose.runtime.produceState<QrRenderState>(
        initialValue = QrRenderState.Loading,
        key1 = payload,
        key2 = isLoadingExternal,
        key3 = retryTick
    ) {
        if (isLoadingExternal || payload.isBlank()) {
            value = if (isLoadingExternal) QrRenderState.Loading else QrRenderState.Error
            return@produceState
        }
        value = QrRenderState.Loading
        val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            generateQrBitmap(payload, 512)
        }
        value = if (bmp != null) QrRenderState.Ready(bmp) else QrRenderState.Error
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(FocusRadius.lg))
            .background(Color.White)
            .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(FocusRadius.lg))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        when (val state = renderState) {
            is QrRenderState.Loading -> {
                androidx.compose.material3.CircularProgressIndicator(
                    color = tokens.primary,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(32.dp)
                )
            }
            is QrRenderState.Ready -> {
                Image(
                    bitmap = state.bitmap.asImageBitmap(),
                    contentDescription = "Pairing QR Code",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            is QrRenderState.Error -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = "QR unavailable",
                        tint = Color(0xFF6B7280),
                        modifier = Modifier.size(36.dp)
                    )
                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF4B5563),
                            textAlign = TextAlign.Center
                        )
                    }
                    if (onRetry != null) {
                        Button(
                            onClick = {
                                retryTick++
                                onRetry()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                            shape = RoundedCornerShape(FocusRadius.pill),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text(
                                text = "تلاش مجدد",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Offline CameraX + ZXing live QR code scanner with graceful permission handling.
 */
@Composable
fun QrCameraScanner(
    isFa: Boolean,
    onQrScanned: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = LocalGlassTokens.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val delivered = remember { AtomicBoolean(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasPermission) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(FocusRadius.xl))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = tokens.primary,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = if (isFa) {
                        "برای اسکن کد QR اجازه دسترسی به دوربین لازم است. می‌توانید از تب کد ۶ رقمی هم استفاده کنید."
                    } else {
                        "Camera permission is required to scan the QR code. You can also enter the 6-digit code manually."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = { launcher.launch(Manifest.permission.CAMERA) },
                    shape = RoundedCornerShape(FocusRadius.pill),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                    modifier = Modifier.testTag("grant_camera_button")
                ) {
                    Text(
                        text = if (isFa) "فعال‌سازی دوربین" else "Enable Camera",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        return
    }

    if (cameraError != null) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(FocusRadius.xl))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = cameraError.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember {
        MultiFormatReader().apply {
            setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            analyzerExecutor.shutdown()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(FocusRadius.xl))
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    runCatching {
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                            try {
                                val text = decodeQrFromImageProxy(reader, imageProxy)
                                if (!text.isNullOrBlank() && delivered.compareAndSet(false, true)) {
                                    previewView.post { onQrScanned(text) }
                                }
                            } catch (t: Throwable) {
                                Log.w("QrScanner", "Decode error", t)
                            } finally {
                                imageProxy.close()
                            }
                        }
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    }.onFailure { err ->
                        Log.w("QrScanner", "Camera bind failed", err)
                        cameraError = if (isFa) {
                            "دوربین در دسترس نیست. لطفاً کد ۶ رقمی را به‌صورت دستی وارد کنید."
                        } else {
                            "Camera unavailable. Please enter the 6-digit code manually."
                        }
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            }
        )

        // Subtle viewfinder frame
        Box(
            modifier = Modifier
                .size(210.dp)
                .border(
                    width = 2.5.dp,
                    color = Color.White.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(24.dp)
                )
        )
    }
}

private fun decodeQrFromImageProxy(reader: MultiFormatReader, imageProxy: ImageProxy): String? {
    val plane = imageProxy.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val data = ByteArray(buffer.remaining())
    buffer.get(data)
    val width = imageProxy.width
    val height = imageProxy.height
    val rowStride = plane.rowStride

    val luminanceSource = if (rowStride == width) {
        PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
    } else {
        val compact = ByteArray(width * height)
        for (y in 0 until height) {
            val srcOffset = y * rowStride
            val dstOffset = y * width
            if (srcOffset + width <= data.size) {
                System.arraycopy(data, srcOffset, compact, dstOffset, width)
            }
        }
        PlanarYUVLuminanceSource(compact, width, height, 0, 0, width, height, false)
    }

    val binaryBitmap = BinaryBitmap(HybridBinarizer(luminanceSource))
    return try {
        reader.decodeWithState(binaryBitmap).text
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}
