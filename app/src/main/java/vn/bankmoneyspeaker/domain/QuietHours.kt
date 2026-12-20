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

    fun format(minuteOfDay: Int): String = "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)
}
