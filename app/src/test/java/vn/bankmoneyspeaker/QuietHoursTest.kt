package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.domain.QuietHours
import java.time.ZoneId
import java.time.ZonedDateTime

class QuietHoursTest {
    private fun m(h: Int, min: Int = 0) = h * 60 + min

    @Test fun `overnight range 22 to 06`() {
        assertTrue(QuietHours.isQuiet(m(22), m(22), m(6)))
        assertTrue(QuietHours.isQuiet(m(23, 59), m(22), m(6)))
        assertTrue(QuietHours.isQuiet(m(0), m(22), m(6)))
        assertTrue(QuietHours.isQuiet(m(5, 59), m(22), m(6)))
        assertFalse(QuietHours.isQuiet(m(6), m(22), m(6)))
        assertFalse(QuietHours.isQuiet(m(12), m(22), m(6)))
        assertFalse(QuietHours.isQuiet(m(21, 59), m(22), m(6)))
    }

    @Test fun `same day range 12 to 13h30`() {
        assertTrue(QuietHours.isQuiet(m(12), m(12), m(13, 30)))
        assertTrue(QuietHours.isQuiet(m(13, 29), m(12), m(13, 30)))
        assertFalse(QuietHours.isQuiet(m(13, 30), m(12), m(13, 30)))
        assertFalse(QuietHours.isQuiet(m(11, 59), m(12), m(13, 30)))
    }

    @Test fun `equal start and end means never quiet`() {
        assertFalse(QuietHours.isQuiet(m(8), m(8), m(8)))
    }

    @Test fun `epoch uses given timezone`() {
        val vn = ZoneId.of("Asia/Ho_Chi_Minh")
        val at23 = ZonedDateTime.of(2026, 12, 19, 23, 15, 0, 0, vn).toInstant().toEpochMilli()
        val at9 = ZonedDateTime.of(2026, 12, 19, 9, 0, 0, 0, vn).toInstant().toEpochMilli()
        assertTrue(QuietHours.isQuietAt(at23, m(22), m(6), vn))
        assertFalse(QuietHours.isQuietAt(at9, m(22), m(6), vn))
    }

    @Test fun `format`() {
        assertEquals("06:05", QuietHours.format(m(6, 5)))
        assertEquals("22:00", QuietHours.format(m(22)))
    }
}
