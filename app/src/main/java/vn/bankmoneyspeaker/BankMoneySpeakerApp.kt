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
import vn.bankmoneyspeaker.data.AppSettings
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
    val transactionRepository = TransactionRepository(database)
    val tts = TextToSpeechManager(context)
    val qrRepository = QrRepository(context, database)
    val posRepository = PosRepository(database)

    /** Bản cache cấu hình để service lọc package nhanh mà không phải đọc DataStore mỗi thông báo. */
    val settingsSnapshot: StateFlow<AppSettings?> = settingsRepository.settings
        .stateIn(appScope, SharingStarted.Eagerly, null)

    val processor = TransactionProcessor(settingsRepository, transactionRepository, tts, appScope, posRepository)

    init {
        // Đồng bộ tốc độ / âm lượng đọc với cấu hình.
        settingsRepository.settings.onEach {
            tts.setSpeechRate(it.speechRate)
            tts.setVolume(it.volume)
            tts.setChimeEnabled(it.chimeEnabled)
            tts.setBoostVolume(it.boostVolume)
        }.launchIn(appScope)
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
