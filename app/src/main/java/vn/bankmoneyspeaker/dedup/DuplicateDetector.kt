package vn.bankmoneyspeaker.dedup

import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.util.VietnameseText
import kotlin.math.abs

/** Thông tin tối thiểu của một giao dịch dùng để so trùng. */
data class DedupRecord(
    val id: Long = 0,
    val bankId: String,
    val source: TransactionSource,
    val transactionId: String?,
    val accountMasked: String?,
    val amount: Long,
    val type: TransactionType,
    val description: String?,
    val balance: Long?,
    val receivedAt: Long,
    val transactionTime: Long?,
    /** StatusBarNotification.key (chỉ có với nguồn NOTIFICATION). */
    val notificationKey: String? = null,
    /** Hash nội dung thô để nhận ra cùng một thông báo được post lại. */
    val contentHash: String? = null
)

data class DedupDecision(
    val status: DuplicateStatus,
    val matchedId: Long? = null,
    val reason: String
)

/**
 * Phát hiện giao dịch trùng lặp.
 *
 * Thứ tự ưu tiên:
 *  1. Cùng mã giao dịch ngân hàng -> DUPLICATE. Khác mã giao dịch -> chắc chắn KHÁC nhau.
 *  2. Cùng notification key + cùng nội dung -> DUPLICATE (thông báo bị post lại / cập nhật).
 *  3. Không có mã giao dịch: so sánh bankId, tài khoản (đã che), số tiền, loại, nội dung chuẩn hóa,
 *     số dư sau giao dịch, thời gian trong cửa sổ cấu hình được.
 *     - Số dư sau giao dịch khác nhau -> hai giao dịch khác nhau (dù cùng số tiền).
 *     - Thời gian giao dịch ghi trong nội dung lệch nhau > 1 phút -> khác nhau.
 *     - Khớp nội dung + khác nguồn (SMS vs Notification) -> DUPLICATE.
 *     - Khớp nhưng không đủ thông tin để khẳng định -> SUSPECTED (nghi trùng), KHÔNG tự loại bỏ.
 */
