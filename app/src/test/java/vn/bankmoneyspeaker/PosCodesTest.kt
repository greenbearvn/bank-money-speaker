package vn.bankmoneyspeaker

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import vn.bankmoneyspeaker.pos.ActionError
import vn.bankmoneyspeaker.pos.IncomingPayment
import vn.bankmoneyspeaker.pos.OrderRef
import vn.bankmoneyspeaker.pos.OrderSnapshot
import vn.bankmoneyspeaker.pos.OrderStatus
import vn.bankmoneyspeaker.pos.PosCodes
import vn.bankmoneyspeaker.pos.PosSpeech
import vn.bankmoneyspeaker.pos.Reconciler
import vn.bankmoneyspeaker.pos.TxReason
import vn.bankmoneyspeaker.pos.TxStatus
import vn.bankmoneyspeaker.qr.TransferInfo
import vn.bankmoneyspeaker.qr.VietQr

/** Find an order the way PosRepository does: new refs by order code, legacy refs by internal order number. */
internal fun lookup(o: OrderSnapshot?): (OrderRef) -> OrderSnapshot? = { r ->
    o?.takeIf {
        when (r) {
            is OrderRef.Coded -> it.orderCode == r.orderCode
            is OrderRef.Legacy -> it.orderNumber == r.orderNumber
        }
    }
}

/** Session code by date + order code by session (201226S1, 201226S1D3). */
class PosCodesTest {
    private val vn = ZoneId.of("Asia/Ho_Chi_Minh")
    /** 20/12/2026 08:30 Vietnam time. */
    private val day = ZonedDateTime.of(2026, 12, 20, 8, 30, 0, 0, vn).toInstant().toEpochMilli()

    private fun order(code: String = "201226S1D3", status: OrderStatus = OrderStatus.PENDING, amount: Long = 150_000) =
        OrderSnapshot(77, code, code.substringBeforeLast('D'), 999, 42, amount, status, "970436", "0011001234567", listOf(null), 0)

    private fun pay(text: String, amount: Long = 150_000) = IncomingPayment("vietcombank", "****4567", amount, day, text)

    @Test fun session_code_is_date_plus_daily_sequence() {
        assertEquals("201226S1", PosCodes.nextSessionCode(day, vn, emptyList()))
        assertEquals("201226S2", PosCodes.nextSessionCode(day, vn, listOf("201226S1")))
        assertEquals("201226S11", PosCodes.nextSessionCode(day, vn, listOf("201226S1", "201226S10", "201226S9")))
        // Other days do not count; a new day restarts at 1.
        assertEquals("201226S1", PosCodes.nextSessionCode(day, vn, listOf("191226S5")))
        assertEquals("211226S1", PosCodes.nextSessionCode(day + 24 * 3_600_000L, vn, listOf("201226S1", "201226S2")))
    }

    @Test fun session_code_uses_local_date_not_utc() {
        // 20/12 00:30 Vietnam = 19/12 17:30 UTC -> still day 20.
        val earlyMorning = ZonedDateTime.of(2026, 12, 20, 0, 30, 0, 0, vn).toInstant().toEpochMilli()
        assertEquals("201226S1", PosCodes.nextSessionCode(earlyMorning, vn, emptyList()))
    }

    @Test fun too_many_sessions_per_day_is_rejected() {
        try {
            PosCodes.nextSessionCode(day, vn, listOf("201226S999")); fail("must throw")
        } catch (_: ActionError) {
        }
    }

    @Test fun codes_are_plain_ascii_and_fit_vietqr_description() {
        val ref = OrderRef.Coded("201226S999", PosCodes.MAX_ORDERS_PER_SESSION)
        assertEquals("BMS201226S999D99999", ref.text)
        assertTrue(ref.text.length <= 25)
        assertTrue(ref.text.all { it in 'A'..'Z' || it in '0'..'9' })
        val payload = VietQr.buildPayload(TransferInfo("970436", "0011001234567", null, 150_000, OrderRef.Coded("201226S1", 3).text))
        assertTrue(payload.contains("BMS201226S1D3"))
        assertTrue(VietQr.isCrcValid(payload))
    }

    @Test fun orders_restart_from_one_in_each_session() {
        // Session 1 has D1..D3, session 2 starts again at D1 (no more D4).
        assertEquals(
            listOf("201226S1D1", "201226S1D2", "201226S1D3", "201226S2D1"),
            listOf(PosCodes.orderCode("201226S1", 1), PosCodes.orderCode("201226S1", 2), PosCodes.orderCode("201226S1", 3), PosCodes.orderCode("201226S2", 1))
        )
    }

    @Test fun coded_ref_found_in_bank_noise() {
        val expected = listOf(OrderRef.Coded("201226S1", 3))
        assertEquals(expected, OrderRef.findAll("MBVCB.123.NGUYEN VAN A chuyen tien.BMS201226S1D3"))
        assertEquals(expected, OrderRef.findAll("bms201226s1d3 chuyển khoản"))
        assertEquals(expected, OrderRef.findAll("ND: BMS 201226 S1 D3-Ma GD 999"))
        assertEquals(expected, OrderRef.findAll("BMS201226S01D03"))
        assertTrue("not misread as a legacy ref", OrderRef.findAll("BMS201226S1D3").none { it is OrderRef.Legacy })
        assertTrue(OrderRef.findAll("XBMS201226S1D3").isEmpty())
        assertTrue(OrderRef.findAll("BMS201226S1D").isEmpty())
        assertTrue(OrderRef.findAll("BMS201226S0D3").isEmpty())
        assertTrue("order seq longer than 5 digits", OrderRef.findAll("BMS201226S1D123456").isEmpty())
    }

    @Test fun coded_ref_exact_amount_is_auto_paid() {
        val d = Reconciler.reconcile(pay("CT BMS201226S1D3"), lookup(order()))
        assertEquals(TxStatus.AUTO_PAID, d.status)
        assertEquals("BMS201226S1D3", d.reference)
        assertEquals(77L, d.orderId)
    }

    @Test fun same_seq_in_another_session_is_a_different_order() {
        val d = Reconciler.reconcile(pay("BMS201226S2D3"), lookup(order("201226S1D3")))
        assertEquals(TxReason.ORDER_NOT_FOUND, d.reason)
        assertNull(d.orderId)
    }

    @Test fun two_different_coded_refs_are_multiple() {
        assertEquals(TxReason.MULTIPLE_REFERENCES, Reconciler.reconcile(pay("BMS201226S1D3 BMS201226S1D4"), lookup(order())).reason)
    }

    @Test fun legacy_qr_still_reconciles_after_upgrade() {
        // Old order: internal number 999 in session 42, now carries code 201226S1D3.
        val d = Reconciler.reconcile(pay("BMS42D999"), lookup(order()))
        assertEquals(TxStatus.AUTO_PAID, d.status)
        assertEquals(77L, d.orderId)
    }

    @Test fun existing_sessions_get_codes_by_open_time() {
        val h = 3_600_000L
        val codes = PosCodes.assignSessionCodes(listOf(3L to day + 2 * h, 1L to day, 2L to day + h, 4L to day + 24 * h), vn)
        assertEquals(mapOf(1L to "201226S1", 2L to "201226S2", 3L to "201226S3", 4L to "211226S1"), codes)
    }

    @Test fun paid_speech_uses_order_number_in_session() {
        assertEquals("Đơn hàng số 3 đã thanh toán một trăm năm mươi nghìn đồng", PosSpeech.paidText(3, 150_000))
    }
}
