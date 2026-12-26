package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.bankmoneyspeaker.data.db.QrHistoryEntity
import vn.bankmoneyspeaker.ui.qr.imageLines

class QrDetailTest {
    private val fixed = QrHistoryEntity(1, "970436", "VCB", "Vietcombank", "1045196017", "Vu Thanh Hung", 150_000, "Thanh toan don hang", 0)
    private val open = fixed.copy(accountName = null, amount = null, description = null)

    /** "Chia sẻ mã QR": the three switches decide what is printed under the QR. */
    @Test fun shareImageLines() {
        assertEquals(listOf("Vietcombank · 1045 196 017", "VU THANH HUNG", "150.000 đ", "Thanh toan don hang"), imageLines(fixed).map { it.replace('\u00A0', ' ') })
        assertEquals(listOf("Vietcombank · 1045 196 017", "Thanh toan don hang"), imageLines(fixed, holder = false, amount = false))
        assertEquals(listOf("Vietcombank · 1045 196 017"), imageLines(open))
    }
}
