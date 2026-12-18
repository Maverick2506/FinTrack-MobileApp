package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.Recurrence
import com.example.data.model.TransactionType
import com.example.domain.ParsedReceipt
import com.example.domain.ReceiptParser
import com.example.ocr.ReceiptOcrRecognizer
import com.example.ui.components.GlassPanel
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.ReceiptReviewForm
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.StaggeredEntryContainer
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel
import kotlinx.coroutines.launch

@Composable
fun ReceiptScannerScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel,
    onSavedToLedger: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val recognizer = remember { ReceiptOcrRecognizer() }

    DisposableEffect(recognizer) {
        onDispose { recognizer.close() }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var parsedReceipt by remember { mutableStateOf<ParsedReceipt?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) permissionDeniedOnce = true
    }

    fun handleExtractedText(rawText: String) {
        if (rawText.isBlank()) {
            scanError = "No readable text found on that receipt. Try brighter lighting or hold steady."
            isProcessing = false
            return
        }
        val parsed = ReceiptParser.parse(
            rawText = rawText,
            creditCards = uiState.snapshot.creditCards,
            rules = uiState.snapshot.rules
        )
        scanError = null
        parsedReceipt = parsed
        isProcessing = false
    }

    // Zero-permission Android Photo Picker for scanning saved receipt images
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isProcessing = true
        scanError = null
        coroutineScope.launch {
            recognizer.recognizeFromUri(context, uri)
                .onSuccess { text -> handleExtractedText(text) }
                .onFailure { err ->
                    scanError = err.localizedMessage ?: "Failed to read receipt image."
                    isProcessing = false
                }
        }
    }

    fun openPhotoPicker() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    AnimatedContent(
        targetState = parsedReceipt,
        transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
        label = "receipt_scanner_state"
    ) { activeParsed ->
        if (activeParsed != null) {
            ReceiptReviewForm(
                parsed = activeParsed,
                creditCards = uiState.snapshot.creditCards,
                onScanAgain = {
                    parsedReceipt = null
                    scanError = null
                },
                onSaveToLedger = { merchant, amount, category, date, acctId, acctName, acctType, notes ->
                    viewModel.saveTransaction(
                        existingId = null,
                        name = merchant,
                        amount = amount,
                        type = TransactionType.EXPENSE,
                        category = category,
                        date = date,
                        accountId = acctId,
                        accountName = acctName,
                        accountType = acctType,
                        isPaid = true,
                        recurrence = Recurrence.NONE,
                        notes = notes,
                        tags = listOf("receipt")
                    )
                    onSavedToLedger()
                }
            )
        } else if (!hasCameraPermission) {
            CameraPermissionGate(
                deniedOnce = permissionDeniedOnce,
                isProcessing = isProcessing,
                errorMessage = scanError,
                onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onPickPhoto = { openPhotoPicker() }
            )
        } else {
            LiveCameraReceiptCapture(
                isProcessing = isProcessing,
                errorMessage = scanError,
                onClearError = { scanError = null },
                onPickPhoto = { openPhotoPicker() },
                onCaptureBitmap = { bitmap, rotationDegrees ->
                    isProcessing = true
                    scanError = null
                    coroutineScope.launch {
                        recognizer.recognizeFromBitmap(bitmap, rotationDegrees)
                            .onSuccess { text -> handleExtractedText(text) }
                            .onFailure { err ->
                                scanError = err.localizedMessage ?: "OCR failed to process capture."
                                isProcessing = false
                            }
                    }
                },
                onCameraError = { msg ->
                    scanError = msg
                    isProcessing = false
                }
            )
        }
    }
}