class DuplicateDetector(
    private val windowMillis: Long = DEFAULT_WINDOW_MS
) {

    fun evaluate(candidate: DedupRecord, existing: List<DedupRecord>): DedupDecision {
        var suspected: DedupDecision? = null
        val candDesc = VietnameseText.normalizeForCompare(candidate.description)

        for (e in existing) {
            if (e.bankId != candidate.bankId) continue

            // (1) Mã giao dịch
            val candTx = candidate.transactionId?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            val exTx = e.transactionId?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            if (candTx != null && exTx != null) {
                // Cùng mã nhưng khác số tiền/loại -> không thể là cùng giao dịch (mã bị trích sai) -> không coi là trùng.
                if (candTx == exTx && e.amount == candidate.amount && e.type == candidate.type) {
                    return DedupDecision(DuplicateStatus.DUPLICATE, e.id, "Trùng mã giao dịch")
                }
                continue
            }

            // (2) Cùng một thông báo được post lại
            val sameNotification = candidate.notificationKey != null && candidate.notificationKey == e.notificationKey
            val sameContent = candidate.contentHash != null && candidate.contentHash == e.contentHash
            if (sameNotification && sameContent) {
                return DedupDecision(DuplicateStatus.DUPLICATE, e.id, "Cùng thông báo được gửi lại")
            }
            // Ngân hàng đẩy lại thông báo cũ (key mới) với nội dung y hệt. Chỉ khẳng định trùng khi nội dung
            // đủ "đặc trưng" (có thời gian giao dịch hoặc số dư) để hai giao dịch thật không thể giống hệt nhau.
            if (sameContent && e.amount == candidate.amount && e.type == candidate.type &&
                (candidate.transactionTime != null || candidate.balance != null) &&
                abs(e.receivedAt - candidate.receivedAt) <= LONG_WINDOW_MS
            ) {
                return DedupDecision(DuplicateStatus.DUPLICATE, e.id, "Ngân hàng gửi lại thông báo cũ")
            }

            // (3) So sánh đặc điểm
            if (e.amount != candidate.amount || e.type != candidate.type) continue
            val exactTime = candidate.transactionTime != null && candidate.transactionTime == e.transactionTime
            val sameBalanceAfter = candidate.balance != null && candidate.balance == e.balance
            val diff = abs(e.receivedAt - candidate.receivedAt)
            // Ngoài cửa sổ ngắn: chỉ còn so khi trùng thời gian giao dịch chính xác hoặc trùng số dư (tối đa 48h).
            if (diff > windowMillis && !((exactTime || sameBalanceAfter) && diff <= LONG_WINDOW_MS)) continue
            if (candidate.transactionTime != null && e.transactionTime != null &&
                abs(candidate.transactionTime - e.transactionTime) > TIME_TOLERANCE_MS
            ) continue
            if (candidate.balance != null && e.balance != null) {
                if (candidate.balance != e.balance) continue
            }
            if (!accountsCompatible(candidate.accountMasked, e.accountMasked)) continue

            val exDesc = VietnameseText.normalizeForCompare(e.description)
            val bothHaveDesc = candDesc.isNotEmpty() && exDesc.isNotEmpty()
            if (bothHaveDesc && !descriptionsMatch(candDesc, exDesc)) continue

            val sameBalance = candidate.balance != null && candidate.balance == e.balance
            val crossSource = candidate.source != e.source

            val decision = when {
                sameNotification ->
                    DedupDecision(DuplicateStatus.DUPLICATE, e.id, "Thông báo cùng key được cập nhật")
                sameBalance ->
                    DedupDecision(DuplicateStatus.DUPLICATE, e.id, "Cùng số tiền và cùng số dư sau giao dịch")
                exactTime ->
                    DedupDecision(DuplicateStatus.DUPLICATE, e.id, "Cùng số tiền và cùng thời gian giao dịch")
                crossSource && bothHaveDesc ->
                    DedupDecision(DuplicateStatus.DUPLICATE, e.id, "Cùng giao dịch nhận qua cả SMS và Notification")
                else ->
                    DedupDecision(
                        DuplicateStatus.SUSPECTED, e.id,
                        "Cùng số tiền trong khoảng thời gian ngắn nhưng không đủ thông tin để khẳng định trùng"
                    )
            }
            if (decision.status == DuplicateStatus.DUPLICATE) return decision
            if (suspected == null) suspected = decision
        }
        return suspected ?: DedupDecision(DuplicateStatus.UNIQUE, null, "Không trùng")
    }

    private fun accountsCompatible(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return true
        val ta = a.takeLast(4).lowercase()
        val tb = b.takeLast(4).lowercase()
        // Ký tự bị che (x, *) coi như khớp bất kỳ.
        return ta.length == tb.length && ta.indices.all { i ->
            ta[i] == tb[i] || ta[i] == 'x' || tb[i] == 'x' || ta[i] == '*' || tb[i] == '*'
        }
    }

    /** Nội dung khớp: giống hệt, hoặc một bên bị cắt ngắn (thông báo thường cắt chữ). */
    private fun descriptionsMatch(a: String, b: String): Boolean {
        if (a == b) return true
        val (short, long) = if (a.length <= b.length) a to b else b to a
        return short.length >= MIN_PREFIX && long.startsWith(short)
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 3 * 60 * 1000L
        private const val TIME_TOLERANCE_MS = 60 * 1000L
        /** Cửa sổ dài để bắt thông báo cũ bị ngân hàng đẩy lại (khi app ngân hàng bị hệ thống ép ngủ). */
        const val LONG_WINDOW_MS = 48 * 60 * 60 * 1000L
        private const val MIN_PREFIX = 8

        /**
         * Khóa chống trùng lưu vào DB.
         *  - Có mã giao dịch: "tx:{bank}:{mã}" (unique trong DB).
         *  - Không có: "fp:{bank}:{type}:{amount}:{account}:{nội dung chuẩn hóa}" (không unique,
         *    vì 2 giao dịch thật có thể giống nhau; được dùng để tra cứu nhanh).
         */
        fun buildKey(r: DedupRecord): String {
            val tx = r.transactionId?.trim()?.uppercase()
            if (!tx.isNullOrEmpty()) return "tx:${r.bankId}:$tx"
            val acc = r.accountMasked?.takeLast(4).orEmpty()
            val desc = VietnameseText.normalizeForCompare(r.description).take(60)
            return "fp:${r.bankId}:${r.type}:${r.amount}:$acc:$desc"
        }

        fun strongKey(r: DedupRecord): String? {
            val tx = r.transactionId?.trim()?.uppercase()
            // Gồm cả loại + số tiền: nếu mã bị trích sai (trùng tiền tố) cũng không chặn nhầm giao dịch khác.
            return if (tx.isNullOrEmpty()) null else "tx:${r.bankId}:$tx:${r.type}:${r.amount}"
        }
    }
}
