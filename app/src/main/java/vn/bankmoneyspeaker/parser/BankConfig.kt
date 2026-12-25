package vn.bankmoneyspeaker.parser

import kotlinx.serialization.Serializable

/**
 * Cấu hình một ngân hàng. Nguồn chuẩn là [BankCatalog] trong code; chỉ bản debug (nhà phát triển)
 * mới sửa / thêm được trong màn hình Cài đặt.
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
    /** true = package đã được nhà phát triển kiểm tra trên điện thoại thật. */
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
 * Danh mục ngân hàng do NHÀ PHÁT TRIỂN quản lý (bản phát hành không cho người dùng sửa).
 *
 * Quy trình khi ngân hàng đổi app / thêm ngân hàng mới:
 *  1. Sửa danh sách dưới đây (package, brandname SMS).
 *  2. Thêm `<package android:name="..."/>` tương ứng vào `<queries>` trong AndroidManifest.xml
 *     (Android 11+ bắt buộc để app nhận ra app ngân hàng đã cài). Test `BankCatalogTest` kiểm tra hai nơi khớp nhau.
 *  3. Nếu ngân hàng dùng cho Bán hàng (đối soát QR): thêm BIN vào `SpeakerBankBins`.
 *
 * verified = true: package đã thấy trên điện thoại thật (đối chiếu 20/12/2026, máy Xiaomi của chủ dự án).
 * Định dạng thông báo của các ngân hàng ngoài 8 ngân hàng đầu chưa có mẫu thật, dùng bộ phân tích chung.
 */
object BankCatalog {
    /** "vietcombank" -> "Vietcombank" for screens (falls back to the id). */
    fun displayName(bankId: String): String = defaults.firstOrNull { it.id == bankId }?.displayName ?: bankId

