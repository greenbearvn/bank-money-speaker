package vn.bankmoneyspeaker.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.BitSet

/**
 * Immutable QR modules (quiet zone included). A few hundred bytes, unlike a display Bitmap (megabytes),
 * so it can be cached and drawn at any size.
 */
class QrCode internal constructor(val size: Int, private val dark: BitSet) {
    fun isDark(x: Int, y: Int): Boolean = dark[y * size + x]

    /** Dark runs of every row, computed once: what the screen draws on each frame. */
    val runs: List<List<Pair<Int, Int>>> by lazy { (0 until size).map { darkRuns(it) } }

    /** Dark runs of one row as (startX, length): screens draw one rectangle per run. */
    fun darkRuns(y: Int): List<Pair<Int, Int>> {
        val runs = mutableListOf<Pair<Int, Int>>()
        var x = 0
        while (x < size) {
            if (isDark(x, y)) {
                val start = x
                while (x < size && isDark(x, y)) x++
                runs += start to (x - start)
            } else x++
        }
        return runs
    }
}

/** Mã hoá payload thành ma trận QR (thuần JVM, test được). */
object QrMatrix {
    /** Quiet zone theo chuẩn QR: tối thiểu 4 module mỗi cạnh. */
    const val QUIET_ZONE_MODULES = 4

    /** Recently shown payloads (order screen, QR list, customer display): encoded once, reused on every recomposition. */
    private const val CACHE_SIZE = 16
    private val cache = object : LinkedHashMap<String, QrCode>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, QrCode>?) = size > CACHE_SIZE
    }

    fun encode(payload: String): BitMatrix {
        val hints = mapOf(
            // Mức M: đủ chịu lỗi khi in / chụp màn hình, QR không quá dày. Không chèn logo.
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to QUIET_ZONE_MODULES,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        // width/height = 0 -> mỗi module đúng 1 điểm, để phóng to theo bội số nguyên (sắc nét).
        return QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
    }

    /** Encodes only when this payload was not encoded recently. Thread-safe; call it off the main thread. */
    fun code(payload: String): QrCode {
        synchronized(cache) { cache[payload]?.let { return it } }
        val m = encode(payload)
        val bits = BitSet(m.width * m.height)
        for (y in 0 until m.height) for (x in 0 until m.width) if (m.get(x, y)) bits.set(y * m.width + x)
        val code = QrCode(m.width, bits)
        synchronized(cache) { cache[payload] = code }
        return code
    }

    /** Cached code or null; cheap, safe on the main thread. */
    fun cached(payload: String): QrCode? = synchronized(cache) { cache[payload] }

    internal fun cachedCount(): Int = synchronized(cache) { cache.size }
    internal fun clearCache() = synchronized(cache) { cache.clear() }
}
