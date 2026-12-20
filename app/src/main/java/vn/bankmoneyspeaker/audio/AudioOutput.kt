package vn.bankmoneyspeaker.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OutputKind { SPEAKER, BLUETOOTH, WIRED, OTHER }

/** Where media audio (and so the announcements) currently plays. */
data class AudioOutput(val kind: OutputKind, val name: String? = null) {
    val isBluetooth: Boolean get() = kind == OutputKind.BLUETOOTH

    val label: String get() = when (kind) {
        OutputKind.SPEAKER -> "Loa điện thoại"
        OutputKind.BLUETOOTH -> name?.let { "$it (Bluetooth)" } ?: "Loa Bluetooth"
        OutputKind.WIRED -> name?.let { "$it (tai nghe có dây)" } ?: "Tai nghe có dây"
        OutputKind.OTHER -> name ?: "Thiết bị khác"
    }
}

/** Android-free view of an AudioDeviceInfo, so the routing rule is unit-testable. */
data class OutputDevice(val type: Int, val name: String?)

object AudioRouting {
    // Same values as AudioDeviceInfo.TYPE_* (kept here so unit tests need no Android).
    const val TYPE_BUILTIN_SPEAKER = 2
    const val TYPE_WIRED_HEADSET = 3
    const val TYPE_WIRED_HEADPHONES = 4
    const val TYPE_BLUETOOTH_SCO = 7
    const val TYPE_BLUETOOTH_A2DP = 8
    const val TYPE_USB_HEADSET = 22
    const val TYPE_HEARING_AID = 23
    const val TYPE_BLE_HEADSET = 26
    const val TYPE_BLE_SPEAKER = 27

    private val BLUETOOTH_MEDIA = setOf(TYPE_BLUETOOTH_A2DP, TYPE_BLE_HEADSET, TYPE_BLE_SPEAKER, TYPE_HEARING_AID)
    private val WIRED = setOf(TYPE_WIRED_HEADSET, TYPE_WIRED_HEADPHONES, TYPE_USB_HEADSET)

    fun kindOf(type: Int): OutputKind = when (type) {
        in BLUETOOTH_MEDIA -> OutputKind.BLUETOOTH
        in WIRED -> OutputKind.WIRED
        TYPE_BUILTIN_SPEAKER -> OutputKind.SPEAKER
        else -> OutputKind.OTHER
    }

    /**
     * Output media will use when Android does not tell us directly (before Android 13): a connected Bluetooth media
     * device wins, then wired headphones, else the phone speaker. Bluetooth SCO is for calls only and is ignored.
     */
    fun guessMediaOutput(devices: List<OutputDevice>): AudioOutput {
        devices.firstOrNull { kindOf(it.type) == OutputKind.BLUETOOTH }?.let { return AudioOutput(OutputKind.BLUETOOTH, clean(it.name)) }
        devices.firstOrNull { kindOf(it.type) == OutputKind.WIRED }?.let { return AudioOutput(OutputKind.WIRED, clean(it.name)) }
        return AudioOutput(OutputKind.SPEAKER)
    }

    /** Output Android actually routes media to (Android 13+), first device decides; empty = unknown -> guess. */
    fun fromRoute(route: List<OutputDevice>, all: List<OutputDevice>): AudioOutput {
        val first = route.firstOrNull() ?: return guessMediaOutput(all)
        val kind = kindOf(first.type)
        return AudioOutput(kind, if (kind == OutputKind.SPEAKER) null else clean(first.name))
    }

    /** Device names can be blank; hide those. */
    private fun clean(name: String?): String? = name?.trim()?.takeIf { it.isNotEmpty() }
}

/** Watches output devices (Bluetooth speaker connected / disconnected) without any Bluetooth permission. */
class AudioOutputMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())

    private val _output = MutableStateFlow(AudioOutput(OutputKind.SPEAKER))
    val output: StateFlow<AudioOutput> = _output.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
    }

    init {
        audioManager.registerAudioDeviceCallback(callback, handler)
        refresh()
    }

    fun refresh() {
        val all = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.toOutputDevice() } }
            .getOrDefault(emptyList())
        val route = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { audioManager.getAudioDevicesForAttributes(MEDIA).map { it.toOutputDevice() } }.getOrDefault(emptyList())
        } else emptyList()
        _output.value = AudioRouting.fromRoute(route, all)
    }

    private fun AudioDeviceInfo.toOutputDevice() = OutputDevice(type, productName?.toString())

    companion object {
        private val MEDIA: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        /** Opens the system Bluetooth screen to pair / connect a speaker. */
        fun openBluetoothSettings(context: Context) {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
                .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
