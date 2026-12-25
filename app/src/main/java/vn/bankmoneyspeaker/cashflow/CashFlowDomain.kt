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
    SHIPPING(CashGroup.EXPENSE, "Vận chuyển", CashDirection.OUT),
    OTHER_EXPENSE(CashGroup.EXPENSE, "Chi phí khác", CashDirection.OUT),
    PERSONAL_SHOPPING(CashGroup.PERSONAL, "Mua sắm cá nhân", CashDirection.OUT),
    FAMILY_TRANSFER(CashGroup.PERSONAL, "Chuyển tiền người thân", CashDirection.OUT),
    PERSONAL_FOOD(CashGroup.PERSONAL, "Ăn uống", CashDirection.OUT),
    PERSONAL_OTHER(CashGroup.PERSONAL, "Chi cá nhân khác", CashDirection.OUT),
    /** Loans: tracked apart, never business cash flow (docs/REPORTS_DESIGN.md §9). */
    LOAN_RECEIVED(CashGroup.OTHER, "Nhận tiền vay", CashDirection.IN),
    LOAN_REPAYMENT(CashGroup.OTHER, "Trả gốc vay", CashDirection.OUT),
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

        /** Category used when the user only picks a group (one tap is enough to save). */
        fun defaultFor(group: CashGroup, type: TransactionType): CashCategory? = when (group) {
            CashGroup.REVENUE -> SALES
            CashGroup.PURCHASE -> SUPPLIER_PAYMENT
            CashGroup.EXPENSE -> OTHER_EXPENSE
            CashGroup.PERSONAL -> PERSONAL_SHOPPING
            CashGroup.OTHER -> if (type == TransactionType.CREDIT) OTHER_INCOME else INTERNAL_TRANSFER
        }.takeIf { it.allows(type) }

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
        "tra luong" to CashCategory.PAYROLL, "tien luong" to CashCategory.PAYROLL, "luong thang" to CashCategory.PAYROLL,
        "van chuyen" to CashCategory.SHIPPING, "phi ship" to CashCategory.SHIPPING, "tien ship" to CashCategory.SHIPPING,
        "cuoc xe" to CashCategory.SHIPPING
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

// =============================================================== Counterparty suggestions

/**
 * Name of the person on the other side of a transfer, read from the transfer content:
 * "chuyen tien toi NGUYEN VAN A", "NGUYEN VAN A chuyen tien", "CK cho Tran Van B".
 * Returns an upper-case key without diacritics ("NGUYEN VAN A"), or null.
 */
object Counterparty {
    private val STOP = setOf(
        "chuyen", "tien", "ck", "ct", "thanh", "toan", "tt", "nhan", "gui", "tra", "mua", "hang", "don", "cho", "toi", "den",
        "tu", "nd", "noi", "dung", "lan", "dot", "thang", "ngay", "luc", "tai", "khoan", "tk", "stk", "so", "phi", "ship",
        "vnd", "ft", "ref", "ibft", "qr", "napas", "bms", "pnh", "giao", "dich", "gd", "khach", "va", "nop", "rut",
        "the", "vi", "momo", "zalopay", "trace", "qua", "app", "mb", "vcb", "bidv", "acb", "tcb", "vpb", "nguoi",
        "ben", "a/c", "acc", "account", "transfer", "from", "to", "payment", "hoan", "coc", "no", "luong", "dien", "nuoc"
    )
    private val INTRO = Regex("(?<![a-z])(?:toi|den|cho|tu|nguoi nhan|nguoi chuyen|ben nhan|ben chuyen)\\s+([a-z ]{3,60})")
    private const val MIN_WORDS = 2
    private const val MAX_WORDS = 5

    fun extract(description: String?): String? {
        val raw = description ?: return null
        val folded = VietnameseText.fold(raw)
        // 1. After an introducing word: "toi nguyen van a ..."
        INTRO.findAll(folded).forEach { m -> name(m.groupValues[1].split(' '))?.let { return it } }
        // 2. A run of upper-case words in the original text: "NGUYEN VAN A".
        // Tokens glued to digits (BMS201226S1D3, FT123) are codes, not names: they break a run.
        val words = VietnameseText.removeDiacritics(raw).split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }
        var run = mutableListOf<String>()
        fun flush(): String? = name(run.map { it.lowercase() }).also { run = mutableListOf() }
        for (w in words) {
            if (w.all { it.isLetter() && it.isUpperCase() } && w.lowercase() !in STOP) run += w
            else flush()?.let { return it }
        }
        return flush()
    }

    private fun name(tokens: List<String>): String? {
        val t = tokens.map { it.trim() }.filter { it.isNotEmpty() }.takeWhile { it !in STOP && it.length <= 7 }.take(MAX_WORDS)
        return if (t.size >= MIN_WORDS) t.joinToString(" ").uppercase() else null
    }

    /** "NGUYEN VAN A" -> "Nguyen Van A" for screens. */
    fun display(key: String): String = key.split(' ').joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }
}

