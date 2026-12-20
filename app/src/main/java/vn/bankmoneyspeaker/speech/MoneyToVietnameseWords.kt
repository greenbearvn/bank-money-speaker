package vn.bankmoneyspeaker.speech

/**
 * Chuyển số tiền (Long) thành chữ tiếng Việt để TTS đọc chính xác, không phụ thuộc khả năng đọc số
 * của engine TTS.
 *
 *  500000      -> "năm trăm nghìn"
 *  1500000     -> "một triệu năm trăm nghìn"
 *  10000000    -> "mười triệu"
 *  1005000     -> "một triệu không trăm linh năm nghìn"
 *  21          -> "hai mươi mốt"
 */
object MoneyToVietnameseWords {

    private val DIGITS = arrayOf("không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín")
    private const val BILLION = 1_000_000_000L

    fun convert(amount: Long): String {
        if (amount == 0L) return "không"
        if (amount < 0L) {
            return if (amount == Long.MIN_VALUE) "âm " + convertPositive(Long.MAX_VALUE)
            else "âm " + convertPositive(-amount)
        }
        return convertPositive(amount)
    }

    /** "Bạn vừa nhận được năm trăm nghìn đồng" dùng chuỗi trả về của hàm này + " đồng". */
    fun toCurrencyWords(amount: Long): String = convert(amount) + " đồng"

    private fun convertPositive(n: Long): String {
        if (n >= BILLION) {
            val high = n / BILLION
            val rest = n % BILLION
            val highWords = convertPositive(high) + " tỷ"
            return if (rest == 0L) highWords else highWords + " " + belowBillion(rest, full = true)
        }
        return belowBillion(n, full = false)
    }

    /** n < 1 tỷ. [full] = nhóm đầu cũng phải đọc đầy đủ "không trăm ..." (khi đứng sau "tỷ"). */
    private fun belowBillion(n: Long, full: Boolean): String {
        val millions = (n / 1_000_000).toInt()
        val thousands = ((n / 1_000) % 1_000).toInt()
        val units = (n % 1_000).toInt()
        val parts = mutableListOf<String>()
        var started = full
        if (millions > 0) {
            parts += readTriple(millions, started) + " triệu"
            started = true
        }
        if (thousands > 0) {
            parts += readTriple(thousands, started) + " nghìn"
            started = true
        }
        if (units > 0) {
            parts += readTriple(units, started)
        }
        return parts.joinToString(" ")
    }

    /** Đọc số 1..999. [full] = bắt buộc đọc hàng trăm (kể cả "không trăm"). */
    private fun readTriple(n: Int, full: Boolean): String {
        val hundreds = n / 100
        val tens = (n / 10) % 10
        val ones = n % 10
        val words = mutableListOf<String>()
        val readHundreds = full || hundreds > 0
        if (readHundreds) words += DIGITS[hundreds] + " trăm"

        when (tens) {
            0 -> if (ones > 0 && readHundreds) words += "linh"
            1 -> words += "mười"
            else -> words += DIGITS[tens] + " mươi"
        }

        if (ones > 0) {
            words += when {
                ones == 1 && tens >= 2 -> "mốt"
                ones == 5 && tens >= 1 -> "lăm"
                ones == 4 && tens >= 2 -> "tư"
                else -> DIGITS[ones]
            }
        }
        return words.joinToString(" ")
    }
}
