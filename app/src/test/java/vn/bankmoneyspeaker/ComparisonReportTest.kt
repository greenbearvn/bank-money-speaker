package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.ClassifiedTx
import vn.bankmoneyspeaker.cashflow.CompareBase
import vn.bankmoneyspeaker.cashflow.CompareMetric
import vn.bankmoneyspeaker.cashflow.ComparisonReport
import vn.bankmoneyspeaker.cashflow.Period
import vn.bankmoneyspeaker.cashflow.PeriodKind
import vn.bankmoneyspeaker.core.TransactionType

class ComparisonReportTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private var id = 0L
    private fun at(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private fun inn(a: Long, t: Long) = ClassifiedTx(++id, TransactionType.CREDIT, a, CashCategory.SALES, null, t)
    private fun out(a: Long, c: CashCategory, t: Long) = ClassifiedTx(++id, TransactionType.DEBIT, a, c, null, t)
    private val dec = Period.of(PeriodKind.MONTH, LocalDate.of(2026, 12, 1))

    /** Sample chart (triệu): Nov 120 / 60 / 12 / 48, Dec 150 / 75 / 15 / 60 → +25%. */
    private val sample = listOf(
        inn(120_000_000, at(2026, 11, 3)), out(60_000_000, CashCategory.SUPPLIER_PAYMENT, at(2026, 11, 4)),
        out(12_000_000, CashCategory.RENT, at(2026, 11, 5)), out(8_000_000, CashCategory.PERSONAL_FOOD, at(2026, 11, 6)),
        inn(150_000_000, at(2026, 12, 3)), out(75_000_000, CashCategory.SUPPLIER_PAYMENT, at(2026, 12, 4)),
        out(15_000_000, CashCategory.PAYROLL, at(2026, 12, 5)), out(10_000_000, CashCategory.PERSONAL_SHOPPING, at(2026, 12, 6)),
        inn(90_000_000, at(2025, 12, 3)), out(50_000_000, CashCategory.SUPPLIER_PAYMENT, at(2025, 12, 4))
    )

    @Test fun month_against_previous_month_like_the_sample() {
        val r = ComparisonReport.build(sample, dec, CompareBase.PREVIOUS, zone)
        assertEquals("Tháng 11/2026 và Tháng 12/2026", r.title)
        assertEquals(listOf(120L, 60, 12, 8, 48), r.metrics.map { it.before / 1_000_000 })
        assertEquals(listOf(150L, 75, 15, 10, 60), r.metrics.map { it.now / 1_000_000 })
        assertEquals(25, r.growth.percent)
        assertEquals("+25%", r.growth.changeText)
        assertEquals(true, r.growth.good)
        // Costs going up is bad for the shop.
        assertEquals(false, r.metric(CompareMetric.EXPENSE).good)
    }

    @Test fun expense_ratio_in_points() {
        val r = ComparisonReport.build(sample, dec, CompareBase.PREVIOUS, zone)
        assertEquals(10.0, r.expenseRatio.before!!, 0.001)
        assertEquals(10.0, r.expenseRatio.now!!, 0.001)
        assertEquals("10,0%", ComparisonReport.pct(r.expenseRatio.now))
        assertEquals("+2,5 điểm %", ComparisonReport.points(2.5))
        assertEquals("−1,0 điểm %", ComparisonReport.points(-1.0))
        assertEquals("—", ComparisonReport.pct(null))
    }

    @Test fun same_period_last_year() {
        val r = ComparisonReport.build(sample, dec, CompareBase.LAST_YEAR, zone)
        assertEquals("Tháng 12/2025", r.previous.label)
        assertEquals(90_000_000, r.metric(CompareMetric.REVENUE).before)
        assertEquals(40_000_000, r.growth.before)
        assertEquals(50, r.growth.percent)
        val week = ComparisonReport.previousOf(Period.of(PeriodKind.WEEK, LocalDate.of(2026, 12, 24)), CompareBase.LAST_YEAR)
        assertEquals(PeriodKind.WEEK, week.kind)
        assertEquals(java.time.DayOfWeek.MONDAY, week.start.dayOfWeek)
    }

    @Test fun no_percent_when_base_is_zero_or_negative() {
        val r = ComparisonReport.build(listOf(inn(5_000_000, at(2026, 12, 3))), dec, CompareBase.PREVIOUS, zone)
        assertNull(r.growth.percent)
        assertEquals("+5.000.000 đ", r.growth.changeText)
        assertNull(r.expenseRatio.before)
        val neg = ComparisonReport.build(listOf(out(2_000_000, CashCategory.RENT, at(2026, 11, 3)), inn(1_000_000, at(2026, 12, 3))),
            dec, CompareBase.PREVIOUS, zone)
        assertEquals(-2_000_000, neg.growth.before)
        assertNull(neg.growth.percent)
        assertEquals("Không đổi", ComparisonReport.build(emptyList(), dec, CompareBase.PREVIOUS, zone).growth.changeText)
    }

    @Test fun compact_texts_for_the_table() {
        val r = ComparisonReport.build(listOf(out(61_500_000, CashCategory.SUPPLIER_PAYMENT, at(2026, 12, 3))), dec, CompareBase.PREVIOUS, zone)
        assertEquals("−61,5 tr", r.growth.compactChangeText)
        assertEquals("0,01", ComparisonReport.millions(10_000))
        assertEquals(">999%", ComparisonReport.pct(182_100.0))
        assertNull(vn.bankmoneyspeaker.cashflow.Ratio(5.0, 182_100.0).points)
    }
}
