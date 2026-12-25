package vn.bankmoneyspeaker.cashflow

import java.time.ZoneId
import vn.bankmoneyspeaker.core.TransactionType

/**
 * Báo cáo › Dòng tiền kinh doanh (docs/REPORTS_DESIGN.md §9):
 *   CF = T(thu KD) − T(nhập hàng) − T(chi phí KD)
 * Not included: personal spending, internal transfers, unclassified, loans (borrowed / repaid principal), other income.
 * Cash flow, not profit: goods bought but not sold yet are stock.
 */
enum class CashFlowLine(val label: String) {
    SALES("Thu từ bán hàng"),
    PURCHASE("Thanh toán nhập hàng"),
    EXPENSE("Chi phí kinh doanh"),
    PERSONAL("Chi tiêu cá nhân"),
    UNCLASSIFIED("Chưa phân loại"),
    OTHER_INCOME("Thu khác"),
    LOAN("Tiền vay (nhận − trả gốc)"),
    INTERNAL("Chuyển giữa tài khoản");

    companion object {
        fun of(c: CashCategory): CashFlowLine = when {
            c == CashCategory.UNCLASSIFIED -> UNCLASSIFIED
            c == CashCategory.INTERNAL_TRANSFER -> INTERNAL
            c == CashCategory.LOAN_RECEIVED || c == CashCategory.LOAN_REPAYMENT -> LOAN
            c == CashCategory.OTHER_INCOME -> OTHER_INCOME
            c.group == CashGroup.REVENUE -> SALES
            c.group == CashGroup.PURCHASE -> PURCHASE
            c.group == CashGroup.EXPENSE -> EXPENSE
            c.group == CashGroup.PERSONAL -> PERSONAL
            else -> OTHER_INCOME
        }

        val BUSINESS = listOf(SALES, PURCHASE, EXPENSE)
        /** Shown under the business line; [OTHER_INCOME], [LOAN], [INTERNAL] only when not zero. */
        val OUTSIDE = listOf(PERSONAL, UNCLASSIFIED, OTHER_INCOME, LOAN, INTERNAL)
        val ALWAYS_SHOWN = setOf(SALES, PURCHASE, EXPENSE, PERSONAL, UNCLASSIFIED)
    }
}

/** Signed amount of one line: money in − money out. */
data class LineValue(val line: CashFlowLine, val net: Long, val moneyIn: Long, val moneyOut: Long, val count: Int)

data class BusinessCashFlowResult(
    val period: Period,
    val business: List<LineValue>,
    /** Lines outside the business cash flow (zero optional lines left out). */
    val outside: List<LineValue>,
    /** Dòng tiền kinh doanh ròng. */
    val businessNet: Long,
    /** Dòng tiền ròng toàn bộ = all money in − all money out. */
    val totalNet: Long,
    val previousBusinessNet: Long,
    val change: PeriodChange
) {
    fun value(line: CashFlowLine): LineValue? = (business + outside).firstOrNull { it.line == line }
}

object BusinessCashFlow {

    private fun inPeriod(items: List<ClassifiedTx>, p: Period, zone: ZoneId): List<ClassifiedTx> {
        val r = p.millis(zone)
        return items.filter { it.at in r && (it.type == TransactionType.CREDIT || it.type == TransactionType.DEBIT) }
    }

    private fun lines(xs: List<ClassifiedTx>): Map<CashFlowLine, LineValue> =
        CashFlowLine.entries.associateWith { line ->
            val mine = xs.filter { CashFlowLine.of(it.category) == line }
            val inn = mine.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount }
            val out = mine.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount }
            LineValue(line, inn - out, inn, out, mine.size)
        }

    private fun businessNet(l: Map<CashFlowLine, LineValue>) = CashFlowLine.BUSINESS.sumOf { l.getValue(it).net }

    /** [items] may cover the previous period too (comparison). */
    fun build(items: List<ClassifiedTx>, period: Period, zone: ZoneId): BusinessCashFlowResult {
        val cur = inPeriod(items, period, zone)
        val l = lines(cur)
        val net = businessNet(l)
        val prevPeriod = period.shift(-1)
        val prevNet = businessNet(lines(inPeriod(items, prevPeriod, zone)))
        return BusinessCashFlowResult(
            period = period,
            business = CashFlowLine.BUSINESS.map(l::getValue),
            outside = CashFlowLine.OUTSIDE.map(l::getValue).filter { it.line in CashFlowLine.ALWAYS_SHOWN || it.count > 0 },
            businessNet = net,
            totalNet = cur.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount } -
                cur.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount },
            previousBusinessNet = prevNet,
            change = PeriodChange(prevPeriod, prevNet, net - prevNet)
        )
    }

    /** Range to load: previous period start .. this period end. */
    fun loadRange(period: Period, zone: ZoneId): LongRange = period.shift(-1).millis(zone).first..period.millis(zone).last

    /** "Tăng 10.000.000 đ so với kỳ trước (+50.000.000 đ)"; works for negative cash flows too (no % then). */
    fun changeText(r: BusinessCashFlowResult): String {
        val d = r.businessNet - r.previousBusinessNet
        val prev = CashFlowReports.signed(r.previousBusinessNet)
        return when {
            d == 0L -> "Bằng kỳ trước ($prev)"
            d > 0 -> "Tốt hơn kỳ trước ${vnd(d)} (kỳ trước $prev)"
            else -> "Kém hơn kỳ trước ${vnd(-d)} (kỳ trước $prev)"
        }
    }
}
