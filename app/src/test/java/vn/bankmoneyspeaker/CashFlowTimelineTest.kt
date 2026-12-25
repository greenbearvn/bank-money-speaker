package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.cashflow.BucketUnit
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.CashFlowTimeline
import vn.bankmoneyspeaker.cashflow.ClassifiedTx
import vn.bankmoneyspeaker.cashflow.Period
import vn.bankmoneyspeaker.cashflow.PeriodKind
import vn.bankmoneyspeaker.core.TransactionType

class CashFlowTimelineTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private var id = 0L
    private fun at(y: Int, m: Int, d: Int, h: Int = 10, min: Int = 0) =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()
    private fun inn(a: Long, t: Long) = ClassifiedTx(++id, TransactionType.CREDIT, a, CashCategory.SALES, null, t)
    private fun out(a: Long, t: Long) = ClassifiedTx(++id, TransactionType.DEBIT, a, CashCategory.RENT, null, t)

    @Test fun periods_contain_the_day() {
        val d = LocalDate.of(2026, 12, 24) // Thursday
        assertEquals(Period(PeriodKind.WEEK, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27)), Period.of(PeriodKind.WEEK, d))
        assertEquals(LocalDate.of(2026, 10, 1), Period.of(PeriodKind.QUARTER, d).start)
        assertEquals(LocalDate.of(2026, 12, 31), Period.of(PeriodKind.QUARTER, d).end)
        assertEquals("Quý 4/2026", Period.of(PeriodKind.QUARTER, d).label)
        assertEquals("Tuần 21/12/2026 – 27/12/2026", Period.of(PeriodKind.WEEK, d).label)
        assertEquals(Period.of(PeriodKind.MONTH, LocalDate.of(2026, 11, 3)), Period.of(PeriodKind.MONTH, d).shift(-1))
        assertEquals(LocalDate.of(2027, 1, 1), Period.of(PeriodKind.QUARTER, d).shift(1).start)
    }

    @Test fun bar_size_follows_the_period() {
        val d = LocalDate.of(2026, 12, 24)
        assertEquals(BucketUnit.HOUR, Period.of(PeriodKind.DAY, d).bucket)
        assertEquals(BucketUnit.DAY, Period.of(PeriodKind.WEEK, d).bucket)
        assertEquals(BucketUnit.MONTH, Period.of(PeriodKind.YEAR, d).bucket)
        assertEquals(BucketUnit.DAY, Period.custom(d.minusDays(30), d).bucket)
        assertEquals(BucketUnit.WEEK, Period.custom(d.minusDays(60), d).bucket)
        assertEquals(BucketUnit.MONTH, Period.custom(d.minusDays(200), d).bucket)
    }

    @Test fun custom_range_is_ordered_and_capped() {
        val a = LocalDate.of(2026, 12, 24)
        assertEquals(Period(PeriodKind.CUSTOM, a.minusDays(5), a), Period.custom(a, a.minusDays(5)))
        assertEquals(Period.MAX_CUSTOM_DAYS, Period.custom(a.minusYears(10), a).days)
        assertEquals(Period(PeriodKind.CUSTOM, a.minusDays(6), a.minusDays(1)), Period.custom(a, a.plusDays(5)).shift(-1))
    }

    @Test fun week_like_the_sample_chart() {
        val p = Period.of(PeriodKind.WEEK, LocalDate.of(2026, 12, 21))
        val items = listOf(
            inn(25_000_000, at(2026, 12, 21)), out(12_000_000, at(2026, 12, 21, 18)),
            inn(18_000_000, at(2026, 12, 22)), out(20_000_000, at(2026, 12, 22)),
            inn(40_000_000, at(2026, 12, 26)), out(25_000_000, at(2026, 12, 26)),
            inn(35_000_000, at(2026, 12, 27, 23, 59)),
            inn(99_000_000, at(2026, 12, 28, 0, 1)) // next Monday: outside
        )
        val t = CashFlowTimeline.build(items, p, zone)
        assertEquals(listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN"), t.bars.map { it.label })
        assertEquals(listOf(25L, 18, 0, 0, 0, 40, 35), t.bars.map { it.credit / 1_000_000 })
        assertEquals(118_000_000, t.totalIn)
        assertEquals(57_000_000, t.totalOut)
        assertEquals("T7", t.topIn?.label)
        assertEquals("Thứ 7, 26/12/2026", t.topIn?.longLabel)
        assertEquals("T7", t.topOut?.label)
        assertEquals(listOf("T3"), t.negative.map { it.label })
        assertEquals("triệu đồng", t.scale.unit)
        assertEquals(listOf(0L, 15_000_000, 30_000_000, 45_000_000), t.scale.ticks)
    }

    @Test fun day_by_hour_and_year_by_month() {
        val day = CashFlowTimeline.build(listOf(inn(50_000, at(2026, 12, 24, 13, 30))), Period.of(PeriodKind.DAY, LocalDate.of(2026, 12, 24)), zone)
        assertEquals(24, day.bars.size)
        assertEquals(50_000, day.bars[13].credit)
        assertEquals("13h", day.bars[13].label)
        assertEquals("nghìn đồng", day.scale.unit)
        val year = CashFlowTimeline.build(listOf(out(1_000, at(2026, 3, 31, 23))), Period.of(PeriodKind.YEAR, LocalDate.of(2026, 5, 1)), zone)
        assertEquals((1..12).map { "T$it" }, year.bars.map { it.label })
        assertEquals(1_000, year.bars[2].debit)
    }

    @Test fun custom_crossing_years_shows_year_in_month_labels() {
        val p = Period.custom(LocalDate.of(2026, 6, 1), LocalDate.of(2027, 2, 10))
        val t = CashFlowTimeline.build(emptyList(), p, zone)
        assertEquals("T6/26", t.bars.first().label)
        assertEquals("T2/27", t.bars.last().label)
        assertNull(t.topIn)
        assertTrue(t.negative.isEmpty())
    }

    @Test fun axis_labels_and_empty_scale() {
        assertEquals("15", CashFlowTimeline.axisLabel(15_000_000, 1_000_000))
        assertEquals("2,5", CashFlowTimeline.axisLabel(2_500_000, 1_000_000))
        val s = CashFlowTimeline.scale(0)
        assertEquals(4, s.ticks.size)
        assertTrue(s.max > 0)
        assertFalse(CashFlowTimeline.scale(7_200_000).max < 7_200_000)
    }
}
