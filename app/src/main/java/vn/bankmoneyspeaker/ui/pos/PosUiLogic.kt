package vn.bankmoneyspeaker.ui.pos

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.PosTransactionEntity
import vn.bankmoneyspeaker.data.statusEnum

/** Pure helpers of the redesigned POS screens ("Bán hàng", design "Bold Smart POS"). */
object PosUi {
    /** "Vũ Thanh Hùng" → "VH"; one word → its first two letters; blank → "?". */
    fun initials(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            words.isEmpty() -> "?"
            words.size == 1 -> words[0].take(2).uppercase()
            else -> (words.first().take(1) + words.last().take(1)).uppercase()
        }
    }

    /** Summary under "Cài đặt QR". */
    fun expiryLabel(minutes: Int) = if (minutes <= 0) "QR không hết hạn" else "Hết hạn sau $minutes phút"

    const val MIN_EXPIRY = 1
    const val MAX_EXPIRY = 120

    /** Stepper value after +/- (the design lets it reach 0 to show the error). */
    fun stepExpiry(current: Int, delta: Int) = (current + delta).coerceIn(0, MAX_EXPIRY)

    fun expiryValid(minutes: Int) = minutes in MIN_EXPIRY..MAX_EXPIRY

    /** Badge on the exception card: every exception needs the owner's confirmation. */
    fun txBadge(t: PosTransactionEntity) = if (t.statusEnum.isException) "Cần xác nhận" else t.statusEnum.label

    /** Second line of an exception card ("Chuyển khoản trễ sau khi mã QR hết hạn"). */
    fun txReason(t: PosTransactionEntity): String {
        val r = t.reasonEnum.label
        return if (t.late) "$r · chuyển sau khi mã QR hết hạn" else r
    }

    private val HM = DateTimeFormatter.ofPattern("HH:mm")
    private val DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    /** "22:18" today, "22:18 · 25/12" before. */
    fun shortTime(at: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(at).atZone(zone)
        return if (t.toLocalDate() == today) t.format(HM) else t.format(HM) + " · " + t.format(DateTimeFormatter.ofPattern("dd/MM"))
    }

    /** "22:18 · 26/12/2026". */
    fun timeDate(at: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(at).atZone(zone)
        return t.format(HM) + " · " + t.format(DMY)
    }

    /** "26/12/2026 · 20:15" (design "Thu chi chưa phân loại"). */
    fun dateTime(at: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(at).atZone(zone)
        return t.format(DMY) + " · " + t.format(HM)
    }

    /** One-tap choices of the "Chọn danh mục" sheet, with the design's wording. */
    data class Choice(val label: String, val category: CashCategory)

    fun choices(type: TransactionType): List<Choice> = when (type) {
        TransactionType.CREDIT -> listOf(
            Choice("Doanh thu bán hàng", CashCategory.SALES),
            Choice("Thu khác", CashCategory.OTHER_INCOME),
            Choice("Nhận tiền vay", CashCategory.LOAN_RECEIVED),
            Choice("Chuyển giữa tài khoản", CashCategory.INTERNAL_TRANSFER)
        )
        TransactionType.DEBIT -> listOf(
            Choice("Nhập hàng", CashCategory.SUPPLIER_PAYMENT),
            Choice("Chi phí vận hành", CashCategory.OTHER_EXPENSE),
            Choice("Vận chuyển", CashCategory.SHIPPING),
            Choice("Chi tiêu cá nhân", CashCategory.PERSONAL_SHOPPING),
            Choice("Chuyển giữa tài khoản", CashCategory.INTERNAL_TRANSFER)
        )
        else -> emptyList()
    }
}
