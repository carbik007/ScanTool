package cz.carbol.scantool.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.graphics.Rect
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import cz.carbol.scantool.R
import cz.carbol.scantool.camera.CameraMode
import cz.carbol.scantool.camera.rememberCameraCore
import cz.carbol.scantool.camera.ScannerCode
import cz.carbol.scantool.camera.ScannerEngine
import cz.carbol.scantool.ui.performScanVibration
import cz.carbol.scantool.ui.components.HorizontalZoomControl
import cz.carbol.scantool.ui.components.VerticalZoomControl
import cz.carbol.scantool.ui.components.RoundActionButton
import cz.carbol.scantool.ui.components.ScanToolHeader
import cz.carbol.scantool.data.settings.AppSettings
import cz.carbol.scantool.data.settings.locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private typealias DetectedCode = ScannerCode

private data class ScanResultUi(
    val value: String,
    val formatName: String,
)

@Composable
fun ScannerScreen(
    settings: AppSettings = AppSettings(),
    sharedZoom: Float = 0f,
    onSharedZoomChange: (Float) -> Unit = {},
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit = {},
    onScanCommitted: (String, String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scope = rememberCoroutineScope()
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionGranted = it
    }

    var detectedCodes by remember { mutableStateOf<List<DetectedCode>>(emptyList()) }
    var selectedValue by remember { mutableStateOf<String?>(null) }
    var lastScan by remember { mutableStateOf<ScanResultUi?>(null) }
    var successFlash by remember { mutableStateOf(false) }
    var torchEnabled by remember(settings.rememberTorch, settings.lastTorch) { mutableStateOf(if (settings.rememberTorch) settings.lastTorch else false) }
    var zoom by remember(settings.lockZoom, sharedZoom) {
        mutableFloatStateOf(if (settings.lockZoom) sharedZoom else 0f)
    }
    var previewWidthPx by remember { mutableFloatStateOf(1f) }
    var scanPaused by remember { mutableStateOf(false) }
    var finderTarget by remember { mutableStateOf<String?>(null) }
    var finderMatched by remember { mutableStateOf(false) }
    var finderDialogOpen by remember { mutableStateOf(false) }
    var finderDraft by remember { mutableStateOf("") }
    var lastAutoZoomAt by remember { mutableStateOf(0L) }
    val scannerEngine = remember { ScannerEngine() }
    val currentSettings by rememberUpdatedState(settings)
    val currentSharedZoomChange by rememberUpdatedState(onSharedZoomChange)

    val cameraCore = rememberCameraCore(
        mode = CameraMode.Scanner,
        enabled = permissionGranted,
        initialZoom = zoom,
        initialTorch = torchEnabled,
    )
    val cameraController = cameraCore.controller
    val options = remember(settings.enabledFormats, finderTarget) {
        val configuredFormats = if (finderTarget != null) {
            setOf("EAN_13", "EAN_8", "UPC_A", "UPC_E")
        } else {
            settings.enabledFormats
        }
        val formats = configuredFormats.mapNotNull {
            when (it) {
                "EAN_13" -> Barcode.FORMAT_EAN_13
                "EAN_8" -> Barcode.FORMAT_EAN_8
                "UPC_A" -> Barcode.FORMAT_UPC_A
                "UPC_E" -> Barcode.FORMAT_UPC_E
                "QR_CODE" -> Barcode.FORMAT_QR_CODE
                "CODE_128" -> Barcode.FORMAT_CODE_128
                "CODE_39" -> Barcode.FORMAT_CODE_39
                "DATA_MATRIX" -> Barcode.FORMAT_DATA_MATRIX
                else -> null
            }
        }
        val first = formats.firstOrNull() ?: Barcode.FORMAT_ALL_FORMATS
        BarcodeScannerOptions.Builder().setBarcodeFormats(first, *formats.drop(1).toIntArray()).build()
    }
    val barcodeScanner: BarcodeScanner = remember(options) { BarcodeScanning.getClient(options) }
    val speechLocale = settings.language.locale ?: currentAppLocale(context)
    val tts = rememberTextToSpeech(context, speechLocale)

    fun speak(value: String) {
        val engine = tts.value ?: return
        scope.launch {
            // Úvodní slovo zůstává vždy s normální rychlostí.
            engine.setSpeechRate(1.0f)
            engine.speak(
                context.getString(R.string.spoken_scanned),
                TextToSpeech.QUEUE_FLUSH,
                null,
                "scan-prefix-${System.nanoTime()}",
            )
            delay(650L)

            // Každý znak je samostatná utterance; prodleva proto skutečně odpovídá posuvníku.
            engine.setSpeechRate(settings.speechRate)
            value.forEachIndexed { index, character ->
                engine.speak(
                    character.toString(),
                    TextToSpeech.QUEUE_ADD,
                    null,
                    "scan-char-$index-${System.nanoTime()}",
                )
                if (index < value.lastIndex && settings.digitPauseMs > 0) {
                    engine.playSilentUtterance(
                        settings.digitPauseMs.toLong(),
                        TextToSpeech.QUEUE_ADD,
                        "scan-pause-$index-${System.nanoTime()}",
                    )
                }
            }
        }
    }

    fun commit(code: DetectedCode) {
        if (scanPaused) return
        val target = finderTarget
        if (target != null && !eanMatches(target, code.value)) return
        scannerEngine.markCommitted(code.value)
        selectedValue = code.value
        val formatName = barcodeFormatName(code.format)
        val committedValue = target ?: code.value
        lastScan = ScanResultUi(committedValue, formatName)
        onScanCommitted(committedValue, formatName)
        successFlash = true
        if (target != null) {
            finderMatched = true
            scanPaused = true
            if (settings.vibration) performScanVibration(context, strong = true)
            if (settings.sound) playFinderMatchTone()
        } else {
            if (settings.vibration) performScanVibration(context, strong = false)
            if (settings.sound && code.format != Barcode.FORMAT_QR_CODE) speak(code.value)
            if (!settings.continuousScanning) scanPaused = true
        }
        if (code.format == Barcode.FORMAT_QR_CODE && settings.autoOpenQrUrl && isWebUrl(code.value)) openQrAction(context, code.value)
        scope.launch {
            delay(550)
            successFlash = false
        }
    }

    val currentCommit by rememberUpdatedState(newValue = { code: DetectedCode -> commit(code) })

    DisposableEffect(permissionGranted, barcodeScanner, cameraController) {
        if (permissionGranted) {
            cameraController.setImageAnalysisAnalyzer(
                ContextCompat.getMainExecutor(context),
                MlKitAnalyzer(
                    listOf(barcodeScanner),
                    ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
                    ContextCompat.getMainExecutor(context),
                ) { result ->
                    val rawCodes = result?.getValue(barcodeScanner).orEmpty().mapNotNull { barcode ->
                        val value = barcode.rawValue?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val bounds = barcode.boundingBox ?: return@mapNotNull null
                        ScannerCode(value, barcode.format, Rect(bounds))
                    }
                    val frame = scannerEngine.processFrame(
                        codes = rawCodes,
                        selectedValue = selectedValue,
                        scanningPaused = scanPaused,
                    )
                    detectedCodes = frame.codes

                    val focusCode = finderTarget?.let { target ->
                        frame.codes.firstOrNull { eanMatches(target, it.value) }
                    } ?: frame.preferredCode
                    focusCode?.let { code ->
                        val now = System.currentTimeMillis()
                        val relativeWidth = code.bounds.width().toFloat() / previewWidthPx.coerceAtLeast(1f)
                        val targetZoom = when {
                            relativeWidth < .16f -> (zoom + .055f).coerceAtMost(1f)
                            relativeWidth > .72f -> (zoom - .035f).coerceAtLeast(0f)
                            else -> zoom
                        }
                        if (currentSettings.autoZoom && targetZoom != zoom && now - lastAutoZoomAt >= 120L) {
                            lastAutoZoomAt = now
                            zoom = targetZoom
                            cameraCore.setLinearZoom(zoom)
                            if (currentSettings.lockZoom) currentSharedZoomChange(zoom)
                        }
                    }

                    val target = finderTarget
                    if (target != null) {
                        frame.codes.firstOrNull { eanMatches(target, it.value) }?.let(currentCommit)
                    } else {
                        frame.automaticCommit?.let(currentCommit)
                    }
                },
            )
        }
        onDispose {
            cameraController.clearImageAnalysisAnalyzer()
            scannerEngine.reset()
        }
    }

    DisposableEffect(barcodeScanner) {
        onDispose { barcodeScanner.close() }
    }

    LaunchedEffect(Unit) {
        if (!permissionGranted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    LaunchedEffect(isLandscape, torchEnabled, permissionGranted, cameraCore) {
        if (permissionGranted && torchEnabled) {
            delay(180L)
            cameraCore.enableTorch(true)
            delay(320L)
            cameraCore.enableTorch(true)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!isLandscape) {
            ScanToolHeader(stringResource(R.string.scanner_title), stringResource(R.string.scanner_subtitle))
        }

        if (!permissionGranted) {
            PermissionPanel(onGrant = { permissionLauncher.launch(Manifest.permission.CAMERA) })
        } else {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(
                        start = if (isLandscape) 6.dp else 14.dp,
                        end = if (isLandscape) 6.dp else 14.dp,
                        top = if (isLandscape) 4.dp else 0.dp,
                    )
                    .background(Color.Black, RoundedCornerShape(28.dp))
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .padding(end = if (isLandscape) 82.dp else 0.dp)
                        .onSizeChanged { previewWidthPx = it.width.toFloat().coerceAtLeast(1f) },
                ) {
                AndroidView(
                    factory = { viewContext ->
                        PreviewView(viewContext).apply {
                            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            controller = cameraController
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                ScannerOverlay(
                    codes = detectedCodes,
                    selectedValue = selectedValue,
                    successFlash = successFlash,
                    windowSize = settings.scanWindowSize,
                    customScale = settings.customScanWindowScale,
                    onCodeTap = { tapped -> commit(tapped) },
                )

                if (!isLandscape) {
                    HorizontalZoomControl(
                        zoom = zoom,
                        onZoomChange = {
                            zoom = it
                            cameraCore.setLinearZoom(it)
                            if (settings.lockZoom) onSharedZoomChange(it)
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }

                Text(
                    if (finderTarget == null) {
                        stringResource(R.string.scanner_hint)
                    } else {
                        stringResource(R.string.ean_finder_camera_hint, finderTarget.orEmpty())
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp)
                        .background(Color.Black.copy(alpha = .58f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )

                if (successFlash) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(82.dp)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = .94f),
                                RoundedCornerShape(28.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(50.dp),
                        )
                    }
                }
                }

                if (isLandscape) {
                    VerticalZoomControl(
                        zoom = zoom,
                        onZoomChange = {
                            zoom = it
                            cameraCore.setLinearZoom(it)
                            if (settings.lockZoom) onSharedZoomChange(it)
                        },
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(76.dp).padding(6.dp),
                    )
                }
            }

            ScanResultPanel(
                result = lastScan,
                torchEnabled = torchEnabled,
                onTorch = {
                    torchEnabled = !torchEnabled
                    cameraCore.enableTorch(torchEnabled)
                    if (settings.rememberTorch) onSettingsChange { it.copy(lastTorch = torchEnabled) }
                },
                onCopy = { value ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.clipboard_scan_label), value))
                },
                onSpeak = { value -> speak(value) },
                onQrAction = { value -> openQrAction(context, value) },
                scanPaused = scanPaused,
                finderTarget = finderTarget,
                finderMatched = finderMatched,
                onOpenFinder = {
                    finderDraft = finderTarget.orEmpty()
                    finderDialogOpen = true
                },
                onStopFinder = {
                    finderTarget = null
                    finderMatched = false
                    scanPaused = false
                    selectedValue = null
                    detectedCodes = emptyList()
                    scannerEngine.rearm()
                },
                onContinue = {
                    scanPaused = false
                    finderMatched = false
                    if (finderTarget != null) lastScan = null
                    selectedValue = finderTarget
                    scannerEngine.rearm()
                },
                compact = isLandscape,
            )
        }
    }
    if (finderDialogOpen) {
        val validTarget = finderDraft.length in setOf(8, 12, 13) && finderDraft.all(Char::isDigit)
        AlertDialog(
            onDismissRequest = { finderDialogOpen = false },
            title = { Text(stringResource(R.string.ean_finder_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.ean_finder_description), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = finderDraft,
                        onValueChange = { value ->
                            if (value.length <= 13 && value.all(Char::isDigit)) finderDraft = value
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.ean_finder_input)) },
                        supportingText = {
                            Text(
                                if (finderDraft.isEmpty() || validTarget) {
                                    stringResource(R.string.ean_finder_supported)
                                } else {
                                    stringResource(R.string.ean_finder_invalid)
                                },
                            )
                        },
                        isError = finderDraft.isNotEmpty() && !validTarget,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        finderTarget = finderDraft
                        finderMatched = false
                        scanPaused = false
                        selectedValue = finderDraft
                        lastScan = null
                        detectedCodes = emptyList()
                        scannerEngine.rearm()
                        finderDialogOpen = false
                    },
                    enabled = validTarget,
                ) { Text(stringResource(R.string.ean_finder_start)) }
            },
            dismissButton = {
                TextButton(onClick = { finderDialogOpen = false }) { Text(stringResource(R.string.history_cancel)) }
            },
        )
    }
}

