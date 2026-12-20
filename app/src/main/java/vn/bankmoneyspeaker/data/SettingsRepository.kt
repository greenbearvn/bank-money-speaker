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

data class AppSettings(
    val speakerEnabled: Boolean = true,
    val notificationSourceEnabled: Boolean = true,
    val smsSourceEnabled: Boolean = false,
    val selectedBankIds: Set<String> = emptySet(),
    val speechRate: Float = 1.0f,
    val volume: Float = 1.0f,
    val readDescription: Boolean = false,
    val readBankName: Boolean = false,
    val announceDebit: Boolean = false,
    val speakSuspectedDuplicates: Boolean = false,
    val creditTemplate: String = SpeechTextBuilder.DEFAULT_CREDIT_TEMPLATE,
    val debitTemplate: String = SpeechTextBuilder.DEFAULT_DEBIT_TEMPLATE,
    val duplicateWindowMinutes: Int = 3,
    /** Giờ im lặng: lưu nhưng không đọc trong khoảng [quietStart, quietEnd) (phút trong ngày). */
    val quietEnabled: Boolean = false,
    val quietStart: Int = QuietHours.DEFAULT_START,
    val quietEnd: Int = QuietHours.DEFAULT_END,
    /** Giao diện: SYSTEM / LIGHT / DARK / AUTO_TIME (tối trong [darkStart, darkEnd)). */
    val themeMode: String = "SYSTEM",
    val darkStart: Int = 18 * 60,
    val darkEnd: Int = 6 * 60,
    /** Android 12+: lấy màu theo hình nền. */
    val dynamicColor: Boolean = true,
    /** "Ting ting" trước khi đọc. */
    val chimeEnabled: Boolean = true,
    /** Tạm tăng âm lượng media lên tối đa khi báo, đọc xong trả lại. */
    val boostVolume: Boolean = true,
    /** Bán hàng: thời hạn QR (phút), 0 = không hết hạn (mặc định đã chốt). */
    val posQrExpiryMinutes: Int = 0,
    /** Bán hàng: QR mặc định kèm số tiền của đơn (khách vẫn có thể sinh QR không kèm tiền). */
    val posQrIncludeAmount: Boolean = true,
    /** Bán hàng: đơn đã thanh toán -> tự tạo đơn mới không định tiền + mở QR toàn màn hình. */
    val posAutoNext: Boolean = true,
    val banks: List<BankConfig> = BankCatalog.defaults
) {
    val selectedBanks: List<BankConfig> get() = banks.filter { it.id in selectedBankIds }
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

class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.settingsDataStore
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val SPEAKER = booleanPreferencesKey("speaker_enabled")
        val NOTIFICATION = booleanPreferencesKey("notification_enabled")
        val SMS = booleanPreferencesKey("sms_enabled")
        val SELECTED_BANKS = stringSetPreferencesKey("selected_banks")
        val RATE = floatPreferencesKey("speech_rate")
        val VOLUME = floatPreferencesKey("volume")
        val READ_DESC = booleanPreferencesKey("read_description")
        val READ_BANK = booleanPreferencesKey("read_bank_name")
        val ANNOUNCE_DEBIT = booleanPreferencesKey("announce_debit")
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
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val CHIME = booleanPreferencesKey("chime_enabled")
        val BOOST = booleanPreferencesKey("boost_volume")
        val POS_EXPIRY = intPreferencesKey("pos_qr_expiry_minutes")
        val POS_INCLUDE_AMOUNT = booleanPreferencesKey("pos_qr_include_amount")
        val POS_AUTO_NEXT = booleanPreferencesKey("pos_auto_next")
    }

    val settings: Flow<AppSettings> = dataStore.data.map { p -> p.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        val banks = this[Keys.BANKS_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<BankConfig>>(raw) }.getOrNull()
        }?.map { stored ->
            // Cấu hình đã lưu từ bản cũ: bổ sung brandname/đầu số mặc định mới (vd: Vietcombank 6167).
            val def = BankCatalog.defaults.firstOrNull { it.id == stored.id }
            if (def == null || stored.custom) stored
            else stored.copy(smsSenders = (stored.smsSenders + def.smsSenders).distinctBy { BankParser.normalizeSender(it) })
        } ?: d.banks
        return AppSettings(
            speakerEnabled = this[Keys.SPEAKER] ?: d.speakerEnabled,
            notificationSourceEnabled = this[Keys.NOTIFICATION] ?: d.notificationSourceEnabled,
            smsSourceEnabled = this[Keys.SMS] ?: d.smsSourceEnabled,
            selectedBankIds = this[Keys.SELECTED_BANKS] ?: d.selectedBankIds,
            speechRate = this[Keys.RATE] ?: d.speechRate,
            volume = this[Keys.VOLUME] ?: d.volume,
            readDescription = this[Keys.READ_DESC] ?: d.readDescription,
            readBankName = this[Keys.READ_BANK] ?: d.readBankName,
            announceDebit = this[Keys.ANNOUNCE_DEBIT] ?: d.announceDebit,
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
            posQrExpiryMinutes = this[Keys.POS_EXPIRY] ?: d.posQrExpiryMinutes,
            posQrIncludeAmount = this[Keys.POS_INCLUDE_AMOUNT] ?: d.posQrIncludeAmount,
            posAutoNext = this[Keys.POS_AUTO_NEXT] ?: d.posAutoNext,
            banks = banks
        )
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        dataStore.edit { block(it) }
    }

    suspend fun setSpeakerEnabled(v: Boolean) = edit { it[Keys.SPEAKER] = v }
    suspend fun setNotificationSourceEnabled(v: Boolean) = edit { it[Keys.NOTIFICATION] = v }
    suspend fun setSmsSourceEnabled(v: Boolean) = edit { it[Keys.SMS] = v }
    suspend fun setSpeechRate(v: Float) = edit { it[Keys.RATE] = v.coerceIn(0.5f, 2.0f) }
    suspend fun setVolume(v: Float) = edit { it[Keys.VOLUME] = v.coerceIn(0f, 1f) }
    suspend fun setReadDescription(v: Boolean) = edit { it[Keys.READ_DESC] = v }
    suspend fun setReadBankName(v: Boolean) = edit { it[Keys.READ_BANK] = v }
    suspend fun setAnnounceDebit(v: Boolean) = edit { it[Keys.ANNOUNCE_DEBIT] = v }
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
    suspend fun setChimeEnabled(v: Boolean) = edit { it[Keys.CHIME] = v }
    suspend fun setBoostVolume(v: Boolean) = edit { it[Keys.BOOST] = v }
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
}
