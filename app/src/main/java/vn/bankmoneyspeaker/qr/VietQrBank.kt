package vn.bankmoneyspeaker.qr

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import vn.bankmoneyspeaker.util.VietnameseText

/** Ngân hàng tham gia VietQR. [bin] là mã BIN NAPAS 6 số (String để giữ nguyên định dạng). */
@Serializable
data class VietQrBank(
    val bin: String,
    val code: String,
    val name: String,
    val shortName: String,
    /** Tên tài nguyên ảnh local (drawable) nếu có; null -> hiển thị chữ viết tắt. */
    val logo: String? = null
)

@Serializable
data class VietQrBankList(
    val source: String = "",
    val verifiedAt: String = "",
    val note: String = "",
    val banks: List<VietQrBank>
)

/** Danh sách ngân hàng đọc từ assets/banks.json (offline). */
object VietQrBanks {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(raw: String): List<VietQrBank> = json.decodeFromString<VietQrBankList>(raw).banks

    /** Tìm theo tên đầy đủ, tên ngắn, mã viết tắt hoặc BIN; không phân biệt hoa thường / dấu. */
    fun search(banks: List<VietQrBank>, query: String): List<VietQrBank> {
        val q = VietnameseText.fold(query.trim()).replace(" ", "")
        if (q.isEmpty()) return banks
        return banks.filter { b ->
            listOf(b.name, b.shortName, b.code, b.bin).any { VietnameseText.fold(it).replace(" ", "").contains(q) }
        }.sortedBy { b ->
            // Ưu tiên khớp đầu tên ngắn / mã / BIN.
            val starts = listOf(b.shortName, b.code, b.bin).any { VietnameseText.fold(it).replace(" ", "").startsWith(q) }
            if (starts) 0 else 1
        }
    }
}
