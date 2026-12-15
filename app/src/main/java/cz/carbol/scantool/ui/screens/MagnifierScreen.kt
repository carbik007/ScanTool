package cz.carbol.scantool.ui.screens

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.View
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import cz.carbol.scantool.R
import cz.carbol.scantool.camera.CameraMode
import cz.carbol.scantool.camera.rememberCameraCore
import cz.carbol.scantool.camera.rememberMagnifierEngine
import cz.carbol.scantool.ui.components.GlassControlBar
import cz.carbol.scantool.ui.components.HorizontalZoomControl
import cz.carbol.scantool.ui.components.RoundActionButton
import cz.carbol.scantool.ui.components.ScanToolHeader
import cz.carbol.scantool.data.settings.AppSettings
import cz.carbol.scantool.data.settings.MagnifierFilter
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private val AnnotationGreen = Color(0xFF8DEB63)
private val AnnotationRed = Color(0xFFFF3B30)
private const val AnnotationNormalWidth = 8f
private const val AnnotationThickWidth = 12f
private const val AnnotationExtraThickWidth = 16f

private enum class AnnotationTool { Draw, EraserSmall, EraserLarge }

private data class DrawSegment(
    val start: Offset,
    val end: Offset,
    val color: Color,
    val strokeWidth: Float,
)

private fun DrawSegment.isNearEraser(eraserStart: Offset, eraserEnd: Offset, radius: Float): Boolean {
    val threshold = radius + strokeWidth / 2f
    val thresholdSquared = threshold * threshold
    return pointToSegmentDistanceSquared(start, eraserStart, eraserEnd) <= thresholdSquared ||
        pointToSegmentDistanceSquared(end, eraserStart, eraserEnd) <= thresholdSquared ||
        pointToSegmentDistanceSquared(eraserStart, start, end) <= thresholdSquared ||
        pointToSegmentDistanceSquared(eraserEnd, start, end) <= thresholdSquared
}

private fun pointToSegmentDistanceSquared(point: Offset, start: Offset, end: Offset): Float {
    val segmentX = end.x - start.x
    val segmentY = end.y - start.y
    val lengthSquared = segmentX * segmentX + segmentY * segmentY
    if (lengthSquared == 0f) {
        val dx = point.x - start.x
        val dy = point.y - start.y
        return dx * dx + dy * dy
    }
    val projection = (((point.x - start.x) * segmentX + (point.y - start.y) * segmentY) / lengthSquared)
        .coerceIn(0f, 1f)
    val closestX = start.x + projection * segmentX
    val closestY = start.y + projection * segmentY
    val dx = point.x - closestX
    val dy = point.y - closestY
    return dx * dx + dy * dy
}

