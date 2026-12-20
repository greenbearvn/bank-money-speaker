package vn.bankmoneyspeaker.qr

import vn.bankmoneyspeaker.data.db.QrHistoryEntity
import vn.bankmoneyspeaker.util.VietnameseText

/** Một tài khoản trong sổ: thông tin mới nhất đã nhập + số lần đã tạo QR. */
data class AccountEntry(
    val latest: QrHistoryEntity,
    val uses: Int,
    val favorite: Boolean
) {
    val bankBin get() = latest.bankBin
    val accountNumber get() = latest.accountNumber
}

/**
 * Sổ tài khoản: tự gom từ lịch sử QR, mỗi (ngân hàng, số tài khoản) một dòng.
 * Tên chủ TK lấy theo lần nhập gần nhất có tên. Yêu thích lên đầu, rồi đến dùng gần nhất.
 */
object AccountBook {
    fun build(history: List<QrHistoryEntity>): List<AccountEntry> =
        history.groupBy { it.bankBin to it.accountNumber }
            .map { (_, items) ->
                val byNewest = items.sortedWith(compareByDescending<QrHistoryEntity> { it.createdAt }.thenByDescending { it.id })
                val newest = byNewest.first()
                val name = byNewest.firstNotNullOfOrNull { it.accountName }
                AccountEntry(newest.copy(accountName = name), items.size, items.any { it.favorite })
            }
            .sortedWith(
                compareByDescending<AccountEntry> { it.favorite }
                    .thenByDescending { it.latest.createdAt }
                    .thenByDescending { it.latest.id }
            )

    /** Tìm theo tên ngân hàng, mã, số tài khoản (bỏ khoảng trắng) hoặc tên chủ TK (không dấu). */
    fun search(entries: List<AccountEntry>, query: String): List<AccountEntry> {
        val q = VietnameseText.fold(query).replace(" ", "")
        if (q.isEmpty()) return entries
        return entries.filter { e ->
            listOfNotNull(e.latest.bankShortName, e.latest.bankCode, e.latest.accountNumber, e.latest.accountName)
                .any { VietnameseText.fold(it).replace(" ", "").contains(q) }
        }
    }
}
