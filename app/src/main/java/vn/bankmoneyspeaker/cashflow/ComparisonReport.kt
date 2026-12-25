package vn.bankmoneyspeaker.cashflow

import java.time.ZoneId

/** Báo cáo › So sánh kỳ (docs/REPORTS_DESIGN.md §10). */
enum class CompareBase(val label: String) { PREVIOUS("Kỳ trước"), LAST_YEAR("Cùng kỳ năm trước") }

enum class CompareMetric(val label: String, val short: String, val higherIsBetter: Boolean) {
    REVENUE("Doanh thu", "Doanh thu", true),
    PURCHASE("Tiền nhập hàng", "Nhập hàng", false),
    EXPENSE("Chi phí kinh doanh", "Chi phí", false),
    PERSONAL("Chi tiêu cá nhân", "Cá nhân", false),
    BUSINESS_NET("Dòng tiền kinh doanh", "Dòng tiền KD", true)
}

data class MetricChange(val metric: CompareMetric, val before: Long, val now: Long) {
    val diff: Long get() = now - before

    /** Rounded %, only when the base is positive (a % of a negative or zero base means nothing). */
    val percent: Int? get() = if (before > 0) Math.round(diff * 100.0 / before).toInt() else null

    /** true = good for the shop, false = bad, null = no change. */
    val good: Boolean? get() = if (diff == 0L) null else (diff > 0) == metric.higherIsBetter

    /** Short form for the table column: "+25%" or "−61,5 tr". */
    val compactChangeText: String get() = when {
        diff == 0L -> "0"
        percent != null -> (if (diff > 0) "+" else "") + "$percent%"
        else -> (if (diff > 0) "+" else "−") + ComparisonReport.millions(kotlin.math.abs(diff)) + " tr"
    }

    val changeText: String get() = when {
        diff == 0L -> "Không đổi"
        percent != null -> (if (diff > 0) "+" else "") + "$percent%"
        else -> CashFlowReports.signed(diff)
    }
}

/** Chi phí kinh doanh / doanh thu, in % (null when no revenue). */
data class Ratio(val before: Double?, val now: Double?) {
    /** Change in percentage points (none when either side is off the scale). */
    val points: Double? get() = if (before != null && now != null && before <= ComparisonReport.RATIO_CAP && now <= ComparisonReport.RATIO_CAP)
        now - before else null
}

data class ComparisonResult(
    val current: Period,
    val previous: Period,
    val base: CompareBase,
    val metrics: List<MetricChange>,
    val expenseRatio: Ratio
) {
    fun metric(m: CompareMetric): MetricChange = metrics.first { it.metric == m }
    val growth: MetricChange get() = metric(CompareMetric.BUSINESS_NET)

    /** "Tháng 11/2026 và Tháng 12/2026". */
    val title: String get() = "${previous.label} và ${current.label}"
}

object ComparisonReport {

    /** The period compared with [current]. */
    fun previousOf(current: Period, base: CompareBase): Period = when (base) {
        CompareBase.PREVIOUS -> current.shift(-1)
        CompareBase.LAST_YEAR -> when (current.kind) {
            PeriodKind.CUSTOM -> Period(PeriodKind.CUSTOM, current.start.minusYears(1), current.end.minusYears(1))
            // Week: same ISO week one year earlier; others: same calendar period.
            else -> Period.of(current.kind, current.start.minusYears(1))
        }
    }

    fun loadRange(current: Period, base: CompareBase, zone: ZoneId): LongRange =
        previousOf(current, base).millis(zone).first..current.millis(zone).last

    private fun values(r: BusinessCashFlowResult): Map<CompareMetric, Long> = mapOf(
        CompareMetric.REVENUE to (r.value(CashFlowLine.SALES)?.net ?: 0),
        CompareMetric.PURCHASE to -(r.value(CashFlowLine.PURCHASE)?.net ?: 0),
        CompareMetric.EXPENSE to -(r.value(CashFlowLine.EXPENSE)?.net ?: 0),
        CompareMetric.PERSONAL to -(r.value(CashFlowLine.PERSONAL)?.net ?: 0),
        CompareMetric.BUSINESS_NET to r.businessNet
    )

    private fun ratio(v: Map<CompareMetric, Long>): Double? {
        val rev = v.getValue(CompareMetric.REVENUE)
        return if (rev > 0) v.getValue(CompareMetric.EXPENSE) * 100.0 / rev else null
    }

    fun build(items: List<ClassifiedTx>, current: Period, base: CompareBase, zone: ZoneId): ComparisonResult {
        val previous = previousOf(current, base)
        val now = values(BusinessCashFlow.build(items, current, zone))
        val before = values(BusinessCashFlow.build(items, previous, zone))
        return ComparisonResult(
            current, previous, base,
            CompareMetric.entries.map { MetricChange(it, before.getValue(it), now.getValue(it)) },
            Ratio(ratio(before), ratio(now))
        )
    }

    /** Above this the ratio means "almost no revenue", not a useful number. */
    const val RATIO_CAP = 999.0

    /** "12,5%" / ">999%" / "—". */
    fun pct(v: Double?): String = when {
        v == null -> "—"
        v > RATIO_CAP -> ">999%"
        else -> "%.1f".format(java.util.Locale.US, v).replace('.', ',') + "%"
    }

    /** 61_500_000 -> "61,5"; 1_250_000 -> "1,25"; 10_000 -> "0,01". */
    fun millions(v: Long): String {
        val m = v / 1_000_000.0
        return (if (m == Math.floor(m)) "%d".format(m.toLong()) else "%.2f".format(java.util.Locale.US, m).trimEnd('0').trimEnd('.'))
            .replace('.', ',')
    }

    /** "+2,0 điểm %" / "−1,5 điểm %". */
    fun points(v: Double?): String = v?.let {
        (if (it > 0) "+" else if (it < 0) "−" else "") + "%.1f".format(java.util.Locale.US, kotlin.math.abs(it)).replace('.', ',') + " điểm %"
    } ?: "—"
}
