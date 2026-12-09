package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size as AndroidSize
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.LiveLogBuffer
import com.example.core.QrCodeUtils
import com.example.i18n.LocalStrings
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MonoTextStyle
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen CameraX QR code scanner for instant import of VLESS/VMess/Trojan/Shadowsocks/
 * Hysteria2/WireGuard/WARP links, Base64/JSON bundles, and HTTPS subscription URLs.
 *
 * Features:
 * - High-resolution `ImageAnalysis` (`1280x720` via `ResolutionSelector`) for dense Reality/xHTTP QRs
 * - Stride-safe YUV extraction with low-contrast and dark-mode (inverted) QR decoding
 * - Proper `ProcessCameraProvider.unbindAll()` cleanup when dismissed
 * - Torch toggle, tap-to-focus with visual ring, pinch-to-zoom, and quick 1x/2x toggle
 * - Back-camera default with automatic front-camera fallback and gallery Photo Picker action
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerDialog(
    onScanned: (String) -> Unit,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val semantic = LocalSemanticColors.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasPermission = granted
            permissionRequestedOnce = true
            if (!granted) {
                val activity = context.findActivity()
                permanentlyDenied = activity != null &&
                    !ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.CAMERA
                    )
            }
        }
    )

    // Request camera permission immediately when the user opens the scanner
    LaunchedEffect(Unit) {
        if (!hasPermission && !permissionRequestedOnce) {
            permissionRequestedOnce = true
            runCatching { permLauncher.launch(Manifest.permission.CAMERA) }
        }
    }

    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var minZoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(1f) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var detectedSuccess by remember { mutableStateOf(false) }

    val handled = remember { AtomicBoolean(false) }
    val isDisposed = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }

    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(850L)
            focusTapOffset = null
        }
    }

    // Explicitly unbind CameraX use cases and stop torch when closing the dialog
    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            runCatching { cameraProviderRef?.unbindAll() }
            boundCamera = null
            cameraProviderRef = null
            runCatching { executor.shutdownNow() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("qr_scanner_dialog"),
            color = if (hasPermission && cameraError == null) Color.Black else MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    hasPermission && cameraError == null -> {
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx).apply {
                                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                }
                                previewViewRef = previewView

                                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                providerFuture.addListener({
                                    if (isDisposed.get()) {
                                        runCatching { providerFuture.get().unbindAll() }
                                        return@addListener
                                    }
                                    runCatching {
                                        val provider = providerFuture.get()
                                        if (isDisposed.get()) {
                                            runCatching { provider.unbindAll() }
                                            return@runCatching
                                        }
                                        cameraProviderRef = provider

                                        val selector = when {
                                            provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                                                CameraSelector.DEFAULT_BACK_CAMERA
                                            provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                                                CameraSelector.DEFAULT_FRONT_CAMERA
                                            else -> throw IllegalStateException(strings.qrCameraUnavailable)
                                        }

                                        val analysisResolution = ResolutionSelector.Builder()
                                            .setResolutionStrategy(
                                                ResolutionStrategy(
                                                    AndroidSize(1280, 720),
                                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                                )
                                            )
                                            .build()

                                        val preview = Preview.Builder()
                                            .build()
                                            .also { it.surfaceProvider = previewView.surfaceProvider }

                                        val analysis = ImageAnalysis.Builder()
                                            .setResolutionSelector(analysisResolution)
                                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                            .build()
                                            .also { imageAnalysis ->
                                                imageAnalysis.setAnalyzer(executor) { imageProxy ->
                                                    try {
                                                        if (!isDisposed.get() && !handled.get()) {
                                                            val text = QrCodeUtils.decodeImageProxy(imageProxy)
                                                            if (!text.isNullOrBlank() && handled.compareAndSet(false, true)) {
                                                                previewView.post {
                                                                    if (isDisposed.get()) return@post
                                                                    runCatching {
                                                                        detectedSuccess = true
                                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                        LiveLogBuffer.i("QR", "Decoded QR payload (${text.length} chars)")
                                                                        runCatching { boundCamera?.cameraControl?.enableTorch(false) }
                                                                        runCatching { provider.unbindAll() }
                                                                        onScanned(text.trim())
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    } finally {
                                                        runCatching { imageProxy.close() }
                                                    }
                                                }
                                            }

                                        provider.unbindAll()
                                        val camera = provider.bindToLifecycle(
                                            lifecycleOwner,
                                            selector,
                                            preview,
                                            analysis
                                        )
                                        boundCamera = camera
                                        hasFlash = camera.cameraInfo.hasFlashUnit()
                                        val zState = camera.cameraInfo.zoomState.value
                                        val minZ = (zState?.minZoomRatio ?: 1f).coerceAtLeast(0.5f)
                                        val maxZ = (zState?.maxZoomRatio ?: 1f).coerceIn(minZ, 6f)
                                        minZoomRatio = minZ
                                        maxZoomRatio = maxZ
                                        zoomRatio = (zState?.zoomRatio ?: 1f).coerceIn(minZ, maxZ)
                                    }.onFailure { err ->
                                        if (!isDisposed.get()) {
                                            LiveLogBuffer.e("QR", "CameraX start failed: ${err.message}")
                                            cameraError = err.localizedMessage ?: strings.qrCameraUnavailable
                                        }
                                    }
                                }, ContextCompat.getMainExecutor(ctx))

                                previewView
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures { offset ->
                                        val cam = boundCamera ?: return@detectTapGestures
                                        val pv = previewViewRef ?: return@detectTapGestures
                                        focusTapOffset = offset
                                        runCatching {
                                            val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                                            val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                                .build()
                                            cam.cameraControl.startFocusAndMetering(action)
                                        }
                                    }
                                }
                                .pointerInput(minZoomRatio, maxZoomRatio) {
                                    detectTransformGestures { _, _, zoomChange, _ ->
                                        val safeMax = maxZoomRatio.coerceAtLeast(minZoomRatio)
                                        if (safeMax <= 1.05f || zoomChange == 1f) return@detectTransformGestures
                                        val cam = boundCamera ?: return@detectTransformGestures
                                        val next = (zoomRatio * zoomChange).coerceIn(minZoomRatio, safeMax)
                                        zoomRatio = next
                                        runCatching { cam.cameraControl.setZoomRatio(next) }
                                    }
                                }
                        )

                        // Scrim + cutout + animated corner viewfinder
                        QrViewfinderOverlay(
                            accentColor = if (detectedSuccess) semantic.pingFast else MaterialTheme.colorScheme.primary,
                            focusTapOffset = focusTapOffset,
                            isScanning = !detectedSuccess,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Translucent Top App Bar
                        TopAppBar(
                            title = {
                                Text(
                                    text = strings.qrScannerTitle,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            navigationIcon = {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("qr_scanner_close")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = strings.close,
                                        tint = Color.White
                                    )
                                }
                            },
                            actions = {
                                TextButton(
                                    onClick = {
                                        onDismiss()
                                        onPickFromGallery()
                                    },
                                    modifier = Modifier.testTag("qr_scanner_gallery")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoLibrary,
                                        contentDescription = strings.qrPickImage,
                                        modifier = Modifier.size(18.dp),
                                        tint = Color.White
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.qrPickImage, color = Color.White)
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Black.copy(alpha = 0.42f)
                            )
                        )

                        // Bottom controls: Torch, Zoom toggle, Hint pill
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasFlash) {
                                    Surface(
                                        onClick = {
                                            val next = !torchEnabled
                                            torchEnabled = next
                                            runCatching { boundCamera?.cameraControl?.enableTorch(next) }
                                        },
                                        shape = CircleShape,
                                        color = if (torchEnabled) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            Color.Black.copy(alpha = 0.62f)
                                        },
                                        modifier = Modifier
                                            .size(52.dp)
                                            .testTag("qr_scanner_torch")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                                contentDescription = strings.qrToggleTorch,
                                                tint = if (torchEnabled) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    Color.White
                                                }
                                            )
                                        }
                                    }
                                }

                                if (maxZoomRatio >= 1.8f) {
                                    Surface(
                                        onClick = {
                                            val safeMax = maxZoomRatio.coerceAtLeast(minZoomRatio)
                                            val target = if (zoomRatio < 1.7f) 2f.coerceIn(minZoomRatio, safeMax)
                                            else 1f.coerceIn(minZoomRatio, safeMax)
                                            zoomRatio = target
                                            runCatching { boundCamera?.cameraControl?.setZoomRatio(target) }
                                        },
                                        shape = RoundedCornerShape(50),
                                        color = if (zoomRatio > 1.15f) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            Color.Black.copy(alpha = 0.62f)
                                        },
                                        modifier = Modifier
                                            .height(52.dp)
                                            .testTag("qr_scanner_zoom")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 18.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = String.format(Locale.US, "%.1fx", zoomRatio),
                                                style = MonoTextStyle.copy(fontWeight = FontWeight.Bold),
                                                color = if (zoomRatio > 1.15f) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    Color.White
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = strings.qrScannerHint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }

                    hasPermission && cameraError != null -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            TopAppBar(
                                title = { Text(strings.qrScannerTitle) },
                                navigationIcon = {
                                    IconButton(onClick = onDismiss) {
                                        Icon(Icons.Rounded.Close, contentDescription = strings.close)
                                    }
                                }
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(MaterialTheme.colorScheme.errorContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(34.dp),
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = strings.qrCameraUnavailable,
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = cameraError.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(24.dp))
                                Button(
                                    onClick = {
                                        onDismiss()
                                        onPickFromGallery()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.qrPickImage)
                                }
                            }
                        }
                    }

                    else -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            TopAppBar(
                                title = { Text(strings.qrScannerTitle) },
                                navigationIcon = {
                                    IconButton(onClick = onDismiss) {
                                        Icon(Icons.Rounded.Close, contentDescription = strings.close)
                                    }
                                }
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CameraAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(34.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = strings.qrPermissionTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = strings.qrPermissionBody,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(24.dp))
                                if (permanentlyDenied) {
                                    Button(
                                        onClick = {
                                            val intent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null)
                                            )
                                            runCatching { context.startActivity(intent) }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("qr_open_settings_button")
                                    ) {
                                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(strings.qrOpenSettings)
                                    }
                                } else {
                                    Button(
                                        onClick = { runCatching { permLauncher.launch(Manifest.permission.CAMERA) } },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("qr_grant_permission_button")
                                    ) {
                                        Text(strings.qrGrantPermission)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onPickFromGallery()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.qrPickImage)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrViewfinderOverlay(
    accentColor: Color,
    focusTapOffset: Offset?,
    isScanning: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "qr_scan_beam")
    val beamProgress by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beam_y"
    )

    Canvas(modifier = modifier) {
        val boxSize = (size.minDimension * 0.72f).coerceAtMost(340.dp.toPx())
        val left = (size.width - boxSize) / 2f
        val top = (size.height - boxSize) / 2f - 18.dp.toPx()
        val radius = 24.dp.toPx()
        val rect = Rect(left, top, left + boxSize, top + boxSize)

        val cutout = Path().apply {
            addRoundRect(RoundRect(rect, CornerRadius(radius, radius)))
        }

        // Semi-transparent dimmed surround outside the viewfinder square
        clipPath(cutout, clipOp = ClipOp.Difference) {
            drawRect(color = Color.Black.copy(alpha = 0.56f))
        }

        // Subtle inner outline
        drawRoundRect(
            color = Color.White.copy(alpha = 0.25f),
            topLeft = Offset(left, top),
            size = Size(boxSize, boxSize),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = 1.dp.toPx())
        )

        // Animated laser beam inside cutout
        if (isScanning) {
            val y = top + boxSize * beamProgress
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        accentColor.copy(alpha = 0.85f),
                        Color.Transparent
                    ),
                    startX = left + 16.dp.toPx(),
                    endX = left + boxSize - 16.dp.toPx()
                ),
                start = Offset(left + 16.dp.toPx(), y),
                end = Offset(left + boxSize - 16.dp.toPx(), y),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Crisp accent corner brackets
        val strokePx = 4.dp.toPx()
        val arm = 26.dp.toPx()
        val arcSize = Size(radius * 2, radius * 2)
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)

        // Top-left
        drawArc(accentColor, 180f, 90f, false, Offset(left, top), arcSize, style = stroke)
        drawLine(accentColor, Offset(left + radius, top), Offset(left + radius + arm, top), strokePx, StrokeCap.Round)
        drawLine(accentColor, Offset(left, top + radius), Offset(left, top + radius + arm), strokePx, StrokeCap.Round)

        // Top-right
        drawArc(accentColor, 270f, 90f, false, Offset(rect.right - radius * 2, top), arcSize, style = stroke)
        drawLine(accentColor, Offset(rect.right - radius - arm, top), Offset(rect.right - radius, top), strokePx, StrokeCap.Round)
        drawLine(accentColor, Offset(rect.right, top + radius), Offset(rect.right, top + radius + arm), strokePx, StrokeCap.Round)

        // Bottom-left
        drawArc(accentColor, 90f, 90f, false, Offset(left, rect.bottom - radius * 2), arcSize, style = stroke)
        drawLine(accentColor, Offset(left + radius, rect.bottom), Offset(left + radius + arm, rect.bottom), strokePx, StrokeCap.Round)
        drawLine(accentColor, Offset(left, rect.bottom - radius - arm), Offset(left, rect.bottom - radius), strokePx, StrokeCap.Round)

        // Bottom-right
        drawArc(accentColor, 0f, 90f, false, Offset(rect.right - radius * 2, rect.bottom - radius * 2), arcSize, style = stroke)
        drawLine(accentColor, Offset(rect.right - radius - arm, rect.bottom), Offset(rect.right - radius, rect.bottom), strokePx, StrokeCap.Round)
        drawLine(accentColor, Offset(rect.right, rect.bottom - radius - arm), Offset(rect.right, rect.bottom - radius), strokePx, StrokeCap.Round)

        // Tap-to-focus ring indicator
        if (focusTapOffset != null) {
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = 28.dp.toPx(),
                center = focusTapOffset,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