@Composable
fun MagnifierScreen(
    settings: AppSettings = AppSettings(),
    sharedZoom: Float = settings.defaultMagnifierZoom,
    onSharedZoomChange: (Float) -> Unit = {},
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit = {},
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionGranted = it
    }

    var zoom by remember(settings.lockZoom, sharedZoom, settings.defaultMagnifierZoom) {
        mutableFloatStateOf(if (settings.lockZoom) sharedZoom else settings.defaultMagnifierZoom)
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var frozenBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var drawingEnabled by remember { mutableStateOf(false) }
    var confirmClearNote by remember { mutableStateOf(false) }
    var frozenScale by remember { mutableFloatStateOf(1f) }
    var frozenPan by remember { mutableStateOf(Offset.Zero) }
    var annotationCanvasSize by remember { mutableStateOf(IntSize.Zero) }
    var annotationColor by remember { mutableStateOf(AnnotationGreen) }
    var annotationStrokeWidth by remember { mutableFloatStateOf(AnnotationNormalWidth) }
    var annotationTool by remember { mutableStateOf(AnnotationTool.Draw) }
    var eraserCursor by remember { mutableStateOf<Offset?>(null) }
    val density = LocalDensity.current
    val smallEraserRadius = with(density) { 12.dp.toPx() }
    val largeEraserRadius = with(density) { 22.dp.toPx() }
    val drawSegments = remember { mutableStateListOf<DrawSegment>() }

    val cameraCore = rememberCameraCore(
        mode = CameraMode.Magnifier,
        enabled = permissionGranted,
        initialZoom = zoom,
    )
    val cameraController = cameraCore.controller
    val magnifierEngine = rememberMagnifierEngine(cameraCore)

    LaunchedEffect(Unit) {
        if (!permissionGranted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    LaunchedEffect(permissionGranted, zoom) {
        if (permissionGranted) magnifierEngine.setZoom(zoom)
    }

    // Re-apply the requested torch state if CameraX recreates its controller after
    // an orientation/layout change. The UI state itself is retained by MainActivity.
    LaunchedEffect(permissionGranted, torchEnabled, magnifierEngine) {
        if (permissionGranted) magnifierEngine.setTorch(torchEnabled)
    }

    // CameraX reconnects asynchronously after a display rotation. Re-apply the
    // requested LED state after the new camera session is ready.
    LaunchedEffect(isLandscape, torchEnabled, permissionGranted, magnifierEngine) {
        if (permissionGranted && torchEnabled) {
            delay(180L)
            magnifierEngine.setTorch(true)
            delay(320L)
            magnifierEngine.setTorch(true)
        }
    }

    DisposableEffect(magnifierEngine) {
        onDispose { magnifierEngine.release() }
    }

    fun freezeOrResume() {
        if (frozenBitmap == null) {
            previewView?.bitmap?.let {
                frozenBitmap = it.copy(Bitmap.Config.ARGB_8888, true).asImageBitmap()
                frozenScale = 1f
                frozenPan = Offset.Zero
                drawSegments.clear()
            }
        } else {
            frozenBitmap = null
            frozenScale = 1f
            frozenPan = Offset.Zero
            drawingEnabled = false
            drawSegments.clear()
        }
    }

    fun snapshotPreview(): ImageBitmap? = previewView?.bitmap
        ?.copy(Bitmap.Config.ARGB_8888, true)
        ?.asImageBitmap()

    fun ensureFrozen(): Boolean {
        if (frozenBitmap == null) {
            val snapshot = snapshotPreview() ?: run {
                Toast.makeText(context, context.getString(R.string.preview_not_ready), Toast.LENGTH_SHORT).show()
                return false
            }
            frozenBitmap = snapshot
            frozenScale = 1f
            frozenPan = Offset.Zero
            drawSegments.clear()
        }
        return true
    }

    fun saveFrozen() {
        val bitmap = frozenBitmap?.asAndroidBitmap()?.withAnnotations(drawSegments, annotationCanvasSize) ?: return
        val uri = saveBitmapToGallery(context, bitmap)
        Toast.makeText(
            context,
            if (uri != null) context.getString(R.string.photo_saved) else context.getString(R.string.photo_save_failed),
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun shareImage() {
        val bitmap = frozenBitmap?.asAndroidBitmap()?.withAnnotations(drawSegments, annotationCanvasSize)
            ?: snapshotPreview()?.asAndroidBitmap()
            ?: run {
                Toast.makeText(context, context.getString(R.string.preview_not_ready), Toast.LENGTH_SHORT).show()
                return
            }
        val uri = saveBitmapToCache(context, bitmap) ?: run {
            Toast.makeText(context, context.getString(R.string.share_failed), Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share)))
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!isLandscape) {
            ScanToolHeader(stringResource(R.string.magnifier_title), stringResource(R.string.magnifier_subtitle))
        }

        if (!permissionGranted) {
            MagnifierPermissionPanel(onGrant = { permissionLauncher.launch(Manifest.permission.CAMERA) })
        } else {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(
                        start = if (isLandscape) 6.dp else 14.dp,
                        end = if (isLandscape) 6.dp else 14.dp,
                        top = if (isLandscape) 4.dp else 0.dp,
                        bottom = if (isLandscape) 4.dp else 0.dp,
                    )
                    .background(Color.Black, RoundedCornerShape(28.dp)),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(end = if (isLandscape) 154.dp else 0.dp),
                ) {
                AndroidView(
                    factory = { viewContext ->
                        PreviewView(viewContext).apply {
                            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            controller = cameraController
                            previewView = this
                        }
                    },
                    update = { view -> applyMagnifierFilter(view, settings) },
                    modifier = Modifier.fillMaxSize(),
                )

                // AndroidView může Compose gesto pohltit, proto je dvojité klepnutí na samostatné vrstvě nad náhledem.
                if (frozenBitmap == null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(cameraController) {
                                detectTapGestures(onDoubleTap = {
                                    zoom = magnifierEngine.nextPreset(zoom)
                                    magnifierEngine.setZoom(zoom, force = true)
                                    if (settings.lockZoom) onSharedZoomChange(zoom)
                                })
                            },
                    ) { }
                }

                frozenBitmap?.let { bitmap ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(drawingEnabled, bitmap) {
                                if (drawingEnabled) return@pointerInput
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    val newScale = (frozenScale * gestureZoom).coerceIn(1f, 5f)
                                    val maxX = size.width * (newScale - 1f) / 2f
                                    val maxY = size.height * (newScale - 1f) / 2f
                                    frozenScale = newScale
                                    frozenPan = Offset(
                                        (frozenPan.x + pan.x).coerceIn(-maxX, maxX),
                                        (frozenPan.y + pan.y).coerceIn(-maxY, maxY),
                                    )
                                }
                            },
                    ) {
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                scaleX = frozenScale
                                scaleY = frozenScale
                                translationX = frozenPan.x
                                translationY = frozenPan.y
                            },
                        ) {
                            Image(
                                painter = BitmapPainter(bitmap),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Canvas(
                                Modifier.fillMaxSize()
                                    .onSizeChanged { annotationCanvasSize = it }
                                    .pointerInput(
                                        drawingEnabled,
                                        bitmap,
                                        annotationColor,
                                        annotationStrokeWidth,
                                        annotationTool,
                                        smallEraserRadius,
                                        largeEraserRadius,
                                    ) {
                                    if (!drawingEnabled) return@pointerInput
                                    var previous: Offset? = null
                                    detectDragGestures(
                                        onDragStart = { position ->
                                            previous = position
                                            if (annotationTool != AnnotationTool.Draw) {
                                                eraserCursor = position
                                                val radius = if (annotationTool == AnnotationTool.EraserSmall) {
                                                    smallEraserRadius
                                                } else {
                                                    largeEraserRadius
                                                }
                                                drawSegments.removeAll {
                                                    it.isNearEraser(position, position, radius)
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            previous = null
                                            eraserCursor = null
                                        },
                                        onDragCancel = {
                                            previous = null
                                            eraserCursor = null
                                        },
                                    ) { change, _ ->
                                        val start = previous ?: change.position
                                        val end = change.position
                                        if (annotationTool == AnnotationTool.Draw) {
                                            drawSegments.add(
                                                DrawSegment(start, end, annotationColor, annotationStrokeWidth),
                                            )
                                        } else {
                                            eraserCursor = end
                                            val radius = if (annotationTool == AnnotationTool.EraserSmall) {
                                                smallEraserRadius
                                            } else {
                                                largeEraserRadius
                                            }
                                            drawSegments.removeAll { it.isNearEraser(start, end, radius) }
                                        }
                                        previous = end
                                    }
                                },
                            ) {
                                drawSegments.forEach { segment ->
                                    drawLine(
                                        segment.color,
                                        segment.start,
                                        segment.end,
                                        segment.strokeWidth,
                                        StrokeCap.Round,
                                    )
                                }
                                if (annotationTool != AnnotationTool.Draw) {
                                    eraserCursor?.let { cursor ->
                                        drawCircle(
                                            color = Color.White,
                                            radius = if (annotationTool == AnnotationTool.EraserSmall) {
                                                smallEraserRadius
                                            } else {
                                                largeEraserRadius
                                            },
                                            center = cursor,
                                            style = Stroke(width = 2f),
                                        )
                                    }
                                }
                                if (drawingEnabled) {
                                    drawRoundRect(
                                        color = if (annotationTool == AnnotationTool.Draw) annotationColor else Color.White,
                                        style = Stroke(width = 3f),
                                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(20f, 20f),
                                    )
                                }
                            }
                        }
                    }
                    if (!drawingEnabled) {
                        Text(
                            stringResource(R.string.magnifier_frozen_gesture_hint),
                            color = Color.White,
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp)
                                .background(Color.Black.copy(alpha = .58f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    } else {
                        AnnotationToolbar(
                            color = annotationColor,
                            strokeWidth = annotationStrokeWidth,
                            tool = annotationTool,
                            onColorChange = {
                                annotationColor = it
                                annotationTool = AnnotationTool.Draw
                            },
                            onStrokeWidthChange = {
                                annotationStrokeWidth = it
                                annotationTool = AnnotationTool.Draw
                            },
                            onToolChange = { annotationTool = it },
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
                        )
                    }
                }

                if (frozenBitmap == null && !isLandscape) {
                    HorizontalZoomControl(
                        zoom = zoom,
                        onZoomChange = {
                            zoom = magnifierEngine.setZoom(it)
                            if (settings.lockZoom) onSharedZoomChange(zoom)
                        },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
                }

                if (isLandscape) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(148.dp)
                            .padding(6.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(24.dp),
                        tonalElevation = 8.dp,
                        shadowElevation = 10.dp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (frozenBitmap == null) {
                                VerticalZoomControl(
                                    zoom = zoom,
                                    onZoomChange = {
                                        zoom = magnifierEngine.setZoom(it)
                                        if (settings.lockZoom) onSharedZoomChange(zoom)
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
                                    icon = Icons.Rounded.FlashlightOn,
                                    contentDescription = stringResource(R.string.action_light),
                                    selected = torchEnabled,
                                    onClick = { torchEnabled = magnifierEngine.toggleTorch() },
                                )
                                RoundActionButton(
                                    icon = if (frozenBitmap == null) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.action_freeze),
                                    selected = frozenBitmap != null,
                                    onClick = ::freezeOrResume,
                                )
                                RoundActionButton(
                                    icon = Icons.Rounded.CameraAlt,
                                    contentDescription = stringResource(R.string.action_photo),
                                    selected = true,
                                    onClick = {
                                        if (frozenBitmap != null) saveFrozen() else capturePhoto(context, cameraController)
                                    },
                                )
                                RoundActionButton(
                                    icon = Icons.Rounded.Draw,
                                    contentDescription = stringResource(R.string.action_note),
                                    selected = drawingEnabled,
                                    onClick = { if (ensureFrozen()) drawingEnabled = !drawingEnabled },
                                    onLongClick = { if (drawSegments.isNotEmpty()) confirmClearNote = true },
                                )
                                RoundActionButton(
                                    icon = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.action_share),
                                    onClick = ::shareImage,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isLandscape) GlassControlBar {
            RoundActionButton(
                icon = Icons.Rounded.FlashlightOn,
                contentDescription = stringResource(R.string.action_light),
                selected = torchEnabled,
                onClick = {
                    torchEnabled = magnifierEngine.toggleTorch()
                },
            )
            RoundActionButton(
                icon = if (frozenBitmap == null) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.action_freeze),
                selected = frozenBitmap != null,
                onClick = ::freezeOrResume,
            )
            RoundActionButton(
                icon = Icons.Rounded.CameraAlt,
                contentDescription = stringResource(R.string.action_photo),
                selected = true,
                onClick = {
                    if (frozenBitmap != null) {
                        saveFrozen()
                    } else {
                        capturePhoto(context, cameraController)
                    }
                },
            )
            RoundActionButton(
                icon = Icons.Rounded.Draw,
                contentDescription = stringResource(R.string.action_note),
                selected = drawingEnabled,
                onClick = {
                    if (ensureFrozen()) drawingEnabled = !drawingEnabled
                },
                onLongClick = {
                    if (drawSegments.isNotEmpty()) confirmClearNote = true
                },
            )
            RoundActionButton(
                icon = Icons.Rounded.Share,
                contentDescription = stringResource(R.string.action_share),
                onClick = ::shareImage,
            )
        }
    }
    if (confirmClearNote) {
        AlertDialog(
            onDismissRequest = { confirmClearNote = false },
            title = { Text(stringResource(R.string.note_clear_title)) },
            text = { Text(stringResource(R.string.note_clear_text)) },
            confirmButton = {
                TextButton(onClick = {
                    drawSegments.clear()
                    confirmClearNote = false
                }) { Text(stringResource(R.string.note_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearNote = false }) { Text(stringResource(R.string.history_cancel)) }
            },
        )
    }
}

@Composable
private fun VerticalZoomControl(
    zoom: Float,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "MAX",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelMedium,
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Slider(
                value = zoom,
                onValueChange = onZoomChange,
                valueRange = 0f..1f,
                modifier = Modifier.requiredWidth(190.dp).graphicsLayer { rotationZ = -90f },
            )
        }
        Text(
            text = "1×",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun AnnotationToolbar(
    color: Color,
    strokeWidth: Float,
    tool: AnnotationTool,
    onColorChange: (Color) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onToolChange: (AnnotationTool) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnnotationColorButton(
                color = AnnotationGreen,
                selected = tool == AnnotationTool.Draw && color == AnnotationGreen,
                description = stringResource(R.string.annotation_color_green),
                onClick = { onColorChange(AnnotationGreen) },
            )
            AnnotationColorButton(
                color = AnnotationRed,
                selected = tool == AnnotationTool.Draw && color == AnnotationRed,
                description = stringResource(R.string.annotation_color_red),
                onClick = { onColorChange(AnnotationRed) },
            )
            Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(26.dp).background(Color.White.copy(alpha = .3f)))
            AnnotationWidthButton(
                lineWidth = AnnotationNormalWidth,
                selected = tool == AnnotationTool.Draw && strokeWidth == AnnotationNormalWidth,
                description = stringResource(R.string.annotation_width_normal),
                onClick = { onStrokeWidthChange(AnnotationNormalWidth) },
            )
            AnnotationWidthButton(
                lineWidth = AnnotationThickWidth,
                selected = tool == AnnotationTool.Draw && strokeWidth == AnnotationThickWidth,
                description = stringResource(R.string.annotation_width_thick),
                onClick = { onStrokeWidthChange(AnnotationThickWidth) },
            )
            AnnotationWidthButton(
                lineWidth = AnnotationExtraThickWidth,
                selected = tool == AnnotationTool.Draw && strokeWidth == AnnotationExtraThickWidth,
                description = stringResource(R.string.annotation_width_extra_thick),
                onClick = { onStrokeWidthChange(AnnotationExtraThickWidth) },
            )
            Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(26.dp).background(Color.White.copy(alpha = .3f)))
            AnnotationEraserButton(
                circleRadius = 6f,
                selected = tool == AnnotationTool.EraserSmall,
                description = stringResource(R.string.annotation_eraser_small),
                onClick = { onToolChange(AnnotationTool.EraserSmall) },
            )
            AnnotationEraserButton(
                circleRadius = 10f,
                selected = tool == AnnotationTool.EraserLarge,
                description = stringResource(R.string.annotation_eraser_large),
                onClick = { onToolChange(AnnotationTool.EraserLarge) },
            )
        }
    }
}

@Composable
private fun AnnotationColorButton(
    color: Color,
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp).semantics { contentDescription = description },
    ) {
        Box(
            Modifier
                .size(24.dp)
                .background(color, CircleShape)
                .border(if (selected) 3.dp else 1.dp, Color.White, CircleShape),
        )
    }
}