    val defaults: List<BankConfig> = listOf(
        BankConfig(
            id = "mbbank", displayName = "MB Bank", spokenName = "MB Bank",
            packageNames = listOf("com.mbmobile"), smsSenders = listOf("MBBANK"), verified = true
        ),
        BankConfig(
            id = "vietcombank", displayName = "Vietcombank", spokenName = "Vietcombank",
            packageNames = listOf("com.VCB"), smsSenders = listOf("Vietcombank", "6167"), verified = true
        ),
        BankConfig(
            id = "techcombank", displayName = "Techcombank", spokenName = "Techcombank",
            packageNames = listOf("vn.com.techcombank.bb.app"), smsSenders = listOf("Techcombank"), verified = true
        ),
        BankConfig(
            id = "bidv", displayName = "BIDV", spokenName = "BIDV",
            packageNames = listOf("com.vnpay.bidv"), smsSenders = listOf("BIDV"), verified = true
        ),
        BankConfig(
            id = "vietinbank", displayName = "VietinBank", spokenName = "VietinBank",
            packageNames = listOf("com.vietinbank.ipay"), smsSenders = listOf("VietinBank"), verified = true
        ),
        BankConfig(
            id = "acb", displayName = "ACB", spokenName = "ACB",
            packageNames = listOf("mobile.acb.com.vn"), smsSenders = listOf("ACB"), verified = true
        ),
        BankConfig(
            id = "tpbank", displayName = "TPBank", spokenName = "TPBank",
            packageNames = listOf("com.tpb.mb.gprsandroid"), smsSenders = listOf("TPBank"), verified = true
        ),
        BankConfig(
            id = "vpbank", displayName = "VPBank", spokenName = "VPBank",
            packageNames = listOf("com.vnpay.vpbankonline"), smsSenders = listOf("VPBank"), verified = true
        ),
        BankConfig(
            id = "hdbank", displayName = "HDBank", spokenName = "HDBank",
            packageNames = listOf("com.vnpay.hdbank"), smsSenders = listOf("HDBank"), verified = true
        ),
        BankConfig(
            id = "msb", displayName = "MSB", spokenName = "MSB",
            packageNames = listOf("com.msb.digibank.retail"), smsSenders = listOf("MSB"), verified = true
        ),
        BankConfig(
            id = "momo", displayName = "Ví MoMo", spokenName = "MoMo",
            packageNames = listOf("com.mservice.momotransfer"), verified = true
        ),
        // ---- Package xác nhận trên Google Play (vi/VN) ngày 20/12/2026, chưa thử trên máy thật (verified = false).
        // Brandname SMS là tên thường gặp, chưa đối chiếu SMS thật.
        BankConfig(
            id = "agribank", displayName = "Agribank", spokenName = "Agribank",
            packageNames = listOf("com.vnpay.Agribank3g"), smsSenders = listOf("Agribank")
        ),
        BankConfig(
            id = "sacombank", displayName = "Sacombank", spokenName = "Sacombank",
            packageNames = listOf("com.sacombank.ewallet"), smsSenders = listOf("Sacombank")
        ),
        BankConfig(
            id = "vib", displayName = "VIB", spokenName = "VIB",
            packageNames = listOf("com.vib.myvib2"), smsSenders = listOf("VIB")
        ),
        BankConfig(
            id = "shb", displayName = "SHB", spokenName = "SHB",
            packageNames = listOf("vn.shb.saha.mbanking"), smsSenders = listOf("SHB")
        ),
        BankConfig(
            id = "seabank", displayName = "SeABank", spokenName = "SeABank",
            packageNames = listOf("vn.com.seabank.mb1"), smsSenders = listOf("SeABank")
        ),
        BankConfig(
            id = "ocb", displayName = "OCB", spokenName = "OCB",
            packageNames = listOf("vn.com.ocb.awe"), smsSenders = listOf("OCB")
        ),
        BankConfig(
            id = "lpbank", displayName = "LPBank", spokenName = "LPBank",
            packageNames = listOf("vn.com.lpbank.digibank"), smsSenders = listOf("LPBank")
        ),
        BankConfig(
            id = "eximbank", displayName = "Eximbank", spokenName = "Eximbank",
            packageNames = listOf("com.vnpay.EximBankOmni"), smsSenders = listOf("Eximbank")
        ),
        BankConfig(
            id = "scb", displayName = "SCB", spokenName = "SCB",
            packageNames = listOf("com.vnpay.SCB"), smsSenders = listOf("SCB")
        ),
        BankConfig(
            id = "namabank", displayName = "Nam A Bank", spokenName = "Nam A Bank",
            packageNames = listOf("ops.namabank.com.vn"), smsSenders = listOf("NamABank")
        ),
        BankConfig(
            id = "bacabank", displayName = "Bac A Bank", spokenName = "Bắc Á Bank",
            packageNames = listOf("com.bab.retailUAT", "com.bab.alphabank"), smsSenders = listOf("BacABank")
        ),
        BankConfig(
            id = "pvcombank", displayName = "PVcomBank", spokenName = "PVcomBank",
            packageNames = listOf("com.pvcombank.retail"), smsSenders = listOf("PVcomBank")
        ),
        BankConfig(
            id = "vietabank", displayName = "VietABank", spokenName = "Việt Á Bank",
            packageNames = listOf("com.vn.vietaomni"), smsSenders = listOf("VietABank")
        ),
        BankConfig(
            id = "abbank", displayName = "ABBANK", spokenName = "ABBank",
            packageNames = listOf("vn.abbank.retail"), smsSenders = listOf("ABBANK")
        ),
        BankConfig(
            id = "kienlongbank", displayName = "KienlongBank", spokenName = "Kiên Long Bank",
            packageNames = listOf("com.sunshine.ksbank"), smsSenders = listOf("KienlongBank")
        ),
        BankConfig(
            id = "baovietbank", displayName = "BAOVIET Bank", spokenName = "Bảo Việt Bank",
            packageNames = listOf("com.vnpay.bvbank"), smsSenders = listOf("BAOVIETBank")
        ),
        BankConfig(
            id = "vietbank", displayName = "Vietbank", spokenName = "Vietbank",
            packageNames = listOf("com.vn.vietbankomni"), smsSenders = listOf("Vietbank")
        ),
        BankConfig(
            id = "pgbank", displayName = "PGBank", spokenName = "PGBank",
            packageNames = listOf("pgbankApp.pgbank.com.vn"), smsSenders = listOf("PGBank")
        ),
        BankConfig(
            id = "saigonbank", displayName = "SAIGONBANK", spokenName = "Sài Gòn Bank",
            packageNames = listOf("com.vnpay.sgbank"), smsSenders = listOf("SAIGONBANK")
        ),
        BankConfig(
            id = "ncb", displayName = "NCB", spokenName = "NCB",
            packageNames = listOf("com.ncb.bank"), smsSenders = listOf("NCB")
        ),
        BankConfig(
            id = "mbv", displayName = "MBV", spokenName = "MBV",
            packageNames = listOf("com.mbv.mobilebanking"), smsSenders = listOf("MBV")
        ),
        BankConfig(
            id = "ivb", displayName = "Indovina Bank", spokenName = "Indovina Bank",
            packageNames = listOf("com.vnpay.ivb"), smsSenders = listOf("IVB")
        ),
        BankConfig(
            id = "coopbank", displayName = "Co-opBank", spokenName = "Co-op Bank",
            packageNames = listOf("com.vnpay.coopbank"), smsSenders = listOf("CoopBank")
        ),
        BankConfig(
            id = "shinhan", displayName = "Shinhan Bank", spokenName = "Shinhan Bank",
            packageNames = listOf("com.shinhan.global.vn.bank"), smsSenders = listOf("ShinhanBank")
        ),
        BankConfig(
            id = "woori", displayName = "Woori Bank", spokenName = "Woori Bank",
            packageNames = listOf("vn.com.woori.smart"), smsSenders = listOf("WooriBank")
        ),
        BankConfig(
            id = "hsbc", displayName = "HSBC", spokenName = "HSBC",
            packageNames = listOf("vn.hsbc.hsbcvietnam"), smsSenders = listOf("HSBC")
        ),
        BankConfig(
            id = "standardchartered", displayName = "Standard Chartered", spokenName = "Standard Chartered",
            packageNames = listOf("com.sc.mobilebanking.vn")
        ),
        BankConfig(
            id = "uob", displayName = "UOB", spokenName = "UOB",
            packageNames = listOf("com.uob.mightyvn"), smsSenders = listOf("UOB")
        ),
        BankConfig(
            id = "gpbank", displayName = "GPBank", spokenName = "GPBank",
            packageNames = listOf("com.gpbank.app"), smsSenders = listOf("GPBank")
        ),
        BankConfig(
            id = "cake", displayName = "Cake", spokenName = "Cake",
            packageNames = listOf("xyz.be.cake")
        ),
        BankConfig(
            id = "timo", displayName = "Timo", spokenName = "Timo",
            packageNames = listOf("io.lifestyle.plus")
        ),
        BankConfig(
            id = "zalopay", displayName = "ZaloPay", spokenName = "ZaloPay",
            packageNames = listOf("vn.com.vng.zalopay")
        ),
        BankConfig(
            id = "viettelmoney", displayName = "Viettel Money", spokenName = "Viettel Money",
            packageNames = listOf("com.bplus.vtpay")
        ),
        BankConfig(
            id = "vnptmoney", displayName = "VNPT Money", spokenName = "VNPT Money",
            packageNames = listOf("vnptpay.vnptmedia.vnpt.com.vnptpay")
        )
    )

    /** Ví / ngân hàng không có trong danh sách BIN VietQR (assets/banks.json): loa vẫn đọc, nhưng không dùng cho Bán hàng. */
    val WITHOUT_VIETQR_BIN: Set<String> = setOf("hsbc", "standardchartered", "uob", "gpbank", "viettelmoney", "vnptmoney")
}
