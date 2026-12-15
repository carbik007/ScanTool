package cz.carbol.scantool.camera

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.camera.core.CameraSelector
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Camera configuration owned by one visible ScanTool screen. */
enum class CameraMode(val enabledUseCases: Int) {
    Magnifier(CameraController.IMAGE_CAPTURE),
    Scanner(CameraController.IMAGE_ANALYSIS),
    Ocr(CameraController.IMAGE_ANALYSIS),
}

/**
 * Single entry point for CameraX in ScanTool.
 *
 * The core owns binding and cleanup. Screens may configure their mode-specific analyzer,
 * but must not bind or unbind the controller directly.
 */
@Stable
class CameraCore internal constructor(
    context: Context,
    val mode: CameraMode,
) {
    val controller: LifecycleCameraController = LifecycleCameraController(context.applicationContext).apply {
        cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        setEnabledUseCases(mode.enabledUseCases)
        setPinchToZoomEnabled(true)
        setTapToFocusEnabled(true)
    }

    private var isBound = false
    private var lifecycleOwner: LifecycleOwner? = null
    private var desiredZoom = 0f
    private var desiredTorch = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val restoreState = Runnable {
        if (isBound) applyDesiredState()
    }
    private val lifecycleObserver = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
            scheduleStateRestore()
        }
    }

    fun bind(lifecycleOwner: LifecycleOwner) {
        if (isBound) return
        controller.bindToLifecycle(lifecycleOwner)
        this.lifecycleOwner = lifecycleOwner
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        isBound = true
        scheduleStateRestore()
    }

    fun setLinearZoom(value: Float) {
        desiredZoom = value.coerceIn(0f, 1f)
        if (isBound) controller.setLinearZoom(desiredZoom)
    }

    fun enableTorch(enabled: Boolean) {
        desiredTorch = enabled
        if (isBound) controller.enableTorch(desiredTorch)
    }

    private fun applyDesiredState() {
        controller.setLinearZoom(desiredZoom)
        controller.enableTorch(desiredTorch)
    }

    private fun scheduleStateRestore() {
        mainHandler.removeCallbacks(restoreState)
        mainHandler.post(restoreState)
        // CameraX may reconnect asynchronously after the display is unlocked.
        mainHandler.postDelayed(restoreState, 150L)
        mainHandler.postDelayed(restoreState, 400L)
    }

    fun release() {
        mainHandler.removeCallbacks(restoreState)
        lifecycleOwner?.lifecycle?.removeObserver(lifecycleObserver)
        lifecycleOwner = null
        if (mode.enabledUseCases and CameraController.IMAGE_ANALYSIS != 0) {
            controller.clearImageAnalysisAnalyzer()
        }
        controller.enableTorch(false)
        controller.unbind()
        isBound = false
    }
}

@Composable
fun rememberCameraCore(
    mode: CameraMode,
    enabled: Boolean,
    initialZoom: Float = 0f,
    initialTorch: Boolean = false,
): CameraCore {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val core = remember(mode) { CameraCore(context, mode) }

    DisposableEffect(core, lifecycleOwner, enabled) {
        if (enabled) {
            core.setLinearZoom(initialZoom)
            core.enableTorch(initialTorch)
            core.bind(lifecycleOwner)
        }
        onDispose { core.release() }
    }

    return core
}
