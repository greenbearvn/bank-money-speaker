package vn.bankmoneyspeaker.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.bankmoneyspeaker.cashflow.Allocation
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.CashFlowClassifier
import vn.bankmoneyspeaker.cashflow.CashFlowError
import vn.bankmoneyspeaker.cashflow.ClassifyContext
import vn.bankmoneyspeaker.cashflow.ClassifyMethod
import vn.bankmoneyspeaker.cashflow.HistoryEntry
import vn.bankmoneyspeaker.cashflow.KeywordRule
import vn.bankmoneyspeaker.cashflow.OpenPurchase
import vn.bankmoneyspeaker.cashflow.PurchaseCodes
import vn.bankmoneyspeaker.cashflow.PurchaseLedger
import vn.bankmoneyspeaker.cashflow.SupplierAccountRef
import vn.bankmoneyspeaker.cashflow.SupplierRef
import vn.bankmoneyspeaker.cashflow.TxInput
import vn.bankmoneyspeaker.cashflow.vnd
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.AppDatabase
import vn.bankmoneyspeaker.data.db.CashClassificationEntity
import vn.bankmoneyspeaker.data.db.CashRuleEntity
import vn.bankmoneyspeaker.data.db.PurchaseOrderEntity
import vn.bankmoneyspeaker.data.db.PurchasePaymentEntity
import vn.bankmoneyspeaker.data.db.SupplierAccountEntity
import vn.bankmoneyspeaker.data.db.SupplierEntity
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.data.db.TxWithClass
import vn.bankmoneyspeaker.pos.ActionError

/**
 * Thu chi (docs/CASHFLOW_DESIGN.md). Reads are open to the UI (the screens are behind the owner login);
 * every write checks the owner through [pos] and is written to the audit log.
 * Automatic classification ([classifyNew], [reclassifyAuto]) runs without a user.
 */
