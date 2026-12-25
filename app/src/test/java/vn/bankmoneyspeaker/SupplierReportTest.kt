package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.Period
import vn.bankmoneyspeaker.cashflow.PeriodKind
import vn.bankmoneyspeaker.cashflow.PurchaseTx
import vn.bankmoneyspeaker.cashflow.SupplierReport
import vn.bankmoneyspeaker.data.db.CashFlowDao

class SupplierReportTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private var id = 0L
    private fun at(m: Int, d: Int, h: Int = 10) = LocalDateTime.of(2026, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()
    private fun tx(amount: Long, sup: Long?, t: Long) = PurchaseTx(++id, amount, t, sup, CashCategory.SUPPLIER_PAYMENT)
    private val dec = Period.of(PeriodKind.MONTH, LocalDate.of(2026, 12, 1))
    private val names = mapOf(1L to "Đầu mối thịt bò", 2L to "Đầu mối rau củ", 3L to "Đầu mối gia vị",
        4L to "Đầu mối thực phẩm", 5L to "Đầu mối gạo", 6L to "Đầu mối trứng", 7L to "Đầu mối đá")

    /** Sample screen: 35 + 15 + 12 + 8 + others 5 = 75 triệu. */
    private val sample = listOf(
        tx(20_000_000, 1, at(12, 2)), tx(15_000_000, 1, at(12, 20)),
        tx(15_000_000, 2, at(12, 5)), tx(12_000_000, 3, at(12, 6)), tx(8_000_000, 4, at(12, 7)),
        tx(2_000_000, 5, at(12, 8)), tx(2_000_000, 6, at(12, 9)), tx(1_000_000, 7, at(12, 10)),
        tx(9_000_000, 1, at(11, 15)), // November: outside, used for the comparison
        tx(30_000_000, 1, at(12, 31, 23)) // ...and Dec 31 late evening is inside
    )

    @Test fun ranking_like_the_sample() {
        val r = SupplierReport.ranking(sample.dropLast(1), names, dec, zone, top = 4)
        assertEquals(listOf("Đầu mối thịt bò", "Đầu mối rau củ", "Đầu mối gia vị", "Đầu mối thực phẩm", "Nhà cung cấp khác (3)"),
            r.top.map { it.name })
        assertEquals(listOf(35_000_000L, 15_000_000, 12_000_000, 8_000_000, 5_000_000), r.top.map { it.total })
        assertEquals(75_000_000, r.total)
        assertEquals(1f, r.top.first().bar, 0.0001f)
        assertEquals(15f / 35, r.top[1].bar, 0.0001f)
        assertEquals(7, r.all.size)
        assertNull(r.unassigned)
    }

    @Test fun unassigned_purchases_have_their_own_row() {
        val r = SupplierReport.ranking(listOf(tx(1_000, 1, at(12, 3)), tx(4_000, null, at(12, 4))), names, dec, zone)
        assertEquals(listOf("Đầu mối thịt bò"), r.top.map { it.name })
        assertEquals(4_000L, r.unassigned?.total)
        assertEquals(1f, r.unassigned!!.bar, 0.0001f)
        assertEquals(5_000, r.total)
    }

    @Test fun same_total_sorted_by_name() {
        val r = SupplierReport.ranking(listOf(tx(1_000, 3, at(12, 3)), tx(1_000, 2, at(12, 3))), names, dec, zone)
        assertEquals(listOf("Đầu mối gia vị", "Đầu mối rau củ"), r.top.map { it.name })
    }

    @Test fun supplier_detail_with_comparison() {
        val d = SupplierReport.detail(sample, 1, dec, zone)
        assertEquals(65_000_000, d.total)
        assertEquals(3, d.count)
        assertEquals(21_666_667, d.average)
        assertEquals(30_000_000L, d.last?.amount)
        assertEquals(listOf(30_000_000L, 15_000_000, 20_000_000), d.txs.map { it.amount })
        assertEquals("Tháng 11/2026", d.change.previous.label)
        assertEquals(9_000_000, d.change.previousTotal)
        assertEquals(622, d.change.percent)
        assertTrue(d.change.text.startsWith("Tăng 56.000.000 đ (+622%)"))
    }

    @Test fun last_payment_comes_from_whole_history() {
        val jan = Period.of(PeriodKind.MONTH, LocalDate.of(2027, 1, 1))
        val d = SupplierReport.detail(sample, 1, jan, zone)
        assertEquals(0, d.total)
        assertEquals(0, d.average)
        assertEquals(30_000_000L, d.last?.amount)
        assertTrue(d.change.text.startsWith("Giảm 65.000.000 đ (-100%)"))
        val none = SupplierReport.detail(sample, 2, Period.of(PeriodKind.MONTH, LocalDate.of(2026, 10, 1)), zone)
        assertEquals("Cả hai kỳ đều chưa nhập", none.change.text)
        assertNull(none.change.percent)
        assertEquals("Kỳ trước chưa nhập", SupplierReport.detail(sample, 2, dec, zone).change.text)
    }

    @Test fun dao_query_lists_every_purchase_category() {
        SupplierReport.PURCHASE_CATEGORY_NAMES.forEach { assertTrue(it, CashFlowDao.PURCHASE_IN.contains("'$it'")) }
        assertEquals(SupplierReport.PURCHASE_CATEGORY_NAMES.size, Regex("'[A-Z_]+'").findAll(CashFlowDao.PURCHASE_IN).count())
    }

    @Test fun demo_data_matches_the_sample_screen() {
        val thisMonth = vn.bankmoneyspeaker.cashflow.SupplierDemo.payments.filter { it.monthsAgo == 0 }
        assertEquals(75_000_000, thisMonth.sumOf { it.amount })
        assertEquals(35_000_000, thisMonth.filter { it.supplier == 0 }.sumOf { it.amount })
        assertTrue(vn.bankmoneyspeaker.cashflow.SupplierDemo.ORDER_PAID.sum() < vn.bankmoneyspeaker.cashflow.SupplierDemo.ORDER_TOTAL)
    }
}