@Composable
private fun ScannerOverlay(
    codes: List<DetectedCode>,
    selectedValue: String?,
    successFlash: Boolean,
    windowSize: cz.carbol.scantool.data.settings.ScanWindowSize,
    customScale: Float,
    onCodeTap: (DetectedCode) -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "scanner-laser")
    val laser by transition.animateFloat(
        initialValue = .12f,
        targetValue = .88f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
        label = "scanner-laser-position",
    )

    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(codes) {
                detectTapGestures { tap ->
                    codes.lastOrNull { it.bounds.contains(tap.x.toInt(), tap.y.toInt()) }?.let(onCodeTap)
                }
            },
    ) {
        drawRect(Color.Black.copy(alpha = .18f))

        if (codes.isEmpty()) {
            val scale = when (windowSize) {
                cz.carbol.scantool.data.settings.ScanWindowSize.SMALL -> .48f
                cz.carbol.scantool.data.settings.ScanWindowSize.MEDIUM -> .68f
                cz.carbol.scantool.data.settings.ScanWindowSize.LARGE -> .86f
                cz.carbol.scantool.data.settings.ScanWindowSize.CUSTOM -> customScale.coerceIn(.35f, .95f)
            }
            val width = size.width * scale
            val height = size.height * (scale * .46f).coerceIn(.18f, .55f)
            val left = (size.width - width) / 2f
            val right = left + width
            val top = (size.height - height) / 2f
            val bottom = top + height
            drawZebraCorners(ComposeRect(left, top, right, bottom), Color(0xFF24E07A), 7f)
            val y = top + (bottom - top) * laser
            drawLine(Color(0xFF24E07A).copy(alpha = .90f), Offset(left + 20f, y), Offset(right - 20f, y), 4f, StrokeCap.Round)
        } else {
            codes.forEach { code ->
                val isSelected = code.value == selectedValue
                val rect = ComposeRect(code.bounds.left.toFloat(), code.bounds.top.toFloat(), code.bounds.right.toFloat(), code.bounds.bottom.toFloat())
                val color = if (successFlash && isSelected) Color(0xFF63FF9F) else if (isSelected) Color(0xFF24E07A) else Color(0xFF9BE8BA)
                drawRoundRect(
                    color = color.copy(alpha = if (isSelected) .20f else .10f),
                    topLeft = rect.topLeft,
                    size = rect.size,
                    cornerRadius = CornerRadius(12f),
                )
                drawRoundRect(
                    color = color,
                    topLeft = rect.topLeft,
                    size = rect.size,
                    cornerRadius = CornerRadius(12f),
                    style = Stroke(width = if (isSelected) 5f else 3f),
                )
                if (isSelected) drawZebraCorners(rect, color, 8f)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawZebraCorners(rect: ComposeRect, color: Color, stroke: Float) {
    val arm = (rect.width.coerceAtMost(rect.height) * .22f).coerceIn(28f, 70f)
    drawLine(color, rect.topLeft, Offset(rect.left + arm, rect.top), stroke, StrokeCap.Round)
    drawLine(color, rect.topLeft, Offset(rect.left, rect.top + arm), stroke, StrokeCap.Round)
    drawLine(color, rect.topRight, Offset(rect.right - arm, rect.top), stroke, StrokeCap.Round)
    drawLine(color, rect.topRight, Offset(rect.right, rect.top + arm), stroke, StrokeCap.Round)
    drawLine(color, rect.bottomLeft, Offset(rect.left + arm, rect.bottom), stroke, StrokeCap.Round)
    drawLine(color, rect.bottomLeft, Offset(rect.left, rect.bottom - arm), stroke, StrokeCap.Round)
    drawLine(color, rect.bottomRight, Offset(rect.right - arm, rect.bottom), stroke, StrokeCap.Round)
    drawLine(color, rect.bottomRight, Offset(rect.right, rect.bottom - arm), stroke, StrokeCap.Round)
}

@Composable
private fun ScanResultPanel(
    result: ScanResultUi?,
    torchEnabled: Boolean,
    onTorch: () -> Unit,
    onCopy: (String) -> Unit,
    onSpeak: (String) -> Unit,
    onQrAction: (String) -> Unit,
    scanPaused: Boolean,
    finderTarget: String?,
    finderMatched: Boolean,
    onOpenFinder: () -> Unit,
    onStopFinder: () -> Unit,
    onContinue: () -> Unit,
    compact: Boolean = false,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(
            horizontal = if (compact) 6.dp else 14.dp,
            vertical = if (compact) 4.dp else 12.dp,
        ),
        shape = RoundedCornerShape(if (compact) 18.dp else 26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = .96f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(if (compact) 6.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundActionButton(
                icon = Icons.Rounded.FlashlightOn,
                contentDescription = stringResource(R.string.action_light),
                selected = torchEnabled,
                onClick = onTorch,
            )
            Spacer(Modifier.width(if (compact) 8.dp else 14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (result == null) stringResource(R.string.waiting_for_scan) else stringResource(R.string.scanned_label),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    result?.value ?: "—",
                    style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                )
                if (!compact) result?.let {
                    Text(it.formatName, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            result?.let {
                if (it.formatName == "QR") {
                    RoundActionButton(Icons.Rounded.OpenInBrowser, stringResource(R.string.qr_action), onClick = { onQrAction(it.value) })
                    Spacer(Modifier.width(8.dp))
                }
                RoundActionButton(Icons.Rounded.ContentCopy, stringResource(R.string.action_copy), onClick = { onCopy(it.value) })
                Spacer(Modifier.width(8.dp))
                RoundActionButton(Icons.Rounded.VolumeUp, stringResource(R.string.action_speak), onClick = { onSpeak(it.value) })
            }
            if (compact) {
                Spacer(Modifier.width(8.dp))
                RoundActionButton(Icons.Rounded.Search, stringResource(R.string.ean_finder_title), onClick = onOpenFinder)
                if (scanPaused) {
                    Spacer(Modifier.width(8.dp))
                    RoundActionButton(Icons.Rounded.PlayArrow, stringResource(R.string.action_scan_next), onClick = onContinue)
                }
            }
        }
        if (!compact && finderTarget == null) {
            TextButton(
                onClick = onOpenFinder,
                modifier = Modifier.align(Alignment.End).padding(horizontal = 10.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.ean_finder_title))
            }
        }
        if (!compact) finderTarget?.let { target ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(if (finderMatched) R.string.ean_finder_found else R.string.ean_finder_active),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (finderMatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(target, style = MaterialTheme.typography.titleMedium)
                }
                TextButton(onClick = onOpenFinder) { Text(stringResource(R.string.ean_finder_change)) }
                TextButton(onClick = onStopFinder) { Text(stringResource(R.string.ean_finder_stop)) }
            }
        }
        if (!compact && scanPaused) {
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (finderTarget != null) R.string.ean_finder_search_again else R.string.action_scan_next))
            }
        }
    }
}

@Composable
private fun PermissionPanel(onGrant: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Card(shape = RoundedCornerShape(26.dp)) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(stringResource(R.string.camera_permission_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.camera_permission_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onGrant) { Text(stringResource(R.string.camera_permission_button)) }
            }
        }
    }
}

