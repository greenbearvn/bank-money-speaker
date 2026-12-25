package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.cashflow.BusinessCashFlow
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.CashFlowLine
import vn.bankmoneyspeaker.cashflow.ClassifiedTx
import vn.bankmoneyspeaker.cashflow.Period
import vn.bankmoneyspeaker.cashflow.PeriodKind
import vn.bankmoneyspeaker.core.TransactionType

class BusinessCashFlowTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private var id = 0L
    private fun at(m: Int, d: Int) = LocalDateTime.of(2026, m, d, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private fun inn(a: Long, c: CashCategory, t: Long) = ClassifiedTx(++id, TransactionType.CREDIT, a, c, null, t)
    private fun out(a: Long, c: CashCategory, t: Long) = ClassifiedTx(++id, TransactionType.DEBIT, a, c, null, t)
    private val dec = Period.of(PeriodKind.MONTH, LocalDate.of(2026, 12, 1))

    /** The sample: 150 − 75 − 15 = 60; − 10 personal − 5 unclassified = 45. */
    private val sample = listOf(
        inn(150_000_000, CashCategory.SALES, at(12, 3)),
        out(60_000_000, CashCategory.SUPPLIER_PAYMENT, at(12, 4)), out(15_000_000, CashCategory.DEBT_PAYMENT, at(12, 5)),
        out(5_000_000, CashCategory.RENT, at(12, 1)), out(10_000_000, CashCategory.PAYROLL, at(12, 6)),
        out(10_000_000, CashCategory.PERSONAL_FOOD, at(12, 7)),
        out(5_000_000, CashCategory.UNCLASSIFIED, at(12, 8)),
        inn(40_000_000, CashCategory.SALES, at(11, 3)), out(30_000_000, CashCategory.SUPPLIER_PAYMENT, at(11, 4))
    )

    @Test fun lines_like_the_sample() {
        val r = BusinessCashFlow.build(sample, dec, zone)
        assertEquals(listOf(150_000_000L, -75_000_000, -15_000_000), r.business.map { it.net })
        assertEquals(60_000_000, r.businessNet)
        assertEquals(-10_000_000L, r.value(CashFlowLine.PERSONAL)?.net)
        assertEquals(-5_000_000L, r.value(CashFlowLine.UNCLASSIFIED)?.net)
        assertEquals(45_000_000, r.totalNet)
        assertEquals(listOf(CashFlowLine.PERSONAL, CashFlowLine.UNCLASSIFIED), r.outside.map { it.line })
    }

    @Test fun loans_internal_and_other_income_stay_out_of_business_flow() {
        val extra = sample + listOf(
            inn(100_000_000, CashCategory.LOAN_RECEIVED, at(12, 9)), out(20_000_000, CashCategory.LOAN_REPAYMENT, at(12, 20)),
            out(30_000_000, CashCategory.INTERNAL_TRANSFER, at(12, 10)), inn(30_000_000, CashCategory.INTERNAL_TRANSFER, at(12, 10)),
            inn(2_000_000, CashCategory.OTHER_INCOME, at(12, 11))
        )
        val r = BusinessCashFlow.build(extra, dec, zone)
        assertEquals(60_000_000, r.businessNet)
        assertEquals(80_000_000L, r.value(CashFlowLine.LOAN)?.net)
        assertEquals(0L, r.value(CashFlowLine.INTERNAL)?.net)
        assertEquals(2_000_000L, r.value(CashFlowLine.OTHER_INCOME)?.net)
        assertEquals(45_000_000 + 80_000_000 + 2_000_000L, r.totalNet)
    }

    @Test fun every_line_adds_up_to_total_net() {
        val extra = sample + listOf(inn(1_000_000, CashCategory.UNCLASSIFIED, at(12, 12)), out(3_000, CashCategory.LOAN_REPAYMENT, at(12, 13)))
        val r = BusinessCashFlow.build(extra, dec, zone)
        assertEquals(r.totalNet, r.businessNet + r.outside.sumOf { it.net })
        assertEquals(-4_000_000L, r.value(CashFlowLine.UNCLASSIFIED)?.net)
    }

    @Test fun every_category_has_one_line() {
        CashCategory.entries.forEach { CashFlowLine.of(it) }
        assertEquals(CashFlowLine.SALES, CashFlowLine.of(CashCategory.SALES))
        assertEquals(CashFlowLine.LOAN, CashFlowLine.of(CashCategory.LOAN_REPAYMENT))
        assertEquals(CashFlowLine.PERSONAL, CashFlowLine.of(CashCategory.FAMILY_TRANSFER))
        assertTrue(CashFlowLine.BUSINESS.none { it in CashFlowLine.OUTSIDE })
    }

    @Test fun comparison_with_previous_month() {
        val r = BusinessCashFlow.build(sample, dec, zone)
        assertEquals(10_000_000, r.previousBusinessNet)
        assertEquals("Tốt hơn kỳ trước 50.000.000 đ (kỳ trước +10.000.000 đ)", BusinessCashFlow.changeText(r))
        val jan = BusinessCashFlow.build(sample, Period.of(PeriodKind.MONTH, LocalDate.of(2027, 1, 1)), zone)
        assertEquals(0, jan.businessNet)
        assertEquals("Kém hơn kỳ trước 60.000.000 đ (kỳ trước +60.000.000 đ)", BusinessCashFlow.changeText(jan))
        assertNull(jan.value(CashFlowLine.LOAN))
    }
}
