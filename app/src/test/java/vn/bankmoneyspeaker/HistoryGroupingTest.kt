package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.ui.history.HistoryGrouping

class HistoryGroupingTest {
    private val vn = ZoneId.of("Asia/Ho_Chi_Minh")
    private val today = LocalDate.of(2026, 12, 20)
    private var nextId = 1L

    private fun at(day: Int, hour: Int, minute: Int = 0) =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, vn).toInstant().toEpochMilli()

    private fun tx(
        receivedAt: Long, amount: Long, type: TransactionType = TransactionType.CREDIT,
        dup: DuplicateStatus = DuplicateStatus.UNIQUE, parse: ParseStatus = ParseStatus.OK
    ) = TransactionEntity(
        id = nextId++, bankId = "vietcombank", transactionId = null, accountMasked = null, amount = amount,
        transactionType = type.name, description = null, source = "NOTIFICATION", receivedAt = receivedAt,
        transactionTime = null, deduplicationKey = null, speechStatus = "SPOKEN", duplicateStatus = dup.name, parseStatus = parse.name
    )

    @Test fun groups_by_local_day_newest_first() {
        val a = tx(at(19, 9), 10_000)
        val b = tx(at(20, 8), 20_000)
        val c = tx(at(20, 21), 30_000)
        val d = tx(at(18, 23, 59), 40_000)
        val groups = HistoryGrouping.byDay(listOf(a, b, c, d), vn, today)
        assertEquals(listOf(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 19), LocalDate.of(2026, 12, 18)), groups.map { it.date })
        assertEquals("newest first inside a day", listOf(c.id, b.id), groups[0].items.map { it.id })
        assertEquals(4, groups.sumOf { it.items.size })
    }

    @Test fun day_boundary_uses_local_time_not_utc() {
        // 00:30 on 20/12 in Vietnam is still 19/12 in UTC.
        val groups = HistoryGrouping.byDay(listOf(tx(at(20, 0, 30), 1), tx(at(19, 23, 30), 1)), vn, today)
        assertEquals(listOf(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 19)), groups.map { it.date })
    }

    @Test fun totals_split_in_and_out_and_skip_duplicates_and_unclear() {
        val g = HistoryGrouping.byDay(
            listOf(
                tx(at(20, 8), 100_000),
                tx(at(20, 9), 50_000),
                tx(at(20, 10), 30_000, TransactionType.DEBIT),
                tx(at(20, 11), 100_000, dup = DuplicateStatus.DUPLICATE),
                tx(at(20, 12), 7_000, parse = ParseStatus.NEEDS_REVIEW),
                tx(at(20, 13), 5_000, dup = DuplicateStatus.SUSPECTED)
            ), vn, today
        ).single()
        assertEquals(155_000L, g.creditTotal)
        assertEquals(30_000L, g.debitTotal)
        assertEquals("all items still listed", 6, g.items.size)
    }

    @Test fun labels() {
        assertEquals("Hôm nay · 20/12/2026", HistoryGrouping.label(today, today))
        assertEquals("Hôm qua · 19/12/2026", HistoryGrouping.label(today.minusDays(1), today))
        assertEquals("Thứ Sáu · 18/12/2026", HistoryGrouping.label(today.minusDays(2), today))
        assertEquals("Chủ Nhật · 13/12/2026", HistoryGrouping.label(LocalDate.of(2026, 12, 13), today))
    }

    @Test fun empty_list_has_no_groups() {
        assertTrue(HistoryGrouping.byDay(emptyList(), vn, today).isEmpty())
    }
}
