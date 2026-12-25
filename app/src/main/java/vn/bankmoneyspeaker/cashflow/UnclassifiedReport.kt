package vn.bankmoneyspeaker.cashflow

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import vn.bankmoneyspeaker.core.TransactionType

/** Báo cáo › Giao dịch chưa phân loại (docs/REPORTS_DESIGN.md §8). */
data class UnclassifiedSummary(
    val count: Int,
    val total: Long,
    val outCount: Int,
    val outTotal: Long,
    val inCount: Int,
    val inTotal: Long,
    /** Time of the oldest one still waiting (null when none). */
    val oldestAt: Long?
) {
    val done: Boolean get() = count == 0
}

enum class UnclassifiedFilter(val label: String) { ALL("Tất cả"), OUT("Tiền ra"), IN("Tiền vào") }

object UnclassifiedReport {

    fun summary(items: List<ClassifiedTx>): UnclassifiedSummary {
        val outs = items.filter { it.type == TransactionType.DEBIT }
        val ins = items.filter { it.type == TransactionType.CREDIT }
        return UnclassifiedSummary(
            count = items.size, total = items.sumOf { it.amount },
            outCount = outs.size, outTotal = outs.sumOf { it.amount },
            inCount = ins.size, inTotal = ins.sumOf { it.amount },
            oldestAt = items.minOfOrNull { it.at }
        )
    }

    fun filter(items: List<ClassifiedTx>, f: UnclassifiedFilter): List<ClassifiedTx> = when (f) {
        UnclassifiedFilter.ALL -> items
        UnclassifiedFilter.OUT -> items.filter { it.type == TransactionType.DEBIT }
        UnclassifiedFilter.IN -> items.filter { it.type == TransactionType.CREDIT }
    }

    /** Newest day first; inside a day newest first. */
    fun byDay(items: List<ClassifiedTx>, zone: ZoneId): List<Pair<LocalDate, List<ClassifiedTx>>> =
        items.sortedByDescending { it.at }
            .groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
            .toList()

    /** "Chờ lâu nhất: 12 ngày" / "từ hôm nay" / "từ hôm qua". */
    fun ageText(oldestAt: Long?, now: Long, zone: ZoneId): String? {
        oldestAt ?: return null
        val days = ChronoUnit.DAYS.between(
            Instant.ofEpochMilli(oldestAt).atZone(zone).toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
        return when {
            days <= 0 -> "Giao dịch cũ nhất: hôm nay"
            days == 1L -> "Giao dịch cũ nhất: hôm qua"
            else -> "Giao dịch cũ nhất: $days ngày trước"
        }
    }

    /** "Thứ 5, 24/12/2026" with "Hôm nay" / "Hôm qua". */
    fun dayLabel(day: LocalDate, today: LocalDate): String {
        val date = "%02d/%02d/%d".format(day.dayOfMonth, day.monthValue, day.year)
        return when (day) {
            today -> "Hôm nay · $date"
            today.minusDays(1) -> "Hôm qua · $date"
            else -> (if (day.dayOfWeek.value == 7) "Chủ nhật" else "Thứ ${day.dayOfWeek.value + 1}") + " · $date"
        }
    }
}
