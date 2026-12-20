package vn.bankmoneyspeaker.parser

import vn.bankmoneyspeaker.core.TransactionSource

/**
 * Parser cho một ngân hàng. Mỗi ngân hàng có định dạng khác nhau có thể cài đặt parser riêng
 * (implement interface này) và đăng ký trong [BankParserRegistry].
 */
interface BankParser {
    val bank: BankConfig

    /** Thông báo đến từ package này có thuộc ngân hàng không. */
    fun matchesPackage(packageName: String): Boolean =
        bank.packageNames.any { it.equals(packageName.trim(), ignoreCase = true) }

    /** SMS từ sender này có thuộc ngân hàng không (so sánh không phân biệt hoa thường, bỏ khoảng trắng). */
    fun matchesSmsSender(sender: String): Boolean {
        val s = normalizeSender(sender)
        return s.isNotEmpty() && bank.smsSenders.any { normalizeSender(it) == s }
    }

    fun parse(title: String?, text: String, source: TransactionSource): ParseResult

    companion object {
        fun normalizeSender(sender: String): String =
            sender.trim().replace(" ", "").replace("-", "").removePrefix("+").lowercase()
    }
}

/**
 * Parser mặc định dùng [TransactionParser] chung + từ khóa / regex tùy chỉnh trong cấu hình ngân hàng.
 * Định dạng chung này phù hợp với đa số thông báo biến động số dư (+/-số tiền, Ghi có/Ghi nợ, Số dư, ND).
 */
open class DefaultBankParser(final override val bank: BankConfig) : BankParser {
    protected val parser = TransactionParser(
        extraCreditKeywords = bank.extraCreditKeywords,
        extraDebitKeywords = bank.extraDebitKeywords,
        customAmountRegex = bank.customAmountRegex
    )

    override fun parse(title: String?, text: String, source: TransactionSource): ParseResult =
        parser.parse(title, text)
}

/**
 * Ví dụ parser riêng: một số app chỉ đặt số tiền ở tiêu đề thông báo và nội dung ở phần text.
 * Parser này thử phân tích phần text trước, nếu không thấy số tiền thì ghép cả tiêu đề.
 * (Khi định dạng thực tế của ngân hàng được xác minh, hãy tạo lớp riêng tương tự.)
 */
class TitleFallbackBankParser(bank: BankConfig) : DefaultBankParser(bank) {
    override fun parse(title: String?, text: String, source: TransactionSource): ParseResult {
        val fromText = parser.parse(text)
        if (fromText.amount != null || fromText.status == vn.bankmoneyspeaker.core.ParseStatus.IGNORED_OTP) return fromText
        return parser.parse(title, text)
    }
}

/** Đăng ký parser theo bankId. Ngân hàng không có parser riêng dùng [DefaultBankParser]. */
class BankParserRegistry(banks: List<BankConfig>) {

    private val parsers: List<BankParser> = banks.map { create(it) }

    val all: List<BankParser> get() = parsers

    fun forBankId(bankId: String): BankParser? = parsers.firstOrNull { it.bank.id == bankId }

    fun forPackage(packageName: String): BankParser? = parsers.firstOrNull { it.matchesPackage(packageName) }

    fun forSmsSender(sender: String): BankParser? = parsers.firstOrNull { it.matchesSmsSender(sender) }

    companion object {
        /** Nơi gắn parser riêng cho từng ngân hàng. */
        private val customFactories: Map<String, (BankConfig) -> BankParser> = mapOf(
            // "vietcombank" to { VietcombankParser(it) },
        )

        fun create(bank: BankConfig): BankParser =
            customFactories[bank.id]?.invoke(bank) ?: DefaultBankParser(bank)
    }
}
