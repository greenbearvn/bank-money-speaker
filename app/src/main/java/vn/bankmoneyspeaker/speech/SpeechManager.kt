package vn.bankmoneyspeaker.speech

/**
 * The app's single speech channel (one instance in AppContainer, application context only).
 *
 * - [speak]: money announcements. Always queued (QUEUE_ADD): never cut, never overlapping, never dropped.
 * - [preview]: "Nghe thử" buttons. Also queued behind announcements, but a new preview is dropped while one is
 *   still waiting or playing, so tapping the button many times does not pile up minutes of test speech.
 */
interface SpeechManager {
    fun speak(text: String, utteranceId: String = "u-${System.nanoTime()}", onDone: ((Boolean) -> Unit)? = null)

    /** Returns false when skipped because another preview is still queued / playing. */
    fun preview(text: String): Boolean
}

/** At most one preview in the queue at a time. Pure Kotlin, used on the TTS main-thread handler. */
class PreviewGate {
    @Volatile private var inFlight: String? = null

    /** Utterance id to use, or null to skip this preview. */
    fun tryStart(id: String): String? = if (inFlight != null) null else id.also { inFlight = it }

    fun finished(id: String?) {
        if (id != null && id == inFlight) inFlight = null
    }

    fun reset() { inFlight = null }

    val busy: Boolean get() = inFlight != null

    companion object {
        const val PREFIX = "preview-"
    }
}
