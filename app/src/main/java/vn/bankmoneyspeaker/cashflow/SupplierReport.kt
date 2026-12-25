package vn.bankmoneyspeaker.cashflow

import java.time.ZoneId

/** Báo cáo › Nhập hàng theo nhà cung cấp (docs/REPORTS_DESIGN.md §5). */

/** A money-out transfer classified in the Nhập hàng group. */
data class PurchaseTx(val id: Long, val amount: Long, val at: Long, val supplierId: Long?, val category: CashCategory, val description: String? = null)

data class SupplierRank(
    /** null = "Nhà cung cấp khác" (grouped) or "Chưa gán nhà cung cấp" (see [unassigned]). */
    val supplierId: Long?,
    val name: String,
    val total: Long,
    val count: Int,
    /** 0..1 against the biggest row, for the bar. */
    val bar: Float,
    val unassigned: Boolean = false,
    /** For the grouped row: how many suppliers it holds. */
    val grouped: Int = 0
)

data class SupplierRanking(
    val period: Period,
    /** Top suppliers then, if any, "Nhà cung cấp khác". */
    val top: List<SupplierRank>,
    /** Every supplier with a purchase in the period, biggest first (for "Xem tất cả"). */
    val all: List<SupplierRank>,
    val unassigned: SupplierRank?,
    val total: Long
)

data class PeriodChange(val previous: Period, val previousTotal: Long, val diff: Long) {
    /** Rounded percent; null when the previous period had nothing to compare with. */
    val percent: Int? get() = if (previousTotal <= 0) null else Math.round(diff * 100.0 / previousTotal).toInt()

    val text: String get() = when {
        previousTotal <= 0 && diff == 0L -> "Cả hai kỳ đều chưa nhập"
        previousTotal <= 0 -> "Kỳ trước chưa nhập"
        diff == 0L -> "Bằng kỳ trước (${vnd(previousTotal)})"
        diff > 0 -> "Tăng ${vnd(diff)} (+$percent%) so với kỳ trước (${vnd(previousTotal)})"
        else -> "Giảm ${vnd(-diff)} (${percent}%) so với kỳ trước (${vnd(previousTotal)})"
    }
}

data class SupplierDetail(
    val supplierId: Long,
    val period: Period,
    val total: Long,
    val count: Int,
    val average: Long,
    /** Latest payment over the whole history, not only this period. */
    val last: PurchaseTx?,
    /** Transactions in the period, newest first. */
    val txs: List<PurchaseTx>,
    val change: PeriodChange
)

object SupplierReport {
    const val TOP = 5
    const val OTHERS_LABEL = "Nhà cung cấp khác"
    const val UNASSIGNED_LABEL = "Chưa gán nhà cung cấp"

    private fun inPeriod(all: List<PurchaseTx>, p: Period, zone: ZoneId): List<PurchaseTx> {
        val r = p.millis(zone)
        return all.filter { it.at in r }
    }

    fun ranking(all: List<PurchaseTx>, names: Map<Long, String>, period: Period, zone: ZoneId, top: Int = TOP): SupplierRanking {
        val xs = inPeriod(all, period, zone)
        val assigned = xs.filter { it.supplierId != null }.groupBy { it.supplierId!! }
            .map { (id, list) -> Triple(id, names[id] ?: "Nhà cung cấp #$id", list) }
            .sortedWith(compareByDescending<Triple<Long, String, List<PurchaseTx>>> { t -> t.third.sumOf { it.amount } }.thenBy { it.second })
        val unassignedTxs = xs.filter { it.supplierId == null }
        val shown = assigned.take(top)
        val rest = assigned.drop(top)
        val othersTotal = rest.sumOf { t -> t.third.sumOf { it.amount } }
        val unassignedTotal = unassignedTxs.sumOf { it.amount }
        val max = (shown.map { t -> t.third.sumOf { it.amount } } + othersTotal + unassignedTotal).maxOrNull()?.takeIf { it > 0 } ?: 1L
        fun row(t: Triple<Long, String, List<PurchaseTx>>): SupplierRank {
            val sum = t.third.sumOf { it.amount }
            return SupplierRank(t.first, t.second, sum, t.third.size, sum.toFloat() / max)
        }
        val topRows = shown.map(::row) + listOfNotNull(
            if (rest.isEmpty()) null
            else SupplierRank(null, "$OTHERS_LABEL (${rest.size})", othersTotal, rest.sumOf { it.third.size }, othersTotal.toFloat() / max, grouped = rest.size)
        )
        return SupplierRanking(
            period = period,
            top = topRows,
            all = assigned.map(::row),
            unassigned = if (unassignedTxs.isEmpty()) null
                else SupplierRank(null, UNASSIGNED_LABEL, unassignedTotal, unassignedTxs.size, unassignedTotal.toFloat() / max, unassigned = true),
            total = xs.sumOf { it.amount }
        )
    }

    fun detail(all: List<PurchaseTx>, supplierId: Long, period: Period, zone: ZoneId): SupplierDetail {
        val mine = all.filter { it.supplierId == supplierId }
        val xs = inPeriod(mine, period, zone).sortedByDescending { it.at }
        val total = xs.sumOf { it.amount }
        val prev = period.shift(-1)
        val prevTotal = inPeriod(mine, prev, zone).sumOf { it.amount }
        return SupplierDetail(
            supplierId = supplierId,
            period = period,
            total = total,
            count = xs.size,
            average = if (xs.isEmpty()) 0 else Math.round(total.toDouble() / xs.size),
            last = mine.maxByOrNull { it.at },
            txs = xs,
            change = PeriodChange(prev, prevTotal, total - prevTotal)
        )
    }

    /** Categories of the Nhập hàng group, as stored in the database (must match the DAO query). */
    val PURCHASE_CATEGORY_NAMES: List<String> = CashCategory.entries.filter { it.group == CashGroup.PURCHASE }.map { it.name }
}
