package cz.carbol.scantool.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import cz.carbol.scantool.R
import cz.carbol.scantool.camera.CameraMode
import cz.carbol.scantool.camera.OcrBlock
import cz.carbol.scantool.camera.OcrEngine
import cz.carbol.scantool.camera.rememberCameraCore
import cz.carbol.scantool.data.settings.AppSettings
import cz.carbol.scantool.ocr.SmartParser
import cz.carbol.scantool.ocr.SmartValue
import cz.carbol.scantool.ocr.SmartValueType
import cz.carbol.scantool.ui.components.HorizontalZoomControl
import cz.carbol.scantool.ui.components.VerticalZoomControl
import cz.carbol.scantool.ui.components.RoundActionButton
import cz.carbol.scantool.ui.components.ScanToolHeader
import cz.carbol.scantool.ui.sharePlainText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun OcrScreen(
    settings: AppSettings,
    sharedZoom: Float,
    onSharedZoomChange: (Float) -> Unit,
    onSaveToHistory: (String) -> Unit,
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionGranted = it
    }
    var blocks by remember { mutableStateOf<List<OcrBlock>>(emptyList()) }
    var recognizedText by remember { mutableStateOf("") }
    var selectedBlockText by remember { mutableStateOf<String?>(null) }
    var manualTextOverride by remember { mutableStateOf<String?>(null) }
    var editorDraft by remember { mutableStateOf("") }
    var editorOpen by remember { mutableStateOf(false) }
    var scanPaused by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var galleryBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var galleryLoading by remember { mutableStateOf(false) }
    var zoom by remember(settings.lockZoom, sharedZoom) {
        mutableFloatStateOf(if (settings.lockZoom) sharedZoom else 0f)
    }
    val currentZoom by rememberUpdatedState(zoom)
    val currentSettings by rememberUpdatedState(settings)
    val engine = remember { OcrEngine() }
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val scope = rememberCoroutineScope()
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scanPaused = true
        selectedBlockText = null
        manualTextOverride = null
        editorOpen = false
        recognizedText = ""
        blocks = emptyList()
        galleryLoading = true
        scope.launch {
            val bitmap = decodeGalleryBitmap(context, uri)
            if (bitmap == null) {
                galleryLoading = false
                scanPaused = galleryBitmap != null
                Toast.makeText(context, R.string.ocr_gallery_load_failed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            galleryBitmap = bitmap
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { result ->
                    val frame = engine.process(result)
                    recognizedText = frame.text
                    blocks = frame.blocks
                    galleryLoading = false
                    if (frame.text.isBlank()) {
                        Toast.makeText(context, R.string.ocr_gallery_no_text, Toast.LENGTH_SHORT).show()
                    }
                }
                .addOnFailureListener {
                    recognizedText = ""
                    blocks = emptyList()
                    galleryLoading = false
                    Toast.makeText(context, R.string.ocr_gallery_recognition_failed, Toast.LENGTH_SHORT).show()
                }
        }
    }
    val cameraActive = permissionGranted && galleryBitmap == null
    val cameraCore = rememberCameraCore(CameraMode.Ocr, cameraActive, zoom)
    val actionText = manualTextOverride ?: selectedBlockText ?: recognizedText
    val smartValues = remember(actionText, settings.smartParserEnabled) {
        if (settings.smartParserEnabled) SmartParser.parse(actionText) else emptyList()
    }

    DisposableEffect(cameraActive, recognizer, cameraCore.controller) {
        if (cameraActive) {
            cameraCore.controller.setImageAnalysisAnalyzer(
                ContextCompat.getMainExecutor(context),
                MlKitAnalyzer(
                    listOf(recognizer),
                    ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
                    ContextCompat.getMainExecutor(context),
                ) { result ->
                    if (!scanPaused) {
                        val frame = engine.process(result?.getValue(recognizer))
                        if (currentSettings.ocrContinuousScanning) {
                            manualTextOverride = null
                            blocks = frame.blocks
                            recognizedText = frame.text
                        } else if (frame.text.isNotBlank()) {
                            // Non-continuous mode accepts the first valid result and freezes
                            // camera analysis immediately, so its boxes cannot jump afterwards.
                            recognizedText = frame.text
                            blocks = frame.blocks
                            manualTextOverride = null
                            scanPaused = true
                        }
                    }
                },
            )
        }
        onDispose { cameraCore.controller.clearImageAnalysisAnalyzer() }
    }
    DisposableEffect(recognizer) { onDispose { recognizer.close() } }
    LaunchedEffect(Unit) {
        if (!permissionGranted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(settings.ocrContinuousScanning) {
        if (settings.ocrContinuousScanning) scanPaused = false
    }
    LaunchedEffect(isLandscape, torchEnabled, cameraActive, cameraCore) {
        if (cameraActive && torchEnabled) {
            delay(180L)
            cameraCore.enableTorch(true)
            delay(320L)
            cameraCore.enableTorch(true)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!isLandscape) {
            ScanToolHeader(stringResource(R.string.ocr_title), stringResource(R.string.ocr_subtitle))
        }
        if (!permissionGranted && galleryBitmap == null) {
            OcrPermissionPanel(
                onGrant = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onGallery = { galleryLauncher.launch(arrayOf("image/*")) },
            )
        } else {
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(
                    start = if (isLandscape) 6.dp else 14.dp,
                    end = if (isLandscape) 6.dp else 14.dp,
                    top = if (isLandscape) 4.dp else 0.dp,
                )
                    .background(Color.Black, RoundedCornerShape(28.dp)),
            ) {
                Box(
                    Modifier.fillMaxSize().padding(end = if (isLandscape) 154.dp else 0.dp),
                ) {
                val gallery = galleryBitmap
                if (gallery == null) {
                    AndroidView(
                        factory = { viewContext ->
                            PreviewView(viewContext).apply {
                                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                controller = cameraCore.controller
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Image(
                        bitmap = gallery.asImageBitmap(),
                        contentDescription = stringResource(R.string.ocr_gallery_image),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                OcrOverlay(
                    blocks = blocks,
                    selectedText = selectedBlockText,
                    sourceWidth = gallery?.width,
                    sourceHeight = gallery?.height,
                    onBlockTap = { block ->
                        manualTextOverride = null
                        selectedBlockText = if (selectedBlockText == block.text) null else block.text
                        scanPaused = true
                    },
                )
                Text(
                    stringResource(if (blocks.isEmpty()) R.string.ocr_hint else R.string.ocr_select_hint), color = Color.White,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp)
                        .background(Color.Black.copy(alpha = .58f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
                if (gallery == null && !isLandscape) {
                    HorizontalZoomControl(
                        zoom = currentZoom,
                        onZoomChange = {
                            zoom = it
                            cameraCore.setLinearZoom(it)
                            if (settings.lockZoom) onSharedZoomChange(it)
                        },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                    )
                }
                if (galleryLoading) {
                    Box(
                        Modifier.fillMaxSize().background(Color.Black.copy(alpha = .48f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Text(
                                stringResource(R.string.ocr_gallery_processing),
                                color = Color.White,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                }
                }

                if (isLandscape) {
                    val gallery = galleryBitmap
                    Surface(
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(148.dp).padding(6.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = .94f),
                        shape = RoundedCornerShape(24.dp),
                        tonalElevation = 8.dp,
                        shadowElevation = 10.dp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (gallery == null) {
                                VerticalZoomControl(
                                    zoom = currentZoom,
                                    onZoomChange = {
                                        zoom = it
                                        cameraCore.setLinearZoom(it)
                                        if (settings.lockZoom) onSharedZoomChange(it)
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                            Column(
                                modifier = Modifier.fillMaxHeight().width(62.dp),
                                verticalArrangement = Arrangement.SpaceEvenly,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                RoundActionButton(
                                    icon = if (gallery != null) Icons.Rounded.CameraAlt else Icons.Rounded.FlashlightOn,
                                    contentDescription = stringResource(if (gallery != null) R.string.action_camera else R.string.action_light),
                                    selected = gallery == null && torchEnabled,
                                    onClick = {
                                        if (gallery != null) {
                                            galleryBitmap = null
                                            galleryLoading = false
                                            recognizedText = ""
                                            selectedBlockText = null
                                            manualTextOverride = null
                                            blocks = emptyList()
                                            scanPaused = false
                                        } else {
                                            torchEnabled = !torchEnabled
                                            cameraCore.enableTorch(torchEnabled)
                                        }
                                    },
                                )
                                RoundActionButton(
                                    icon = if (scanPaused && gallery == null) Icons.Rounded.PlayArrow else Icons.Rounded.PhotoLibrary,
                                    contentDescription = stringResource(if (scanPaused && gallery == null) R.string.action_scan_next else R.string.action_gallery),
                                    onClick = {
                                        if (scanPaused && gallery == null) {
                                            recognizedText = ""
                                            selectedBlockText = null
                                            manualTextOverride = null
                                            blocks = emptyList()
                                            scanPaused = false
                                        } else {
                                            galleryLauncher.launch(arrayOf("image/*"))
                                        }
                                    },
                                )
                                RoundActionButton(
                                    icon = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.action_copy),
                                    enabled = actionText.isNotBlank(),
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.ocr_clipboard_label), actionText))
                                    },
                                )
                                RoundActionButton(
                                    icon = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.action_share),
                                    enabled = actionText.isNotBlank(),
                                    onClick = { sharePlainText(context, actionText) },
                                )
                                RoundActionButton(
                                    icon = Icons.Rounded.Save,
                                    contentDescription = stringResource(R.string.ocr_save_history),
                                    enabled = actionText.isNotBlank(),
                                    onClick = { onSaveToHistory(actionText) },
                                )
                            }
                        }
                    }
                }
            }
            OcrResultPanel(
                text = actionText,
                selectedBlockText = selectedBlockText,
                isEdited = manualTextOverride != null,
                onShowAllText = {
                    manualTextOverride = null
                    selectedBlockText = null
                },
                onEdit = {
                    editorDraft = actionText
                    editorOpen = true
                    scanPaused = true
                },
                onRestoreOriginal = { manualTextOverride = null },
                torchEnabled = torchEnabled,
                onTorch = {
                    torchEnabled = !torchEnabled
                    cameraCore.enableTorch(torchEnabled)
                },
                onCopy = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.ocr_clipboard_label), actionText))
                    Toast.makeText(context, R.string.ocr_copied, Toast.LENGTH_SHORT).show()
                },
                onShare = {
                    sharePlainText(context, actionText)
                },
                onSave = {
                    onSaveToHistory(actionText)
                    Toast.makeText(context, R.string.ocr_saved, Toast.LENGTH_SHORT).show()
                },
                scanPaused = scanPaused && galleryBitmap == null,
                galleryLoading = galleryLoading,
                onContinue = {
                    recognizedText = ""
                    selectedBlockText = null
                    manualTextOverride = null
                    editorOpen = false
                    blocks = emptyList()
                    scanPaused = false
                },
                smartValues = smartValues,
                onSmartValue = { openSmartValue(context, it) },
                isGallery = galleryBitmap != null,
                onPickImage = { galleryLauncher.launch(arrayOf("image/*")) },
                onBackToCamera = {
                    galleryBitmap = null
                    galleryLoading = false
                    recognizedText = ""
                    selectedBlockText = null
                    manualTextOverride = null
                    editorOpen = false
                    blocks = emptyList()
                    scanPaused = false
                },
                compact = isLandscape,
            )
        }
    }
    if (editorOpen) {
        OcrEditorDialog(
            value = editorDraft,
            onValueChange = { editorDraft = it },
            onConfirm = {
                manualTextOverride = editorDraft
                editorOpen = false
            },
            onDismiss = { editorOpen = false },
        )
    }
}

@Composable
private fun OcrEditorDialog(
    value: String,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ocr_editor_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 380.dp),
                    label = { Text(stringResource(R.string.ocr_editor_field)) },
                    singleLine = false,
                )
                Text(
                    textStats(value),
                    modifier = Modifier.align(Alignment.End).padding(top = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.ocr_editor_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ocr_editor_cancel)) }
        },
    )
}