@Composable
private fun rememberTextToSpeech(context: Context, locale: Locale): androidx.compose.runtime.State<TextToSpeech?> {
    val state = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context, locale) {
        var disposed = false
        lateinit var engine: TextToSpeech
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = engine.setLanguage(locale)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.getDefault())
                }
                if (!disposed) state.value = engine
            }
        }
        onDispose {
            disposed = true
            if (state.value === engine) state.value = null
            engine.stop()
            engine.shutdown()
        }
    }
    return state
}

private fun barcodeFormatName(format: Int): String = when (format) {
    Barcode.FORMAT_EAN_13 -> "EAN-13"
    Barcode.FORMAT_EAN_8 -> "EAN-8"
    Barcode.FORMAT_UPC_A -> "UPC-A"
    Barcode.FORMAT_UPC_E -> "UPC-E"
    Barcode.FORMAT_CODE_39 -> "CODE-39"
    Barcode.FORMAT_CODE_93 -> "CODE-93"
    Barcode.FORMAT_CODE_128 -> "CODE-128"
    Barcode.FORMAT_CODABAR -> "CODABAR"
    Barcode.FORMAT_ITF -> "ITF"
    Barcode.FORMAT_QR_CODE -> "QR"
    Barcode.FORMAT_DATA_MATRIX -> "DATA MATRIX"
    Barcode.FORMAT_PDF417 -> "PDF417"
    Barcode.FORMAT_AZTEC -> "AZTEC"
    else -> "BARCODE"
}