class CashFlowRepository(
    private val db: AppDatabase,
    private val pos: PosRepository,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val dao = db.cashFlowDao()
    private val lock = Mutex()

    val suppliers: Flow<List<SupplierEntity>> = dao.observeSuppliers()
    val supplierAccounts: Flow<List<SupplierAccountEntity>> = dao.observeSupplierAccounts()
    val rules: Flow<List<CashRuleEntity>> = dao.observeRules()
    val purchases: Flow<List<PurchaseOrderEntity>> = dao.observePurchases()
    val payments: Flow<List<PurchasePaymentEntity>> = dao.observePayments()
    val unclassifiedCount: Flow<Int> = dao.observeUnclassifiedCount()
    val manualHistory = dao.observeManualHistory()
    val unclassified = dao.observeUnclassified()

    /** "Áp dụng quy tắc tự động": re-runs supplier accounts, codes, keywords and history; returns how many got a category. */
    suspend fun applyRules(): Int {
        owner()
        val before = dao.unclassifiedCountNow()
        reclassifyAuto()
        val classified = (before - dao.unclassifiedCountNow()).coerceAtLeast(0)
        pos.recordAudit("CF_APPLY_RULES", "Áp dụng quy tắc tự động: $classified giao dịch được phân loại")
        return classified
    }
    val purchaseTransfers = dao.observePurchaseTransfers()
    fun month(from: Long, to: Long): Flow<List<TxWithClass>> = dao.observeMonth(from, to)
    fun recentDebits(limit: Int = 300): Flow<List<TxWithClass>> = dao.observeRecentDebits(limit)

    private fun owner() = try { pos.requireOwner() } catch (e: ActionError) { throw CashFlowError(e.message ?: "Không có quyền") }

    // ============================================================ Automatic classification

    private suspend fun context(): ClassifyContext {
        val accounts = dao.supplierAccounts().groupBy { it.supplierId }
        val suppliers = dao.suppliers().map { s ->
            SupplierRef(s.id, s.name, accounts[s.id].orEmpty().map { SupplierAccountRef(it.accountNumber, it.accountName) }, s.active)
        }
        val paid = dao.payments().groupBy { it.purchaseOrderId }.mapValues { (_, v) -> v.sumOf { it.amount } }
        val open = dao.purchases().filter { !it.cancelled }
            .map { OpenPurchase(it.id, it.code, it.supplierId, PurchaseLedger.remaining(it.total, paid[it.id] ?: 0), it.orderDate) }
            .filter { it.remaining > 0 }
            .sortedBy { it.createdAt }
        return ClassifyContext(
            suppliers = suppliers,
            rules = dao.rules().map { KeywordRule(it.keyword, CashCategory.of(it.category), it.supplierId) },
            openPurchases = open,
            history = dao.manualHistory().map {
                HistoryEntry(CashFlowClassifier.signature(it.description), CashCategory.of(it.category), it.supplierId)
            }
        )
    }

    private fun TransactionEntity.input() = TxInput(type, amount, description)

    /** New bank transaction (called by TransactionProcessor). Auto-allocates to purchase orders named in the description. */
    suspend fun classifyNew(txId: Long) = lock.withLock {
        db.withTransaction {
            val tx = dao.transaction(txId) ?: return@withTransaction
            if (dao.classification(txId) != null) return@withTransaction
            classifyFirstTime(tx, context())
        }
    }

    private suspend fun classifyFirstTime(tx: TransactionEntity, ctx: ClassifyContext) {
        val s = CashFlowClassifier.classify(tx.input(), ctx)
        dao.upsertClassification(CashClassificationEntity(tx.id, s.category.name, s.supplierId, s.method.name, s.detail, now()))
        if (s.allocations.isNotEmpty() && dao.allocatedFrom(tx.id) == 0L) {
            s.allocations.forEach { a -> insertPayment(a, tx, "Tự động theo mã đơn trong nội dung") }
            pos.recordAudit("CF_AUTO_ALLOCATE", "${vnd(tx.amount)} → " + s.allocations.joinToString { vnd(it.amount) }, tx.id)
        }
    }

    private suspend fun insertPayment(a: Allocation, tx: TransactionEntity, note: String) {
        dao.insertPayment(PurchasePaymentEntity(purchaseOrderId = a.purchaseId, transactionId = tx.id, amount = a.amount,
            paidAt = tx.receivedAt, note = note, createdAt = now()))
    }

    /**
     * Backfill transactions recorded before this feature, then re-run the classifier on every row the user has not
     * chosen by hand (after suppliers / rules / purchase orders changed). Re-runs never allocate money.
     */
    suspend fun reclassifyAuto(limit: Int = 3000) = lock.withLock {
        db.withTransaction {
            val ctx = context()
            dao.withoutClassification(limit).forEach { classifyFirstTime(it, ctx) }
            dao.autoClassified(limit).forEach { tx ->
                val s = CashFlowClassifier.classify(tx.input(), ctx)
                val old = dao.classification(tx.id)
                if (old != null && (old.category != s.category.name || old.supplierId != s.supplierId || old.method != s.method.name)) {
                    dao.upsertClassification(old.copy(category = s.category.name, supplierId = s.supplierId, method = s.method.name,
                        detail = s.detail, updatedAt = now()))
                }
            }
        }
    }

    // ============================================================ Manual classification

    /**
     * The user's choice. [rememberKeyword] creates a keyword rule for next time.
     * [payDebt] = pay this supplier's open purchase orders, oldest first, with the part of the transaction not yet allocated.
     */
    suspend fun classifyManually(
        txId: Long, category: CashCategory, supplierId: Long?, rememberKeyword: String?, payDebt: Boolean
    ) {
        owner()
        lock.withLock {
            db.withTransaction {
                val tx = dao.transaction(txId) ?: throw CashFlowError("Không tìm thấy giao dịch")
                if (!category.allows(tx.type) || category == CashCategory.UNCLASSIFIED) throw CashFlowError("Loại không hợp lệ cho giao dịch này")
                val sup = supplierId?.takeIf { category.isPurchase }
                dao.upsertClassification(CashClassificationEntity(txId, category.name, sup, ClassifyMethod.MANUAL.name, null, now()))
                val kw = rememberKeyword?.let(CashFlowClassifier::normalizeKeyword)?.takeIf { it.length >= 2 }
                if (kw != null) dao.insertRule(CashRuleEntity(keyword = kw, category = category.name, supplierId = sup, createdAt = now()))
                var allocatedText = ""
                if (payDebt && sup != null && tx.type == TransactionType.DEBIT) {
                    val left = tx.amount - dao.allocatedFrom(txId)
                    val open = context().openPurchases.filter { it.supplierId == sup }
                    val alloc = PurchaseLedger.autoAllocate(left, open)
                    alloc.forEach { insertPayment(it, tx, "Trừ công nợ khi phân loại") }
                    if (alloc.isNotEmpty()) allocatedText = "; trừ nợ " + vnd(alloc.sumOf { it.amount })
                }
                pos.recordAudit("CF_CLASSIFY", "${vnd(tx.amount)} → ${category.label}" +
                    (kw?.let { "; ghi nhớ \"$it\"" } ?: "") + allocatedText, txId)
            }
        }
        if (rememberKeyword != null) reclassifyAuto()
    }

    /** What a quick action changed, so it can be undone. */
    data class QuickResult(val applied: Int, val skipped: Int, val previous: List<Pair<Long, CashClassificationEntity?>>)

    /**
     * Swipe / multi-select: one category per transaction from [pick] (null = not allowed for that transaction, skipped).
     * A supplier already attached is kept when the new category is still a purchase.
     */
    suspend fun quickClassify(txIds: List<Long>, label: String, pick: (TransactionType) -> CashCategory?): QuickResult {
        owner()
        return lock.withLock {
            db.withTransaction {
                val previous = mutableListOf<Pair<Long, CashClassificationEntity?>>()
                var skipped = 0
                for (id in txIds.distinct()) {
                    val tx = dao.transaction(id)
                    val cat = tx?.let { pick(it.type) }
                    if (tx == null || cat == null || !cat.allows(tx.type)) { skipped++; continue }
                    val old = dao.classification(id)
                    previous += id to old
                    val sup = old?.supplierId?.takeIf { cat.isPurchase && CashCategory.of(old.category).isPurchase }
                    dao.upsertClassification(CashClassificationEntity(id, cat.name, sup, ClassifyMethod.MANUAL.name, null, now()))
                }
                if (previous.isNotEmpty()) pos.recordAudit("CF_QUICK_CLASSIFY", "${previous.size} giao dịch → $label",
                    previous.singleOrNull()?.first)
                QuickResult(previous.size, skipped, previous)
            }
        }
    }

    /** Undo of [quickClassify]: puts back exactly what was there before. */
    suspend fun undoQuick(result: QuickResult) {
        owner()
        lock.withLock {
            db.withTransaction {
                result.previous.forEach { (id, old) -> if (old != null) dao.upsertClassification(old) else dao.deleteClassification(id) }
                pos.recordAudit("CF_UNDO_CLASSIFY", "Hoàn tác ${result.previous.size} giao dịch", result.previous.singleOrNull()?.first)
            }
        }
        if (result.previous.any { it.second == null }) reclassifyAuto()
    }

    /**
     * Debug only (Kiểm thử): sample history so "Gợi ý phân loại" can be seen:
     * Nguyen Van A 12 x nhập hàng, Tran Van B 8 x vận chuyển, Pham Thi D mixed, Le Thi C no history,
     * then one waiting transfer for each. Removed with "Xoá tất cả giao dịch giả lập" (note "[Giả lập]").
     */
    suspend fun seedSuggestionDemo(): Int {
        if (!vn.bankmoneyspeaker.BuildConfig.DEBUG) throw CashFlowError("Chỉ có ở bản debug")
        val t0 = now()
        val txDao = db.transactionDao()
        val rows = vn.bankmoneyspeaker.cashflow.SuggestionDemo.rows(t0)
        return lock.withLock {
            db.withTransaction {
                val waiting = mutableListOf<TransactionEntity>()
                rows.forEachIndexed { i, r ->
                    val e = TransactionEntity(
                        bankId = "vietcombank", transactionId = "DEMO$t0$i", accountMasked = "0011xxx999", amount = r.amount,
                        transactionType = TransactionType.DEBIT.name, description = r.desc, source = "NOTIFICATION",
                        receivedAt = r.at, transactionTime = r.at, deduplicationKey = null,
                        speechStatus = vn.bankmoneyspeaker.core.SpeechStatus.SKIPPED_DEBIT.name,
                        duplicateStatus = vn.bankmoneyspeaker.core.DuplicateStatus.UNIQUE.name,
                        uniqueTxKey = "demo:$t0:$i",
                        note = vn.bankmoneyspeaker.domain.TransactionProcessor.SIMULATED_LABEL + " Dữ liệu mẫu gợi ý thu chi"
                    )
                    val id = txDao.insert(e)
                    if (r.manual != null) dao.upsertClassification(
                        CashClassificationEntity(id, r.manual.name, null, ClassifyMethod.MANUAL.name, null, r.at))
                    else waiting += e.copy(id = id)
                }
                val ctx = context()
                waiting.forEach { classifyFirstTime(it, ctx) }
                rows.size
            }
        }
    }

    /**
     * Debug only: suppliers, Nhập hàng transfers this month and last month, one open purchase order, so
     * "Báo cáo › Nhập hàng theo nhà cung cấp" can be seen. Days after today are moved to today.
     * Removed with "Xoá tất cả giao dịch giả lập".
     */
    suspend fun seedSupplierDemo(): Int {
        if (!vn.bankmoneyspeaker.BuildConfig.DEBUG) throw CashFlowError("Chỉ có ở bản debug")
        val t0 = now()
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now(zone)
        val label = vn.bankmoneyspeaker.domain.TransactionProcessor.SIMULATED_LABEL
        val txDao = db.transactionDao()
        return lock.withLock {
            db.withTransaction {
                val ids = vn.bankmoneyspeaker.cashflow.SupplierDemo.suppliers.map { s ->
                    dao.insertSupplier(SupplierEntity(name = s.name, goodsGroup = s.goods, debtLimit = s.debtLimit,
                        note = "$label Dữ liệu mẫu", createdAt = t0))
                }
                var firstTx: Long? = null
                vn.bankmoneyspeaker.cashflow.SupplierDemo.payments.forEachIndexed { i, p ->
                    val month = today.minusMonths(p.monthsAgo.toLong())
                    var day = month.withDayOfMonth(minOf(p.day, month.lengthOfMonth()))
                    if (day.isAfter(today)) day = today
                    val at = day.atTime(9 + i % 8, 15).atZone(zone).toInstant().toEpochMilli().coerceAtMost(t0)
                    val id = txDao.insert(TransactionEntity(
                        bankId = "vietcombank", transactionId = "DEMOSUP$t0$i", accountMasked = "0011xxx999", amount = p.amount,
                        transactionType = TransactionType.DEBIT.name, description = p.desc, source = "NOTIFICATION",
                        receivedAt = at, transactionTime = at, deduplicationKey = null,
                        speechStatus = vn.bankmoneyspeaker.core.SpeechStatus.SKIPPED_DEBIT.name,
                        duplicateStatus = vn.bankmoneyspeaker.core.DuplicateStatus.UNIQUE.name,
                        uniqueTxKey = "demosup:$t0:$i", note = "$label Dữ liệu mẫu nhập hàng"
                    ))
                    if (firstTx == null) firstTx = id
                    dao.upsertClassification(CashClassificationEntity(id, CashCategory.SUPPLIER_PAYMENT.name, ids[p.supplier],
                        ClassifyMethod.MANUAL.name, null, at))
                }
                val orderId = dao.insertPurchase(PurchaseOrderEntity(code = PurchaseCodes.next(dao.purchaseCodes()), supplierId = ids[0],
                    total = vn.bankmoneyspeaker.cashflow.SupplierDemo.ORDER_TOTAL, note = "$label Dữ liệu mẫu",
                    orderDate = t0 - 5 * 86_400_000L, createdAt = t0))
                vn.bankmoneyspeaker.cashflow.SupplierDemo.ORDER_PAID.forEachIndexed { i, a ->
                    dao.insertPayment(PurchasePaymentEntity(purchaseOrderId = orderId, transactionId = if (i == 0) firstTx else null,
                        amount = a, paidAt = t0 - (4 - i) * 86_400_000L, note = "$label Dữ liệu mẫu", createdAt = t0))
                }
                vn.bankmoneyspeaker.cashflow.SupplierDemo.payments.size
            }
        }
    }

    /**
     * Debug only: business expenses this month (the 15 triệu sample table) and last month, so
     * "Báo cáo › Chi phí kinh doanh" can be seen. Removed with "Xoá tất cả giao dịch giả lập".
     */
    suspend fun seedExpenseDemo(): Int = seedCategoryDemo(vn.bankmoneyspeaker.cashflow.ExpenseDemo.rows, "chi phí", "DEMOEXP")

    /** Debug only: personal spending this month (the 10 triệu sample table) and last month. */
    suspend fun seedPersonalDemo(): Int = seedCategoryDemo(vn.bankmoneyspeaker.cashflow.PersonalDemo.rows, "chi tiêu cá nhân", "DEMOPER")

    private suspend fun seedCategoryDemo(rows: List<vn.bankmoneyspeaker.cashflow.ExpenseDemo.Row>, what: String, tag: String): Int {
        if (!vn.bankmoneyspeaker.BuildConfig.DEBUG) throw CashFlowError("Chỉ có ở bản debug")
        val t0 = now()
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now(zone)
        val label = vn.bankmoneyspeaker.domain.TransactionProcessor.SIMULATED_LABEL
        val txDao = db.transactionDao()
        return lock.withLock {
            db.withTransaction {
                rows.forEachIndexed { i, r ->
                    val month = today.minusMonths(r.monthsAgo.toLong())
                    var day = month.withDayOfMonth(minOf(r.day, month.lengthOfMonth()))
                    if (day.isAfter(today)) day = today
                    val at = day.atTime(8 + i % 9, 30).atZone(zone).toInstant().toEpochMilli().coerceAtMost(t0)
                    val id = txDao.insert(TransactionEntity(
                        bankId = "vietcombank", transactionId = "$tag$t0$i", accountMasked = "0011xxx999", amount = r.amount,
                        transactionType = TransactionType.DEBIT.name, description = r.desc, source = "NOTIFICATION",
                        receivedAt = at, transactionTime = at, deduplicationKey = null,
                        speechStatus = vn.bankmoneyspeaker.core.SpeechStatus.SKIPPED_DEBIT.name,
                        duplicateStatus = vn.bankmoneyspeaker.core.DuplicateStatus.UNIQUE.name,
                        uniqueTxKey = "${tag.lowercase()}:$t0:$i", note = "$label Dữ liệu mẫu $what"
                    ))
                    dao.upsertClassification(CashClassificationEntity(id, r.category.name, null, ClassifyMethod.MANUAL.name, null, at))
                }
                rows.size
            }
        }
    }

    /** Removes the debug suppliers / purchase orders (their transactions go with "[Giả lập]" transactions). */
    suspend fun deleteDemoSuppliers(): Int {
        val label = vn.bankmoneyspeaker.domain.TransactionProcessor.SIMULATED_LABEL
        return db.withTransaction {
            dao.deleteDemoPayments(label); dao.deleteDemoPurchases(label); dao.deleteDemoSuppliers(label)
        }
    }

    suspend fun deleteRule(id: Long) {
        owner()
        dao.deleteRule(id)
        pos.recordAudit("CF_DELETE_RULE", "Xoá quy tắc #$id")
        reclassifyAuto()
    }

    // ============================================================ Suppliers

    data class AccountInput(val bankName: String, val accountNumber: String, val accountName: String?)

    suspend fun saveSupplier(
        id: Long?, name: String, phone: String?, goodsGroup: String?, debtLimit: Long?, note: String?, accounts: List<AccountInput>
    ): Long {
        owner()
        val clean = name.trim()
        if (clean.isEmpty()) throw CashFlowError("Nhập tên nhà cung cấp")
        val accs = accounts.map { it.copy(accountNumber = it.accountNumber.filter(Char::isDigit), bankName = it.bankName.trim()) }
            .filter { it.accountNumber.isNotEmpty() }
        accs.firstOrNull { it.accountNumber.length < 6 }?.let { throw CashFlowError("Số tài khoản phải có ít nhất 6 chữ số") }
        val saved = lock.withLock {
            db.withTransaction {
                val others = dao.supplierAccounts().filter { it.supplierId != id }
                accs.firstOrNull { a -> others.any { it.accountNumber == a.accountNumber } }
                    ?.let { throw CashFlowError("STK ${it.accountNumber} đã thuộc nhà cung cấp khác") }
                val sid = if (id == null) {
                    dao.insertSupplier(SupplierEntity(name = clean, phone = phone?.trim()?.ifEmpty { null },
                        goodsGroup = goodsGroup?.trim()?.ifEmpty { null }, debtLimit = debtLimit?.takeIf { it > 0 },
                        note = note?.trim()?.ifEmpty { null }, createdAt = now()))
                } else {
                    val old = dao.supplier(id) ?: throw CashFlowError("Không tìm thấy nhà cung cấp")
                    dao.updateSupplier(old.copy(name = clean, phone = phone?.trim()?.ifEmpty { null },
                        goodsGroup = goodsGroup?.trim()?.ifEmpty { null }, debtLimit = debtLimit?.takeIf { it > 0 },
                        note = note?.trim()?.ifEmpty { null }))
                    id
                }
                dao.deleteSupplierAccounts(sid)
                dao.insertSupplierAccounts(accs.map {
                    SupplierAccountEntity(supplierId = sid, bankName = it.bankName, accountNumber = it.accountNumber,
                        accountName = it.accountName?.trim()?.ifEmpty { null })
                })
                pos.recordAudit(if (id == null) "CF_ADD_SUPPLIER" else "CF_EDIT_SUPPLIER", clean)
                sid
            }
        }
        reclassifyAuto()
        return saved
    }

    suspend fun setSupplierActive(id: Long, active: Boolean) {
        owner()
        val s = dao.supplier(id) ?: throw CashFlowError("Không tìm thấy nhà cung cấp")
        dao.updateSupplier(s.copy(active = active))
        pos.recordAudit(if (active) "CF_ENABLE_SUPPLIER" else "CF_DISABLE_SUPPLIER", s.name)
        reclassifyAuto()
    }

    // ============================================================ Purchase orders

    suspend fun createPurchase(supplierId: Long, total: Long, note: String?, orderDate: Long = now()): Long {
        owner()
        if (total <= 0) throw CashFlowError("Tổng tiền nhập phải lớn hơn 0")
        val id = lock.withLock {
            db.withTransaction {
                val s = dao.supplier(supplierId)?.takeIf { it.active } ?: throw CashFlowError("Nhà cung cấp không tồn tại hoặc đã ngưng")
                val code = PurchaseCodes.next(dao.purchaseCodes())
                val newId = dao.insertPurchase(PurchaseOrderEntity(code = code, supplierId = supplierId, total = total,
                    note = note?.trim()?.ifEmpty { null }, orderDate = orderDate, createdAt = now()))
                pos.recordAudit("CF_CREATE_PURCHASE", "$code · ${s.name} · ${vnd(total)}")
                newId
            }
        }
        reclassifyAuto()
        return id
    }

    suspend fun cancelPurchase(id: Long) {
        owner()
        lock.withLock {
            db.withTransaction {
                val p = dao.purchase(id) ?: throw CashFlowError("Không tìm thấy đơn nhập")
                if (dao.paidFor(id) > 0) throw CashFlowError("Đơn đã có thanh toán, hãy xoá các đợt thanh toán trước")
                dao.updatePurchase(p.copy(cancelled = true))
                pos.recordAudit("CF_CANCEL_PURCHASE", p.code)
            }
        }
    }

    /** One payment for a purchase order: from a bank transaction ([txId]) or cash ([txId] = null). */
    suspend fun addPayment(purchaseId: Long, txId: Long?, amount: Long, note: String?) {
        owner()
        lock.withLock {
            db.withTransaction {
                val p = dao.purchase(purchaseId) ?: throw CashFlowError("Không tìm thấy đơn nhập")
                val remaining = PurchaseLedger.remaining(p.total, dao.paidFor(purchaseId))
                val tx = txId?.let { dao.transaction(it) ?: throw CashFlowError("Không tìm thấy giao dịch") }
                if (tx != null && tx.type != TransactionType.DEBIT) throw CashFlowError("Chỉ dùng được giao dịch tiền ra")
                val unallocated = tx?.let { it.amount - dao.allocatedFrom(it.id) }
                PurchaseLedger.validatePayment(amount, remaining, p.cancelled, unallocated)
                dao.insertPayment(PurchasePaymentEntity(purchaseOrderId = purchaseId, transactionId = tx?.id, amount = amount,
                    paidAt = tx?.receivedAt ?: now(), note = note?.trim()?.ifEmpty { null } ?: if (tx == null) "Tiền mặt / khác" else null,
                    createdAt = now()))
                // The bank transaction now clearly is a purchase payment for this supplier.
                if (tx != null) {
                    val c = dao.classification(tx.id)
                    if (c == null || !CashCategory.of(c.category).isPurchase || c.supplierId != p.supplierId) {
                        dao.upsertClassification(CashClassificationEntity(tx.id, CashCategory.DEBT_PAYMENT.name, p.supplierId,
                            ClassifyMethod.MANUAL.name, p.code, now()))
                    }
                }
                pos.recordAudit("CF_ADD_PAYMENT", "${p.code} · ${vnd(amount)}" + if (tx == null) " (tiền mặt)" else "", tx?.id)
            }
        }
    }

    suspend fun deletePayment(paymentId: Long) {
        owner()
        lock.withLock {
            db.withTransaction {
                val pay = dao.payment(paymentId) ?: return@withTransaction
                val p = dao.purchase(pay.purchaseOrderId)
                dao.deletePayment(paymentId)
                pos.recordAudit("CF_DELETE_PAYMENT", "${p?.code} · ${vnd(pay.amount)}", pay.transactionId)
            }
        }
    }

    suspend fun allocatedFrom(txId: Long) = dao.allocatedFrom(txId)
}
