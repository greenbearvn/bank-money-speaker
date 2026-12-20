package vn.bankmoneyspeaker.cashflow

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.util.VietnameseText

/*
 * Cash-flow classification, suppliers and purchase-order debt (docs/CASHFLOW_DESIGN.md).
 * Pure Kotlin: no Android / Room types, fully unit-tested.
 */

class CashFlowError(message: String) : Exception(message)

// =============================================================== Categories

enum class CashGroup(val label: String) {
    REVENUE("Doanh thu"), PURCHASE("Nhập hàng"), EXPENSE("Chi phí kinh doanh"), PERSONAL("Chi tiêu cá nhân"), OTHER("Khác")
}

enum class CashDirection { IN, OUT, BOTH }

enum class CashCategory(val group: CashGroup, val label: String, val direction: CashDirection) {
    SALES(CashGroup.REVENUE, "Bán hàng", CashDirection.IN),
    OTHER_INCOME(CashGroup.OTHER, "Thu khác", CashDirection.IN),
    SUPPLIER_PAYMENT(CashGroup.PURCHASE, "Thanh toán đầu mối", CashDirection.OUT),
    PURCHASE_DEPOSIT(CashGroup.PURCHASE, "Đặt cọc nhập hàng", CashDirection.OUT),
    DEBT_PAYMENT(CashGroup.PURCHASE, "Thanh toán công nợ", CashDirection.OUT),
    RENT(CashGroup.EXPENSE, "Tiền thuê mặt bằng", CashDirection.OUT),
    UTILITIES(CashGroup.EXPENSE, "Điện, nước", CashDirection.OUT),
    PAYROLL(CashGroup.EXPENSE, "Lương nhân viên", CashDirection.OUT),
    OTHER_EXPENSE(CashGroup.EXPENSE, "Chi phí khác", CashDirection.OUT),
    PERSONAL_SHOPPING(CashGroup.PERSONAL, "Mua sắm cá nhân", CashDirection.OUT),
    FAMILY_TRANSFER(CashGroup.PERSONAL, "Chuyển tiền người thân", CashDirection.OUT),
    INTERNAL_TRANSFER(CashGroup.OTHER, "Chuyển giữa tài khoản", CashDirection.BOTH),
    UNCLASSIFIED(CashGroup.OTHER, "Chưa phân loại", CashDirection.BOTH);

    fun allows(type: TransactionType): Boolean = when (direction) {
        CashDirection.BOTH -> type != TransactionType.UNKNOWN
        CashDirection.IN -> type == TransactionType.CREDIT
        CashDirection.OUT -> type == TransactionType.DEBIT
    }

    val isPurchase: Boolean get() = group == CashGroup.PURCHASE

    companion object {
        fun of(name: String?): CashCategory = entries.firstOrNull { it.name == name } ?: UNCLASSIFIED

        /** Choices offered to the user for one transaction (never UNCLASSIFIED). */
        fun choicesFor(type: TransactionType): List<CashCategory> = entries.filter { it != UNCLASSIFIED && it.allows(type) }
    }
}

enum class ClassifyMethod(val label: String) {
    ACCOUNT("Số tài khoản người nhận đã đăng ký"),
    ACCOUNT_NAME("Tên người nhận đã đăng ký"),
    PURCHASE_CODE("Mã đơn nhập hàng trong nội dung"),
    KEYWORD("Từ khoá trong nội dung"),
    HISTORY("Giống giao dịch đã phân loại trước đó"),
    DEFAULT("Tiền vào mặc định là bán hàng"),
    MANUAL("Người dùng chọn"),
    NONE("Chưa xác định được");

    companion object {
        fun of(name: String?): ClassifyMethod = entries.firstOrNull { it.name == name } ?: NONE
    }
}

// =============================================================== Classifier

data class TxInput(val type: TransactionType, val amount: Long, val description: String?)

data class SupplierAccountRef(val accountNumber: String, val accountName: String?)
data class SupplierRef(val id: Long, val name: String, val accounts: List<SupplierAccountRef>, val active: Boolean = true)

/** [keyword] is stored folded (no diacritics, lower case). */
data class KeywordRule(val keyword: String, val category: CashCategory, val supplierId: Long?)

data class OpenPurchase(val id: Long, val code: String, val supplierId: Long, val remaining: Long, val createdAt: Long)

/** A transaction the user classified by hand: [signature] = [CashFlowClassifier.signature] of its description. */
data class HistoryEntry(val signature: String, val category: CashCategory, val supplierId: Long?)

