package vn.bankmoneyspeaker.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.bankmoneyspeaker.qr.QrCode
import vn.bankmoneyspeaker.qr.QrMatrix
import vn.bankmoneyspeaker.qr.QrScale

/**
 * QR on screen without a Bitmap: modules are drawn as rectangles, sharp at any size, almost no memory.
 * Encoded off the main thread, only when [payload] changes (recomposition reuses it; [QrMatrix] caches recent payloads).
 */
@Composable
fun QrCodeView(payload: String, contentDescription: String, modifier: Modifier = Modifier) {
    // Already encoded (cache): shown at once. Otherwise blank while encoding: never the previous payload's code.
    val code by produceState(initialValue = QrMatrix.cached(payload), payload) {
        value = QrMatrix.cached(payload)
            ?: withContext(Dispatchers.Default) { runCatching { QrMatrix.code(payload) }.getOrNull() }
    }
    Box(modifier.background(Color.White).semantics { this.contentDescription = contentDescription }) {
        val c = code ?: return@Box
        Canvas(Modifier.fillMaxSize()) {
            val box = minOf(size.width, size.height)
            val (cell, offset) = QrScale.fit(c.size, box)
            val ox = (size.width - box) / 2f + offset
            val oy = (size.height - box) / 2f + offset
            c.runs.forEachIndexed { y, row -> for ((x, len) in row) {
                drawRect(Color.Black, Offset(ox + x * cell, oy + y * cell), Size(len * cell, cell))
            } }
        }
    }
}
