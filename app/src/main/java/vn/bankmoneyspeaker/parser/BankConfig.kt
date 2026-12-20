package vn.bankmoneyspeaker.parser

import kotlinx.serialization.Serializable

/**
 * Cấu hình một ngân hàng. Người dùng có thể sửa packageName, SMS sender và mẫu nhận diện
 * trong màn hình Cài đặt, vì vậy KHÔNG có giá trị nào được coi là "chắc chắn đúng" trong code.
 */
@Serializable
data class BankConfig(
    val id: String,
    val displayName: String,
    /** Tên đọc trong câu thông báo (ví dụ "Vietcombank"). */
    val spokenName: String = displayName,
    /** Package name của app ngân hàng trên điện thoại. */
    val packageNames: List<String> = emptyList(),
    /** Brandname/ số gửi SMS biến động số dư. */
    val smsSenders: List<String> = emptyList(),
    /** false = giá trị mặc định chưa được người dùng xác minh trên thiết bị thật. */
    val verified: Boolean = false,
    /** Từ khóa bổ sung để nhận diện giao dịch cộng tiền (không dấu, chữ thường). */
    val extraCreditKeywords: List<String> = emptyList(),
    /** Từ khóa bổ sung để nhận diện giao dịch trừ tiền (không dấu, chữ thường). */
    val extraDebitKeywords: List<String> = emptyList(),
    /**
     * Regex tùy chỉnh để lấy số tiền, áp dụng trên nội dung đã bỏ dấu + chữ thường.
     * Group 1 phải là số tiền, có thể kèm dấu +/- (ví dụ: `ps:\s*([+-]?[\d.,]+)`).
     */
    val customAmountRegex: String? = null,
    /** Bank do người dùng tự thêm. */
    val custom: Boolean = false
)

/**
 * Danh sách ngân hàng mặc định.
 *
 * LƯU Ý: packageName/ SMS sender dưới đây là GỢI Ý ban đầu, CHƯA được xác minh
 * (verified = false). Ngân hàng có thể đổi app/brandname bất kỳ lúc nào. Người dùng nên kiểm tra
 * package name thực tế (Cài đặt Android > Ứng dụng > [app ngân hàng] hoặc trên Google Play URL
 * `id=...`) và sửa trong màn hình Cài đặt của ứng dụng.
 */
object BankCatalog {
    val defaults: List<BankConfig> = listOf(
        BankConfig(
            id = "mbbank", displayName = "MB Bank", spokenName = "MB Bank",
            packageNames = listOf("com.mbmobile"), smsSenders = listOf("MBBANK")
        ),
        BankConfig(
            id = "vietcombank", displayName = "Vietcombank", spokenName = "Vietcombank",
            packageNames = listOf("com.VCB"), smsSenders = listOf("Vietcombank", "6167")
        ),
        BankConfig(
            id = "techcombank", displayName = "Techcombank", spokenName = "Techcombank",
            packageNames = listOf("vn.com.techcombank.bb.app"), smsSenders = listOf("Techcombank")
        ),
        BankConfig(
            id = "bidv", displayName = "BIDV", spokenName = "BIDV",
            packageNames = listOf("com.vnpay.bidv"), smsSenders = listOf("BIDV")
        ),
        BankConfig(
            id = "vietinbank", displayName = "VietinBank", spokenName = "VietinBank",
            packageNames = listOf("com.vietinbank.ipay"), smsSenders = listOf("VietinBank")
        ),
        BankConfig(
            id = "acb", displayName = "ACB", spokenName = "ACB",
            packageNames = listOf("mobile.acb.com.vn"), smsSenders = listOf("ACB")
        ),
        BankConfig(
            id = "tpbank", displayName = "TPBank", spokenName = "TPBank",
            packageNames = listOf("com.tpb.mb.gprsandroid"), smsSenders = listOf("TPBank")
        ),
        BankConfig(
            id = "vpbank", displayName = "VPBank", spokenName = "VPBank",
            packageNames = listOf("com.vnpay.vpbankonline"), smsSenders = listOf("VPBank")
        )
    )
}