data class ClassifyContext(
    val suppliers: List<SupplierRef> = emptyList(),
    val rules: List<KeywordRule> = emptyList(),
    val openPurchases: List<OpenPurchase> = emptyList(),
    /** Most recent first. */
    val history: List<HistoryEntry> = emptyList()
)

data class Suggestion(
    val category: CashCategory,
    val supplierId: Long? = null,
    val method: ClassifyMethod = ClassifyMethod.NONE,
    /** Purchase orders to pay from this transaction (only with [ClassifyMethod.PURCHASE_CODE] or a code found with the account). */
    val allocations: List<Allocation> = emptyList(),
    val detail: String? = null
)

data class Allocation(val purchaseId: Long, val amount: Long)

object CashFlowClassifier {

    private const val MIN_ACCOUNT_DIGITS = 6
    private const val MIN_SIGNATURE = 6

    /** Built-in keywords for money going out (folded). Checked in this order: more specific first. */
    val BUILT_IN_OUT: List<Pair<String, CashCategory>> = listOf(
        "dat coc" to CashCategory.PURCHASE_DEPOSIT, "tien coc" to CashCategory.PURCHASE_DEPOSIT, "coc hang" to CashCategory.PURCHASE_DEPOSIT,
        "cong no" to CashCategory.DEBT_PAYMENT, "tra no" to CashCategory.DEBT_PAYMENT, "thanh toan no" to CashCategory.DEBT_PAYMENT,
        "tien hang" to CashCategory.SUPPLIER_PAYMENT, "nhap hang" to CashCategory.SUPPLIER_PAYMENT,
        "lay hang" to CashCategory.SUPPLIER_PAYMENT, "thanh toan hang" to CashCategory.SUPPLIER_PAYMENT,
        "thue nha" to CashCategory.RENT, "tien nha" to CashCategory.RENT, "mat bang" to CashCategory.RENT,
        "thue kiot" to CashCategory.RENT, "thue cua hang" to CashCategory.RENT,
        "tien dien" to CashCategory.UTILITIES, "tien nuoc" to CashCategory.UTILITIES, "hoa don dien" to CashCategory.UTILITIES,
        "hoa don nuoc" to CashCategory.UTILITIES, "evn" to CashCategory.UTILITIES, "cuoc internet" to CashCategory.UTILITIES,
        "tra luong" to CashCategory.PAYROLL, "tien luong" to CashCategory.PAYROLL, "luong thang" to CashCategory.PAYROLL
    )

    fun classify(tx: TxInput, ctx: ClassifyContext): Suggestion {
        if (tx.type == TransactionType.UNKNOWN || tx.amount <= 0) return Suggestion(CashCategory.UNCLASSIFIED)
        val folded = VietnameseText.fold(tx.description.orEmpty())
        val joined = joinDigits(folded)
        val out = tx.type == TransactionType.DEBIT
        val codes = PurchaseCodes.find(folded)

        if (out) {
            // 1. Registered recipient account number, then account holder name.
            val active = ctx.suppliers.filter { it.active }
            val byAccount = active.filter { s -> s.accounts.any { a -> containsAccount(joined, a.accountNumber) } }
            val byName = if (byAccount.isEmpty()) active.filter { s -> s.accounts.any { a -> containsName(folded, a.accountName) } } else emptyList()
            val hit = byAccount.singleOrNull() ?: byName.singleOrNull()
            if (hit != null) {
                val alloc = allocate(tx.amount, codes, ctx.openPurchases.filter { it.supplierId == hit.id })
                return Suggestion(
                    category = if (alloc.isNotEmpty()) CashCategory.DEBT_PAYMENT else CashCategory.SUPPLIER_PAYMENT,
                    supplierId = hit.id,
                    method = if (byAccount.isNotEmpty()) ClassifyMethod.ACCOUNT else ClassifyMethod.ACCOUNT_NAME,
                    allocations = alloc,
                    detail = hit.name
                )
            }

            // 2. Purchase order code(s) in the description.
            val coded = codes.mapNotNull { c -> ctx.openPurchases.firstOrNull { it.code == c } }
            val supplierIds = coded.map { it.supplierId }.distinct()
            if (supplierIds.size == 1) {
                val alloc = allocate(tx.amount, codes, coded)
                return Suggestion(CashCategory.DEBT_PAYMENT, supplierIds.single(), ClassifyMethod.PURCHASE_CODE, alloc,
                    coded.joinToString { it.code })
            }
        }

        // 3. Keywords: user rules (longest first), then built-in ones.
        ctx.rules.filter { it.category.allows(tx.type) && it.keyword.isNotBlank() }
            .sortedByDescending { it.keyword.length }
            .firstOrNull { containsWord(folded, it.keyword) }
            ?.let { return Suggestion(it.category, it.supplierId, ClassifyMethod.KEYWORD, detail = it.keyword) }
        if (out) BUILT_IN_OUT.firstOrNull { (kw, _) -> containsWord(folded, kw) }
            ?.let { (kw, cat) -> return Suggestion(cat, null, ClassifyMethod.KEYWORD, detail = kw) }

        // 4. Same description as a transaction the user classified before.
        val sig = signature(tx.description)
        if (sig.length >= MIN_SIGNATURE) ctx.history.firstOrNull { it.signature == sig && it.category.allows(tx.type) }
            ?.let { return Suggestion(it.category, it.supplierId, ClassifyMethod.HISTORY) }

        // 5. Defaults.
        return if (out) Suggestion(CashCategory.UNCLASSIFIED) else Suggestion(CashCategory.SALES, method = ClassifyMethod.DEFAULT)
    }

