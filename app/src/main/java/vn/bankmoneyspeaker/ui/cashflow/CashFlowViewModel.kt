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

/** Unclassified transactions of one counterparty, with what their history suggests. */
data class SuggestionGroup(val suggestion: vn.bankmoneyspeaker.cashflow.CounterpartySuggestion, val txs: List<TxWithClass>) {
    val total: Long get() = txs.sumOf { it.tx.amount }
}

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

    /** (counterparty, category) of every transaction the user classified by hand. */
    private val counterpartyHistory = repo.manualHistory.map { rows ->
        rows.mapNotNull { r -> vn.bankmoneyspeaker.cashflow.Counterparty.extract(r.description)?.let { it to CashCategory.of(r.category) } }
    }

    /** Suggestion per unclassified transaction of the month (only when a counterparty name is found). Never applied automatically. */
    val suggestions: StateFlow<Map<Long, vn.bankmoneyspeaker.cashflow.CounterpartySuggestion>> =
        combine(monthTx, counterpartyHistory) { txs, history ->
            txs.filter { it.category == CashCategory.UNCLASSIFIED }.mapNotNull { t ->
                vn.bankmoneyspeaker.cashflow.Counterparty.extract(t.tx.description)?.let { name ->
                    t.tx.id to vn.bankmoneyspeaker.cashflow.CounterpartySuggester.suggest(name, t.tx.type, history)
                }
            }.toMap()
        }.state(emptyMap())

    val suggestionGroups: StateFlow<List<SuggestionGroup>> = combine(monthTx, suggestions) { txs, sug ->
        txs.filter { it.tx.id in sug }.groupBy { sug.getValue(it.tx.id).counterparty to it.tx.type }
            .map { (_, list) -> SuggestionGroup(sug.getValue(list.first().tx.id), list) }
            .sortedWith(compareBy<SuggestionGroup> { it.suggestion.level.ordinal }.thenByDescending { it.suggestion.total })
    }.state(emptyList())

    /** Báo cáo › Dòng tiền theo thời gian. */
    val period = MutableStateFlow(vn.bankmoneyspeaker.cashflow.Period.of(vn.bankmoneyspeaker.cashflow.PeriodKind.WEEK, java.time.LocalDate.now()))

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val timeline: StateFlow<vn.bankmoneyspeaker.cashflow.Timeline?> = period.flatMapLatest { p ->
        val zone = java.time.ZoneId.systemDefault()
        val r = p.millis(zone)
        repo.month(r.first, r.last).map { list ->
            vn.bankmoneyspeaker.cashflow.CashFlowTimeline.build(
                list.map { ClassifiedTx(it.tx.id, it.tx.type, it.tx.amount, it.category, it.cfSupplierId, it.tx.receivedAt) }, p, zone)
        }
    }.state(null)

    /** Báo cáo › Giao dịch chưa phân loại: all time, with counterparty suggestions. */
    val unclassifiedTxs: StateFlow<List<TxWithClass>?> = repo.unclassified.state(null)

    val unclassifiedSuggestions: StateFlow<Map<Long, vn.bankmoneyspeaker.cashflow.CounterpartySuggestion>> =
        combine(repo.unclassified, counterpartyHistory) { txs, history ->
            txs.mapNotNull { t ->
                vn.bankmoneyspeaker.cashflow.Counterparty.extract(t.tx.description)?.let { name ->
                    t.tx.id to vn.bankmoneyspeaker.cashflow.CounterpartySuggester.suggest(name, t.tx.type, history)
                }
            }.toMap()
        }.state(emptyMap())

    fun applyRules() {
        var n = 0
        run(onOk = { _messages.tryEmit(if (n > 0) "Đã tự phân loại $n giao dịch theo quy tắc" else "Không có giao dịch nào khớp quy tắc") }) {
            n = repo.applyRules()
        }
    }

    /** Báo cáo › So sánh kỳ: this period vs previous period / same period last year. */
    val comparePeriod = MutableStateFlow(vn.bankmoneyspeaker.cashflow.Period.of(vn.bankmoneyspeaker.cashflow.PeriodKind.MONTH, java.time.LocalDate.now()))
    val compareBase = MutableStateFlow(vn.bankmoneyspeaker.cashflow.CompareBase.PREVIOUS)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val comparison: StateFlow<vn.bankmoneyspeaker.cashflow.ComparisonResult?> = combine(comparePeriod, compareBase) { p, b -> p to b }
        .flatMapLatest { (p, b) ->
            val zone = java.time.ZoneId.systemDefault()
            val r = vn.bankmoneyspeaker.cashflow.ComparisonReport.loadRange(p, b, zone)
            repo.month(r.first, r.last).map { list ->
                vn.bankmoneyspeaker.cashflow.ComparisonReport.build(
                    list.map { ClassifiedTx(it.tx.id, it.tx.type, it.tx.amount, it.category, it.cfSupplierId, it.tx.receivedAt) }, p, b, zone)
            }
        }.state(null)

    fun setCompareKind(kind: vn.bankmoneyspeaker.cashflow.PeriodKind) {
        comparePeriod.value = vn.bankmoneyspeaker.cashflow.Period.of(kind, java.time.LocalDate.now())
    }
    fun setCompareCustom(a: java.time.LocalDate, b: java.time.LocalDate) {
        comparePeriod.value = vn.bankmoneyspeaker.cashflow.Period.custom(a, b)
    }
    fun shiftCompare(n: Int) {
        val next = comparePeriod.value.shift(n)
        if (!next.start.isAfter(java.time.LocalDate.now())) comparePeriod.value = next
    }

    /** Báo cáo › Dòng tiền kinh doanh: own period (default this month), previous period loaded for the comparison. */
    val businessPeriod = MutableStateFlow(vn.bankmoneyspeaker.cashflow.Period.of(vn.bankmoneyspeaker.cashflow.PeriodKind.MONTH, java.time.LocalDate.now()))

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val businessCashFlow: StateFlow<vn.bankmoneyspeaker.cashflow.BusinessCashFlowResult?> = businessPeriod.flatMapLatest { p ->
        val zone = java.time.ZoneId.systemDefault()
        val r = vn.bankmoneyspeaker.cashflow.BusinessCashFlow.loadRange(p, zone)
        repo.month(r.first, r.last).map { list ->
            vn.bankmoneyspeaker.cashflow.BusinessCashFlow.build(
                list.map { ClassifiedTx(it.tx.id, it.tx.type, it.tx.amount, it.category, it.cfSupplierId, it.tx.receivedAt) }, p, zone)
        }
    }.state(null)

    fun setBusinessKind(kind: vn.bankmoneyspeaker.cashflow.PeriodKind) {
        businessPeriod.value = vn.bankmoneyspeaker.cashflow.Period.of(kind, java.time.LocalDate.now())
    }
    fun setBusinessCustom(a: java.time.LocalDate, b: java.time.LocalDate) {
        businessPeriod.value = vn.bankmoneyspeaker.cashflow.Period.custom(a, b)
    }
    fun shiftBusiness(n: Int) {
        val next = businessPeriod.value.shift(n)
        if (!next.start.isAfter(java.time.LocalDate.now())) businessPeriod.value = next
    }

    /** Báo cáo › Chi phí kinh doanh / Chi tiêu cá nhân: each with its own period, default this month. */
    val expense = TableReportState(vn.bankmoneyspeaker.cashflow.ExpenseReport)
    val personal = TableReportState(vn.bankmoneyspeaker.cashflow.PersonalReport)

    fun tableReport(personalReport: Boolean) = if (personalReport) personal else expense

    /** Period, data (previous period included, for the comparison) and drill-down of one table report. */
    inner class TableReportState(val table: vn.bankmoneyspeaker.cashflow.CategoryTableReport) {
        val period = MutableStateFlow(vn.bankmoneyspeaker.cashflow.Period.of(vn.bankmoneyspeaker.cashflow.PeriodKind.MONTH, java.time.LocalDate.now()))

        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        private val txs: StateFlow<Pair<vn.bankmoneyspeaker.cashflow.Period, List<TxWithClass>>?> = period.flatMapLatest { p ->
            val r = table.loadRange(p, java.time.ZoneId.systemDefault())
            repo.month(r.first, r.last).map { p to it }
        }.state(null)

        private fun List<TxWithClass>.classified() =
            map { ClassifiedTx(it.tx.id, it.tx.type, it.tx.amount, it.category, it.cfSupplierId, it.tx.receivedAt) }

        val report: StateFlow<vn.bankmoneyspeaker.cashflow.ExpenseReportResult?> = txs.map { v ->
            v?.let { (p, list) -> table.build(list.classified(), p, java.time.ZoneId.systemDefault()) }
        }.state(null)

        /** Drill-down: bank transfers of one row in the selected period. */
        fun transactions(category: CashCategory) = txs.map { v ->
            v?.let { (p, list) ->
                val byId = list.associateBy { it.tx.id }
                table.transactions(list.classified(), category, p, java.time.ZoneId.systemDefault()).mapNotNull(byId::get)
            }
        }

        fun setKind(kind: vn.bankmoneyspeaker.cashflow.PeriodKind) {
            period.value = vn.bankmoneyspeaker.cashflow.Period.of(kind, java.time.LocalDate.now())
        }
        fun setCustom(a: java.time.LocalDate, b: java.time.LocalDate) {
            period.value = vn.bankmoneyspeaker.cashflow.Period.custom(a, b)
        }
        fun shift(n: Int) {
            val next = period.value.shift(n)
            if (!next.start.isAfter(java.time.LocalDate.now())) period.value = next
        }
    }

    /** Báo cáo › Nhập hàng theo nhà cung cấp: own period, default this month. */
    val supplierPeriod = MutableStateFlow(vn.bankmoneyspeaker.cashflow.Period.of(vn.bankmoneyspeaker.cashflow.PeriodKind.MONTH, java.time.LocalDate.now()))

    private val purchaseTxs = repo.purchaseTransfers.map { list ->
        list.map { vn.bankmoneyspeaker.cashflow.PurchaseTx(it.tx.id, it.tx.amount, it.tx.receivedAt, it.cfSupplierId, it.category, it.tx.description) }
    }

    val supplierRanking: StateFlow<vn.bankmoneyspeaker.cashflow.SupplierRanking?> =
        combine(purchaseTxs, repo.suppliers, supplierPeriod) { txs, sups, p ->
            vn.bankmoneyspeaker.cashflow.SupplierReport.ranking(txs, sups.associate { it.id to it.name }, p, java.time.ZoneId.systemDefault())
        }.state(null)

    fun supplierDetail(id: Long) = combine(purchaseTxs, supplierPeriod) { txs, p ->
        vn.bankmoneyspeaker.cashflow.SupplierReport.detail(txs, id, p, java.time.ZoneId.systemDefault())
    }

    fun setSupplierPeriodKind(kind: vn.bankmoneyspeaker.cashflow.PeriodKind) {
        supplierPeriod.value = vn.bankmoneyspeaker.cashflow.Period.of(kind, java.time.LocalDate.now())
    }
    fun setSupplierCustom(a: java.time.LocalDate, b: java.time.LocalDate) {
        supplierPeriod.value = vn.bankmoneyspeaker.cashflow.Period.custom(a, b)
    }
    fun shiftSupplierPeriod(n: Int) {
        val next = supplierPeriod.value.shift(n)
        if (!next.start.isAfter(java.time.LocalDate.now())) supplierPeriod.value = next
    }

    fun setPeriodKind(kind: vn.bankmoneyspeaker.cashflow.PeriodKind) {
        period.value = vn.bankmoneyspeaker.cashflow.Period.of(kind, java.time.LocalDate.now())
    }
    fun setCustomPeriod(a: java.time.LocalDate, b: java.time.LocalDate) {
        period.value = vn.bankmoneyspeaker.cashflow.Period.custom(a, b)
    }
    fun shiftPeriod(n: Int) {
        val next = period.value.shift(n)
        if (!next.start.isAfter(java.time.LocalDate.now())) period.value = next
    }

    /** Báo cáo › Tổng quan of the selected month (docs/REPORTS_DESIGN.md). */
    val overview: StateFlow<vn.bankmoneyspeaker.cashflow.OverviewReport> = monthTx.map { list ->
        vn.bankmoneyspeaker.cashflow.CashFlowReports.overview(
            list.map { ClassifiedTx(it.tx.id, it.tx.type, it.tx.amount, it.category, it.cfSupplierId, it.tx.receivedAt) })
    }.state(vn.bankmoneyspeaker.cashflow.CashFlowReports.overview(emptyList()))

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

    fun setMonth(m: YearMonth) { if (m <= YearMonth.now()) month.value = m }
    fun prevMonth() { month.value = month.value.minusMonths(1) }
    fun nextMonth() { if (month.value < YearMonth.now()) month.value = month.value.plusMonths(1) }

    /** Swipe / multi-select classification; [onDone] gets what changed (for the undo snackbar). */
    fun quick(ids: List<Long>, label: String, pick: (vn.bankmoneyspeaker.core.TransactionType) -> CashCategory?,
              onDone: (vn.bankmoneyspeaker.data.CashFlowRepository.QuickResult) -> Unit) {
        var result: vn.bankmoneyspeaker.data.CashFlowRepository.QuickResult? = null
        run(onOk = { result?.let(onDone) }) { result = repo.quickClassify(ids, label, pick) }
    }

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
