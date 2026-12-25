package vn.bankmoneyspeaker.speech

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.util.AppLog
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * [SpeechManager] dùng chung cho cả app (một instance trong AppContainer). Quản lý Android TextToSpeech:
 *  - Chỉ một engine TextToSpeech cho cả app, không tạo theo từng giao dịch; chỉ giữ application context.
 *  - Khởi tạo bất đồng bộ (lazy), kiểm tra hỗ trợ tiếng Việt vi-VN.
 *  - Hàng đợi: luôn dùng QUEUE_ADD -> không ngắt câu đang đọc khi có giao dịch mới.
 *    Câu đến trước khi TTS sẵn sàng được giữ trong [pending] và phát khi khởi tạo xong.
 *  - Điều chỉnh tốc độ đọc, âm lượng (KEY_PARAM_VOLUME).
 *  - Giải phóng TTS (shutdown) khi không còn màn hình nào dùng và đã rảnh [IDLE_RELEASE_MS].
 */
class TextToSpeechManager(context: Context) : SpeechManager {

    enum class Status { NOT_INITIALIZED, INITIALIZING, READY, LANGUAGE_MISSING_DATA, LANGUAGE_NOT_SUPPORTED, NO_ENGINE, ERROR }

    private data class Request(val text: String, val utteranceId: String, val onDone: ((Boolean) -> Unit)?)

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _status = MutableStateFlow(Status.NOT_INITIALIZED)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    /** Giọng tiếng Việt chạy trên máy (không cần mạng) của engine đang dùng; rỗng khi TTS chưa sẵn sàng. */
    val voices: StateFlow<List<VoiceOption>> = _voices.asStateFlow()

    // Chỉ truy cập trên main thread.
    private var tts: TextToSpeech? = null
    private val pending = ArrayDeque<Request>()
    private var uiUsers = 0
    private var speaking = 0

    private val callbacks = ConcurrentHashMap<String, (Boolean) -> Unit>()
    private val previews = PreviewGate()

    @Volatile private var speechRate = 1.0f
    @Volatile private var pitch = VoiceCatalog.DEFAULT_PITCH
    /** Tên giọng đã chọn (android.speech.tts.Voice.name), null = giọng mặc định của engine. */
    @Volatile private var voiceName: String? = null
    @Volatile private var volume = 1.0f
    /** Phát tiếng "ting ting" trước mỗi câu đọc. */
    @Volatile private var chimeEnabled = true
    /** Đang phát qua loa Bluetooth (AudioOutputMonitor cập nhật). */
    @Volatile private var bluetoothOutput = false
    /** Phát một đoạn im lặng trước lượt đọc khi ra loa Bluetooth, để loa thức dậy, không mất tiếng đầu. */
    @Volatile private var bluetoothWake = true
    /** Tạm đẩy âm lượng media lên tối đa khi báo, trả lại như cũ sau khi đọc xong. */
    @Volatile private var boostVolume = true
    private var savedMusicVolume: Int? = null
    private var chimeRegistered = false

    private val focusRequest: AudioFocusRequest =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(AUDIO_ATTRIBUTES)
            .build()

    private val idleRelease = Runnable {
        if (uiUsers == 0 && speaking == 0 && pending.isEmpty()) shutdownInternal()
    }

    /** Màn hình UI gọi khi hiển thị (để TTS sẵn sàng, hiển thị trạng thái). */
    fun acquire() = mainHandler.post {
        uiUsers++
        mainHandler.removeCallbacks(idleRelease)
        ensureInitialized()
    }