@Composable
private fun CameraPermissionGate(
    deniedOnce: Boolean,
    isProcessing: Boolean,
    errorMessage: String?,
    onRequestPermission: () -> Unit,
    onPickPhoto: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        StaggeredEntryContainer(index = 0) {
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
                borderColor = EmeraldBorder
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(EmeraldSurface)
                            .border(1.dp, EmeraldBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DocumentScanner,
                            contentDescription = "Receipt scanner",
                            tint = Emerald400,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Text(
                        text = "Scan Receipts On-Device",
                        style = MaterialTheme.typography.titleLarge,
                        color = Zinc100,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = if (deniedOnce) {
                            "Camera permission was declined. You can grant camera access in system settings or pick a receipt photo from your gallery."
                        } else {
                            "Point your camera at any paper or digital receipt to automatically extract the merchant, total, date, and category — processed privately on your device."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Zinc400,
                        textAlign = TextAlign.Center
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(RoseSurface)
                                .border(1.dp, RoseBorder, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = Rose400,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    if (isProcessing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Emerald400
                            )
                            Text("Reading receipt text...", style = MaterialTheme.typography.bodyMedium, color = Zinc100)
                        }
                    } else {
                        PrimaryActionButton(
                            text = "Enable Camera Scanner",
                            icon = Icons.Outlined.CameraAlt,
                            onClick = onRequestPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            testTag = "receipt_grant_camera_button"
                        )
                        SecondaryActionButton(
                            text = "Pick Receipt Photo",
                            icon = Icons.Outlined.PhotoLibrary,
                            onClick = onPickPhoto,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            testTag = "receipt_pick_photo_button"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveCameraReceiptCapture(
    isProcessing: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onPickPhoto: () -> Unit,
    onCaptureBitmap: (android.graphics.Bitmap, Int) -> Unit,
    onCameraError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var cameraUnavailable by remember { mutableStateOf(false) }

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var cameraProvider: ProcessCameraProvider? = null

        providerFuture.addListener(
            {
                runCatching {
                    val provider = providerFuture.get()
                    cameraProvider = provider

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()

                    val selector = when {
                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> null
                    }

                    if (selector == null) {
                        cameraUnavailable = true
                        onCameraError("No camera detected on this device. Use the gallery button to scan a receipt photo.")
                    } else {
                        provider.unbindAll()
                        val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                        boundCamera = camera
                        imageCapture = capture
                        cameraUnavailable = false
                    }
                }.onFailure { err ->
                    cameraUnavailable = true
                    onCameraError(err.localizedMessage ?: "Camera preview unavailable. Pick a receipt photo instead.")
                }
            },
            mainExecutor
        )

        onDispose {
            runCatching { cameraProvider?.unbindAll() }
            boundCamera = null
            imageCapture = null
        }
    }

    fun takeReceiptPhoto() {
        val capture = imageCapture
        if (capture == null || isProcessing) return
        onClearError()
        capture.takePicture(
            mainExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val rotation = image.imageInfo.rotationDegrees
                        val bitmap = image.toBitmap()
                        onCaptureBitmap(bitmap, rotation)
                    } catch (e: Exception) {
                        onCameraError(e.localizedMessage ?: "Could not decode captured photo.")
                    } finally {
                        image.close()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    onCameraError(exception.localizedMessage ?: "Capture failed. Try again.")
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Zinc950)
    ) {
        if (!cameraUnavailable) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Reticle & Animated Scan Line Overlay
        ReceiptReticleOverlay(isScanning = isProcessing)

        // Top Instruction & Flash Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Zinc950.copy(alpha = 0.78f),
                border = androidx.compose.foundation.BorderStroke(1.dp, GlassBorder)
            ) {
                Text(
                    text = "Align receipt inside frame",
                    style = MaterialTheme.typography.labelMedium,
                    color = Zinc100,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }

            if (boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                Surface(
                    shape = CircleShape,
                    color = Zinc950.copy(alpha = 0.78f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassBorder)
                ) {
                    IconButton(
                        onClick = {
                            val next = !torchEnabled
                            torchEnabled = next
                            boundCamera?.cameraControl?.enableTorch(next)
                        },
                        modifier = Modifier.testTag("receipt_torch_button")
                    ) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                            contentDescription = if (torchEnabled) "Turn off flash" else "Turn on flash",
                            tint = if (torchEnabled) Emerald400 else Zinc100
                        )
                    }
                }
            }
        }

        // Bottom Controls Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Zinc950.copy(alpha = 0.92f), Zinc950)
                    )
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!errorMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(RoseSurface)
                        .border(1.dp, RoseBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = Rose400,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery Photo Picker (Zero-permission PickVisualMedia)
                Surface(
                    shape = CircleShape,
                    color = Zinc900.copy(alpha = 0.9f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassBorder)
                ) {
                    IconButton(
                        onClick = onPickPhoto,
                        enabled = !isProcessing,
                        modifier = Modifier.testTag("receipt_gallery_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = "Pick receipt photo from gallery",
                            tint = Zinc100
                        )
                    }
                }

                // Primary Capture Shutter Button
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(if (isProcessing || cameraUnavailable) Zinc850 else Emerald500)
                        .border(3.dp, Zinc100.copy(alpha = 0.85f), CircleShape)
                        .clickable(enabled = !isProcessing && !cameraUnavailable) { takeReceiptPhoto() }
                        .testTag("receipt_capture_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = Emerald400
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = "Capture and scan receipt",
                            tint = if (cameraUnavailable) Zinc500 else Zinc950,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                // Spacer to keep shutter symmetrically centered
                Spacer(Modifier.size(48.dp))
            }

            Text(
                text = if (isProcessing) "Extracting merchant, total & date on-device..."
                else "Tap shutter to scan · Or choose a photo from gallery",
                style = MaterialTheme.typography.labelSmall,
                color = Zinc400,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ReceiptReticleOverlay(isScanning: Boolean) {
    val scanTransition = rememberInfiniteTransition(label = "receipt_scan_beam")
    val beamProgress by scanTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "receipt_scan_beam_y"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val frameWidth = size.width * 0.80f
        val frameHeight = size.height * 0.56f
        val left = (size.width - frameWidth) / 2f
        val top = (size.height - frameHeight) / 2f - 20.dp.toPx()
        val right = left + frameWidth
        val bottom = top + frameHeight

        val scrimColor = Zinc950.copy(alpha = 0.42f)
        drawRect(color = scrimColor, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(size.width, top.coerceAtLeast(0f)))
        drawRect(color = scrimColor, topLeft = Offset(0f, bottom), size = androidx.compose.ui.geometry.Size(size.width, (size.height - bottom).coerceAtLeast(0f)))
        drawRect(color = scrimColor, topLeft = Offset(0f, top), size = androidx.compose.ui.geometry.Size(left, frameHeight))
        drawRect(color = scrimColor, topLeft = Offset(right, top), size = androidx.compose.ui.geometry.Size((size.width - right).coerceAtLeast(0f), frameHeight))

        val cornerLen = 26.dp.toPx()
        val strokeW = 3.dp.toPx()
        val bracketColor = Emerald400

        // Top-Left corner
        drawLine(bracketColor, Offset(left, top + cornerLen), Offset(left, top), strokeW, StrokeCap.Round)
        drawLine(bracketColor, Offset(left, top), Offset(left + cornerLen, top), strokeW, StrokeCap.Round)
        // Top-Right corner
        drawLine(bracketColor, Offset(right - cornerLen, top), Offset(right, top), strokeW, StrokeCap.Round)
        drawLine(bracketColor, Offset(right, top), Offset(right, top + cornerLen), strokeW, StrokeCap.Round)
        // Bottom-Left corner
        drawLine(bracketColor, Offset(left, bottom - cornerLen), Offset(left, bottom), strokeW, StrokeCap.Round)
        drawLine(bracketColor, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeW, StrokeCap.Round)
        // Bottom-Right corner
        drawLine(bracketColor, Offset(right - cornerLen, bottom), Offset(right, bottom), strokeW, StrokeCap.Round)
        drawLine(bracketColor, Offset(right, bottom - cornerLen), Offset(right, bottom), strokeW, StrokeCap.Round)

        if (isScanning) {
            val beamY = top + frameHeight * beamProgress
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Emerald400, Color.Transparent),
                    startX = left,
                    endX = right
                ),
                start = Offset(left + 6.dp.toPx(), beamY),
                end = Offset(right - 6.dp.toPx(), beamY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
