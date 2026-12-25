package vn.bankmoneyspeaker

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.CashFlowReports
import vn.bankmoneyspeaker.cashflow.ClassifiedTx
import vn.bankmoneyspeaker.cashflow.OutSlice
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.pos.Permission
import vn.bankmoneyspeaker.pos.Rbac
import vn.bankmoneyspeaker.pos.Role

class CashFlowReportTest {
    private var id = 0L
    private fun out(amount: Long, c: CashCategory) = ClassifiedTx(++id, TransactionType.DEBIT, amount, c, null, 0)
    private fun inn(amount: Long, c: CashCategory = CashCategory.SALES) = ClassifiedTx(++id, TransactionType.CREDIT, amount, c, null, 0)

    /** The figures of the sample screen: 150M in, 105M out (75 + 15 + 10 + 5). */
    private val sample = listOf(
        inn(150_000_000),
        out(60_000_000, CashCategory.SUPPLIER_PAYMENT), out(15_000_000, CashCategory.DEBT_PAYMENT),
        out(10_000_000, CashCategory.RENT), out(5_000_000, CashCategory.SHIPPING),
        out(10_000_000, CashCategory.PERSONAL_SHOPPING),
        out(3_000_000, CashCategory.UNCLASSIFIED), out(2_000_000, CashCategory.UNCLASSIFIED)
    )

    @Test fun totals_and_net_like_the_sample() {
        val r = CashFlowReports.overview(sample)
        assertEquals(150_000_000, r.totalIn)
        assertEquals(105_000_000, r.totalOut)
        assertEquals(45_000_000, r.net)
        assertEquals("+45.000.000 đ", CashFlowReports.signed(r.net))
        assertEquals(2, r.unclassifiedCount)
        assertEquals(5_000_000, r.unclassifiedAmount)
    }

    @Test fun slices_in_fixed_order_without_empty_groups() {
        val r = CashFlowReports.overview(sample)
        assertEquals(listOf(OutSlice.PURCHASE, OutSlice.EXPENSE, OutSlice.PERSONAL, OutSlice.UNCLASSIFIED), r.slices.map { it.slice })
        assertEquals(listOf(75_000_000L, 15_000_000L, 10_000_000L, 5_000_000L), r.slices.map { it.amount })
        assertEquals(listOf(71, 14, 10, 5), r.slices.map { it.percent })
        assertEquals(1f, r.slices.sumOf { it.fraction.toDouble() }.toFloat(), 0.0001f)
    }

    @Test fun internal_transfer_has_its_own_slice() {
        val r = CashFlowReports.overview(listOf(out(1_000, CashCategory.INTERNAL_TRANSFER), out(3_000, CashCategory.PAYROLL)))
        assertEquals(listOf(OutSlice.EXPENSE, OutSlice.INTERNAL), r.slices.map { it.slice })
    }

    @Test fun negative_net_and_empty_month() {
        val r = CashFlowReports.overview(listOf(inn(1_000_000), out(3_000_000, CashCategory.RENT)))
        assertEquals("−2.000.000 đ", CashFlowReports.signed(r.net))
        val empty = CashFlowReports.overview(emptyList())
        assertEquals(0, empty.net)
        assertTrue(empty.slices.isEmpty())
        assertEquals("0 đ", CashFlowReports.signed(0))
    }

    @Test fun donut_arcs_cover_the_circle() {
        val arcs = CashFlowReports.arcs(listOf(0.5f, 0.25f, 0.25f), gapDeg = 2f)
        assertEquals(-89f, arcs[0].first, 0.001f)
        assertEquals(178f, arcs[0].second, 0.001f)
        assertEquals(91f, arcs[1].first, 0.001f)
        assertEquals(360f, arcs.sumOf { it.second.toDouble() }.toFloat() + 3 * 2f, 0.01f)
        // One slice = full ring without a gap.
        assertEquals(-90f to 360f, CashFlowReports.arcs(listOf(1f)).single())
    }

    @Test fun month_picker_goes_back_from_current_month() {
        val m = CashFlowReports.pickerMonths(YearMonth.of(2026, 2), 3)
        assertEquals(listOf(YearMonth.of(2026, 2), YearMonth.of(2026, 1), YearMonth.of(2025, 12)), m)
    }

    @Test fun only_owner_sees_reports() {
        assertTrue(Rbac.can(Role.OWNER, Permission.VIEW_REPORTS))
        assertFalse(Rbac.can(Role.STAFF, Permission.VIEW_REPORTS))
    }
}