private fun eanMatches(target: String, detected: String): Boolean =
    target == detected ||
        (target.length == 13 && target.startsWith('0') && target.drop(1) == detected) ||
        (detected.length == 13 && detected.startsWith('0') && detected.drop(1) == target)

private fun playFinderMatchTone() {
    runCatching {
        val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_ALARM, 100)
        tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 180)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 220)
        }, 260L)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 600L)
    }
}

@Suppress("DEPRECATION")
private fun currentAppLocale(context: Context): Locale =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        context.resources.configuration.locales[0]
    } else {
        context.resources.configuration.locale
    }


private fun isWebUrl(value: String): Boolean = runCatching {
    val uri = Uri.parse(value.trim())
    uri.scheme.equals("https", true) || uri.scheme.equals("http", true)
}.getOrDefault(false)

private fun openQrAction(context: Context, raw: String) {
    val value = raw.trim()
    val intent = when {
        isWebUrl(value) -> Intent(Intent.ACTION_VIEW, Uri.parse(value))
        value.startsWith("tel:", true) -> Intent(Intent.ACTION_DIAL, Uri.parse(value))
        value.startsWith("mailto:", true) -> Intent(Intent.ACTION_SENDTO, Uri.parse(value))
        value.startsWith("geo:", true) -> Intent(Intent.ACTION_VIEW, Uri.parse(value))
        else -> null
    }
    if (intent != null) {
        runCatching { context.startActivity(intent) }.onFailure {
            Toast.makeText(context, context.getString(R.string.qr_no_app), Toast.LENGTH_SHORT).show()
        }
    } else {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("QR", value))
        Toast.makeText(context, when {
            value.startsWith("WIFI:", true) -> context.getString(R.string.qr_wifi_copied)
            value.startsWith("BEGIN:VCARD", true) -> context.getString(R.string.qr_contact_copied)
            value.startsWith("BEGIN:VEVENT", true) -> context.getString(R.string.qr_event_copied)
            else -> context.getString(R.string.qr_content_copied)
        }, Toast.LENGTH_SHORT).show()
    }
}
