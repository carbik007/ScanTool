package cz.carbol.scantool.camera

import android.graphics.Rect
import com.google.mlkit.vision.text.Text

data class OcrBlock(val text: String, val bounds: Rect)

data class OcrFrame(val text: String, val blocks: List<OcrBlock>)

/** Converts ML Kit output into UI-independent OCR data. */
class OcrEngine {
    fun process(result: Text?): OcrFrame {
        if (result == null) return OcrFrame("", emptyList())
        val blocks = result.textBlocks.mapNotNull { block ->
            val value = block.text.trim()
            val bounds = block.boundingBox
            if (value.isEmpty() || bounds == null) null else OcrBlock(value, Rect(bounds))
        }
        return OcrFrame(
            text = blocks.joinToString("\n") { it.text },
            blocks = blocks,
        )
    }
}
