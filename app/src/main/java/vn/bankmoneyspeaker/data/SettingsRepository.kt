package vn.bankmoneyspeaker.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import vn.bankmoneyspeaker.parser.BankCatalog
import vn.bankmoneyspeaker.parser.BankConfig
import vn.bankmoneyspeaker.parser.BankParser
import vn.bankmoneyspeaker.domain.QuietHours
import vn.bankmoneyspeaker.speech.SpeechTextBuilder
import vn.bankmoneyspeaker.speech.VoiceCatalog

data class AppSettings(
    val speakerEnabled: Boolean = true,
    val notificationSourceEnabled: Boolean = true,
    val smsSourceEnabled: Boolean = false,
    val selectedBankIds: Set<String> = emptySet(),
    /** true (mặc định): tự theo dõi mọi app ngân hàng trong danh mục có trên máy, không cần chọn tay. */
    val bankAuto: Boolean = true,
    /** App ngân hàng trong danh mục đang cài trên máy (InstalledBankDetector cập nhật). */
    val installedBankIds: Set<String> = emptySet(),
    /** Được sửa danh mục / chọn tay ngân hàng: chỉ bản debug của nhà phát triển. */
    val banksEditable: Boolean = false,
    val speechRate: Float = 1.0f,
    /** Giọng đọc (tên Voice của engine TTS); rỗng = giọng mặc định. */
    val ttsVoice: String = "",
    /** Cao độ giọng 0.5–2.0, 1.0 = bình thường. */
    val ttsPitch: Float = 1.0f,
    val volume: Float = 1.0f,
    val readDescription: Boolean = false,
    val readBankName: Boolean = false,
    val announceDebit: Boolean = false,
    /** Read money in aloud (Cài đặt › Nguồn giao dịch › Thông báo tiền vào). Off = save only. */
    val announceCredit: Boolean = true,
    val speakSuspectedDuplicates: Boolean = false,
    val creditTemplate: String = SpeechTextBuilder.DEFAULT_CREDIT_TEMPLATE,
    val debitTemplate: String = SpeechTextBuilder.DEFAULT_DEBIT_TEMPLATE,
    val duplicateWindowMinutes: Int = 3,
    /** Giờ im lặng: lưu nhưng không đọc trong khoảng [quietStart, quietEnd) (phút trong ngày). */
    val quietEnabled: Boolean = false,
    val quietStart: Int = QuietHours.DEFAULT_START,
    val quietEnd: Int = QuietHours.DEFAULT_END,
    /** Days the quiet hours repeat on (1 = Monday .. 7 = Sunday); all days by default (old behaviour). */
    val quietDays: Set<Int> = QuietHours.ALL_DAYS,
    /** During quiet hours, vibrate briefly when money comes in (instead of reading it). */
    val quietVibrate: Boolean = false,
    /** Giao diện: SYSTEM / LIGHT / DARK / AUTO_TIME (tối trong [darkStart, darkEnd)). */
    val themeMode: String = "SYSTEM",
    val darkStart: Int = 18 * 60,
    val darkEnd: Int = 6 * 60,
    /** Android 12+: lấy màu theo hình nền. */
    /** Off = the app's design colours (default); on = colours from the wallpaper (Android 12+). */
    val dynamicColor: Boolean = false,
    /** "Ting ting" trước khi đọc. */
    val chimeEnabled: Boolean = true,
    /** Phát im lặng ngắn trước khi đọc khi ra loa Bluetooth (loa hay mất tiếng đầu khi vừa thức dậy). */
    val bluetoothWake: Boolean = true,
    /** Tạm tăng âm lượng media lên tối đa khi báo, đọc xong trả lại. */
    val boostVolume: Boolean = true,
    /** Bán hàng: thời hạn QR (phút), 0 = không hết hạn (mặc định đã chốt). */
    val posQrExpiryMinutes: Int = 0,
    /** Bán hàng: QR mặc định kèm số tiền của đơn (khách vẫn có thể sinh QR không kèm tiền). */
    val posQrIncludeAmount: Boolean = true,
    /** Bán hàng: đơn đã thanh toán -> tự tạo đơn mới không định tiền + mở QR toàn màn hình. */
    val posAutoNext: Boolean = true,
    /** Remove the bank app's balance-change notification (pop-up, shade, lock screen) once read, so others cannot see it. */
    val hideBankNotifications: Boolean = true,
    /** Ids of archived sales sessions ("Kho lưu trữ"): hidden from the lists, nothing deleted. */
    val posArchivedSessions: Set<Long> = emptySet(),
    /** "Tự động lưu trữ": closed sessions older than [posAutoArchiveDays] days go to the archive. */
    val posAutoArchive: Boolean = false,
    val posAutoArchiveDays: Int = 90,
    val banks: List<BankConfig> = BankCatalog.defaults
) {
    /** Ngân hàng đang theo dõi để hiển thị: tự nhận = app đã cài; chọn tay = danh sách đã tích. */
    val selectedBanks: List<BankConfig> get() =
        if (bankAuto) banks.filter { it.id in installedBankIds } else banks.filter { it.id in selectedBankIds }

    /**
     * Ngân hàng được lọc nhận thông báo / SMS. Tự nhận = cả danh mục: app nào gửi được thông báo thì chắc chắn đã cài,
     * nên app ngân hàng vừa cài cũng được đọc ngay, không phải chờ mở lại app.
     */
    val monitoredBanks: List<BankConfig> get() = if (bankAuto) banks else selectedBanks
    val duplicateWindowMillis: Long get() = duplicateWindowMinutes.coerceIn(1, 60) * 60_000L

    val speechOptions: SpeechTextBuilder.Options
        get() = SpeechTextBuilder.Options(
            creditTemplate = creditTemplate,
            debitTemplate = debitTemplate,
            readBankName = readBankName,
            readDescription = readDescription
        )
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(
    context: Context,
    /** Bản phát hành: danh mục ngân hàng lấy cố định từ code, khách không sửa được. */
    private val banksEditable: Boolean = vn.bankmoneyspeaker.BuildConfig.DEBUG
) {

    private val dataStore = context.applicationContext.settingsDataStore
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val SPEAKER = booleanPreferencesKey("speaker_enabled")
        val NOTIFICATION = booleanPreferencesKey("notification_enabled")
        val SMS = booleanPreferencesKey("sms_enabled")
        val SELECTED_BANKS = stringSetPreferencesKey("selected_banks")
        val BANK_AUTO = booleanPreferencesKey("bank_auto")
        val INSTALLED_BANKS = stringSetPreferencesKey("installed_banks")
        val RATE = floatPreferencesKey("speech_rate")
        val VOLUME = floatPreferencesKey("volume")
        val READ_DESC = booleanPreferencesKey("read_description")
        val READ_BANK = booleanPreferencesKey("read_bank_name")
        val ANNOUNCE_DEBIT = booleanPreferencesKey("announce_debit")
        val ANNOUNCE_CREDIT = booleanPreferencesKey("announce_credit")
        val QUIET_DAYS = stringSetPreferencesKey("quiet_days")
        val QUIET_VIBRATE = booleanPreferencesKey("quiet_vibrate")
        val SPEAK_SUSPECTED = booleanPreferencesKey("speak_suspected")
        val CREDIT_TEMPLATE = stringPreferencesKey("credit_template")
        val DEBIT_TEMPLATE = stringPreferencesKey("debit_template")
        val DUP_WINDOW = intPreferencesKey("duplicate_window_minutes")
        val BANKS_JSON = stringPreferencesKey("banks_json")
        val QUIET_ON = booleanPreferencesKey("quiet_enabled")
        val QUIET_START = intPreferencesKey("quiet_start")
        val QUIET_END = intPreferencesKey("quiet_end")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DARK_START = intPreferencesKey("dark_start")
        val DARK_END = intPreferencesKey("dark_end")
        // New key: the old "dynamic_color" was on by default; everyone starts with the design colours again.
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_wallpaper")
        val CHIME = booleanPreferencesKey("chime_enabled")
        val TTS_VOICE = stringPreferencesKey("tts_voice")
        val BT_WAKE = booleanPreferencesKey("bluetooth_wake")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val BOOST = booleanPreferencesKey("boost_volume")
        val POS_EXPIRY = intPreferencesKey("pos_qr_expiry_minutes")
        val POS_INCLUDE_AMOUNT = booleanPreferencesKey("pos_qr_include_amount")
        val POS_AUTO_NEXT = booleanPreferencesKey("pos_auto_next")
        val HIDE_BANK_NOTIFS = booleanPreferencesKey("hide_bank_notifications")
        val POS_ARCHIVED = stringSetPreferencesKey("pos_archived_sessions")
        val POS_AUTO_ARCHIVE = booleanPreferencesKey("pos_auto_archive")
        val POS_AUTO_ARCHIVE_DAYS = androidx.datastore.preferences.core.intPreferencesKey("pos_auto_archive_days")
    }

    val settings: Flow<AppSettings> = dataStore.data.map { p -> p.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        val banks = if (!banksEditable) BankCatalog.defaults else this[Keys.BANKS_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<BankConfig>>(raw) }.getOrNull()
        }?.map { stored ->
            // Cấu hình đã lưu từ bản cũ: bổ sung brandname/đầu số mặc định mới (vd: Vietcombank 6167).
            val def = BankCatalog.defaults.firstOrNull { it.id == stored.id }
            if (def == null || stored.custom) stored
            else stored.copy(
                smsSenders = (stored.smsSenders + def.smsSenders).distinctBy { BankParser.normalizeSender(it) },
                verified = stored.verified || (def.verified && stored.packageNames == def.packageNames)
            )
        }?.let { stored ->
            // Ngân hàng mới nhà phát triển thêm vào danh mục luôn xuất hiện, kể cả khi đã lưu danh sách riêng.
            stored + BankCatalog.defaults.filter { def -> stored.none { it.id == def.id } }
        } ?: d.banks
        return AppSettings(
            speakerEnabled = this[Keys.SPEAKER] ?: d.speakerEnabled,
            notificationSourceEnabled = this[Keys.NOTIFICATION] ?: d.notificationSourceEnabled,
            smsSourceEnabled = this[Keys.SMS] ?: d.smsSourceEnabled,
            selectedBankIds = this[Keys.SELECTED_BANKS] ?: d.selectedBankIds,
            bankAuto = if (banksEditable) this[Keys.BANK_AUTO] ?: d.bankAuto else true,
            installedBankIds = this[Keys.INSTALLED_BANKS] ?: d.installedBankIds,
            banksEditable = banksEditable,
            speechRate = this[Keys.RATE] ?: d.speechRate,
            ttsVoice = this[Keys.TTS_VOICE] ?: d.ttsVoice,
            ttsPitch = this[Keys.TTS_PITCH] ?: d.ttsPitch,
            volume = this[Keys.VOLUME] ?: d.volume,
            readDescription = this[Keys.READ_DESC] ?: d.readDescription,
            readBankName = this[Keys.READ_BANK] ?: d.readBankName,
            announceDebit = this[Keys.ANNOUNCE_DEBIT] ?: d.announceDebit,
            announceCredit = this[Keys.ANNOUNCE_CREDIT] ?: d.announceCredit,
            quietDays = this[Keys.QUIET_DAYS]?.mapNotNull { it.toIntOrNull() }?.filter { it in 1..7 }?.toSet() ?: d.quietDays,
            quietVibrate = this[Keys.QUIET_VIBRATE] ?: d.quietVibrate,
            speakSuspectedDuplicates = this[Keys.SPEAK_SUSPECTED] ?: d.speakSuspectedDuplicates,
            creditTemplate = this[Keys.CREDIT_TEMPLATE] ?: d.creditTemplate,
            debitTemplate = this[Keys.DEBIT_TEMPLATE] ?: d.debitTemplate,
            duplicateWindowMinutes = this[Keys.DUP_WINDOW] ?: d.duplicateWindowMinutes,
            quietEnabled = this[Keys.QUIET_ON] ?: d.quietEnabled,
            quietStart = this[Keys.QUIET_START] ?: d.quietStart,
            quietEnd = this[Keys.QUIET_END] ?: d.quietEnd,
            themeMode = this[Keys.THEME_MODE] ?: d.themeMode,
            darkStart = this[Keys.DARK_START] ?: d.darkStart,
            darkEnd = this[Keys.DARK_END] ?: d.darkEnd,
            dynamicColor = this[Keys.DYNAMIC_COLOR] ?: d.dynamicColor,
            chimeEnabled = this[Keys.CHIME] ?: d.chimeEnabled,
            boostVolume = this[Keys.BOOST] ?: d.boostVolume,
            bluetoothWake = this[Keys.BT_WAKE] ?: d.bluetoothWake,
            posQrExpiryMinutes = this[Keys.POS_EXPIRY] ?: d.posQrExpiryMinutes,
            posQrIncludeAmount = this[Keys.POS_INCLUDE_AMOUNT] ?: d.posQrIncludeAmount,
            posAutoNext = this[Keys.POS_AUTO_NEXT] ?: d.posAutoNext,
            hideBankNotifications = this[Keys.HIDE_BANK_NOTIFS] ?: d.hideBankNotifications,
            posArchivedSessions = this[Keys.POS_ARCHIVED]?.mapNotNull { it.toLongOrNull() }?.toSet() ?: d.posArchivedSessions,
            posAutoArchive = this[Keys.POS_AUTO_ARCHIVE] ?: d.posAutoArchive,
            posAutoArchiveDays = this[Keys.POS_AUTO_ARCHIVE_DAYS] ?: d.posAutoArchiveDays,
            banks = banks
        )
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        dataStore.edit { block(it) }
    }

    suspend fun setSpeakerEnabled(v: Boolean) = edit { it[Keys.SPEAKER] = v }
    suspend fun setNotificationSourceEnabled(v: Boolean) = edit { it[Keys.NOTIFICATION] = v }
    suspend fun setHideBankNotifications(v: Boolean) = edit { it[Keys.HIDE_BANK_NOTIFS] = v }
    suspend fun setSmsSourceEnabled(v: Boolean) = edit { it[Keys.SMS] = v }
    suspend fun setSpeechRate(v: Float) = edit { it[Keys.RATE] = v.coerceIn(0.5f, 2.0f) }
    suspend fun setVolume(v: Float) = edit { it[Keys.VOLUME] = v.coerceIn(0f, 1f) }
    suspend fun setReadDescription(v: Boolean) = edit { it[Keys.READ_DESC] = v }
    suspend fun setReadBankName(v: Boolean) = edit { it[Keys.READ_BANK] = v }
    suspend fun setAnnounceDebit(v: Boolean) = edit { it[Keys.ANNOUNCE_DEBIT] = v }
    suspend fun setAnnounceCredit(v: Boolean) = edit { it[Keys.ANNOUNCE_CREDIT] = v }
    suspend fun setQuietDays(v: Set<Int>) = edit { it[Keys.QUIET_DAYS] = v.filter { d -> d in 1..7 }.map { d -> d.toString() }.toSet() }
    suspend fun setQuietVibrate(v: Boolean) = edit { it[Keys.QUIET_VIBRATE] = v }

    /** "Khôi phục cài đặt giọng đọc" from a backup file. */
    suspend fun restoreVoice(b: vn.bankmoneyspeaker.ui.settings.VoiceBackup) = edit {
        it[Keys.TTS_VOICE] = b.ttsVoice; it[Keys.RATE] = b.speechRate; it[Keys.TTS_PITCH] = b.ttsPitch; it[Keys.VOLUME] = b.volume
        it[Keys.CHIME] = b.chimeEnabled; it[Keys.BT_WAKE] = b.bluetoothWake; it[Keys.BOOST] = b.boostVolume
        it[Keys.READ_DESC] = b.readDescription; it[Keys.READ_BANK] = b.readBankName
        if (b.creditTemplate.isNotBlank()) it[Keys.CREDIT_TEMPLATE] = b.creditTemplate
        if (b.debitTemplate.isNotBlank()) it[Keys.DEBIT_TEMPLATE] = b.debitTemplate
    }
    suspend fun setSpeakSuspected(v: Boolean) = edit { it[Keys.SPEAK_SUSPECTED] = v }
    suspend fun setCreditTemplate(v: String) = edit { it[Keys.CREDIT_TEMPLATE] = v }
    suspend fun setDebitTemplate(v: String) = edit { it[Keys.DEBIT_TEMPLATE] = v }
    suspend fun setDuplicateWindowMinutes(v: Int) = edit { it[Keys.DUP_WINDOW] = v.coerceIn(1, 60) }

    suspend fun setQuietEnabled(v: Boolean) = edit { it[Keys.QUIET_ON] = v }
    suspend fun setQuietStart(v: Int) = edit { it[Keys.QUIET_START] = v.coerceIn(0, 1439) }
    suspend fun setQuietEnd(v: Int) = edit { it[Keys.QUIET_END] = v.coerceIn(0, 1439) }

    suspend fun setPosQrExpiryMinutes(v: Int) = edit { it[Keys.POS_EXPIRY] = v.coerceIn(0, 24 * 60) }
    suspend fun setPosQrIncludeAmount(v: Boolean) = edit { it[Keys.POS_INCLUDE_AMOUNT] = v }
    suspend fun setPosAutoNext(v: Boolean) = edit { it[Keys.POS_AUTO_NEXT] = v }
    suspend fun archiveSessions(ids: Collection<Long>) = edit { p ->
        p[Keys.POS_ARCHIVED] = (p[Keys.POS_ARCHIVED].orEmpty() + ids.map { it.toString() })
    }
    suspend fun restoreSession(id: Long) = edit { p -> p[Keys.POS_ARCHIVED] = p[Keys.POS_ARCHIVED].orEmpty() - id.toString() }
    suspend fun setPosAutoArchive(enabled: Boolean, days: Int) = edit {
        it[Keys.POS_AUTO_ARCHIVE] = enabled
        it[Keys.POS_AUTO_ARCHIVE_DAYS] = days
    }
    suspend fun setChimeEnabled(v: Boolean) = edit { it[Keys.CHIME] = v }
    suspend fun setTtsVoice(name: String?) = edit { it[Keys.TTS_VOICE] = name.orEmpty() }
    suspend fun setTtsPitch(v: Float) = edit { it[Keys.TTS_PITCH] = VoiceCatalog.clampPitch(v) }
    suspend fun setBoostVolume(v: Boolean) = edit { it[Keys.BOOST] = v }
    suspend fun setBluetoothWake(v: Boolean) = edit { it[Keys.BT_WAKE] = v }
    suspend fun setThemeMode(v: String) = edit { it[Keys.THEME_MODE] = v }
    suspend fun setDarkStart(v: Int) = edit { it[Keys.DARK_START] = v.coerceIn(0, 1439) }
    suspend fun setDarkEnd(v: Int) = edit { it[Keys.DARK_END] = v.coerceIn(0, 1439) }
    suspend fun setDynamicColor(v: Boolean) = edit { it[Keys.DYNAMIC_COLOR] = v }

    suspend fun setBankSelected(bankId: String, selected: Boolean) = edit { p ->
        val currentSet = p[Keys.SELECTED_BANKS] ?: emptySet()
        p[Keys.SELECTED_BANKS] = if (selected) currentSet + bankId else currentSet - bankId
    }

    /** Thêm mới hoặc cập nhật cấu hình ngân hàng (theo id). */
    suspend fun upsertBank(bank: BankConfig) {
        val banks = current().banks.toMutableList()
        val idx = banks.indexOfFirst { it.id == bank.id }
        if (idx >= 0) banks[idx] = bank else banks += bank
        edit { it[Keys.BANKS_JSON] = json.encodeToString(banks) }
    }

    suspend fun removeBank(bankId: String) {
        val banks = current().banks.filterNot { it.id == bankId }
        edit {
            it[Keys.BANKS_JSON] = json.encodeToString(banks)
            it[Keys.SELECTED_BANKS] = (it[Keys.SELECTED_BANKS] ?: emptySet()) - bankId
        }
    }

    suspend fun resetBanksToDefault() = edit { it.remove(Keys.BANKS_JSON) }

    suspend fun setBankAuto(v: Boolean) = edit { it[Keys.BANK_AUTO] = v }

    /** Ghi lại app ngân hàng đang cài (chỉ ghi khi thay đổi). */
    suspend fun setInstalledBanks(ids: Set<String>) = edit { if (it[Keys.INSTALLED_BANKS] != ids) it[Keys.INSTALLED_BANKS] = ids }
}
