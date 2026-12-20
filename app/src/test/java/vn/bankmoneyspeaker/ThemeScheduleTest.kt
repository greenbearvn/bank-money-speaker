package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.ui.theme.ThemeMode
import vn.bankmoneyspeaker.ui.theme.ThemeSchedule

class ThemeScheduleTest {
    private fun m(h: Int, min: Int = 0) = h * 60 + min
    private fun auto(at: Int, start: Int = m(18), end: Int = m(6)) =
        ThemeSchedule.isDark(ThemeMode.AUTO_TIME, systemDark = false, minuteOfDay = at, darkStart = start, darkEnd = end)

    @Test fun `fixed modes ignore time`() {
        for (t in listOf(m(0), m(12), m(23, 59))) {
            assertFalse(ThemeSchedule.isDark(ThemeMode.LIGHT, true, t, m(18), m(6)))
            assertTrue(ThemeSchedule.isDark(ThemeMode.DARK, false, t, m(18), m(6)))
        }
    }

    @Test fun `system mode follows system`() {
        assertTrue(ThemeSchedule.isDark(ThemeMode.SYSTEM, true, m(12), m(18), m(6)))
        assertFalse(ThemeSchedule.isDark(ThemeMode.SYSTEM, false, m(23), m(18), m(6)))
    }

    @Test fun `auto overnight 18 to 06`() {
        assertTrue(auto(m(18))); assertTrue(auto(m(23, 59))); assertTrue(auto(m(0))); assertTrue(auto(m(5, 59)))
        assertFalse(auto(m(6))); assertFalse(auto(m(12))); assertFalse(auto(m(17, 59)))
    }

    @Test fun `auto same day range and equal bounds`() {
        assertTrue(auto(m(13), start = m(12), end = m(14)))
        assertFalse(auto(m(14), start = m(12), end = m(14)))
        assertFalse(auto(m(3), start = m(8), end = m(8)))
    }

    @Test fun `auto does not depend on system setting`() {
        assertFalse(ThemeSchedule.isDark(ThemeMode.AUTO_TIME, true, m(12), m(18), m(6)))
    }

    @Test fun `unknown stored name falls back to system`() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("BLUE"))
        assertEquals(ThemeMode.AUTO_TIME, ThemeMode.fromName("AUTO_TIME"))
    }

    @Test fun `next switch time`() {
        // 17:00:00, tối từ 18:00 -> 60 phút.
        assertEquals(60 * 60_000L, ThemeSchedule.millisUntilNextSwitch(m(17), 0, m(18), m(6)))
        // 17:59:30 -> 30 giây.
        assertEquals(30_000L, ThemeSchedule.millisUntilNextSwitch(m(17, 59), 30, m(18), m(6)))
        // 23:00 -> mốc kế tiếp là 06:00 = 7 giờ.
        assertEquals(7 * 60 * 60_000L, ThemeSchedule.millisUntilNextSwitch(m(23), 0, m(18), m(6)))
        // Đúng 18:00:00 -> mốc kế tiếp là 06:00 (12 giờ), không phải 0.
        assertEquals(12 * 60 * 60_000L, ThemeSchedule.millisUntilNextSwitch(m(18), 0, m(18), m(6)))
        assertEquals(Long.MAX_VALUE, ThemeSchedule.millisUntilNextSwitch(m(1), 0, m(8), m(8)))
    }
}
