package vn.bankmoneyspeaker.qr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface

/**
 * Bitmaps only for files (Lưu ảnh / Chia sẻ). Screens draw [QrCode] directly (QrCodeView), no Bitmap.
 * Call these off the main thread and recycle the result once it is written.
 */
object QrImage {
    /** Big enough for print / Zalo, small enough for memory: at most 1024 px (≈4 MB while it exists). */
    const val FILE_PX = 1024

    fun qrBitmap(payload: String, targetPx: Int = FILE_PX): Bitmap {
        val m = QrMatrix.code(payload)
        val scale = QrScale.integerScale(m.size, targetPx)
        val size = m.size * scale
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val my = y / scale
            val row = y * size
            for (x in 0 until size) pixels[row + x] = if (m.isDark(x / scale, my)) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Ảnh để lưu / chia sẻ: QR + thông tin chuyển khoản bên dưới (nằm ngoài quiet zone, không đè lên QR).
     */
    fun shareImage(payload: String, lines: List<String>): Bitmap {
        val qr = qrBitmap(payload, FILE_PX)
        val pad = qr.width / 16
        val textSize = qr.width / 22f
        val lineH = (textSize * 1.4f).toInt()
        val out = Bitmap.createBitmap(qr.width, qr.height + pad + lines.size * lineH + pad, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(qr, 0f, 0f, null)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            this.textSize = textSize
            textAlign = Paint.Align.CENTER
        }
        lines.forEachIndexed { i, line ->
            paint.typeface = if (i == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            c.drawText(line, out.width / 2f, (qr.height + i * lineH + lineH).toFloat(), paint)
        }
        qr.recycle()
        return out
    }
}

/** Pixel maths shared by the file bitmap and the on-screen view (pure, tested). */
object QrScale {
    /** Whole pixels per module so edges stay sharp; at least 1. */
    fun integerScale(modules: Int, targetPx: Int): Int = (targetPx / modules).coerceAtLeast(1)

    /** Module size and offset to centre the code in a [boxPx] square, whole pixels when the box is big enough. */
    fun fit(modules: Int, boxPx: Float): Pair<Float, Float> {
        val whole = kotlin.math.floor(boxPx / modules)
        val cell = if (whole >= 1f) whole else boxPx / modules
        return cell to (boxPx - cell * modules) / 2f
    }
}
