package vn.bankmoneyspeaker.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.audio.AudioOutput
import vn.bankmoneyspeaker.audio.AudioOutputMonitor
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.parser.BankConfig
import vn.bankmoneyspeaker.speech.SpeechTextBuilder
import vn.bankmoneyspeaker.speech.TextToSpeechManager
import vn.bankmoneyspeaker.speech.VoiceOption

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as BankMoneySpeakerApp).container
    private val repo = container.settingsRepository

    val settings: StateFlow<AppSettings?> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setSpeakerEnabled(v: Boolean) = launch { repo.setSpeakerEnabled(v) }
    fun setChimeEnabled(v: Boolean) = launch { repo.setChimeEnabled(v) }
    fun setBoostVolume(v: Boolean) = launch { repo.setBoostVolume(v) }
    fun setThemeMode(v: String) = launch { repo.setThemeMode(v) }
    fun setDarkStart(v: Int) = launch { repo.setDarkStart(v) }
    fun setDarkEnd(v: Int) = launch { repo.setDarkEnd(v) }
    fun setDynamicColor(v: Boolean) = launch { repo.setDynamicColor(v) }
    fun setQuietEnabled(v: Boolean) = launch { repo.setQuietEnabled(v) }
    fun setQuietStart(v: Int) = launch { repo.setQuietStart(v) }
    fun setQuietEnd(v: Int) = launch { repo.setQuietEnd(v) }
    fun setNotificationSource(v: Boolean) = launch { repo.setNotificationSourceEnabled(v) }
    fun setSmsSource(v: Boolean) = launch { repo.setSmsSourceEnabled(v) }
    fun setSpeechRate(v: Float) = launch { repo.setSpeechRate(v) }
    fun setPitch(v: Float) = launch { repo.setTtsPitch(v) }

    /** Giọng tiếng Việt có trên máy (rỗng khi TTS chưa sẵn sàng). */
    val voices: StateFlow<List<VoiceOption>> = container.tts.voices

    /** Chọn giọng ([name] null = mặc định), lưu lại và đọc thử ngay bằng giọng đó. */
    fun selectVoice(name: String?, pitch: Float) {
        launch { repo.setTtsVoice(name) }
        container.tts.setVoice(name)
        previewVoice(pitch)
    }

    /** Đọc thử câu mẫu với giọng hiện tại và cao độ [pitch] (chưa cần lưu). */
    fun previewVoice(pitch: Float) {
        val s = settings.value ?: AppSettings()
        container.tts.setSpeechRate(s.speechRate)
        container.tts.setVolume(s.volume)
        container.tts.setPitch(pitch)
        container.tts.speak(SpeechTextBuilder.build(1_500_000, TransactionType.CREDIT, "Ngân hàng", null, s.speechOptions))
    }

    /** Thiết bị đang phát: loa điện thoại / loa Bluetooth / tai nghe. */
    val audioOutput: StateFlow<AudioOutput> = container.audioOutput.output
    fun setBluetoothWake(v: Boolean) = launch { repo.setBluetoothWake(v) }
    fun openBluetoothSettings() = AudioOutputMonitor.openBluetoothSettings(getApplication())
    fun refreshAudioOutput() = container.audioOutput.refresh()

    fun openVoiceDownload() = TextToSpeechManager.openInstallVoiceData(getApplication())
    fun setVolume(v: Float) = launch { repo.setVolume(v) }
    fun setReadDescription(v: Boolean) = launch { repo.setReadDescription(v) }
    fun setReadBankName(v: Boolean) = launch { repo.setReadBankName(v) }
    fun setAnnounceDebit(v: Boolean) = launch { repo.setAnnounceDebit(v) }
    fun setSpeakSuspected(v: Boolean) = launch { repo.setSpeakSuspected(v) }
    fun setDuplicateWindow(v: Int) = launch { repo.setDuplicateWindowMinutes(v) }
    fun setTemplates(credit: String, debit: String) = launch {
        repo.setCreditTemplate(credit.ifBlank { SpeechTextBuilder.DEFAULT_CREDIT_TEMPLATE })
        repo.setDebitTemplate(debit.ifBlank { SpeechTextBuilder.DEFAULT_DEBIT_TEMPLATE })
    }

    fun setBankSelected(id: String, selected: Boolean) = launch { repo.setBankSelected(id, selected) }
    fun saveBank(bank: BankConfig) = launch { repo.upsertBank(bank) }
    fun deleteBank(id: String) = launch { repo.removeBank(id) }
    fun resetBanks() = launch { repo.resetBanksToDefault() }
    fun setBankAuto(v: Boolean) = launch { repo.setBankAuto(v) }
    fun refreshInstalledBanks() = container.refreshInstalledBanks()

    fun clearHistory() = launch { container.transactionRepository.deleteAll() }

    /** Phát thử với cấu hình hiện tại (kể cả mẫu câu chưa lưu). */
    fun previewSpeech(rate: Float, volume: Float, creditTemplate: String) {
        val s = settings.value ?: AppSettings()
        val text = SpeechTextBuilder.build(
            1_500_000, TransactionType.CREDIT,
            s.selectedBanks.firstOrNull()?.spokenName ?: "Ngân hàng",
            "Thanh toan don hang 123",
            s.speechOptions.copy(creditTemplate = creditTemplate)
        )
        container.tts.setSpeechRate(rate)
        container.tts.setVolume(volume)
        container.tts.speak(text)
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
