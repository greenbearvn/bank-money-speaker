package vn.bankmoneyspeaker.ui.cashflow

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.CashFlowError
import vn.bankmoneyspeaker.cashflow.CashFlowSummaries
import vn.bankmoneyspeaker.cashflow.CashFlowSummary
import vn.bankmoneyspeaker.cashflow.ClassifiedTx
import vn.bankmoneyspeaker.cashflow.MonthRange
import vn.bankmoneyspeaker.cashflow.PurchaseLedger
import vn.bankmoneyspeaker.cashflow.PurchaseStatus
import vn.bankmoneyspeaker.data.db.CashRuleEntity
import vn.bankmoneyspeaker.data.db.PurchaseOrderEntity
import vn.bankmoneyspeaker.data.db.PurchasePaymentEntity
import vn.bankmoneyspeaker.data.db.SupplierAccountEntity
import vn.bankmoneyspeaker.data.db.SupplierEntity
import vn.bankmoneyspeaker.data.db.TxWithClass
import vn.bankmoneyspeaker.pos.ActionError

/** A purchase order with its payments and computed debt. */
data class PurchaseView(
    val order: PurchaseOrderEntity,
    val supplierName: String,
    val payments: List<PurchasePaymentEntity>,
    val paid: Long,
    val remaining: Long,
    val status: PurchaseStatus,
    val percent: Int
)

data class SupplierStats(val purchased: Long, val paid: Long, val outstanding: Long, val openOrders: Int, val overLimit: Boolean)

val TxWithClass.category: CashCategory get() = CashCategory.of(cfCategory)

@OptIn(ExperimentalCoroutinesApi::class)
class CashFlowViewModel(application: Application) : AndroidViewModel(application) {
    private val c = (application as BankMoneySpeakerApp).container
    val repo = c.cashFlowRepository
    private val zone: ZoneId get() = ZoneId.systemDefault()

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val month = MutableStateFlow(YearMonth.now())

    val monthTx: StateFlow<List<TxWithClass>> = month
        .flatMapLatest { m -> MonthRange.of(m, zone).let { r -> repo.month(r.first, r.last) } }
        .state(emptyList())

    val summary: StateFlow<CashFlowSummary> = monthTx.map { list ->
        CashFlowSummaries.of(list.map { ClassifiedTx(it.tx.id, it.tx.type, it.tx.amount, it.category, it.cfSupplierId, it.tx.receivedAt) })
    }.state(CashFlowSummaries.of(emptyList()))

    val suppliers: StateFlow<List<SupplierEntity>> = repo.suppliers.state(emptyList())
    val supplierAccounts: StateFlow<List<SupplierAccountEntity>> = repo.supplierAccounts.state(emptyList())
    val rules: StateFlow<List<CashRuleEntity>> = repo.rules.state(emptyList())
    val recentDebits: StateFlow<List<TxWithClass>> = repo.recentDebits().state(emptyList())

    val purchases: StateFlow<List<PurchaseView>> =
        combine(repo.purchases, repo.payments, repo.suppliers) { orders, pays, sups ->
            val byOrder = pays.groupBy { it.purchaseOrderId }
            val names = sups.associate { it.id to it.name }
            orders.map { o ->
                val p = byOrder[o.id].orEmpty()
                val paid = p.sumOf { it.amount }
                PurchaseView(o, names[o.supplierId] ?: "?", p, paid, PurchaseLedger.remaining(o.total, paid),
                    PurchaseLedger.status(o.total, paid, o.cancelled), PurchaseLedger.percent(o.total, paid))
            }
        }.state(emptyList())

    /** Allocated amount per bank transaction id (to show how much of a transfer is still free). */
    val allocatedByTx: StateFlow<Map<Long, Long>> = repo.payments.map { pays ->
        pays.filter { it.transactionId != null }.groupBy { it.transactionId!! }.mapValues { (_, v) -> v.sumOf { it.amount } }
    }.state(emptyMap())

    val supplierStats: StateFlow<Map<Long, SupplierStats>> = combine(purchases, suppliers) { views, sups ->
        sups.associate { s ->
            val mine = views.filter { it.order.supplierId == s.id && it.status != PurchaseStatus.CANCELLED }
            val outstanding = mine.sumOf { it.remaining }
            s.id to SupplierStats(mine.sumOf { it.order.total }, mine.sumOf { it.paid }, outstanding,
                mine.count { it.remaining > 0 }, PurchaseLedger.overLimit(outstanding, s.debtLimit))
        }
    }.state(emptyMap())

    /** Bank names for supplier accounts (VietQR list shipped with the app). */
    var bankNames: List<String> = emptyList(); private set

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    init {
        viewModelScope.launch {
            bankNames = runCatching { c.qrRepository.banks().map { it.shortName } }.getOrDefault(emptyList())
            runCatching { repo.reclassifyAuto() }
        }
    }

    fun prevMonth() { month.value = month.value.minusMonths(1) }
    fun nextMonth() { if (month.value < YearMonth.now()) month.value = month.value.plusMonths(1) }

    fun run(success: String? = null, onOk: (() -> Unit)? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                success?.let { _messages.tryEmit(it) }
                onOk?.invoke()
            } catch (e: CashFlowError) {
                _messages.tryEmit(e.message ?: "Lỗi")
            } catch (e: ActionError) {
                _messages.tryEmit(e.message ?: "Lỗi")
            } catch (e: Exception) {
                _messages.tryEmit("Lỗi: ${e.message}")
            }
        }
    }
}
