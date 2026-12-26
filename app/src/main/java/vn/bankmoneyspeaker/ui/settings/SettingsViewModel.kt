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
    fun setHideBankNotifications(v: Boolean) = launch { repo.setHideBankNotifications(v) }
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
        container.tts.preview(SpeechTextBuilder.build(1_500_000, TransactionType.CREDIT, "Ngân hàng", null, s.speechOptions))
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
        container.tts.preview(text)
    }

    // ------------------------------------------------------------------ added for the redesigned settings

    fun setAnnounceCredit(v: Boolean) = launch { repo.setAnnounceCredit(v) }
    fun setQuietDays(v: Set<Int>) = launch { repo.setQuietDays(v) }
    fun setQuietVibrate(v: Boolean) = launch { repo.setQuietVibrate(v) }

    /** Saves the whole quiet-hours screen at once ("Lưu thay đổi"). */
    fun saveQuiet(enabled: Boolean, start: Int, end: Int, days: Set<Int>, vibrate: Boolean) = launch {
        repo.setQuietEnabled(enabled); repo.setQuietStart(start); repo.setQuietEnd(end); repo.setQuietDays(days); repo.setQuietVibrate(vibrate)
    }

    /** Saves the appearance screen at once. */
    fun saveTheme(mode: String, darkStart: Int, darkEnd: Int, dynamic: Boolean) = launch {
        repo.setThemeMode(mode); repo.setDarkStart(darkStart); repo.setDarkEnd(darkEnd); repo.setDynamicColor(dynamic)
    }

    /** Values of the voice screen before "Lưu thay đổi". */
    data class VoiceDraft(
        val voice: String, val rate: Float, val volume: Float, val pitch: Float,
        val chime: Boolean, val bluetoothWake: Boolean, val boost: Boolean, val readDescription: Boolean, val readBank: Boolean
    ) {
        companion object {
            fun of(s: AppSettings) = VoiceDraft(s.ttsVoice, s.speechRate, s.volume, s.ttsPitch, s.chimeEnabled, s.bluetoothWake,
                s.boostVolume, s.readDescription, s.readBankName)
        }
    }

    fun saveVoice(d: VoiceDraft) = launch {
        repo.setTtsVoice(d.voice.ifBlank { null }); repo.setSpeechRate(d.rate); repo.setVolume(d.volume); repo.setTtsPitch(d.pitch)
        repo.setChimeEnabled(d.chime); repo.setBluetoothWake(d.bluetoothWake); repo.setBoostVolume(d.boost)
        repo.setReadDescription(d.readDescription); repo.setReadBankName(d.readBank)
    }

    /** Reads the sample sentence with not-yet-saved voice values. */
    fun previewDraft(d: VoiceDraft, amount: Long = 20_000) {
        val s = settings.value ?: AppSettings()
        container.tts.setVoice(d.voice.ifBlank { null })
        container.tts.setSpeechRate(d.rate)
        container.tts.setVolume(d.volume)
        container.tts.setPitch(d.pitch)
        container.tts.preview(SpeechTextBuilder.build(amount, TransactionType.CREDIT, (s.selectedBanks.firstOrNull() ?: s.monitoredBanks.firstOrNull())?.spokenName ?: "Ngân hàng",
            "Thanh toan don hang", s.speechOptions.copy(readBankName = d.readBank, readDescription = d.readDescription)))
    }

    /** Puts the saved voice back after previews that were not saved. */
    fun restoreSavedVoice() {
        val s = settings.value ?: return
        container.tts.setVoice(s.ttsVoice.ifBlank { null }); container.tts.setSpeechRate(s.speechRate)
        container.tts.setVolume(s.volume); container.tts.setPitch(s.ttsPitch)
    }

    /** Reads one template with sample values (Mẫu câu thông báo › Nghe thử). */
    fun previewTemplate(type: TransactionType, template: String) {
        val s = settings.value ?: AppSettings()
        val opts = if (type == TransactionType.DEBIT) s.speechOptions.copy(debitTemplate = template) else s.speechOptions.copy(creditTemplate = template)
        restoreSavedVoice()
        container.tts.preview(SpeechTextBuilder.build(if (type == TransactionType.DEBIT) 30_000 else 20_000, type,
            (s.selectedBanks.firstOrNull() ?: s.monitoredBanks.firstOrNull())?.spokenName ?: "Ngân hàng", "Thanh toan don hang", opts))
    }

    // ------------------------------------------------------------------ data management

    val transactionCount: StateFlow<Long> = container.transactionRepository.observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    /** Bytes on the phone: database (with its journal files) and settings. */
    data class Storage(val database: Long, val settings: Long) { val total: Long get() = database + settings }

    fun storage(): Storage {
        val ctx = getApplication<Application>()
        val db = ctx.getDatabasePath("bank_money_speaker.db")
        val dbBytes = listOf(db, java.io.File(db.path + "-wal"), java.io.File(db.path + "-shm")).sumOf { if (it.exists()) it.length() else 0L }
        val prefs = java.io.File(ctx.filesDir, "datastore").listFiles()?.sumOf { it.length() } ?: 0L
        return Storage(dbBytes, prefs)
    }

    /** Writes the voice backup to a file the user picked (Storage Access Framework, no permission needed). */
    fun exportVoice(uri: android.net.Uri, onDone: (Boolean) -> Unit) = launch {
        val s = settings.value ?: AppSettings()
        val ok = runCatching {
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use {
                it.write(VoiceBackup.encode(VoiceBackup.of(s)).toByteArray(Charsets.UTF_8))
            }
        }.isSuccess
        onDone(ok)
    }

    fun importVoice(uri: android.net.Uri, onDone: (Boolean) -> Unit) = launch {
        val text = runCatching {
            getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull()
        val backup = text?.let { VoiceBackup.decode(it) }
        if (backup != null) repo.restoreVoice(backup)
        onDone(backup != null)
    }

    /** Logged-in account (Cài đặt › Tài khoản). */
    val session = container.accountRepository.session
    fun logout() = launch { container.accountRepository.logout() }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