/** Suggestion only: the user always confirms (docs/CASHFLOW_DESIGN.md §3b). */
data class CounterpartySuggestion(
    val counterparty: String,
    val category: CashCategory?,
    /** Past transactions of this person with [category]. */
    val count: Int,
    /** Past transactions of this person the user classified. */
    val total: Int,
    val level: Level
) {
    enum class Level { STRONG, WEAK, NONE }

    val label: String get() = category?.let { if (it.group == CashGroup.PURCHASE) it.group.label else it.label } ?: "Cần xác nhận"

    val reason: String get() = when {
        category == null -> "Chưa có lịch sử giao dịch"
        count == total -> "$total giao dịch trước đều là ${label.lowercase()}"
        else -> "$count/$total giao dịch trước là ${label.lowercase()}"
    }
}

object CounterpartySuggester {
    /** Share of past transactions needed for a strong suggestion. */
    const val STRONG_SHARE = 0.8
    const val STRONG_MIN = 2

    /** [history]: (counterparty key, category the user chose) of transactions classified by hand. */
    fun suggest(counterparty: String, type: TransactionType, history: List<Pair<String, CashCategory>>): CounterpartySuggestion {
        val mine = history.filter { it.first == counterparty && it.second.allows(type) && it.second != CashCategory.UNCLASSIFIED }
        if (mine.isEmpty()) return CounterpartySuggestion(counterparty, null, 0, 0, CounterpartySuggestion.Level.NONE)
        val (top, n) = mine.groupingBy { it.second }.eachCount().maxWith(compareBy<Map.Entry<CashCategory, Int>> { it.value }.thenBy { -it.key.ordinal })
            .let { it.key to it.value }
        val strong = mine.size >= STRONG_MIN && n.toDouble() / mine.size >= STRONG_SHARE
        return CounterpartySuggestion(counterparty, top, n, mine.size,
            if (strong) CounterpartySuggestion.Level.STRONG else CounterpartySuggestion.Level.WEAK)
    }
}

/** Sample data for the debug button "Tạo dữ liệu mẫu: chi phí kinh doanh" (this month = the 15 triệu sample table). */
object ExpenseDemo {
    data class Row(val category: CashCategory, val amount: Long, val monthsAgo: Int, val day: Int, val desc: String)

    val rows = listOf(
        Row(CashCategory.RENT, 5_000_000, 0, 1, "Tien thue mat bang thang nay"),
        Row(CashCategory.PAYROLL, 3_000_000, 0, 5, "Tra luong nhan vien Lan"),
        Row(CashCategory.PAYROLL, 3_000_000, 0, 5, "Tra luong nhan vien Hung"),
        Row(CashCategory.UTILITIES, 1_400_000, 0, 8, "Thanh toan tien dien EVN"),
        Row(CashCategory.UTILITIES, 600_000, 0, 9, "Thanh toan tien nuoc"),
        Row(CashCategory.SHIPPING, 400_000, 0, 3, "Phi ship don hang"),
        Row(CashCategory.SHIPPING, 600_000, 0, 12, "Cuoc van chuyen hang"),
        Row(CashCategory.OTHER_EXPENSE, 1_000_000, 0, 10, "Sua tu lanh"),
        Row(CashCategory.RENT, 5_000_000, 1, 1, "Tien thue mat bang"),
        Row(CashCategory.PAYROLL, 6_000_000, 1, 5, "Tra luong nhan vien"),
        Row(CashCategory.UTILITIES, 1_800_000, 1, 8, "Tien dien nuoc"),
        Row(CashCategory.SHIPPING, 700_000, 1, 15, "Phi ship")
    )
}

/** Sample data for the debug button "Tạo dữ liệu mẫu: chi tiêu cá nhân" (this month = the 10 triệu sample table). */
object PersonalDemo {
    val rows = listOf(
        ExpenseDemo.Row(CashCategory.PERSONAL_SHOPPING, 2_500_000, 0, 6, "Mua quan ao"),
        ExpenseDemo.Row(CashCategory.PERSONAL_SHOPPING, 1_500_000, 0, 14, "Mua do gia dung"),
        ExpenseDemo.Row(CashCategory.PERSONAL_FOOD, 1_200_000, 0, 7, "An toi gia dinh"),
        ExpenseDemo.Row(CashCategory.PERSONAL_FOOD, 1_800_000, 0, 15, "Di cho thang"),
        ExpenseDemo.Row(CashCategory.FAMILY_TRANSFER, 2_000_000, 0, 10, "Gui tien cho bo me"),
        ExpenseDemo.Row(CashCategory.PERSONAL_OTHER, 1_000_000, 0, 12, "Dong hoc phi tieng Anh"),
        ExpenseDemo.Row(CashCategory.PERSONAL_SHOPPING, 3_000_000, 1, 8, "Mua sam"),
        ExpenseDemo.Row(CashCategory.PERSONAL_FOOD, 2_500_000, 1, 12, "An uong"),
        ExpenseDemo.Row(CashCategory.FAMILY_TRANSFER, 2_000_000, 1, 10, "Gui tien bo me")
    )
}

