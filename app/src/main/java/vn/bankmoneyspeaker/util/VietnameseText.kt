package vn.bankmoneyspeaker.util

import java.text.Normalizer

/**
 * Tiện ích xử lý chuỗi tiếng Việt.
 *
 * [fold] bỏ dấu + chuyển chữ thường **giữ nguyên độ dài chuỗi** (mỗi ký tự -> đúng 1 ký tự),
 * nhờ vậy vị trí tìm được trên chuỗi đã chuẩn hóa có thể dùng để cắt chuỗi gốc.
 */
object VietnameseText {

    fun foldChar(c: Char): Char {
        if (c == 'đ' || c == 'Đ') return 'd'
        if (c.code < 128) return c.lowercaseChar()
        val decomposed = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
        val base = decomposed.firstOrNull() ?: c
        return base.lowercaseChar()
    }

    fun fold(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) sb.append(foldChar(c))
        return sb.toString()
    }

    /** Bỏ dấu nhưng GIỮ hoa/thường ("Đặng Văn A" -> "Dang Van A"). Chấp nhận cả chuỗi dạng NFD. */
    fun removeDiacritics(text: String): String {
        val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
        val sb = StringBuilder(nfc.length)
        for (c in nfc) {
            when {
                c == 'đ' -> sb.append('d')
                c == 'Đ' -> sb.append('D')
                c.code < 128 -> sb.append(c)
                else -> {
                    val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first()
                    // Dấu kết hợp đứng riêng (không có ký tự gốc) -> bỏ.
                    if (Character.getType(base) != Character.NON_SPACING_MARK.toInt()) sb.append(base)
                }
            }
        }
        return sb.toString()
    }

    /** Chuẩn hóa để so sánh nội dung: bỏ dấu, chữ thường, chỉ giữ chữ/số, gộp khoảng trắng. */
    fun normalizeForCompare(text: String?): String {
        if (text.isNullOrBlank()) return ""
        return fold(text)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
    }
}
