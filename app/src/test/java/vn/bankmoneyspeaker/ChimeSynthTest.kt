package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.speech.ChimeSynth
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class ChimeSynthTest {
    private val pcm = ChimeSynth.pcm()

    @Test fun `length about one second`() {
        val sec = pcm.size.toDouble() / ChimeSynth.SAMPLE_RATE
        assertTrue("$sec", sec in 0.8..1.5)
    }

    @Test fun `loud but not clipped`() {
        val peak = pcm.maxOf { abs(it.toInt()) }
        assertTrue("peak=$peak", peak >= (32767 * 0.9).toInt())
        assertTrue("peak=$peak", peak <= 32767)
    }

    @Test fun `starts and ends near silence (no click)`() {
        assertTrue(abs(pcm.first().toInt()) < 500)
        assertTrue(pcm.takeLast(20).all { abs(it.toInt()) < 1500 })
    }

    @Test fun `two strikes are audible`() {
        fun rms(fromSec: Double, toSec: Double): Double {
            val a = (fromSec * ChimeSynth.SAMPLE_RATE).toInt(); val b = (toSec * ChimeSynth.SAMPLE_RATE).toInt()
            return Math.sqrt((a until b).sumOf { pcm[it].toDouble() * pcm[it] } / (b - a))
        }
        // Ngay sau tiếng thứ nhất (0s) và tiếng thứ hai (0.28s) đều có năng lượng lớn.
        assertTrue(rms(0.0, 0.05) > 3000)
        assertTrue(rms(0.28, 0.33) > 3000)
        // Tiếng thứ hai nổi lên so với đuôi tắt dần của tiếng thứ nhất.
        assertTrue(rms(0.28, 0.33) > rms(0.22, 0.27))
    }

    @Test fun `valid wav header`() {
        val w = ChimeSynth.wav(pcm)
        val b = ByteBuffer.wrap(w).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(w, 0, 4)); assertEquals("WAVE", String(w, 8, 4))
        assertEquals("fmt ", String(w, 12, 4)); assertEquals("data", String(w, 36, 4))
        assertEquals(w.size - 8, b.getInt(4))
        assertEquals(1, b.getShort(20).toInt())   // PCM
        assertEquals(1, b.getShort(22).toInt())   // mono
        assertEquals(ChimeSynth.SAMPLE_RATE, b.getInt(24))
        assertEquals(16, b.getShort(34).toInt())
        assertEquals(pcm.size * 2, b.getInt(40))
        assertEquals(44 + pcm.size * 2, w.size)
        assertEquals(pcm[100], b.getShort(44 + 200))
    }

    @Test fun `deterministic`() = assertTrue(pcm.contentEquals(ChimeSynth.pcm()))
}

/**
 * res/raw/ting_ting.wav phải khớp ChimeSynth (engine TTS chạy ở tiến trình khác chỉ đọc được tài nguyên
 * đóng gói, không đọc được file trong thư mục riêng của app).
 * Tạo lại file: chạy test với biến môi trường REGEN_CHIME=1.
 */
class ChimeResourceTest {
    @Test fun `raw resource matches synth`() {
        val f = listOf("src/main/res/raw/ting_ting.wav", "app/src/main/res/raw/ting_ting.wav")
            .map { java.io.File(it) }.firstOrNull { it.parentFile.exists() } ?: error("Không thấy thư mục res/raw")
        val expected = ChimeSynth.wav()
        if (System.getenv("REGEN_CHIME") == "1") f.writeBytes(expected)
        assertTrue("res/raw/ting_ting.wav lệch với ChimeSynth: chạy lại với REGEN_CHIME=1", f.readBytes().contentEquals(expected))
    }
}
