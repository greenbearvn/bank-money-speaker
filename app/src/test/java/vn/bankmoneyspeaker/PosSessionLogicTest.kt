package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.data.db.PosSessionEntity
import vn.bankmoneyspeaker.data.db.SessionStats
import vn.bankmoneyspeaker.ui.pos.PosSessions
import vn.bankmoneyspeaker.ui.pos.SessionFilter
import vn.bankmoneyspeaker.ui.pos.SessionRange
import vn.bankmoneyspeaker.ui.pos.SessionTab

class PosSessionLogicTest {
    private val zone = ZoneOffset.ofHours(7)
    private val today = LocalDate.of(2026, 12, 26)
    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun s(id: Long, code: String, day: LocalDate, open: Boolean, by: Long = 1, closeDay: LocalDate = day, closeH: Int = 17) = PosSessionEntity(
        id = id, number = id, code = code, name = code, status = if (open) "OPEN" else "CLOSED",
        openedAt = at(day, 8), openedBy = by, closedAt = if (open) null else at(closeDay, closeH, 30), closedBy = if (open) null else by
    )
    private val sessions = listOf(
        s(1, "261226S1", today, open = true, by = 1),
        s(2, "251226S1", today.minusDays(1), open = false, by = 2),
        s(3, "241226S2", today.minusDays(2), open = false, by = 1),
        s(4, "151126S1", LocalDate.of(2026, 11, 15), open = false, by = 3),
        s(5, "010626S1", LocalDate.of(2026, 6, 1), open = false, by = 2)
    )
    private val names = mapOf(1L to "Minh Hằng", 2L to "Quốc Bảo", 3L to "Lan Anh")
    private fun stat(id: Long, ex: Int = 0, pending: Int = 0) = SessionStats(id, 3, 2, pending, 4, 100_000, ex)

    private fun ids(f: SessionFilter, archived: Set<Long> = emptySet()) =
        PosSessions.filter(sessions, archived, f, { names[it] }, today, zone).map { it.id }

    @Test fun tabsRangesAndSearch() {
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), ids(SessionFilter()))          // open first, then newest
        assertEquals(listOf(1L), ids(SessionFilter(tab = SessionTab.OPEN)))
        assertEquals(listOf(2L, 3L, 4L, 5L), ids(SessionFilter(tab = SessionTab.CLOSED)))
        assertEquals(listOf(1L, 2L, 3L), ids(SessionFilter(range = SessionRange.THIS_MONTH)))
        assertEquals(listOf(1L), ids(SessionFilter(range = SessionRange.TODAY)))
        assertEquals(listOf(4L), ids(SessionFilter(range = SessionRange.LAST_MONTH)))
        assertEquals(listOf(2L), ids(SessionFilter(query = "2512")))
        assertEquals(listOf(2L, 5L), ids(SessionFilter(query = "quoc bao")))   // opener name, no accents
        assertEquals(listOf(1L, 3L), ids(SessionFilter(openerId = 1)))
        assertEquals(listOf(1L, 3L, 4L, 5L), ids(SessionFilter(), archived = setOf(2)))
        assertEquals(2, SessionFilter(range = SessionRange.TODAY, openerId = 1).activeCount)
    }

    @Test fun archiveRules() {
        val stats = mapOf(2L to stat(2), 3L to stat(3, ex = 1), 4L to stat(4, pending = 1), 5L to stat(5))
        assertFalse(PosSessions.archivable(sessions[0], stat(1)))              // still open
        assertEquals(listOf(2L, 5L), PosSessions.archiveCandidates(sessions, stats, emptySet()).map { it.id })
        assertEquals(listOf(5L), PosSessions.archiveCandidates(sessions, stats, setOf(2)).map { it.id })
        val now = at(today, 12)
        assertEquals(listOf(5L), PosSessions.autoArchive(sessions, stats, emptySet(), 90, now).map { it.id })
        assertEquals(listOf(5L), PosSessions.autoArchive(sessions, stats, emptySet(), 1, now).map { it.id })      // closed 18.5 h ago
        assertEquals(listOf(2L, 5L), PosSessions.autoArchive(sessions, stats, emptySet(), 1, at(today, 18)).map { it.id })
        assertTrue(PosSessions.validDays(90)); assertFalse(PosSessions.validDays(0))
    }

    @Test fun textsAndArchiveGroups() {
        assertEquals("26/12/2026 · Mở lúc 08:00", PosSessions.timeLine(sessions[0], zone))
        assertEquals("25/12/2026 · 08:00 – 17:30", PosSessions.timeLine(sessions[1], zone))
        val overnight = s(9, "241226S3", today.minusDays(2), open = false, closeDay = today.minusDays(1), closeH = 6)
        assertEquals("24/12/2026 · 08:00 – 25/12 06:30", PosSessions.timeLine(overnight, zone))
        assertEquals("Mở lúc 08:00 · 26/12/2026", PosSessions.openedLine(sessions[0], zone))
        val g = PosSessions.archiveGroups(sessions, setOf(2, 4, 5), "", null, zone)
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11), YearMonth.of(2026, 6)), g.map { it.first })
        assertEquals(listOf(4L), PosSessions.archiveGroups(sessions, setOf(2, 4, 5), "1511", null, zone).flatMap { it.second }.map { it.id })
        assertEquals("Tháng 12/2026", PosSessions.monthLabel(YearMonth.of(2026, 12)))
        assertEquals(listOf(2026), PosSessions.archiveYears(sessions, setOf(2, 4), zone))
    }
}