    /** Description without digits / punctuation, used to recognise the same counterpart again. */
    fun signature(description: String?): String =
        VietnameseText.fold(description.orEmpty())
            .replace(Regex("[^a-z ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** Suggested keyword for "remember this": first 3 meaningful words of the description. */
    fun suggestKeyword(description: String?): String =
        signature(description).split(' ').filter { it.length >= 2 }.take(3).joinToString(" ")

    fun normalizeKeyword(raw: String): String = VietnameseText.fold(raw).replace(Regex("\\s+"), " ").trim()

    /** "0123 456 789" / "0123.456.789" -> "0123456789" so account numbers can be found. */
    internal fun joinDigits(text: String): String = text.replace(Regex("(?<=\\d)[ .\\-](?=\\d)"), "")

    internal fun containsAccount(joinedText: String, account: String): Boolean {
        val digits = account.filter(Char::isDigit)
        if (digits.length < MIN_ACCOUNT_DIGITS) return false
        return Regex("(?<!\\d)$digits(?!\\d)").containsMatchIn(joinedText)
    }

    internal fun containsName(folded: String, name: String?): Boolean {
        val n = normalizeKeyword(name.orEmpty())
        if (n.split(' ').size < 2 || n.length < 6) return false
        return containsWord(folded, n)
    }

    internal fun containsWord(folded: String, keyword: String): Boolean {
        val k = Regex.escape(keyword.trim()).replace(" ", "\\E\\s+\\Q")
        return Regex("(?<![a-z0-9])$k(?![a-z0-9])").containsMatchIn(folded)
    }

    /** Pays [codes] in the order they appear; never more than each order's remaining debt. */
    private fun allocate(amount: Long, codes: List<String>, orders: List<OpenPurchase>): List<Allocation> {
        val byCode = codes.mapNotNull { c -> orders.firstOrNull { it.code == c } }.distinctBy { it.id }
        return PurchaseLedger.autoAllocate(amount, byCode)
    }
}

// =============================================================== Purchase orders

object PurchaseCodes {
    const val PREFIX = "PNH"
    private val CODE = Regex("(?<![a-z0-9])pnh\\s?0*(\\d{1,9})(?!\\d)")

    fun format(number: Long): String = PREFIX + number.toString().padStart(6, '0')

    fun numberOf(code: String): Long? = code.removePrefix(PREFIX).toLongOrNull()

    fun next(existing: List<String>): String = format((existing.mapNotNull(::numberOf).maxOrNull() ?: 0L) + 1)

    /** Codes found in a folded description, in order, without duplicates. */
    fun find(folded: String): List<String> =
        CODE.findAll(folded).mapNotNull { it.groupValues[1].toLongOrNull()?.takeIf { n -> n > 0 } }.map(::format).distinct().toList()
}

enum class PurchaseStatus(val label: String) {
    UNPAID("Chưa thanh toán"), PARTIAL("Còn công nợ"), PAID("Đã thanh toán"), CANCELLED("Đã huỷ")
}

object PurchaseLedger {

    fun status(total: Long, paid: Long, cancelled: Boolean): PurchaseStatus = when {
        cancelled -> PurchaseStatus.CANCELLED
        paid <= 0 -> PurchaseStatus.UNPAID
        paid >= total -> PurchaseStatus.PAID
        else -> PurchaseStatus.PARTIAL
    }

    fun remaining(total: Long, paid: Long): Long = (total - paid).coerceAtLeast(0)

    fun percent(total: Long, paid: Long): Int = if (total <= 0) 0 else ((paid.coerceIn(0, total) * 100) / total).toInt()

    /** Fills orders in the given order (pass oldest first for "trừ nợ đơn cũ trước"); leftover stays unallocated. */
    fun autoAllocate(amount: Long, orders: List<OpenPurchase>): List<Allocation> {
        var left = amount
        val out = mutableListOf<Allocation>()
        for (o in orders) {
            if (left <= 0) break
            val pay = minOf(left, o.remaining)
            if (pay > 0) { out += Allocation(o.id, pay); left -= pay }
        }
        return out
    }

    /**
     * Rules for one payment: positive, not above the order's remaining debt and, when it comes from a bank
     * transaction, not above the part of that transaction not yet allocated.
     */
    fun validatePayment(amount: Long, orderRemaining: Long, cancelled: Boolean, txUnallocated: Long?) {
        if (cancelled) throw CashFlowError("Đơn nhập đã huỷ")
        if (amount <= 0) throw CashFlowError("Số tiền phải lớn hơn 0")
        if (orderRemaining <= 0) throw CashFlowError("Đơn nhập đã thanh toán đủ")
        if (amount > orderRemaining) throw CashFlowError("Vượt số còn nợ của đơn (${vnd(orderRemaining)})")
        if (txUnallocated != null && amount > txUnallocated) throw CashFlowError("Vượt số tiền còn lại của giao dịch (${vnd(txUnallocated)})")
    }

    fun overLimit(outstanding: Long, limit: Long?): Boolean = limit != null && limit > 0 && outstanding > limit
}

// =============================================================== Summary

data class ClassifiedTx(
    val id: Long, val type: TransactionType, val amount: Long, val category: CashCategory, val supplierId: Long?, val at: Long
)

data class SummaryRow(val label: String, val amount: Long, val unclassified: Boolean = false)

data class CashFlowSummary(
    val totalIn: Long,
    val totalOut: Long,
    val outRows: List<SummaryRow>,
    val inRows: List<SummaryRow>,
    val unclassifiedCount: Int
)

object CashFlowSummaries {
    private val OUT_GROUPS = listOf(CashGroup.PURCHASE, CashGroup.EXPENSE, CashGroup.PERSONAL)

    fun of(items: List<ClassifiedTx>): CashFlowSummary {
        val outs = items.filter { it.type == TransactionType.DEBIT }
        val ins = items.filter { it.type == TransactionType.CREDIT }
        fun sum(xs: List<ClassifiedTx>) = xs.sumOf { it.amount }
        val outRows = OUT_GROUPS.map { g -> SummaryRow(g.label, sum(outs.filter { it.category.group == g })) } +
            SummaryRow(CashCategory.INTERNAL_TRANSFER.label, sum(outs.filter { it.category == CashCategory.INTERNAL_TRANSFER })) +
            SummaryRow(CashCategory.UNCLASSIFIED.label, sum(outs.filter { it.category == CashCategory.UNCLASSIFIED }), unclassified = true)
        val inRows = listOf(CashCategory.SALES, CashCategory.OTHER_INCOME, CashCategory.INTERNAL_TRANSFER, CashCategory.UNCLASSIFIED)
            .map { c -> SummaryRow(c.label, sum(ins.filter { it.category == c }), unclassified = c == CashCategory.UNCLASSIFIED) }
        return CashFlowSummary(
            totalIn = sum(ins), totalOut = sum(outs),
            outRows = outRows, inRows = inRows,
            unclassifiedCount = items.count { it.category == CashCategory.UNCLASSIFIED }
        )
    }
}

object MonthRange {
    /** [from, to] epoch millis of a calendar month in [zone]. */
    fun of(month: YearMonth, zone: ZoneId): LongRange {
        val from = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        return from..to
    }

    fun monthOf(millis: Long, zone: ZoneId): YearMonth = YearMonth.from(Instant.ofEpochMilli(millis).atZone(zone))

    fun label(month: YearMonth): String = "Tháng ${month.monthValue}/${month.year}"
}

fun vnd(amount: Long): String = "%,d".format(java.util.Locale.US, amount).replace(',', '.') + " đ"

/** "1234567890" -> "1234****" style used on screens. */
fun maskAccount(account: String): String {
    val d = account.filter(Char::isDigit)
    return if (d.length <= 4) d else d.take(4) + "*".repeat((d.length - 4).coerceAtMost(6))
}
