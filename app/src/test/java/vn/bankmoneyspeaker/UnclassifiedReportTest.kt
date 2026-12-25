package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.ClassifiedTx
import vn.bankmoneyspeaker.cashflow.UnclassifiedFilter
import vn.bankmoneyspeaker.cashflow.UnclassifiedReport
import vn.bankmoneyspeaker.core.TransactionType

class UnclassifiedReportTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private var id = 0L
    private fun at(d: Int, h: Int = 10) = LocalDateTime.of(2026, 12, d, h, 0).atZone(zone).toInstant().toEpochMilli()
    private fun out(a: Long, t: Long) = ClassifiedTx(++id, TransactionType.DEBIT, a, CashCategory.UNCLASSIFIED, null, t)
    private fun inn(a: Long, t: Long) = ClassifiedTx(++id, TransactionType.CREDIT, a, CashCategory.UNCLASSIFIED, null, t)

    /** Sample card: 12 transactions, 5.000.000 đ. */
    private val sample = List(8) { out(500_000, at(10 + it)) } + List(4) { inn(250_000, at(20, 8 + it)) }

    @Test fun summary_like_the_sample() {
        val s = UnclassifiedReport.summary(sample)
        assertEquals(12, s.count)
        assertEquals(5_000_000, s.total)
        assertEquals(8, s.outCount)
        assertEquals(4_000_000, s.outTotal)
        assertEquals(4, s.inCount)
        assertEquals(1_000_000, s.inTotal)
        assertEquals(at(10), s.oldestAt)
        assertTrue(UnclassifiedReport.summary(emptyList()).done)
    }

    @Test fun filter_by_direction() {
        assertEquals(8, UnclassifiedReport.filter(sample, UnclassifiedFilter.OUT).size)
        assertEquals(4, UnclassifiedReport.filter(sample, UnclassifiedFilter.IN).size)
        assertEquals(12, UnclassifiedReport.filter(sample, UnclassifiedFilter.ALL).size)
    }

    @Test fun grouped_by_day_newest_first() {
        val g = UnclassifiedReport.byDay(sample, zone)
        assertEquals(LocalDate.of(2026, 12, 20), g.first().first)
        assertEquals(4, g.first().second.size) // the 4 credits of the 20th
        assertEquals(LocalDate.of(2026, 12, 10), g.last().first)
        assertTrue(g.first().second.zipWithNext().all { (a, b) -> a.at >= b.at })
    }

    @Test fun age_and_day_labels() {
        assertEquals("Giao dịch cũ nhất: 14 ngày trước", UnclassifiedReport.ageText(at(10), at(24), zone))
        assertEquals("Giao dịch cũ nhất: hôm qua", UnclassifiedReport.ageText(at(23, 23), at(24, 1), zone))
        assertEquals("Giao dịch cũ nhất: hôm nay", UnclassifiedReport.ageText(at(24, 1), at(24, 9), zone))
        assertNull(UnclassifiedReport.ageText(null, at(24), zone))
        val today = LocalDate.of(2026, 12, 24)
        assertEquals("Hôm nay · 24/12/2026", UnclassifiedReport.dayLabel(today, today))
        assertEquals("Hôm qua · 23/12/2026", UnclassifiedReport.dayLabel(today.minusDays(1), today))
        assertEquals("Thứ 2 · 21/12/2026", UnclassifiedReport.dayLabel(LocalDate.of(2026, 12, 21), today))
        assertEquals("Chủ nhật · 20/12/2026", UnclassifiedReport.dayLabel(LocalDate.of(2026, 12, 20), today))
    }
}
