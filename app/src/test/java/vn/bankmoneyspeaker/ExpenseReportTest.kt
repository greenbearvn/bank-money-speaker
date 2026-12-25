package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.CashGroup
import vn.bankmoneyspeaker.cashflow.ClassifiedTx
import vn.bankmoneyspeaker.cashflow.ExpenseDemo
import vn.bankmoneyspeaker.cashflow.ExpenseReport
import vn.bankmoneyspeaker.cashflow.Period
import vn.bankmoneyspeaker.cashflow.PeriodKind
import vn.bankmoneyspeaker.core.TransactionType

class ExpenseReportTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private var id = 0L
    private fun at(m: Int, d: Int, h: Int = 10) = LocalDateTime.of(2026, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()
    private fun out(a: Long, c: CashCategory, t: Long) = ClassifiedTx(++id, TransactionType.DEBIT, a, c, null, t)
    private val dec = Period.of(PeriodKind.MONTH, LocalDate.of(2026, 12, 1))

    /** The sample table: 5 + 6 + 2 + 1 + 1 = 15 triệu. */
    private val sample = listOf(
        out(5_000_000, CashCategory.RENT, at(12, 1)),
        out(3_000_000, CashCategory.PAYROLL, at(12, 5)), out(3_000_000, CashCategory.PAYROLL, at(12, 5, 11)),
        out(1_400_000, CashCategory.UTILITIES, at(12, 10)), out(600_000, CashCategory.UTILITIES, at(12, 11)),
        out(400_000, CashCategory.SHIPPING, at(12, 3)), out(600_000, CashCategory.SHIPPING, at(12, 20)),
        out(1_000_000, CashCategory.OTHER_EXPENSE, at(12, 22)),
        // not expenses
        out(9_000_000, CashCategory.SUPPLIER_PAYMENT, at(12, 2)), out(500_000, CashCategory.PERSONAL_SHOPPING, at(12, 2)),
        ClassifiedTx(++id, TransactionType.CREDIT, 7_000_000, CashCategory.SALES, null, at(12, 2)),
        out(700_000, CashCategory.UNCLASSIFIED, at(12, 23)),
        // November: comparison only
        out(5_000_000, CashCategory.RENT, at(11, 1)), out(6_000_000, CashCategory.PAYROLL, at(11, 5))
    )

    @Test fun table_like_the_sample() {
        val r = ExpenseReport.build(sample, dec, zone)
        assertEquals(listOf("Thuê mặt bằng", "Lương nhân viên", "Điện, nước", "Vận chuyển", "Chi phí khác"), r.rows.map { it.label })
        assertEquals(listOf(5_000_000L, 6_000_000, 2_000_000, 1_000_000, 1_000_000), r.rows.map { it.total })
        assertEquals(listOf(1, 2, 2, 2, 1), r.rows.map { it.count })
        assertEquals(15_000_000, r.total)
        assertEquals(listOf(33, 40, 13, 7, 7), r.rows.map { it.percent })
        assertEquals(1, r.unclassifiedCount)
        assertEquals(700_000, r.unclassifiedAmount)
    }

    @Test fun compares_with_previous_period() {
        val r = ExpenseReport.build(sample, dec, zone)
        assertEquals(11_000_000, r.change.previousTotal)
        assertEquals(4_000_000, r.change.diff)
        assertEquals(36, r.change.percent)
    }

    @Test fun empty_rows_still_shown() {
        val r = ExpenseReport.build(listOf(out(1_000, CashCategory.RENT, at(12, 1))), dec, zone)
        assertEquals(5, r.rows.size)
        assertEquals(0, r.rows[1].total)
        assertEquals(100, r.rows[0].percent)
        val none = ExpenseReport.build(emptyList(), dec, zone)
        assertTrue(none.rows.all { it.total == 0L && it.percent == 0 })
    }

    @Test fun drill_down_lists_transfers_of_one_row_newest_first() {
        val ids = ExpenseReport.transactions(sample, CashCategory.SHIPPING, dec, zone)
        assertEquals(listOf(7L, 6L), ids)
        assertTrue(ExpenseReport.transactions(sample, CashCategory.RENT, dec, zone).size == 1) // November's rent is outside
    }

    @Test fun every_expense_category_has_a_row() {
        assertEquals(CashCategory.entries.filter { it.group == CashGroup.EXPENSE }.toSet(), ExpenseReport.ROWS.map { it.first }.toSet())
    }

    @Test fun demo_data_matches_the_sample() {
        val thisMonth = ExpenseDemo.rows.filter { it.monthsAgo == 0 }
        assertEquals(15_000_000, thisMonth.sumOf { it.amount })
        assertEquals(6_000_000, thisMonth.filter { it.category == CashCategory.PAYROLL }.sumOf { it.amount })
    }
}

class PersonalReportTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private var id = 0L
    private fun at(m: Int, d: Int) = LocalDateTime.of(2026, m, d, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private fun out(a: Long, c: CashCategory, t: Long) = ClassifiedTx(++id, TransactionType.DEBIT, a, c, null, t)
    private val dec = Period.of(PeriodKind.MONTH, LocalDate.of(2026, 12, 1))

    private val sample = listOf(
        out(4_000_000, CashCategory.PERSONAL_SHOPPING, at(12, 3)), out(3_000_000, CashCategory.PERSONAL_FOOD, at(12, 4)),
        out(2_000_000, CashCategory.FAMILY_TRANSFER, at(12, 5)), out(1_000_000, CashCategory.PERSONAL_OTHER, at(12, 6)),
        out(5_000_000, CashCategory.RENT, at(12, 1)), out(8_000_000, CashCategory.SUPPLIER_PAYMENT, at(12, 2))
    )

    @Test fun table_like_the_sample() {
        val r = vn.bankmoneyspeaker.cashflow.PersonalReport.build(sample, dec, zone)
        assertEquals(listOf("Mua sắm", "Ăn uống", "Gia đình", "Khác"), r.rows.map { it.label })
        assertEquals(listOf(4_000_000L, 3_000_000, 2_000_000, 1_000_000), r.rows.map { it.total })
        assertEquals(10_000_000, r.total)
    }

    @Test fun personal_spending_is_never_a_business_expense() {
        assertEquals(5_000_000, ExpenseReport.build(sample, dec, zone).total)
        assertTrue(ExpenseReport.ROWS.none { it.first.group == CashGroup.PERSONAL })
        assertTrue(vn.bankmoneyspeaker.cashflow.PersonalReport.ROWS.none { it.first.group == CashGroup.EXPENSE })
    }

    @Test fun every_personal_category_has_a_row() {
        assertEquals(CashCategory.entries.filter { it.group == CashGroup.PERSONAL }.toSet(),
            vn.bankmoneyspeaker.cashflow.PersonalReport.ROWS.map { it.first }.toSet())
    }

    @Test fun demo_data_matches_the_sample() {
        val r = vn.bankmoneyspeaker.cashflow.PersonalDemo.rows.filter { it.monthsAgo == 0 }
        assertEquals(10_000_000, r.sumOf { it.amount })
        assertEquals(4_000_000, r.filter { it.category == CashCategory.PERSONAL_SHOPPING }.sumOf { it.amount })
        assertEquals(3_000_000, r.filter { it.category == CashCategory.PERSONAL_FOOD }.sumOf { it.amount })
    }
}
