package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.speech.TextToSpeechManager
import vn.bankmoneyspeaker.ui.home.HealthInput
import vn.bankmoneyspeaker.ui.home.HomeStatus
import vn.bankmoneyspeaker.ui.home.SpeakerState

class HomeStatusTest {
    private val ok = HealthInput(
        speakerEnabled = true, notificationAccess = true, listenerConnected = true, tts = TextToSpeechManager.Status.READY,
        smsWanted = false, smsGranted = false, ignoringBatteryOptimization = true, monitoredBanks = 2
    )

    @Test fun all_good() {
        assertEquals(SpeakerState.ACTIVE, HomeStatus.speaker(ok))
        assertTrue(HomeStatus.issues(ok).isEmpty())
        assertEquals("Hệ thống hoạt động tốt", HomeStatus.healthTitle(HomeStatus.issues(ok)))
    }

    @Test fun speaker_off_wins() {
        assertEquals(SpeakerState.OFF, HomeStatus.speaker(ok.copy(speakerEnabled = false, notificationAccess = false)))
    }

    @Test fun missing_permission_needs_attention() {
        val h = ok.copy(notificationAccess = false, listenerConnected = false)
        assertEquals(SpeakerState.NEEDS_ATTENTION, HomeStatus.speaker(h))
        assertEquals(listOf("Chưa cấp quyền đọc thông báo"), HomeStatus.issues(h))
        assertEquals("Chưa cấp quyền đọc thông báo", HomeStatus.healthTitle(HomeStatus.issues(h)))
    }

    @Test fun battery_only_is_an_issue_but_speaker_still_active() {
        val h = ok.copy(ignoringBatteryOptimization = false)
        assertEquals(SpeakerState.ACTIVE, HomeStatus.speaker(h))
        assertEquals(1, HomeStatus.issues(h).size)
    }

    @Test fun several_issues_and_sms() {
        val h = ok.copy(tts = TextToSpeechManager.Status.NO_ENGINE, smsWanted = true, smsGranted = false, monitoredBanks = 0)
        assertEquals(3, HomeStatus.issues(h).size)
        assertEquals("3 mục cần kiểm tra", HomeStatus.healthTitle(HomeStatus.issues(h)))
        assertEquals(SpeakerState.NEEDS_ATTENTION, HomeStatus.speaker(h))
        // Starting up is not a problem.
        assertEquals(SpeakerState.ACTIVE, HomeStatus.speaker(ok.copy(tts = TextToSpeechManager.Status.INITIALIZING)))
    }

    @Test fun today_line_like_the_design() {
        assertEquals("2 giao dịch · 2 ngân hàng", HomeStatus.todayLine(2, 2))
        assertEquals("Chưa có giao dịch hôm nay", HomeStatus.todayLine(0, 0))
    }
}
