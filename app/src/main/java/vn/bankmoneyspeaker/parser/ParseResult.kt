package vn.bankmoneyspeaker.parser

import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionType

/** Kết quả phân tích một thông báo / SMS. Số tiền luôn là Long (VND, không có phần thập phân). */
data class ParseResult(
    val status: ParseStatus,
    val type: TransactionType = TransactionType.UNKNOWN,
    val amount: Long? = null,
    val balance: Long? = null,
    val description: String? = null,
    val accountMasked: String? = null,
    val transactionId: String? = null,
    /** Thời gian giao dịch đọc được trong nội dung (epoch millis), nếu có. */
    val transactionTime: Long? = null,
    /** Lý do (để hiển thị ở màn hình kiểm thử / lịch sử). */
    val reason: String? = null
) {
    val isSpeakable: Boolean
        get() = status == ParseStatus.OK && amount != null && amount > 0 &&
            type != TransactionType.UNKNOWN

    companion object {
        fun otp() = ParseResult(ParseStatus.IGNORED_OTP, reason = "Nội dung chứa OTP/mã xác thực")
        fun notTransaction(reason: String) = ParseResult(ParseStatus.NOT_TRANSACTION, reason = reason)
    }
}
