package vn.bankmoneyspeaker.ui.pos

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import vn.bankmoneyspeaker.data.db.PosSessionEntity
import vn.bankmoneyspeaker.data.db.SessionStats
import vn.bankmoneyspeaker.data.statusEnum
import vn.bankmoneyspeaker.pos.SessionStatus
import vn.bankmoneyspeaker.util.VietnameseText

/** Tabs of "Phiên bán hàng". */
enum class SessionTab(val label: String) { ALL("Tất cả"), OPEN("Đang mở"), CLOSED("Đã đóng") }

/** Time filter of "Phiên bán hàng" (by the day the session was opened). */
enum class SessionRange(val label: String) {
    THIS_MONTH("Tháng này"), TODAY("Hôm nay"), LAST_7("7 ngày qua"), LAST_MONTH("Tháng trước"), ALL("Tất cả thời gian");

    /** Inclusive day range, null = no limit. */
    fun days(today: LocalDate): ClosedRange<LocalDate>? = when (this) {
        THIS_MONTH -> today.withDayOfMonth(1)..today
        TODAY -> today..today
        LAST_7 -> today.minusDays(6)..today
        LAST_MONTH -> YearMonth.from(today).minusMonths(1).let { it.atDay(1)..it.atEndOfMonth() }
        ALL -> null
    }
}

data class SessionFilter(
    val tab: SessionTab = SessionTab.ALL,
    val range: SessionRange = SessionRange.ALL,
    val query: String = "",
    /** Only sessions opened by this user (null = everyone). */
    val openerId: Long? = null
) {
    /** Filters other than the tab (shown as a dot on the filter button). */
    val activeCount: Int get() = (if (range != SessionRange.ALL) 1 else 0) + (if (openerId != null) 1 else 0)
}

/** Pure rules of the session screens ("Bán hàng", "Phiên bán hàng", "Kho lưu trữ", "Quản lý lưu trữ"). */
object PosSessions {
    const val PAGE = 20
    val ARCHIVE_PRESETS = listOf(30, 60, 90, 180)
    const val MIN_ARCHIVE_DAYS = 1
    const val MAX_ARCHIVE_DAYS = 3650

    private fun day(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

    /** Open sessions not archived, newest first ("Phiên đang mở" on the dashboard). */
    fun active(sessions: List<PosSessionEntity>, archived: Set<Long>) =
        sessions.filter { it.statusEnum == SessionStatus.OPEN && it.id !in archived }.sortedByDescending { it.openedAt }

    /** "Phiên bán hàng": not archived, tab, time range, opener and text (session code or opener name, accents ignored). */
    fun filter(
        sessions: List<PosSessionEntity>, archived: Set<Long>, f: SessionFilter, openerName: (Long) -> String?,
        today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()
    ): List<PosSessionEntity> {
        val range = f.range.days(today)
        val q = VietnameseText.fold(f.query.trim()).replace(" ", "")
        return sessions.asSequence()
            .filter { it.id !in archived }
            .filter { when (f.tab) { SessionTab.ALL -> true; SessionTab.OPEN -> it.statusEnum == SessionStatus.OPEN; SessionTab.CLOSED -> it.statusEnum == SessionStatus.CLOSED } }
            .filter { range == null || day(it.openedAt, zone) in range }
            .filter { f.openerId == null || it.openedBy == f.openerId }
            .filter { s ->
                q.isEmpty() || VietnameseText.fold(s.code).contains(q) ||
                    openerName(s.openedBy)?.let { VietnameseText.fold(it).replace(" ", "").contains(q) } == true
            }
            // Open sessions first, then newest.
            .sortedWith(compareByDescending<PosSessionEntity> { it.statusEnum == SessionStatus.OPEN }.thenByDescending { it.openedAt })
            .toList()
    }

    /** May go to the archive: closed, no transaction waiting for the owner, no order still waiting for money. */
    fun archivable(s: PosSessionEntity, stats: SessionStats?): Boolean =
        s.statusEnum == SessionStatus.CLOSED && (stats == null || (stats.openExceptions == 0 && stats.pendingOrders == 0))

    /** Archivable sessions not archived yet ("Lưu trữ ngay"). */
    fun archiveCandidates(sessions: List<PosSessionEntity>, stats: Map<Long, SessionStats>, archived: Set<Long>) =
        sessions.filter { it.id !in archived && archivable(it, stats[it.id]) }

    /** "Tự động lưu trữ": archivable sessions closed at least [days] days ago. */
    fun autoArchive(sessions: List<PosSessionEntity>, stats: Map<Long, SessionStats>, archived: Set<Long>, days: Int, now: Long): List<PosSessionEntity> {
        val limit = now - days.coerceAtLeast(MIN_ARCHIVE_DAYS) * 86_400_000L
        return archiveCandidates(sessions, stats, archived).filter { (it.closedAt ?: Long.MAX_VALUE) <= limit }
    }

    private val DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val DM = DateTimeFormatter.ofPattern("dd/MM")
    private val HM = DateTimeFormatter.ofPattern("HH:mm")

    /** "26/12/2026 · Mở lúc 17:17" (open) / "25/12/2026 · 08:00 – 17:30" / "25/12/2026 · 22:00 – 26/12 06:00". */
    fun timeLine(s: PosSessionEntity, zone: ZoneId = ZoneId.systemDefault()): String {
        val o = Instant.ofEpochMilli(s.openedAt).atZone(zone)
        val c = s.closedAt?.let { Instant.ofEpochMilli(it).atZone(zone) }
        return o.format(DMY) + " · " + when {
            c == null -> "Mở lúc " + o.format(HM)
            c.toLocalDate() == o.toLocalDate() -> o.format(HM) + " – " + c.format(HM)
            else -> o.format(HM) + " – " + c.format(DM) + " " + c.format(HM)
        }
    }

    /** "Mở lúc 17:17 · 26/12/2026" (dashboard card). */
    fun openedLine(s: PosSessionEntity, zone: ZoneId = ZoneId.systemDefault()): String {
        val o = Instant.ofEpochMilli(s.openedAt).atZone(zone)
        return "Mở lúc " + o.format(HM) + " · " + o.format(DMY)
    }

    /** "Kho lưu trữ": grouped by the month the session was opened, newest first; [year] null = all years. */
    fun archiveGroups(
        sessions: List<PosSessionEntity>, archived: Set<Long>, query: String, year: Int?, zone: ZoneId = ZoneId.systemDefault()
    ): List<Pair<YearMonth, List<PosSessionEntity>>> {
        val q = VietnameseText.fold(query.trim()).replace(" ", "")
        return sessions.filter { it.id in archived }
            .filter { q.isEmpty() || VietnameseText.fold(it.code).contains(q) }
            .filter { year == null || day(it.openedAt, zone).year == year }
            .sortedByDescending { it.openedAt }
            .groupBy { YearMonth.from(day(it.openedAt, zone)) }
            .toList()
    }

    fun monthLabel(m: YearMonth) = "Tháng %02d/%d".format(m.monthValue, m.year)

    /** Years present in the archive, newest first (the year chip). */
    fun archiveYears(sessions: List<PosSessionEntity>, archived: Set<Long>, zone: ZoneId = ZoneId.systemDefault()) =
        sessions.filter { it.id in archived }.map { day(it.openedAt, zone).year }.distinct().sortedDescending()

    fun validDays(days: Int) = days in MIN_ARCHIVE_DAYS..MAX_ARCHIVE_DAYS
}
