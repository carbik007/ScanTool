package cz.carbol.scantool.camera

import android.graphics.Rect

/** One barcode observation produced by ML Kit for the current camera frame. */
data class ScannerCode(
    val value: String,
    val format: Int,
    val bounds: Rect,
)

/** Stable result of processing one scanner frame. */
data class ScannerFrame(
    val codes: List<ScannerCode>,
    val preferredCode: ScannerCode?,
    val automaticCommit: ScannerCode?,
)

/**
 * Stateful scanner pipeline independent from Compose and CameraX.
 *
 * ML Kit may temporarily lose a barcode for one or two frames. The engine therefore keeps
 * recently visible values alive for [missingFrameTolerance] frames. This prevents the same
 * stationary barcode from being reported repeatedly when detection briefly flickers.
 */
class ScannerEngine(
    private val missingFrameTolerance: Int = 3,
    private val duplicateCooldownMs: Long = 1_800L,
) {
    private data class Visibility(var missingFrames: Int = 0)

    private val visible = linkedMapOf<String, Visibility>()
    private var lastCommittedValue: String? = null
    private var lastCommittedAt: Long = 0L

    fun processFrame(
        codes: List<ScannerCode>,
        selectedValue: String?,
        scanningPaused: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): ScannerFrame {
        val uniqueCodes = codes
            .filter { it.value.isNotBlank() }
            .distinctBy { it.value }

        val valuesInFrame = uniqueCodes.mapTo(hashSetOf()) { it.value }
        val newlyVisible = hashSetOf<String>()

        uniqueCodes.forEach { code ->
            val state = visible[code.value]
            if (state == null) {
                visible[code.value] = Visibility()
                newlyVisible += code.value
            } else {
                state.missingFrames = 0
            }
        }

        val iterator = visible.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in valuesInFrame) {
                entry.value.missingFrames += 1
                if (entry.value.missingFrames > missingFrameTolerance) iterator.remove()
            }
        }

        val preferred = uniqueCodes.firstOrNull { it.value == selectedValue }
            ?: uniqueCodes.maxByOrNull { it.bounds.width().toLong() * it.bounds.height().toLong() }

        val commit = uniqueCodes
            .asSequence()
            .filter { it.value in newlyVisible }
            .filter {
                it.value != lastCommittedValue || nowMs - lastCommittedAt >= duplicateCooldownMs
            }
            .maxByOrNull { it.bounds.width().toLong() * it.bounds.height().toLong() }
            ?.takeUnless { scanningPaused }

        return ScannerFrame(uniqueCodes, preferred, commit)
    }

    fun markCommitted(value: String, nowMs: Long = System.currentTimeMillis()) {
        lastCommittedValue = value
        lastCommittedAt = nowMs
    }

    /** Allows a stationary code to be scanned again after the user explicitly continues. */
    fun rearm() {
        visible.clear()
    }

    fun reset() {
        visible.clear()
        lastCommittedValue = null
        lastCommittedAt = 0L
    }
}
