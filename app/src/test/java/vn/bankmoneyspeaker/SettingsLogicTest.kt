package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.domain.QuietHours
import vn.bankmoneyspeaker.ui.settings.SettingsSearch
import vn.bankmoneyspeaker.ui.settings.SettingsText
import vn.bankmoneyspeaker.ui.settings.VoiceBackup
import vn.bankmoneyspeaker.ui.theme.ThemeMode

class SettingsLogicTest {
    private val weekdays = (1..5).toSet()

    @Test fun quiet_days_same_day_range() {
        // 12:00–14:00 on weekdays
        assertTrue(QuietHours.isQuietOn(1, 13 * 60, 12 * 60, 14 * 60, weekdays))
        assertFalse(QuietHours.isQuietOn(6, 13 * 60, 12 * 60, 14 * 60, weekdays))
        assertFalse(QuietHours.isQuietOn(1, 14 * 60, 12 * 60, 14 * 60, weekdays))
    }

    @Test fun quiet_days_overnight_belongs_to_start_day() {
        val start = 22 * 60; val end = 6 * 60 + 30
        assertTrue(QuietHours.isQuietOn(5, 23 * 60, start, end, weekdays))      // Friday night
        assertTrue(QuietHours.isQuietOn(6, 2 * 60, start, end, weekdays))       // Saturday 02:00 = Friday's night
        assertFalse(QuietHours.isQuietOn(6, 23 * 60, start, end, weekdays))     // Saturday night not selected
        assertFalse(QuietHours.isQuietOn(1, 2 * 60, start, end, weekdays))      // Monday 02:00 = Sunday's night
        assertTrue(QuietHours.isQuietOn(1, 2 * 60, start, end, setOf(7)))       // ...selected Sunday
        assertFalse(QuietHours.isQuietOn(3, 7 * 60, start, end, QuietHours.ALL_DAYS))
    }

    @Test fun quiet_all_days_matches_old_rule() {
        for (m in 0 until 1440 step 30) for (d in 1..7) {
            assertEquals(QuietHours.isQuiet(m, 22 * 60, 6 * 60), QuietHours.isQuietOn(d, m, 22 * 60, 6 * 60, QuietHours.ALL_DAYS))
        }
        assertFalse(QuietHours.isQuietOn(1, 60, 0, 360, emptySet()))
    }

    @Test fun days_label() {
        assertEquals("Hằng ngày", QuietHours.daysLabel(QuietHours.ALL_DAYS))
        assertEquals("T2 – T6", QuietHours.daysLabel(weekdays))
        assertEquals("Cuối tuần", QuietHours.daysLabel(setOf(6, 7)))
        assertEquals("T2, T4, CN", QuietHours.daysLabel(setOf(7, 1, 3)))
    }

    @Test fun summaries() {
        assertEquals("Ứng dụng ngân hàng, SMS", SettingsText.source(true, true, true))
        assertEquals("Ứng dụng ngân hàng", SettingsText.source(true, true, false))
        assertEquals("Chưa bật nguồn nào", SettingsText.source(false, false, true))
        assertEquals("Kiểm tra trong 3 phút", SettingsText.duplicate(3))
        assertEquals("Mặc định của máy · Tốc độ 1.0x", SettingsText.voice("Mặc định của máy", 1f))
        assertEquals("00:00 – 06:00", SettingsText.quiet(true, 0, 360, QuietHours.ALL_DAYS))
        assertEquals("22:00 – 06:30 · T2 – T6", SettingsText.quiet(true, 1320, 390, weekdays))
        assertEquals("Đang tắt", SettingsText.quiet(false, 0, 360, QuietHours.ALL_DAYS))
        assertEquals("Chế độ tối", SettingsText.theme(ThemeMode.DARK))
        assertEquals("11,8 MB", SettingsText.bytes(12_400_000))
        assertEquals("900 B", SettingsText.bytes(900))
        assertEquals("1.248", SettingsText.count(1248))
        assertEquals("Bạn vừa nhận được 20.000 đồng", SettingsText.previewTemplate("Bạn vừa nhận được {amount} đồng", "20.000", "VCB", ""))
        assertEquals("VCB: +20.000 Thanh toán", SettingsText.previewTemplate("{bank}: +{amount} {description}", "20.000", "VCB", "Thanh toán"))
    }

    @Test fun search_ignores_diacritics() {
        assertTrue(SettingsSearch.matches("giong", "Giọng đọc", "Mặc định"))
        assertTrue(SettingsSearch.matches("BLUETOOTH", "Loa Bluetooth"))
        assertTrue(SettingsSearch.matches("", "anything"))
        assertFalse(SettingsSearch.matches("pin", "Giọng đọc", "Tốc độ"))
    }

    @Test fun voice_backup_round_trip_and_bad_files() {
        val s = AppSettings(speechRate = 1.3f, ttsVoice = "vi-vn-x-gft-local", creditTemplate = "Nhận {amount}", readBankName = true)
        val text = VoiceBackup.encode(VoiceBackup.of(s))
        val back = VoiceBackup.decode(text)!!
        assertEquals(1.3f, back.speechRate, 0.0001f)
        assertEquals("vi-vn-x-gft-local", back.ttsVoice)
        assertEquals("Nhận {amount}", back.creditTemplate)
        assertTrue(back.readBankName)
        assertNull(VoiceBackup.decode("hello"))
        assertNull(VoiceBackup.decode("{\"version\": 9}"))
        assertEquals(2f, VoiceBackup.decode("{\"version\":1,\"speechRate\":9}")!!.speechRate, 0f)
    }
}