@Composable
private fun OcrPermissionPanel(onGrant: () -> Unit, onGallery: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Card(shape = RoundedCornerShape(26.dp)) {
            Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(stringResource(R.string.camera_permission_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.ocr_camera_permission_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.material3.Button(onClick = onGrant) {
                    Text(stringResource(R.string.camera_permission_button))
                }
                OutlinedButton(onClick = onGallery) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                    androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.ocr_gallery_choose))
                }
            }
        }
    }
}

@Composable
private fun OcrOverlay(
    blocks: List<OcrBlock>,
    selectedText: String?,
    sourceWidth: Int?,
    sourceHeight: Int?,
    onBlockTap: (OcrBlock) -> Unit,
) {
    val selectedColor = MaterialTheme.colorScheme.tertiary
    Canvas(
        Modifier.fillMaxSize().pointerInput(blocks, selectedText, sourceWidth, sourceHeight) {
            detectTapGestures { tap ->
                blocks.lastOrNull { block ->
                    displayRect(block, sourceWidth, sourceHeight, size.width.toFloat(), size.height.toFloat()).contains(tap)
                }?.let(onBlockTap)
            }
        },
    ) {
        blocks.forEach { block ->
            val rect = displayRect(block, sourceWidth, sourceHeight, size.width, size.height)
            val selected = selectedText == block.text
            val color = if (selected) selectedColor else Color(0xFF63FF9F)
            drawRoundRect(
                color = color.copy(alpha = if (selected) .30f else .18f),
                topLeft = rect.topLeft,
                size = rect.size,
                cornerRadius = CornerRadius(8f),
            )
            drawRoundRect(
                color = color,
                topLeft = rect.topLeft,
                size = rect.size,
                cornerRadius = CornerRadius(8f),
                style = Stroke(if (selected) 7f else 3f),
            )
        }
    }
}

