package cz.carbol.scantool.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import cz.carbol.scantool.R

fun sharePlainText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.ocr_share_title)))
    }.onFailure {
        Toast.makeText(context, R.string.ocr_share_unavailable, Toast.LENGTH_SHORT).show()
    }
}
