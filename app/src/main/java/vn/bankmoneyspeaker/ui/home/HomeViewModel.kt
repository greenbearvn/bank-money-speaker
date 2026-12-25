package vn.bankmoneyspeaker.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.audio.AudioOutput
import vn.bankmoneyspeaker.audio.OutputKind
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.data.db.DailySummary
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.service.ListenerStatus
import vn.bankmoneyspeaker.sms.SmsFeature
import vn.bankmoneyspeaker.speech.SpeechTextBuilder
import vn.bankmoneyspeaker.speech.TextToSpeechManager
import vn.bankmoneyspeaker.ui.common.DayRange
import vn.bankmoneyspeaker.ui.common.SystemSettings

data class PermissionState(
    val notificationAccess: Boolean = false,
    val sms: Boolean = false,
    val ignoringBatteryOptimization: Boolean = false
)

data class HomeUiState(
    val settings: AppSettings = AppSettings(),
    val ttsStatus: TextToSpeechManager.Status = TextToSpeechManager.Status.NOT_INITIALIZED,
    val listenerConnected: Boolean = false,
    val permissions: PermissionState = PermissionState(),
    val smsBuiltIn: Boolean = SmsFeature.isBuiltIn,
    val todayTotal: Long = 0,
    val todayCount: Int = 0,
    val todayBanks: Int = 0,
    val latest: TransactionEntity? = null,
    /** Thiết bị đang phát tiếng báo. */
    val output: AudioOutput = AudioOutput(OutputKind.SPEAKER)
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as BankMoneySpeakerApp).container
    private val permissions = MutableStateFlow(PermissionState())
    private val todayStart = MutableStateFlow(DayRange.startOfDay())

    private val summary = todayStart.flatMapLatest { start ->
        container.transactionRepository.observeCreditSummary(start, DayRange.endOfDay(start) + 1)
    }

    val state: StateFlow<HomeUiState> = combine(
        container.settingsRepository.settings,
        container.tts.status,
        ListenerStatus.connected,
        permissions,
        combine(summary, container.transactionRepository.observeLatest(), container.audioOutput.output) { s: DailySummary, l: TransactionEntity?, o: AudioOutput -> Triple(s, l, o) }
    ) { settings, tts, connected, perms, (sum, latest, output) ->
        HomeUiState(
            output = output,
            settings = settings,
            ttsStatus = tts,
            listenerConnected = connected,
            permissions = perms,
            todayTotal = sum.total ?: 0L,
            todayCount = sum.count,
            todayBanks = sum.banks,
            latest = latest
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Gọi khi màn hình resume (người dùng có thể vừa cấp quyền trong Cài đặt hệ thống). */
    fun refresh() {
        val ctx = getApplication<Application>()
        permissions.value = PermissionState(
            notificationAccess = ListenerStatus.isPermissionGranted(ctx),
            sms = SmsFeature.hasPermission(ctx),
            ignoringBatteryOptimization = SystemSettings.isIgnoringBatteryOptimizations(ctx)
        )
        todayStart.value = DayRange.startOfDay()
        container.audioOutput.refresh()
        container.refreshInstalledBanks()
    }

    fun setSpeakerEnabled(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setSpeakerEnabled(enabled)
    }

    fun testSpeak() {
        val s = state.value.settings
        val text = SpeechTextBuilder.build(
            500_000, TransactionType.CREDIT,
            s.selectedBanks.firstOrNull()?.spokenName ?: "ngân hàng",
            "Thanh toan don hang 123", s.speechOptions
        )
        container.tts.setSpeechRate(s.speechRate)
        container.tts.setVolume(s.volume)
        container.tts.preview(text)
    }

    fun recheckTts() = container.tts.recheck()
}