@Composable
private fun AnnotationWidthButton(
    lineWidth: Float,
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(36.dp)
            .semantics { contentDescription = description }
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = .28f),
                shape = RoundedCornerShape(12.dp),
            ),
    ) {
        Canvas(Modifier.width(22.dp).height(15.dp)) {
            drawLine(
                color = Color.White,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = lineWidth / 1.7f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun AnnotationEraserButton(
    circleRadius: Float,
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(36.dp)
            .semantics { contentDescription = description }
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = .28f),
                shape = RoundedCornerShape(12.dp),
            ),
    ) {
        Canvas(Modifier.size(22.dp)) {
            drawCircle(
                color = Color.White,
                radius = circleRadius,
                center = center,
                style = Stroke(width = 2f),
            )
        }
    }
}

@Composable
private fun MagnifierPermissionPanel(onGrant: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
            Text(stringResource(R.string.camera_permission_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.camera_permission_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            Button(onClick = onGrant) { Text(stringResource(R.string.camera_permission_button)) }
        }
    }
}

private fun capturePhoto(context: Context, cameraController: LifecycleCameraController) {
    val name = "ScanTool_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ScanTool")
        }
    }
    val options = ImageCapture.OutputFileOptions.Builder(
        context.contentResolver,
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        values,
    ).build()

    cameraController.takePicture(
        options,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                Toast.makeText(context, context.getString(R.string.photo_saved), Toast.LENGTH_SHORT).show()
            }

            override fun onError(exception: ImageCaptureException) {
                Toast.makeText(context, context.getString(R.string.photo_save_failed), Toast.LENGTH_SHORT).show()
            }
        },
    )
}

private fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Uri? {
    val name = "ScanTool_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ScanTool")
        }
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    return runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 94, stream)
        } ?: error("Output stream unavailable")
        uri
    }.getOrElse {
        context.contentResolver.delete(uri, null, null)
        null
    }
}

private fun saveBitmapToCache(context: Context, bitmap: Bitmap): Uri? = runCatching {
    val directory = File(context.cacheDir, "shared_images").apply { mkdirs() }
    val file = File(directory, "scantool_share.jpg")
    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}.getOrNull()

/**
 * Burns the Compose annotation layer into a full-resolution copy of the frozen frame.
 * Draw points are stored in the overlay's local coordinates. The frozen bitmap normally
 * has the same aspect ratio as the preview; independent X/Y factors also keep the export
 * correct if CameraX returns a bitmap with a different pixel density.
 */
private fun Bitmap.withAnnotations(segments: List<DrawSegment>, canvasSize: IntSize): Bitmap {
    if (segments.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) return this

    val output = copy(Bitmap.Config.ARGB_8888, true)
    val scaleX = output.width.toFloat() / canvasSize.width.toFloat()
    val scaleY = output.height.toFloat() / canvasSize.height.toFloat()
    val strokeScale = (scaleX + scaleY) / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val canvas = android.graphics.Canvas(output)
    segments.forEach { segment ->
        paint.color = segment.color.toArgb()
        paint.strokeWidth = segment.strokeWidth * strokeScale
        canvas.drawLine(
            segment.start.x * scaleX,
            segment.start.y * scaleY,
            segment.end.x * scaleX,
            segment.end.y * scaleY,
            paint,
        )
    }
    return output
}


