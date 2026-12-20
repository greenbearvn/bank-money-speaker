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
