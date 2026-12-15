package cz.carbol.scantool.camera

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import kotlin.math.abs

/**
 * State-independent magnifier controls shared by the Compose screen.
 *
 * Keeps camera commands smooth and centralized, so UI gestures do not flood CameraX
 * with nearly identical zoom requests. User-visible state remains in Compose.
 */
@Stable
class MagnifierEngine internal constructor(
    private val cameraCore: CameraCore,
) {
    private var lastZoom = Float.NaN
    private var lastZoomCommandAt = 0L
    private var torchEnabled = false

    fun setZoom(value: Float, force: Boolean = false): Float {
        val normalized = value.coerceIn(0f, 1f)
        val now = SystemClock.elapsedRealtime()
        val changedEnough = lastZoom.isNaN() || abs(normalized - lastZoom) >= 0.002f
        val frameReady = now - lastZoomCommandAt >= 16L

        if (force || (changedEnough && frameReady)) {
            cameraCore.setLinearZoom(normalized)
            lastZoom = normalized
            lastZoomCommandAt = now
        }
        return normalized
    }

    fun nextPreset(current: Float): Float = when {
        current < .18f -> .28f
        current < .42f -> .55f
        current < .72f -> .86f
        else -> 0f
    }

    fun setTorch(enabled: Boolean): Boolean {
        torchEnabled = enabled
        cameraCore.enableTorch(enabled)
        return torchEnabled
    }

    fun toggleTorch(): Boolean = setTorch(!torchEnabled)

    fun release() {
        if (torchEnabled) setTorch(false)
    }
}

@Composable
fun rememberMagnifierEngine(cameraCore: CameraCore): MagnifierEngine =
    remember(cameraCore) { MagnifierEngine(cameraCore) }
