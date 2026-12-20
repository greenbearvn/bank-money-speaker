package vn.bankmoneyspeaker.speech

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Tự tổng hợp tiếng chuông "ting ting" (không dùng file nhạc bên ngoài, không cần Internet).
 * Mỗi tiếng là một nốt chuông: âm cơ bản + các bồi âm kiểu chuông kim loại, tắt dần theo hàm mũ.
 * Hai tiếng: Sol6 rồi Đô7 (đi lên, nghe vui tai, rõ cả ở nơi ồn).
 */
object ChimeSynth {
    const val SAMPLE_RATE = 44_100
    /** Biên độ đỉnh ~ -0.5 dBFS: to nhất có thể mà không bị vỡ tiếng. */
    const val PEAK = 0.94

    private data class Strike(val startSec: Double, val freq: Double, val lengthSec: Double)

    private val STRIKES = listOf(
        Strike(0.00, 1567.98, 0.55),  // G6 "ting"
        Strike(0.28, 2093.00, 0.80)   // C7 "ting"
    )
    // Tỉ lệ tần số / biên độ / tốc độ tắt của bồi âm (kiểu chuông nhỏ).
    private val PARTIALS = listOf(Triple(1.0, 1.0, 6.0), Triple(2.0, 0.45, 9.0), Triple(3.01, 0.22, 13.0), Triple(4.17, 0.12, 18.0))

    val durationSec: Double get() = STRIKES.maxOf { it.startSec + it.lengthSec }

    fun pcm(): ShortArray {
        val n = (durationSec * SAMPLE_RATE).roundToInt()
        val buf = DoubleArray(n)
        val attack = (0.004 * SAMPLE_RATE).toInt() // 4 ms vào tiếng, tránh tiếng "bụp"
        for (s in STRIKES) {
            val start = (s.startSec * SAMPLE_RATE).roundToInt()
            val len = (s.lengthSec * SAMPLE_RATE).roundToInt()
            val release = (0.02 * SAMPLE_RATE).toInt()
            for (i in 0 until min(len, n - start)) {
                val t = i.toDouble() / SAMPLE_RATE
                var v = 0.0
                for ((ratio, amp, decay) in PARTIALS) v += amp * exp(-decay * t) * sin(2 * PI * s.freq * ratio * t)
                val env = when {
                    i < attack -> i.toDouble() / attack
                    i > len - release -> (len - i).toDouble() / release
                    else -> 1.0
                }
                buf[start + i] += v * env
            }
        }
        val max = buf.maxOf { abs(it) }.takeIf { it > 0 } ?: 1.0
        return ShortArray(n) { (buf[it] / max * PEAK * Short.MAX_VALUE).roundToInt().coerceIn(-32767, 32767).toShort() }
    }

    /** File WAV PCM 16-bit mono (để đăng ký làm earcon cho TextToSpeech). */
    fun wav(samples: ShortArray = pcm()): ByteArray {
        val dataLen = samples.size * 2
        val out = java.nio.ByteBuffer.allocate(44 + dataLen).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray()); out.putInt(36 + dataLen); out.put("WAVE".toByteArray())
        out.put("fmt ".toByteArray()); out.putInt(16); out.putShort(1); out.putShort(1)
        out.putInt(SAMPLE_RATE); out.putInt(SAMPLE_RATE * 2); out.putShort(2); out.putShort(16)
        out.put("data".toByteArray()); out.putInt(dataLen)
        for (s in samples) out.putShort(s)
        return out.array()
    }
}
