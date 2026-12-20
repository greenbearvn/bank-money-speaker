package vn.bankmoneyspeaker.qr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface

/** Dựng Bitmap QR: nền trắng, module đen, phóng to bội số nguyên (không mờ), giữ quiet zone. */
object QrImage {

    fun qrBitmap(payload: String, targetPx: Int = 1024): Bitmap {
        val m = QrMatrix.encode(payload)
        val scale = (targetPx / m.width).coerceAtLeast(1)
        val size = m.width * scale
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val my = y / scale
            val row = y * size
            for (x in 0 until size) pixels[row + x] = if (m.get(x / scale, my)) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Ảnh để lưu / chia sẻ: QR + thông tin chuyển khoản bên dưới (nằm ngoài quiet zone, không đè lên QR).
     */
    fun shareImage(payload: String, lines: List<String>): Bitmap {
        val qr = qrBitmap(payload, 1024)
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
