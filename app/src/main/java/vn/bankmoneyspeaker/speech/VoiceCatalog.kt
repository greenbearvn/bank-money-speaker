package vn.bankmoneyspeaker.speech

/** Minimal, Android-free view of a TTS voice (android.speech.tts.Voice), so the selection logic is unit-testable. */
data class VoiceInfo(
    val name: String,
    /** ISO language, e.g. "vi" (Locale.language). */
    val language: String,
    val networkRequired: Boolean,
    /** Engine reports the voice data as not downloaded (TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED). */
    val notInstalled: Boolean
)

/** A Vietnamese voice the user can pick. [label] is shown in Settings ("Giọng 1", ...). */
data class VoiceOption(val name: String, val label: String, val needsDownload: Boolean)

object VoiceCatalog {
    const val MIN_PITCH = 0.5f
    const val MAX_PITCH = 2.0f
    const val DEFAULT_PITCH = 1.0f

    /**
     * Vietnamese voices offered in Settings, stable order, numbered "Giọng 1..n".
     * Network voices are left out: they send the spoken text (amounts) to the engine's server,
     * which breaks the app's on-device-only rule. The "...-language" alias is the engine default, shown as "Mặc định".
     */
    fun options(voices: List<VoiceInfo>): List<VoiceOption> =
        voices.asSequence()
            .filter { it.language.equals("vi", ignoreCase = true) }
            .filter { !it.networkRequired && !it.name.endsWith("-network") }
            .filter { !it.name.endsWith("-language") }
            .distinctBy { it.name }
            .sortedBy { it.name }
            .mapIndexed { i, v -> VoiceOption(v.name, "Giọng ${i + 1} (${shortCode(v.name)})", v.notInstalled) }
            .toList()

    /** "vi-vn-x-gft-local" -> "gft"; unknown formats return the full name. */
    fun shortCode(name: String): String =
        Regex("^[a-z]{2}-[a-z]{2}-x-([a-z0-9]+)(-.*)?$", RegexOption.IGNORE_CASE).find(name)?.groupValues?.get(1) ?: name

    /** The saved voice if the engine still offers it, else null (engine default). */
    fun resolve(saved: String?, available: List<VoiceOption>): String? =
        saved?.takeIf { s -> available.any { it.name == s } }

    fun clampPitch(p: Float): Float = if (p.isNaN()) DEFAULT_PITCH else p.coerceIn(MIN_PITCH, MAX_PITCH)
}