/** Sample data for the debug button "Tạo dữ liệu mẫu: nhập hàng theo nhà cung cấp". */
object SupplierDemo {
    data class Sup(val name: String, val goods: String, val debtLimit: Long?)
    /** [supplier] index into [suppliers]; [monthsAgo] 0 = this month. */
    data class Pay(val supplier: Int, val amount: Long, val monthsAgo: Int, val day: Int, val desc: String)

    val suppliers = listOf(
        Sup("Đầu mối thịt bò", "Thịt bò", 20_000_000), Sup("Đầu mối rau củ", "Rau củ", null), Sup("Đầu mối gia vị", "Gia vị", null),
        Sup("Đầu mối thực phẩm", "Thực phẩm khô", null), Sup("Đầu mối gạo", "Gạo", null), Sup("Đầu mối trứng", "Trứng", null),
        Sup("Đầu mối nước đá", "Nước đá", null)
    )

    /** This month: 35 + 15 + 12 + 8 + 3 + 1.5 + 0.5 = 75 triệu (like the sample screen); last month for the comparison. */
    val payments = listOf(
        Pay(0, 20_000_000, 0, 2, "TT tien bo dot 1"), Pay(0, 15_000_000, 0, 9, "TT tien bo dot 2"),
        Pay(1, 9_000_000, 0, 3, "tien rau tuan 1"), Pay(1, 6_000_000, 0, 10, "tien rau tuan 2"),
        Pay(2, 12_000_000, 0, 5, "gia vi thang"), Pay(3, 8_000_000, 0, 6, "hang kho"),
        Pay(4, 3_000_000, 0, 7, "gao"), Pay(5, 1_500_000, 0, 8, "trung"), Pay(6, 500_000, 0, 4, "da vien"),
        Pay(0, 25_000_000, 1, 12, "TT tien bo"), Pay(1, 18_000_000, 1, 14, "tien rau"), Pay(2, 9_000_000, 1, 16, "gia vi"),
        Pay(3, 8_000_000, 1, 18, "hang kho")
    )

    /** One open purchase order: Đầu mối thịt bò, 10 triệu, 6 triệu paid in two rounds. */
    const val ORDER_TOTAL = 10_000_000L
    val ORDER_PAID = listOf(2_000_000L, 4_000_000L)
}

/** Sample data for the debug button "Tạo dữ liệu mẫu: gợi ý thu chi" (money going out only). */
object SuggestionDemo {
    data class Row(val desc: String, val amount: Long, val at: Long, val manual: CashCategory?)

    fun rows(t0: Long): List<Row> {
        val day = 24 * 3600_000L
        return buildList {
            repeat(12) { i -> add(Row("NGUYEN VAN A ck lan ${i + 1}", 2_000_000L + i * 150_000, t0 - (i + 1) * day - 3_600_000, CashCategory.SUPPLIER_PAYMENT)) }
            repeat(8) { i -> add(Row("TRAN VAN B ck dot ${i + 1}", 150_000L + i * 20_000, t0 - (i + 1) * day - 7_200_000, CashCategory.SHIPPING)) }
            repeat(3) { i -> add(Row("PHAM THI D ck ngay ${i + 1}", 300_000L, t0 - (i + 2) * day, CashCategory.PERSONAL_SHOPPING)) }
            repeat(2) { i -> add(Row("PHAM THI D ck so ${i + 1}", 1_200_000L, t0 - (i + 5) * day, CashCategory.SUPPLIER_PAYMENT)) }
            add(Row("CK cho NGUYEN VAN A", 3_200_000L, t0 - 40 * 60_000, null))
            add(Row("CK cho NGUYEN VAN A", 1_800_000L, t0 - 30 * 60_000, null))
            add(Row("TRAN VAN B nhan tien", 450_000L, t0 - 20 * 60_000, null))
            add(Row("PHAM THI D ck", 700_000L, t0 - 15 * 60_000, null))
            add(Row("Chuyen khoan den LE THI C", 1_000_000L, t0 - 10 * 60_000, null))
        }
    }
}

// =============================================================== Quick classification (mobile gestures)

object QuickClassify {
    enum class Swipe { LEFT, RIGHT }

    /** Share of the card width the finger must travel before a swipe counts. */
    const val THRESHOLD = 0.35f

    /** Swipe left = Nhập hàng, swipe right = Chi tiêu cá nhân. Only money going out. */
    fun forSwipe(swipe: Swipe, type: TransactionType): CashCategory? = when {
        type != TransactionType.DEBIT -> null
        swipe == Swipe.LEFT -> CashCategory.SUPPLIER_PAYMENT
        else -> CashCategory.PERSONAL_SHOPPING
    }

    /** Negative offset = finger moved to the left. */
    fun swipeFrom(offsetPx: Float, widthPx: Float, threshold: Float = THRESHOLD): Swipe? = when {
        widthPx <= 0f -> null
        offsetPx <= -widthPx * threshold -> Swipe.LEFT
        offsetPx >= widthPx * threshold -> Swipe.RIGHT
        else -> null
    }

    /** Groups worth offering for a multi-selection: those valid for at least one selected transaction. */
    fun groupsFor(types: Collection<TransactionType>): List<CashGroup> =
        CashGroup.entries.filter { g -> types.any { CashCategory.defaultFor(g, it) != null } }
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
