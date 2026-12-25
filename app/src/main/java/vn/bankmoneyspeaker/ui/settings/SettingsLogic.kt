package vn.bankmoneyspeaker.ui.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.domain.QuietHours
import vn.bankmoneyspeaker.ui.theme.ThemeMode
import vn.bankmoneyspeaker.util.VietnameseText

/** Pure helpers of the settings screens (unit tested in SettingsLogicTest). */
object SettingsText {

    fun source(notification: Boolean, sms: Boolean, smsBuilt: Boolean): String = buildList {
        if (notification) add("Ứng dụng ngân hàng")
        if (sms && smsBuilt) add("SMS")
    }.joinToString(", ").ifEmpty { "Chưa bật nguồn nào" }

    fun duplicate(minutes: Int): String = "Kiểm tra trong $minutes phút"

    fun rate(v: Float): String = "%.1fx".format(java.util.Locale.US, v)

    fun voice(voiceLabel: String, rate: Float): String = "$voiceLabel · Tốc độ ${rate(rate)}"

    fun quiet(enabled: Boolean, start: Int, end: Int, days: Set<Int>): String =
        if (!enabled) "Đang tắt"
        else "${QuietHours.format(start)} – ${QuietHours.format(end)}" + if (days.size < 7) " · ${QuietHours.daysLabel(days)}" else ""

    fun theme(mode: ThemeMode): String = when (mode) {
        ThemeMode.DARK -> "Chế độ tối"
        ThemeMode.LIGHT -> "Chế độ sáng"
        ThemeMode.SYSTEM -> "Theo hệ thống"
        ThemeMode.AUTO_TIME -> "Theo lịch hẹn"
    }

    /** 12_400_000 -> "11,8 MB"; 900 -> "900 B". */
    fun bytes(n: Long): String = when {
        n < 1024 -> "$n B"
        n < 1024 * 1024 -> "%.1f KB".format(java.util.Locale.US, n / 1024.0).replace('.', ',')
        else -> "%.1f MB".format(java.util.Locale.US, n / 1024.0 / 1024.0).replace('.', ',')
    }

    /** 1248 -> "1.248". */
    fun count(n: Long): String = "%,d".format(java.util.Locale.US, n).replace(',', '.')

    /** Fill a template the way the speaker does, for the live preview ("{amount}" as digits for reading). */
    fun previewTemplate(template: String, amount: String, bank: String, description: String): String =
        template.replace("{amount}", amount).replace("{bank}", bank).replace("{description}", description).trim()
}

/** Settings search: diacritics and case ignored ("giong" finds "Giọng đọc"). */
object SettingsSearch {
    fun matches(query: String, vararg texts: String): Boolean {
        val q = VietnameseText.fold(query.trim())
        if (q.isEmpty()) return true
        return texts.any { VietnameseText.fold(it).contains(q) }
    }
}

/** Duplicate check windows offered by the sheet (minutes). */
val DuplicateWindows = listOf(1, 3, 5, 10, 15, 30)

/** "Sao lưu cài đặt giọng đọc": the voice part of the settings, as a small JSON file. */
@Serializable
data class VoiceBackup(
    val version: Int = 1,
    val ttsVoice: String = "",
    val speechRate: Float = 1f,
    val ttsPitch: Float = 1f,
    val volume: Float = 1f,
    val chimeEnabled: Boolean = true,
    val bluetoothWake: Boolean = true,
    val boostVolume: Boolean = true,
    val readDescription: Boolean = false,
    val readBankName: Boolean = false,
    val creditTemplate: String = "",
    val debitTemplate: String = ""
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

        fun of(s: AppSettings) = VoiceBackup(
            ttsVoice = s.ttsVoice, speechRate = s.speechRate, ttsPitch = s.ttsPitch, volume = s.volume,
            chimeEnabled = s.chimeEnabled, bluetoothWake = s.bluetoothWake, boostVolume = s.boostVolume,
            readDescription = s.readDescription, readBankName = s.readBankName,
            creditTemplate = s.creditTemplate, debitTemplate = s.debitTemplate
        )

        fun encode(b: VoiceBackup): String = json.encodeToString(serializer(), b)

        /** null when the file is not a voice backup of this app. Values out of range are clamped. */
        fun decode(text: String): VoiceBackup? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
            ?.takeIf { it.version == 1 }
            ?.let {
                it.copy(
                    speechRate = it.speechRate.coerceIn(0.5f, 2f),
                    ttsPitch = it.ttsPitch.coerceIn(0.5f, 2f),
                    volume = it.volume.coerceIn(0f, 1f)
                )
            }
    }
}
