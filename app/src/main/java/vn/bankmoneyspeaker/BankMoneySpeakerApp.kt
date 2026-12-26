package vn.bankmoneyspeaker

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import vn.bankmoneyspeaker.audio.AudioOutputMonitor
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.data.CashFlowRepository
import vn.bankmoneyspeaker.parser.InstalledBankDetector
import vn.bankmoneyspeaker.data.SettingsRepository
import vn.bankmoneyspeaker.data.TransactionRepository
import vn.bankmoneyspeaker.data.PosRepository
import vn.bankmoneyspeaker.data.QrRepository
import vn.bankmoneyspeaker.data.db.AppDatabase
import vn.bankmoneyspeaker.domain.TransactionProcessor
import vn.bankmoneyspeaker.speech.TextToSpeechManager

/** Dependency container thủ công (không cần thư viện DI). */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase = AppDatabase.create(context)
    val settingsRepository = SettingsRepository(context)
    /** App accounts and login session (docs/AUTH_DESIGN.md). */
    val accountRepository = vn.bankmoneyspeaker.auth.AccountRepository(context, appScope)
    val transactionRepository = TransactionRepository(database)
    val tts = TextToSpeechManager(context)
    /** Thiết bị đang phát (loa máy / loa Bluetooth / tai nghe). */
    val audioOutput = AudioOutputMonitor(context)
    private val bankDetector = InstalledBankDetector(context)

    /** Dò lại app ngân hàng đã cài (khi mở app / quay lại màn hình) và lưu nếu có thay đổi. */
    fun refreshInstalledBanks() {
        appScope.launch {
            val s = settingsRepository.current()
            settingsRepository.setInstalledBanks(bankDetector.detect(s.banks))
        }
    }
    val qrRepository = QrRepository(context, database)
    val posRepository = PosRepository(database)
    val cashFlowRepository = CashFlowRepository(database, posRepository)

    /** Bản cache cấu hình để service lọc package nhanh mà không phải đọc DataStore mỗi thông báo. */
    val settingsSnapshot: StateFlow<AppSettings?> = settingsRepository.settings
        .stateIn(appScope, SharingStarted.Eagerly, null)

    val processor = TransactionProcessor(settingsRepository, transactionRepository, tts, appScope, posRepository, cashFlowRepository,
        quietAlert = { vibrateShort(context) })

    init {
        // Đồng bộ tốc độ / âm lượng đọc với cấu hình.
        settingsRepository.settings.onEach {
            tts.setSpeechRate(it.speechRate)
            tts.setPitch(it.ttsPitch)
            tts.setVoice(it.ttsVoice)
            tts.setVolume(it.volume)
            tts.setChimeEnabled(it.chimeEnabled)
            tts.setBoostVolume(it.boostVolume)
            tts.setBluetoothWake(it.bluetoothWake)
        }.launchIn(appScope)
        audioOutput.output.onEach { tts.setBluetoothOutput(it.isBluetooth) }.launchIn(appScope)
        refreshInstalledBanks()
    }
}

class BankMoneySpeakerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Two short pulses (money in during quiet hours). */
private fun vibrateShort(context: android.content.Context) {
    val pattern = longArrayOf(0, 120, 120, 120)
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        val vm = context.getSystemService(android.os.VibratorManager::class.java) ?: return
        vm.defaultVibrator.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
    } else {
        @Suppress("DEPRECATION")
        val v = context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator ?: return
        v.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
    }
}
