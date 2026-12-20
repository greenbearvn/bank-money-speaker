package vn.bankmoneyspeaker.speech

import vn.bankmoneyspeaker.core.TransactionType

/**
 * Tạo câu phát âm thanh từ mẫu câu người dùng cấu hình.
 *
 * Biến hỗ trợ trong mẫu:
 *  {amount}       số tiền bằng chữ, ví dụ "năm trăm nghìn"
 *  {bank}         tên ngân hàng (chỉ khi bật "đọc tên ngân hàng", ngược lại là rỗng)
 *  {description}  nội dung chuyển khoản (chỉ khi bật "đọc nội dung", ngược lại là rỗng)
 *
 * Nếu mẫu không chứa {bank}/{description} mà người dùng bật tùy chọn tương ứng,
 * thông tin sẽ được thêm vào đầu/cuối câu.
 */
object SpeechTextBuilder {

    const val DEFAULT_CREDIT_TEMPLATE = "Bạn vừa nhận được {amount} đồng"
    const val DEFAULT_DEBIT_TEMPLATE = "Tài khoản vừa bị trừ {amount} đồng"

    data class Options(
        val creditTemplate: String = DEFAULT_CREDIT_TEMPLATE,
        val debitTemplate: String = DEFAULT_DEBIT_TEMPLATE,
        val readBankName: Boolean = false,
        val readDescription: Boolean = false
    )

    fun build(
        amount: Long,
        type: TransactionType,
        bankName: String?,
        description: String?,
        options: Options
    ): String {
        val template = when (type) {
            TransactionType.DEBIT -> options.debitTemplate.ifBlank { DEFAULT_DEBIT_TEMPLATE }
            else -> options.creditTemplate.ifBlank { DEFAULT_CREDIT_TEMPLATE }
        }
        val amountWords = MoneyToVietnameseWords.convert(amount)
        val bank = if (options.readBankName) bankName?.trim().orEmpty() else ""
        val desc = if (options.readDescription) sanitizeDescription(description) else ""

        var text = template
            .replace("{amount}", amountWords)
            .replace("{bank}", bank)
            .replace("{description}", desc)

        if (bank.isNotEmpty() && !template.contains("{bank}")) text = "$bank. $text"
        if (desc.isNotEmpty() && !template.contains("{description}")) text = "$text. Nội dung: $desc"

        return text.replace(Regex("\\s+"), " ").replace(" .", ".").trim()
    }

    /** Bỏ ký tự đặc biệt khó đọc, giới hạn độ dài để câu đọc không quá dài. */
    private fun sanitizeDescription(description: String?): String {
        if (description.isNullOrBlank()) return ""
        return description
            .replace(Regex("[_*#@<>\\[\\]{}|\\\\^~`]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(120)
    }
}
