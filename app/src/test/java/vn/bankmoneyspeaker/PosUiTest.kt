package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.PosTransactionEntity
import vn.bankmoneyspeaker.pos.PinHasher
import vn.bankmoneyspeaker.ui.pos.PosUi

class PosUiTest {
    private fun tx(status: String, reason: String = "ORDER_NOT_FOUND", late: Boolean = false, at: Long = 0) = PosTransactionEntity(
        speakerTransactionId = null, bankId = "vietcombank", accountMasked = null, amount = 185_000, description = null,
        reference = null, receivedAt = at, orderId = null, status = status, reason = reason, late = late, createdAt = 0, updatedAt = 0
    )

    @Test fun initials() {
        assertEquals("VH", PosUi.initials("Vũ Thanh Hùng"))
        assertEquals("AD", PosUi.initials("  Admin  "))
        assertEquals("?", PosUi.initials(" "))
        assertEquals("NA", PosUi.initials("nguyen van an"))
    }

    @Test fun expiry() {
        assertEquals("Hết hạn sau 5 phút", PosUi.expiryLabel(5))
        assertEquals("QR không hết hạn", PosUi.expiryLabel(0))
        assertEquals(0, PosUi.stepExpiry(1, -1))
        assertEquals(0, PosUi.stepExpiry(0, -1))
        assertEquals(PosUi.MAX_EXPIRY, PosUi.stepExpiry(PosUi.MAX_EXPIRY, 1))
        assertFalse(PosUi.expiryValid(0))
        assertTrue(PosUi.expiryValid(1))
        assertTrue(PosUi.expiryValid(120))
        assertFalse(PosUi.expiryValid(121))
    }

    @Test fun exceptionTexts() {
        assertEquals("Cần xác nhận", PosUi.txBadge(tx("UNMATCHED")))
        assertEquals("Cần xác nhận", PosUi.txBadge(tx("UNDERPAID")))
        assertEquals("Đã xác nhận", PosUi.txBadge(tx("RESOLVED_PAID")))
        assertEquals("Mã đơn không tồn tại", PosUi.txReason(tx("UNMATCHED")))
        assertTrue(PosUi.txReason(tx("MANUAL_REVIEW", "EXACT", late = true)).endsWith("chuyển sau khi mã QR hết hạn"))
    }

    @Test fun times() {
        val zone = ZoneOffset.ofHours(7)
        val at = LocalDate.of(2026, 12, 26).atTime(22, 18).atZone(zone).toInstant().toEpochMilli()
        assertEquals("22:18", PosUi.shortTime(at, LocalDate.of(2026, 12, 26), zone))
        assertEquals("22:18 · 26/12", PosUi.shortTime(at, LocalDate.of(2026, 12, 27), zone))
        assertEquals("22:18 · 26/12/2026", PosUi.timeDate(at, zone))
        assertEquals("26/12/2026 · 22:18", PosUi.dateTime(at, zone))
    }

    /** Every one-tap choice must be allowed for its direction, or the classification would be skipped. */
    @Test fun choicesMatchDirection() {
        val credit = PosUi.choices(TransactionType.CREDIT)
        val debit = PosUi.choices(TransactionType.DEBIT)
        assertTrue(credit.all { it.category.allows(TransactionType.CREDIT) })
        assertTrue(debit.all { it.category.allows(TransactionType.DEBIT) })
        assertEquals(listOf("Nhập hàng", "Chi phí vận hành", "Vận chuyển"), debit.take(3).map { it.label })
        assertEquals(CashCategory.SALES, credit.first().category)
        assertTrue(PosUi.choices(TransactionType.UNKNOWN).isEmpty())
    }

    @Test fun randomPinIsValidAndVaries() {
        val pins = (1..20).map { PinHasher.randomUnusedPin() }
        assertTrue(pins.all { PinHasher.isValidPin(it) && it.length == 8 })
        assertTrue(pins.toSet().size > 1)
    }
}
