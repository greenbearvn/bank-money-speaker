package vn.bankmoneyspeaker.ui.theme

import vn.bankmoneyspeaker.domain.QuietHours

/** Chế độ giao diện. */
enum class ThemeMode(val label: String) {
    SYSTEM("Theo hệ thống"),
    LIGHT("Sáng"),
    DARK("Tối"),
    AUTO_TIME("Tự động theo giờ");

    companion object {
        fun fromName(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/** Logic thuần (test được): giao diện tối hay sáng tại một thời điểm. */
object ThemeSchedule {
    const val DEFAULT_DARK_START = 18 * 60
    const val DEFAULT_DARK_END = 6 * 60

    /**
     * AUTO_TIME: tối trong khoảng [darkStart, darkEnd) (phút trong ngày, có thể qua nửa đêm).
     * darkStart == darkEnd -> không có khoảng tối -> luôn sáng.
     */
    fun isDark(mode: ThemeMode, systemDark: Boolean, minuteOfDay: Int, darkStart: Int, darkEnd: Int): Boolean = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.AUTO_TIME -> QuietHours.isQuiet(minuteOfDay, darkStart, darkEnd)
    }

    /** Số mili giây tới lần đổi giao diện tiếp theo (để hẹn giờ cập nhật, không phải kiểm tra liên tục). */
    fun millisUntilNextSwitch(nowMinuteOfDay: Int, secondsIntoMinute: Int, darkStart: Int, darkEnd: Int): Long {
        if (darkStart == darkEnd) return Long.MAX_VALUE
        fun until(target: Int) = ((target - nowMinuteOfDay + 1440) % 1440).let { if (it == 0) 1440 else it }
        val minutes = minOf(until(darkStart), until(darkEnd))
        return minutes * 60_000L - secondsIntoMinute * 1000L
    }
}