    /** Màn hình UI gọi khi ẩn. */
    fun release() = mainHandler.post {
        uiUsers = (uiUsers - 1).coerceAtLeast(0)
        scheduleIdleRelease()
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.5f, 2.0f)
        mainHandler.post { tts?.setSpeechRate(speechRate) }
    }

    /** Cao độ giọng: thấp hơn 1 nghe trầm hơn, cao hơn 1 nghe thanh hơn. */
    fun setPitch(p: Float) {
        val v = VoiceCatalog.clampPitch(p)
        if (v == pitch) return
        pitch = v
        mainHandler.post { tts?.setPitch(pitch) }
    }

    /** Chọn giọng đọc; null hoặc giọng không còn trên máy = giọng mặc định. */
    fun setVoice(name: String?) {
        val v = name?.takeIf { it.isNotBlank() }
        if (v == voiceName) return
        voiceName = v
        mainHandler.post { if (_status.value == Status.READY) applyVoice() }
    }

    fun setChimeEnabled(v: Boolean) { chimeEnabled = v }
    fun setBluetoothOutput(v: Boolean) { bluetoothOutput = v }
    fun setBluetoothWake(v: Boolean) { bluetoothWake = v }
    fun setBoostVolume(v: Boolean) { boostVolume = v }

    fun setVolume(v: Float) {
        volume = v.coerceIn(0f, 1f)
    }

    /** "Nghe thử": vào cùng hàng đợi, nhưng bỏ qua nếu một câu nghe thử khác còn đang chờ / đang đọc. */
    override fun preview(text: String): Boolean {
        if (text.isBlank() || previews.busy) return false
        mainHandler.post {
            val id = previews.tryStart(PreviewGate.PREFIX + System.nanoTime()) ?: return@post
            speak(text, id)
        }
        return true
    }

    /** Thêm câu vào hàng đợi phát. [onDone] được gọi với true khi đọc xong, false nếu lỗi. */
    override fun speak(text: String, utteranceId: String, onDone: ((Boolean) -> Unit)?) {
        if (text.isBlank()) {
            onDone?.invoke(false); return
        }
        mainHandler.post {
            mainHandler.removeCallbacks(idleRelease)
            when (_status.value) {
                Status.READY -> doSpeak(Request(text, utteranceId, onDone))
                Status.NOT_INITIALIZED, Status.INITIALIZING -> {
                    pending.addLast(Request(text, utteranceId, onDone))
                    ensureInitialized()
                }
                Status.ERROR, Status.NO_ENGINE -> {
                    // Thử khởi tạo lại một lần.
                    pending.addLast(Request(text, utteranceId, onDone))
                    shutdownInternal()
                    ensureInitialized()
                }
                Status.LANGUAGE_MISSING_DATA, Status.LANGUAGE_NOT_SUPPORTED -> {
                    // Kiểm tra lại: người dùng có thể vừa cài giọng tiếng Việt.
                    if (applyVietnamese()) doSpeak(Request(text, utteranceId, onDone))
                    else { previews.finished(utteranceId); onDone?.invoke(false) }
                }
            }
        }
    }

    /** Khởi tạo lại để kiểm tra giọng đọc sau khi người dùng cài dữ liệu TTS. */
    fun recheck() = mainHandler.post {
        shutdownInternal()
        ensureInitialized()
    }

    /** Các engine đã thử trong lượt khởi tạo hiện tại (để thử engine khác khi engine mặc định lỗi). */
    private val triedEngines = mutableSetOf<String?>()

    private fun ensureInitialized() {
        if (tts != null) return
        triedEngines.clear()
        // Ưu tiên Google TTS nếu đã cài (một số engine như của Xiaomi từ chối app bên thứ ba).
        startEngine(if (isInstalled(GOOGLE_TTS)) GOOGLE_TTS else null)
    }

    private fun startEngine(enginePackage: String?) {
        _status.value = Status.INITIALIZING
        triedEngines += enginePackage
        tts = if (enginePackage == null) {
            TextToSpeech(appContext) { result -> mainHandler.post { onInit(result) } }
        } else {
            TextToSpeech(appContext, { result -> mainHandler.post { onInit(result) } }, enginePackage)
        }
    }

    /** Thử engine tiếp theo chưa dùng. Trả về true nếu đã bắt đầu khởi tạo engine khác. */
    private fun tryNextEngine(current: TextToSpeech): Boolean {
        // Engine mặc định của hệ thống (khi khởi tạo không chỉ định package) cũng tính là đã thử.
        if (null in triedEngines) runCatching { current.defaultEngine }.getOrNull()?.let { triedEngines += it }
        val candidates = runCatching { current.engines.map { it.name } }.getOrDefault(emptyList())
            .sortedByDescending { it == GOOGLE_TTS }
        val next = candidates.firstOrNull { it !in triedEngines } ?: return false
        AppLog.w("TTS: thử engine khác: $next")
        runCatching { current.shutdown() }
        tts = null
        startEngine(next)
        return true
    }

    private fun isInstalled(pkg: String): Boolean = runCatching {
        appContext.packageManager.getPackageInfo(pkg, 0); true
    }.getOrDefault(false)

    private fun onInit(result: Int) {
        val engine = tts ?: return
        if (result != TextToSpeech.SUCCESS) {
            if (tryNextEngine(engine)) return
            val noEngine = runCatching { engine.engines.isEmpty() }.getOrDefault(false)
            AppLog.w("TTS init failed: $result, engines=${runCatching { engine.engines.map { it.name } }.getOrNull()}")
            _status.value = if (noEngine) Status.NO_ENGINE else Status.ERROR
            failPending()
            return
        }
        engine.setAudioAttributes(AUDIO_ATTRIBUTES)
        engine.setSpeechRate(speechRate)
        engine.setPitch(pitch)
        engine.setOnUtteranceProgressListener(progressListener)
        registerChime(engine)
        if (applyVietnamese()) {
            while (pending.isNotEmpty()) doSpeak(pending.removeFirst())
        } else {
            // Engine này không có tiếng Việt -> thử engine khác (nếu có) trước khi báo lỗi.
            if (tryNextEngine(engine)) return
            failPending()
        }
        scheduleIdleRelease()
    }

    private fun applyVietnamese(): Boolean {
        val engine = tts ?: return false
        val r = runCatching { engine.setLanguage(VIETNAMESE) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        _status.value = when (r) {
            TextToSpeech.LANG_MISSING_DATA -> Status.LANGUAGE_MISSING_DATA
            TextToSpeech.LANG_NOT_SUPPORTED -> Status.LANGUAGE_NOT_SUPPORTED
            else -> Status.READY
        }
        if (_status.value == Status.READY) {
            refreshVoices(engine)
            applyVoice()
        }
        return _status.value == Status.READY
    }

    private fun refreshVoices(engine: TextToSpeech) {
        val all = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
        _voices.value = VoiceCatalog.options(all.map {
            VoiceInfo(
                name = it.name,
                language = it.locale.language,
                networkRequired = it.isNetworkConnectionRequired,
                notInstalled = it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true
            )
        })
    }

    /** Áp giọng đã chọn; giọng không có / chưa tải thì giữ giọng tiếng Việt mặc định (setLanguage). */
    private fun applyVoice() {
        val engine = tts ?: return
        val wanted = VoiceCatalog.resolve(voiceName, _voices.value)
            ?.takeIf { name -> _voices.value.none { it.name == name && it.needsDownload } }
        val voice = wanted?.let { name -> runCatching { engine.voices?.firstOrNull { it.name == name } }.getOrNull() }
        if (voice != null) {
            if (runCatching { engine.voice?.name }.getOrNull() == voice.name) return
            if (runCatching { engine.setVoice(voice) }.getOrDefault(TextToSpeech.ERROR) == TextToSpeech.SUCCESS) return
            AppLog.w("TTS: không chọn được giọng ${voice.name}, dùng giọng mặc định")
        }
        runCatching { engine.setLanguage(VIETNAMESE) }
    }

    private fun doSpeak(req: Request) {
        val engine = tts ?: run { previews.finished(req.utteranceId); req.onDone?.invoke(false); return }
        req.onDone?.let { callbacks[req.utteranceId] = it }
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume)
        }
        if (speaking == 0) {
            boostIfEnabled()
            audioManager.requestAudioFocus(focusRequest)
            // Loa Bluetooth hay "ngủ" khi rảnh và nuốt mất nửa giây đầu: phát im lặng trước, cùng hàng đợi.
            if (bluetoothOutput && bluetoothWake) {
                engine.playSilentUtterance(BLUETOOTH_WAKE_MS, TextToSpeech.QUEUE_ADD, req.utteranceId + WAKE_SUFFIX)
            }
        }
        // "Ting ting" cùng hàng đợi với câu đọc -> luôn phát ngay trước câu, không chồng tiếng.
        // Không đếm earcon vào [speaking]: một số engine không báo onDone cho earcon. Chuông nằm trước câu đọc
        // trong cùng hàng đợi nên khi câu đọc xong thì chuông chắc chắn đã xong.
        if (chimeEnabled && chimeRegistered) {
            engine.playEarcon(EARCON, TextToSpeech.QUEUE_ADD, params, req.utteranceId + CHIME_SUFFIX)
        }
        speaking++
        val r = engine.speak(req.text, TextToSpeech.QUEUE_ADD, params, req.utteranceId)
        if (r != TextToSpeech.SUCCESS) finishUtterance(req.utteranceId, false)
    }

    private fun failPending() {
        while (pending.isNotEmpty()) pending.removeFirst().let { previews.finished(it.utteranceId); it.onDone?.invoke(false) }
    }

    private fun finishUtterance(id: String?, success: Boolean) {
        if (id?.endsWith(CHIME_SUFFIX) == true || id?.endsWith(WAKE_SUFFIX) == true) return // chuông / im lặng: bỏ qua
        mainHandler.post {
            previews.finished(id)
            speaking = (speaking - 1).coerceAtLeast(0)
            if (speaking == 0) {
                audioManager.abandonAudioFocusRequest(focusRequest)
                restoreVolume()
                scheduleIdleRelease()
            }
        }
        id?.let { callbacks.remove(it)?.invoke(success) }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit
        override fun onDone(utteranceId: String?) = finishUtterance(utteranceId, true)
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = finishUtterance(utteranceId, false)
        override fun onError(utteranceId: String?, errorCode: Int) = finishUtterance(utteranceId, false)
    }

    /**
     * Đăng ký tiếng chuông làm earcon. Dùng tài nguyên res/raw (engine TTS chạy ở tiến trình khác đọc được),
     * KHÔNG dùng file trong thư mục riêng của app (engine không có quyền mở -> phát im lặng).
     */
    private fun registerChime(engine: TextToSpeech) {
        chimeRegistered = runCatching {
            engine.addEarcon(EARCON, appContext.packageName, R.raw.ting_ting) == TextToSpeech.SUCCESS
        }.onFailure { AppLog.w("Không đăng ký được tiếng chuông: ${it.message}") }.getOrDefault(false)
        runCatching { java.io.File(appContext.filesDir, "chime_v1.wav").delete() } // dọn file của bản cũ
    }

    private fun boostIfEnabled() {
        if (!boostVolume) return
        runCatching {
            val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (cur < max) {
                savedMusicVolume = cur
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, max, 0)
            }
        }
    }

    private fun restoreVolume() {
        val saved = savedMusicVolume ?: return
        savedMusicVolume = null
        runCatching {
            // Chỉ trả lại nếu người dùng không tự chỉnh âm lượng trong lúc đọc.
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == max) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, saved, 0)
            }
        }
    }

    private fun scheduleIdleRelease() {
        mainHandler.removeCallbacks(idleRelease)
        if (uiUsers == 0) mainHandler.postDelayed(idleRelease, IDLE_RELEASE_MS)
    }

    private fun shutdownInternal() {
        tts?.let {
            runCatching { it.stop() }
            runCatching { it.shutdown() }
        }
        tts = null
        _voices.value = emptyList()
        if (_status.value == Status.READY || _status.value == Status.INITIALIZING) {
            _status.value = Status.NOT_INITIALIZED
        }
        callbacks.values.forEach { it(false) }
        callbacks.clear()
        previews.reset()
        speaking = 0
        chimeRegistered = false
        restoreVolume()
    }

    /** Giải phóng hoàn toàn (khi process kết thúc / app không dùng nữa). */
    fun shutdown() = mainHandler.post { shutdownInternal() }

    companion object {
        val VIETNAMESE: Locale = Locale.forLanguageTag("vi-VN")
        const val GOOGLE_TTS = "com.google.android.tts"
        private const val EARCON = "[ting]"
        private const val CHIME_SUFFIX = "#chime"
        private const val WAKE_SUFFIX = "#wake"
        const val BLUETOOTH_WAKE_MS = 700L
        private const val IDLE_RELEASE_MS = 2 * 60 * 1000L

        private val AUDIO_ATTRIBUTES: AudioAttributes by lazy {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        }

        /** Mở màn hình cài dữ liệu giọng nói của engine TTS. */
        fun openInstallVoiceData(context: Context) {
            val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                openTtsSettings(context)
            }
        }

        /** Mở cài đặt "Chuyển văn bản thành giọng nói" của hệ thống. */
        fun openTtsSettings(context: Context) {
            val intent = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}
