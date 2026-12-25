package vn.bankmoneyspeaker.domain

import java.time.Instant
import java.time.ZoneId

/**
 * Khoảng giờ im lặng: trong khoảng này giao dịch vẫn được lưu lịch sử nhưng không đọc.
 * Thời gian tính bằng phút trong ngày (0..1439). Hỗ trợ khoảng qua nửa đêm (vd 22:00 -> 06:00).
 * Bắt đầu tính là im lặng, kết thúc thì không (khoảng [start, end)). start == end -> không im lặng.
 */
object QuietHours {
    const val DEFAULT_START = 22 * 60
    const val DEFAULT_END = 6 * 60

    fun isQuiet(minuteOfDay: Int, start: Int, end: Int): Boolean = when {
        start == end -> false
        start < end -> minuteOfDay in start until end
        else -> minuteOfDay >= start || minuteOfDay < end
    }

    fun isQuietAt(epochMillis: Long, start: Int, end: Int, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val t = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime()
        return isQuiet(t.hour * 60 + t.minute, start, end)
    }

    /** Every day (1 = Monday .. 7 = Sunday, [java.time.DayOfWeek.getValue]). */
    val ALL_DAYS: Set<Int> = (1..7).toSet()

    /**
     * Quiet hours repeated only on [days]. A range over midnight belongs to the day it starts:
     * 22:00 → 06:30 on Monday is still quiet at 02:00 on Tuesday, even if Tuesday is not selected.
     */
    fun isQuietOn(dayOfWeek: Int, minuteOfDay: Int, start: Int, end: Int, days: Set<Int>): Boolean = when {
        start == end || days.isEmpty() -> false
        start < end -> dayOfWeek in days && minuteOfDay in start until end
        minuteOfDay >= start -> dayOfWeek in days
        minuteOfDay < end -> (if (dayOfWeek == 1) 7 else dayOfWeek - 1) in days
        else -> false
    }

    fun isQuietAt(epochMillis: Long, start: Int, end: Int, days: Set<Int>, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val t = Instant.ofEpochMilli(epochMillis).atZone(zone)
        return isQuietOn(t.dayOfWeek.value, t.hour * 60 + t.minute, start, end, days)
    }

    /** "T2 – T6" / "Hằng ngày" / "T7, CN" for summaries. */
    fun daysLabel(days: Set<Int>): String {
        val names = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
        val sorted = days.filter { it in 1..7 }.sorted()
        return when {
            sorted.size == 7 -> "Hằng ngày"
            sorted.isEmpty() -> "Không ngày nào"
            sorted == (1..5).toList() -> "T2 – T6"
            sorted == listOf(6, 7) -> "Cuối tuần"
            else -> sorted.joinToString(", ") { names[it - 1] }
        }
    }

    fun format(minuteOfDay: Int): String = "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)
}