private fun displayRect(
    block: OcrBlock,
    sourceWidth: Int?,
    sourceHeight: Int?,
    canvasWidth: Float,
    canvasHeight: Float,
): ComposeRect {
    val bounds = block.bounds
    if (sourceWidth == null || sourceHeight == null || sourceWidth <= 0 || sourceHeight <= 0) {
        return ComposeRect(
            bounds.left.toFloat(), bounds.top.toFloat(),
            bounds.right.toFloat(), bounds.bottom.toFloat(),
        )
    }
    val scale = minOf(canvasWidth / sourceWidth, canvasHeight / sourceHeight)
    val offsetX = (canvasWidth - sourceWidth * scale) / 2f
    val offsetY = (canvasHeight - sourceHeight * scale) / 2f
    return ComposeRect(
        offsetX + bounds.left * scale,
        offsetY + bounds.top * scale,
        offsetX + bounds.right * scale,
        offsetY + bounds.bottom * scale,
    )
}

@Composable
private fun OcrResultPanel(
    text: String,
    selectedBlockText: String?,
    isEdited: Boolean,
    onShowAllText: () -> Unit,
    onEdit: () -> Unit,
    onRestoreOriginal: () -> Unit,
    torchEnabled: Boolean,
    onTorch: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    scanPaused: Boolean,
    galleryLoading: Boolean,
    onContinue: () -> Unit,
    smartValues: List<SmartValue>,
    onSmartValue: (SmartValue) -> Unit,
    isGallery: Boolean,
    onPickImage: () -> Unit,
    onBackToCamera: () -> Unit,
    compact: Boolean = false,
) {
    if (compact) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(
                        when {
                            galleryLoading -> R.string.ocr_status_processing
                            isEdited -> R.string.ocr_status_edited
                            isGallery -> R.string.ocr_status_gallery
                            scanPaused -> R.string.ocr_status_paused
                            else -> R.string.ocr_status_live
                        },
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                )
                androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
                Text(
                    text.ifBlank { "—" },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
                if (text.isNotBlank()) {
                    TextButton(onClick = onEdit) { Text(stringResource(R.string.ocr_edit)) }
                }
            }
        }
        return
    }
    Card(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(8.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(
                    when {
                        galleryLoading -> R.string.ocr_status_processing
                        isEdited -> R.string.ocr_status_edited
                        isGallery -> R.string.ocr_status_gallery
                        scanPaused -> R.string.ocr_status_paused
                        else -> R.string.ocr_status_live
                    },
                ),
                modifier = Modifier.background(
                    MaterialTheme.colorScheme.primaryContainer,
                    RoundedCornerShape(50),
                ).padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                when {
                    isEdited -> stringResource(R.string.ocr_edited_text)
                    text.isBlank() -> stringResource(R.string.ocr_waiting)
                    selectedBlockText != null -> stringResource(R.string.ocr_selected_block)
                    else -> stringResource(R.string.ocr_found)
                },
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (selectedBlockText != null) {
                    TextButton(onClick = onShowAllText) {
                        Text(stringResource(R.string.ocr_show_all_text))
                    }
                }
                if (isEdited) {
                    TextButton(onClick = onRestoreOriginal) {
                        Text(stringResource(R.string.ocr_editor_restore))
                    }
                }
                if (text.isNotBlank()) {
                    TextButton(onClick = onEdit) {
                        Text(stringResource(R.string.ocr_edit))
                    }
                }
            }
            Text(
                text.ifBlank { "—" },
                modifier = Modifier.fillMaxWidth().heightIn(max = 112.dp).verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (text.isNotBlank()) {
                Text(
                    textStats(text),
                    modifier = Modifier.align(Alignment.End),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (smartValues.isNotEmpty()) {
                Text(stringResource(R.string.smart_parser_title), style = MaterialTheme.typography.titleSmall)
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 132.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    smartValues.forEach { item -> SmartValueRow(item, onSmartValue) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (isGallery) {
                    OcrAction(Icons.Rounded.CameraAlt, R.string.action_camera, true, onBackToCamera)
                } else {
                    OcrAction(Icons.Rounded.FlashlightOn, R.string.action_light, true, onTorch, torchEnabled)
                }
                OcrAction(Icons.Rounded.PhotoLibrary, R.string.action_gallery, true, onPickImage)
                OcrAction(Icons.Rounded.ContentCopy, R.string.action_copy, text.isNotBlank(), onCopy)
                OcrAction(Icons.Rounded.Share, R.string.action_share, text.isNotBlank(), onShare)
                OcrAction(Icons.Rounded.Save, R.string.ocr_save_history, text.isNotBlank(), onSave)
            }
            if (scanPaused) {
                Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(stringResource(R.string.action_scan_next))
                }
            }
        }
    }
}

@Composable
private fun textStats(text: String): String {
    val lines = if (text.isEmpty()) 0 else text.lineSequence().count()
    return stringResource(R.string.ocr_text_stats, text.length, lines)
}

@Composable
private fun SmartValueRow(item: SmartValue, onClick: (SmartValue) -> Unit) {
    val icon = when (item.type) {
        SmartValueType.EMAIL -> Icons.Rounded.Email
        SmartValueType.PHONE -> Icons.Rounded.Phone
        SmartValueType.WEB -> Icons.Rounded.Language
        SmartValueType.SERIAL -> Icons.Rounded.Tag
        SmartValueType.VIN -> Icons.Rounded.DirectionsCar
    }
    val label = when (item.type) {
        SmartValueType.EMAIL -> R.string.smart_parser_email
        SmartValueType.PHONE -> R.string.smart_parser_phone
        SmartValueType.WEB -> R.string.smart_parser_web
        SmartValueType.SERIAL -> R.string.smart_parser_serial
        SmartValueType.VIN -> R.string.smart_parser_vin
    }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(item.value, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
        IconButton(onClick = { onClick(item) }) {
            Icon(
                if (item.type in setOf(SmartValueType.EMAIL, SmartValueType.PHONE, SmartValueType.WEB)) Icons.Rounded.PlayArrow else Icons.Rounded.ContentCopy,
                contentDescription = stringResource(if (item.type in setOf(SmartValueType.EMAIL, SmartValueType.PHONE, SmartValueType.WEB)) R.string.smart_parser_open else R.string.action_copy),
            )
        }
    }
}

private fun openSmartValue(context: Context, item: SmartValue) {
    val intent = when (item.type) {
        SmartValueType.EMAIL -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${item.value}"))
        SmartValueType.PHONE -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:${item.value.filter { it.isDigit() || it == '+' }}"))
        SmartValueType.WEB -> Intent(Intent.ACTION_VIEW, Uri.parse(if (item.value.startsWith("http", true)) item.value else "https://${item.value}"))
        SmartValueType.SERIAL, SmartValueType.VIN -> null
    }
    if (intent != null) {
        runCatching { context.startActivity(intent) }.onFailure {
            copySmartValue(context, item.value)
        }
    } else {
        copySmartValue(context, item.value)
    }
}

private fun copySmartValue(context: Context, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.ocr_clipboard_label), value))
    Toast.makeText(context, R.string.ocr_copied, Toast.LENGTH_SHORT).show()
}

private suspend fun decodeGalleryBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val scale = minOf(1f, MAX_GALLERY_IMAGE_SIZE.toFloat() / maxOf(width, height))
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (width * scale).toInt().coerceAtLeast(1),
                        (height * scale).toInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > MAX_GALLERY_IMAGE_SIZE) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }
    }.getOrNull()
}

private const val MAX_GALLERY_IMAGE_SIZE = 2048

@Composable
private fun OcrAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundActionButton(
            icon = icon,
            contentDescription = stringResource(label),
            selected = selected,
            enabled = enabled,
            onClick = onClick,
        )
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = .45f),
            maxLines = 1,
        )
    }
}
