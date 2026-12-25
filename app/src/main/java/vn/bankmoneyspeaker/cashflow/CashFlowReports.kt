package vn.bankmoneyspeaker.cashflow

import java.time.YearMonth
import vn.bankmoneyspeaker.core.TransactionType

/** Groups of money going out on the overview report, in a fixed order so colours stay the same month to month. */
enum class OutSlice(val label: String) {
    PURCHASE("Nhập hàng"),
    EXPENSE("Chi phí kinh doanh"),
    PERSONAL("Chi tiêu cá nhân"),
    INTERNAL("Chuyển giữa tài khoản"),
    LOAN("Trả gốc vay"),
    UNCLASSIFIED("Chưa phân loại");

    companion object {
        fun of(c: CashCategory): OutSlice = when {
            c == CashCategory.UNCLASSIFIED -> UNCLASSIFIED
            c == CashCategory.INTERNAL_TRANSFER -> INTERNAL
            c == CashCategory.LOAN_REPAYMENT -> LOAN
            c.group == CashGroup.PURCHASE -> PURCHASE
            c.group == CashGroup.PERSONAL -> PERSONAL
            else -> EXPENSE // EXPENSE group (and any future out category)
        }
    }
}

data class SliceValue(val slice: OutSlice, val amount: Long, val fraction: Float) {
    /** Rounded percent for display. */
    val percent: Int get() = Math.round(fraction * 100)
}

data class OverviewReport(
    val totalIn: Long,
    val totalOut: Long,
    val slices: List<SliceValue>,
    val unclassifiedCount: Int,
    val unclassifiedAmount: Long
) {
    val net: Long get() = totalIn - totalOut
}

object CashFlowReports {

    /** Overview of one month (docs/REPORTS_DESIGN.md). [items] already follow the counting rule (no duplicates...). */
    fun overview(items: List<ClassifiedTx>): OverviewReport {
        val outs = items.filter { it.type == TransactionType.DEBIT }
        val totalOut = outs.sumOf { it.amount }
        val by = outs.groupBy { OutSlice.of(it.category) }.mapValues { (_, v) -> v.sumOf { it.amount } }
        val slices = OutSlice.entries.mapNotNull { s ->
            val a = by[s] ?: 0
            if (a <= 0) null else SliceValue(s, a, if (totalOut > 0) a.toFloat() / totalOut else 0f)
        }
        val unclassified = items.filter { it.category == CashCategory.UNCLASSIFIED }
        return OverviewReport(
            totalIn = items.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount },
            totalOut = totalOut,
            slices = slices,
            unclassifiedCount = unclassified.size,
            unclassifiedAmount = unclassified.sumOf { it.amount }
        )
    }

    /**
     * Start angle and sweep (degrees, clockwise from 12 o'clock) of each donut slice. A small [gapDeg] separates slices;
     * a single slice is a full ring.
     */
    fun arcs(fractions: List<Float>, gapDeg: Float = 2f): List<Pair<Float, Float>> {
        val gap = if (fractions.size > 1) gapDeg else 0f
        var start = -90f
        return fractions.map { f ->
            val sweep = (f * 360f - gap).coerceAtLeast(0.5f)
            (start + gap / 2 to sweep).also { start += f * 360f }
        }
    }

    /** Months offered by the month picker: current month first, going back [count] months. */
    fun pickerMonths(now: YearMonth, count: Int = 12): List<YearMonth> = (0 until count).map { now.minusMonths(it.toLong()) }

    /** "+45.000.000 đ" / "−5.000.000 đ" / "0 đ". */
    fun signed(amount: Long): String = when {
        amount > 0 -> "+" + vnd(amount)
        amount < 0 -> "−" + vnd(-amount)
        else -> vnd(0)
    }
}
