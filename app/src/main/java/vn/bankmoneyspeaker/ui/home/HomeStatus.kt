package vn.bankmoneyspeaker.ui.home

import vn.bankmoneyspeaker.speech.TextToSpeechManager

/** Pill on the speaker card of the home screen. */
enum class SpeakerState(val label: String) {
    ACTIVE("Đang hoạt động"),
    OFF("Đang tắt"),
    NEEDS_ATTENTION("Cần kiểm tra")
}

/** Inputs of the home status, kept free of Android types so they can be unit tested. */
data class HealthInput(
    val speakerEnabled: Boolean,
    val notificationAccess: Boolean,
    val listenerConnected: Boolean,
    val tts: TextToSpeechManager.Status,
    /** SMS source on and built into this flavor. */
    val smsWanted: Boolean,
    val smsGranted: Boolean,
    val ignoringBatteryOptimization: Boolean,
    val monitoredBanks: Int
)

object HomeStatus {

    private fun ttsOk(s: TextToSpeechManager.Status) =
        s == TextToSpeechManager.Status.READY || s == TextToSpeechManager.Status.INITIALIZING || s == TextToSpeechManager.Status.NOT_INITIALIZED

    /** Problems that stop or may stop the speaker, most important first ("Hệ thống hoạt động tốt" when empty). */
    fun issues(h: HealthInput): List<String> = buildList {
        if (!h.notificationAccess) add("Chưa cấp quyền đọc thông báo")
        else if (!h.listenerConnected) add("Dịch vụ nhận thông báo chưa kết nối")
        if (!ttsOk(h.tts)) add("Giọng đọc tiếng Việt chưa sẵn sàng")
        if (h.smsWanted && !h.smsGranted) add("Chưa cấp quyền nhận SMS")
        if (h.monitoredBanks == 0) add("Chưa có app ngân hàng nào được theo dõi")
        if (!h.ignoringBatteryOptimization) add("Chưa tắt tối ưu hoá pin (có thể bị dừng khi chạy nền)")
    }

    /** Battery optimisation alone does not stop the speaker now, so it does not turn the pill orange. */
    fun speaker(h: HealthInput): SpeakerState = when {
        !h.speakerEnabled -> SpeakerState.OFF
        !h.notificationAccess || !h.listenerConnected || !ttsOk(h.tts) || h.monitoredBanks == 0 -> SpeakerState.NEEDS_ATTENTION
        else -> SpeakerState.ACTIVE
    }

    fun healthTitle(issues: List<String>): String = when (issues.size) {
        0 -> "Hệ thống hoạt động tốt"
        1 -> issues.first()
        else -> "${issues.size} mục cần kiểm tra"
    }

    /** "2 giao dịch · 2 ngân hàng" under today's total. */
    fun todayLine(count: Int, banks: Int): String =
        if (count == 0) "Chưa có giao dịch hôm nay" else "$count giao dịch · $banks ngân hàng"
}