private fun applyMagnifierFilter(view: PreviewView, settings: AppSettings) {
    val contrast = settings.magnifierContrast.coerceIn(0.5f, 2f)
    val brightness = settings.magnifierBrightness.coerceIn(-0.5f, 0.5f) * 255f
    val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
    val base = ColorMatrix(floatArrayOf(
        contrast, 0f, 0f, 0f, translate,
        0f, contrast, 0f, 0f, translate,
        0f, 0f, contrast, 0f, translate,
        0f, 0f, 0f, 1f, 0f,
    ))
    when (settings.magnifierFilter) {
        MagnifierFilter.NORMAL -> Unit
        MagnifierFilter.GRAYSCALE -> base.postConcat(ColorMatrix().apply { setSaturation(0f) })
        MagnifierFilter.NEGATIVE -> base.postConcat(ColorMatrix(floatArrayOf(
            -1f,0f,0f,0f,255f, 0f,-1f,0f,0f,255f, 0f,0f,-1f,0f,255f, 0f,0f,0f,1f,0f
        )))
        MagnifierFilter.HIGH_CONTRAST -> base.postConcat(ColorMatrix(floatArrayOf(
            1.45f,0f,0f,0f,-55f, 0f,1.45f,0f,0f,-55f, 0f,0f,1.45f,0f,-55f, 0f,0f,0f,1f,0f
        )))
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(base) }
    view.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
}
