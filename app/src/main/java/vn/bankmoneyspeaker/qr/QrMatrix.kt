package vn.bankmoneyspeaker.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Mã hoá payload thành ma trận QR (thuần JVM, test được). */
object QrMatrix {
    /** Quiet zone theo chuẩn QR: tối thiểu 4 module mỗi cạnh. */
    const val QUIET_ZONE_MODULES = 4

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
}
