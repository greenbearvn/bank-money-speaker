package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.qr.QrMatrix
import vn.bankmoneyspeaker.qr.QrScale
import vn.bankmoneyspeaker.speech.PreviewGate

class SpeechAndQrAuditTest {

    // ------------------------------------------------------------ speech

    @Test fun `only one preview waits in the queue`() {
        val g = PreviewGate()
        assertEquals("p1", g.tryStart("p1"))
        assertNull("second tap while the first is queued is dropped", g.tryStart("p2"))
        g.finished("tx-5") // a money announcement finishing does not free the gate
        assertTrue(g.busy)
        g.finished("p1")
        assertFalse(g.busy)
        assertEquals("p3", g.tryStart("p3"))
        g.reset()
        assertFalse(g.busy)
    }

    // ------------------------------------------------------------ QR

    private val payload = "00020101021238570010A000000727012700069704360113001100123456702080QRIBFTTA530370454061500005802VN62170813BMS201226S1D36304ABCD"

    @Test fun `same payload is encoded once`() {
        QrMatrix.clearCache()
        val a = QrMatrix.code(payload)
        val b = QrMatrix.code(payload)
        assertSame(a, b)
        assertSame(a, QrMatrix.cached(payload))
        assertNotSame(a, QrMatrix.code(payload + "X"))
    }

    @Test fun `cache keeps only recent payloads`() {
        QrMatrix.clearCache()
        repeat(40) { QrMatrix.code("P$it") }
        assertEquals(16, QrMatrix.cachedCount())
        assertNull(QrMatrix.cached("P0"))
        assertNotNull(QrMatrix.cached("P39"))
    }

    @Test fun `cached code matches the encoder`() {
        val m = QrMatrix.encode(payload)
        val c = QrMatrix.code(payload)
        assertEquals(m.width, c.size)
        for (y in 0 until m.height) for (x in 0 until m.width) assertEquals(m.get(x, y), c.isDark(x, y))
        // Runs cover exactly the dark modules.
        for (y in 0 until c.size) {
            val fromRuns = c.runs[y].sumOf { it.second }
            assertEquals((0 until c.size).count { c.isDark(it, y) }, fromRuns)
        }
        // Quiet zone: first 4 rows / columns are light.
        assertTrue((0 until c.size).none { c.isDark(it, 0) || c.isDark(0, it) || c.isDark(it, 3) })
    }

    @Test fun `pixel maths keeps modules sharp`() {
        assertEquals(24, QrScale.integerScale(41, 1024)) // 984 px file, not more than asked
        assertEquals(1, QrScale.integerScale(41, 20))
        val (cell, offset) = QrScale.fit(41, 1000f)
        assertEquals(24f, cell)
        assertEquals((1000f - 24f * 41) / 2f, offset)
        val (small, o2) = QrScale.fit(41, 30f)
        assertEquals(30f / 41, small, 0.0001f)
        assertEquals(0f, o2, 0.0001f)
    }
}
