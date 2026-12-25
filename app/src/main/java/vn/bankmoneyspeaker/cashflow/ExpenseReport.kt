package vn.bankmoneyspeaker.cashflow

import java.time.ZoneId
import vn.bankmoneyspeaker.core.TransactionType

/**
 * Table reports by category of one group (docs/REPORTS_DESIGN.md §6, §7):
 * Chi phí kinh doanh ([ExpenseReport]) and Chi tiêu cá nhân ([PersonalReport]).
 */
data class ExpenseRow(val category: CashCategory, val label: String, val total: Long, val count: Int, val share: Float) {
    val percent: Int get() = Math.round(share * 100)
}

data class ExpenseReportResult(
    val period: Period,
    val rows: List<ExpenseRow>,
    val total: Long,
    val change: PeriodChange,
    /** Money out in the period still "Chưa phân loại": maybe some of it belongs here. */
    val unclassifiedCount: Int,
    val unclassifiedAmount: Long
)

open class CategoryTableReport(
    val group: CashGroup,
    /** Fixed order of the table, with the labels of the report. */
    val ROWS: List<Pair<CashCategory, String>>
) {
    fun label(c: CashCategory): String = ROWS.firstOrNull { it.first == c }?.second ?: c.label

    private fun inPeriod(items: List<ClassifiedTx>, p: Period, zone: ZoneId): List<ClassifiedTx> {
        val r = p.millis(zone)
        return items.filter { it.at in r && it.type == TransactionType.DEBIT }
    }

    /** [items] may cover more than [period] (e.g. also the previous period, for the comparison). */
    fun build(items: List<ClassifiedTx>, period: Period, zone: ZoneId): ExpenseReportResult {
        val cur = inPeriod(items, period, zone)
        val mine = cur.filter { it.category.group == group }
        val total = mine.sumOf { it.amount }
        val rows = ROWS.map { (c, label) ->
            val xs = mine.filter { it.category == c }
            val sum = xs.sumOf { it.amount }
            ExpenseRow(c, label, sum, xs.size, if (total > 0) sum.toFloat() / total else 0f)
        }
        val prev = period.shift(-1)
        val prevTotal = inPeriod(items, prev, zone).filter { it.category.group == group }.sumOf { it.amount }
        val unclassified = cur.filter { it.category == CashCategory.UNCLASSIFIED }
        return ExpenseReportResult(period, rows, total, PeriodChange(prev, prevTotal, total - prevTotal),
            unclassified.size, unclassified.sumOf { it.amount })
    }

    /** Drill-down: ids of the transfers of [category] in [period], newest first. */
    fun transactions(items: List<ClassifiedTx>, category: CashCategory, period: Period, zone: ZoneId): List<Long> =
        inPeriod(items, period, zone).filter { it.category == category }.sortedByDescending { it.at }.map { it.id }

    /** Range to load: previous period start .. this period end. */
    fun loadRange(period: Period, zone: ZoneId): LongRange = period.shift(-1).millis(zone).first..period.millis(zone).last
}

object ExpenseReport : CategoryTableReport(
    CashGroup.EXPENSE,
    listOf(
        CashCategory.RENT to "Thuê mặt bằng",
        CashCategory.PAYROLL to "Lương nhân viên",
        CashCategory.UTILITIES to "Điện, nước",
        CashCategory.SHIPPING to "Vận chuyển",
        CashCategory.OTHER_EXPENSE to "Chi phí khác"
    )
)

/** Kept apart from the shop's running costs: never counted in Chi phí kinh doanh. */
object PersonalReport : CategoryTableReport(
    CashGroup.PERSONAL,
    listOf(
        CashCategory.PERSONAL_SHOPPING to "Mua sắm",
        CashCategory.PERSONAL_FOOD to "Ăn uống",
        CashCategory.FAMILY_TRANSFER to "Gia đình",
        CashCategory.PERSONAL_OTHER to "Khác"
    )
)
