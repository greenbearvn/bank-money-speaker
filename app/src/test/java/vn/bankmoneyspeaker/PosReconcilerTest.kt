package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import vn.bankmoneyspeaker.pos.ActionError
import vn.bankmoneyspeaker.pos.IncomingPayment
import vn.bankmoneyspeaker.pos.OrderQr
import vn.bankmoneyspeaker.pos.OrderRef
import vn.bankmoneyspeaker.pos.OrderSnapshot
import vn.bankmoneyspeaker.pos.OrderState
import vn.bankmoneyspeaker.pos.OrderStatus
import vn.bankmoneyspeaker.pos.OwnerActions
import vn.bankmoneyspeaker.pos.Permission
import vn.bankmoneyspeaker.pos.PinHasher
import vn.bankmoneyspeaker.pos.PinLockout
import vn.bankmoneyspeaker.pos.PosSpeech
import vn.bankmoneyspeaker.pos.Rbac
import vn.bankmoneyspeaker.pos.Reconciler
import vn.bankmoneyspeaker.pos.Role
import vn.bankmoneyspeaker.pos.SessionStatus
import vn.bankmoneyspeaker.pos.TxReason
import vn.bankmoneyspeaker.pos.TxState
import vn.bankmoneyspeaker.pos.TxStatus
import vn.bankmoneyspeaker.qr.TransferInfo
import vn.bankmoneyspeaker.qr.VietQr

/** Đối soát theo BRD (docs/POS_DESIGN.md). Dữ liệu tài khoản/giao dịch là số giả. */
class PosReconcilerTest {

    private val NOW = 1_800_000_000_000L
    private val VCB_BIN = "970436"

    private fun order(
        number: Long = 345, session: Long = 12, amount: Long = 150_000, status: OrderStatus = OrderStatus.PENDING,
        bin: String = VCB_BIN, account: String = "0011001234567", expiries: List<Long?> = listOf(null), others: Int = 0
        , code: String = "201226S1D3"
    ) = OrderSnapshot(1000 + number, code, code.substringBeforeLast('D'), number, session, amount, status, bin, account, expiries, others)

    private fun pay(amount: Long = 150_000, text: String = "MBVCB.123.NGUYEN VAN A chuyen tien.BMS12D345", bank: String = "vietcombank",
                    acc: String? = "****4567", at: Long = NOW) = IncomingPayment(bank, acc, amount, at, text)

    private fun run(p: IncomingPayment, o: OrderSnapshot?) = Reconciler.reconcile(p, lookup(o))

    // ------------------------------------------------ Mã định danh

    @Test fun ref_text_is_short_ascii_and_fits_vietqr_description() {
        val ref = OrderRef.Legacy(999_999, 999_999_999).text
        assertEquals("BMS999999D999999999", ref)
        assertTrue(ref.length <= 25)
        assertTrue(ref.all { it in 'A'..'Z' || it in '0'..'9' })
        // Đưa được vào QR, giữ nguyên sau chuẩn hoá nội dung VietQR.
        val payload = VietQr.buildPayload(TransferInfo(VCB_BIN, "0011001234567", null, 150_000, ref))
        assertTrue(payload.contains(ref))
        assertTrue(VietQr.isCrcValid(payload))
    }

    @Test fun ref_found_inside_bank_noise_case_spaces_and_diacritics() {
        assertEquals(listOf(OrderRef.Legacy(12, 345)), OrderRef.findAll("IBFT bms12d345 chuyển khoản"))
        assertEquals(listOf(OrderRef.Legacy(12, 345)), OrderRef.findAll("ND: BMS 12 D 345-Ma GD 999"))
        assertEquals(listOf(OrderRef.Legacy(12, 345)), OrderRef.findAll("MBVCB.1.ABC.BMS12D345.CT tu 0011"))
        assertEquals(listOf(OrderRef.Legacy(12, 345)), OrderRef.findAll("BMS12D345 BMS12D345"))
    }

    @Test fun ref_not_found_in_lookalikes() {
        assertTrue(OrderRef.findAll(null).isEmpty())
        assertTrue(OrderRef.findAll("thanh toan don 345").isEmpty())
        assertTrue(OrderRef.findAll("XBMS12D345").isEmpty())        // dính chữ phía trước
        assertTrue(OrderRef.findAll("BMSD345").isEmpty())
        // Số đơn bị nối thêm chữ số -> không cắt bớt thành đơn khác.
        assertTrue(OrderRef.findAll("BMS12D3456789012").none { it == OrderRef.Legacy(12, 345) })
    }

    // ------------------------------------------------ Bảng SINGLE PAYMENT (BRD 2.3)

    @Test fun exact_amount_is_auto_paid() {
        val d = run(pay(), order())
        assertEquals(TxStatus.AUTO_PAID, d.status)
        assertEquals(TxReason.EXACT, d.reason)
        assertEquals(OrderStatus.PAID, d.newOrderStatus)
        assertEquals(1345L, d.orderId)
        assertFalse(d.late)
    }

    @Test fun underpaid_keeps_order_pending() {
        val d = run(pay(amount = 100_000), order())
        assertEquals(TxStatus.UNDERPAID, d.status)
        assertNull("đơn giữ nguyên PENDING", d.newOrderStatus)
        assertTrue(d.status.isException)
    }

    @Test fun overpaid_goes_to_manual_review() {
        val d = run(pay(amount = 150_001), order())
        assertEquals(TxStatus.MANUAL_REVIEW, d.status)
        assertEquals(TxReason.OVERPAID, d.reason)
        assertEquals(OrderStatus.MANUAL_REVIEW, d.newOrderStatus)
    }

    @Test fun second_payment_on_paid_order_is_manual_review_and_never_repays() {
        val d = run(pay(), order(status = OrderStatus.PAID, others = 1))
        assertEquals(TxStatus.MANUAL_REVIEW, d.status)
        assertEquals(TxReason.SECOND_PAYMENT, d.reason)
        assertNull("đơn PAID không đổi", d.newOrderStatus)
    }

    @Test fun no_summing_two_partial_transfers() {
        // Lần 1 thiếu 100k, lần 2 thêm 50k (cộng lại = đủ) -> KHÔNG tự PAID.
        val first = run(pay(amount = 100_000), order())
        assertEquals(TxStatus.UNDERPAID, first.status)
        val second = run(pay(amount = 50_000), order(others = 1))
        assertEquals(TxStatus.MANUAL_REVIEW, second.status)
        assertEquals(TxReason.SECOND_PAYMENT, second.reason)
        assertEquals(OrderStatus.MANUAL_REVIEW, second.newOrderStatus)
        // Kể cả lần 2 đúng bằng số tiền đơn.
        assertEquals(TxStatus.MANUAL_REVIEW, run(pay(amount = 150_000), order(others = 1)).status)
    }

    @Test fun rejected_earlier_transaction_does_not_block_auto_paid() {
        // otherActiveTransactions không tính GD đã REJECTED.
        assertEquals(TxStatus.AUTO_PAID, run(pay(), order(others = 0)).status)
    }

    // ------------------------------------------------ Không tìm thấy đơn (BRD 6.2 – phương án A)

    @Test fun no_reference_is_unmatched_even_if_amount_matches_an_order() {
        val d = run(pay(text = "NGUYEN VAN A chuyen tien"), order())
        assertEquals(TxStatus.UNMATCHED, d.status)
        assertEquals(TxReason.NO_REFERENCE, d.reason)
        assertNull("không ghép theo số tiền", d.orderId)
    }

    @Test fun unknown_order_is_unmatched() {
        val d = run(pay(text = "BMS12D999"), order())
        assertEquals(TxStatus.UNMATCHED, d.status)
        assertEquals(TxReason.ORDER_NOT_FOUND, d.reason)
        assertEquals("BMS12D999", d.reference)
    }

    @Test fun two_different_orders_in_content_is_unmatched() {
        val d = run(pay(text = "BMS12D345 BMS12D346"), order())
        assertEquals(TxStatus.UNMATCHED, d.status)
        assertEquals(TxReason.MULTIPLE_REFERENCES, d.reason)
        assertNull(d.orderId)
    }

    // ------------------------------------------------ Tài khoản / phiên

    @Test fun wrong_bank_is_account_mismatch() {
        val d = run(pay(bank = "mbbank"), order())
        assertEquals(TxStatus.MANUAL_REVIEW, d.status)
        assertEquals(TxReason.ACCOUNT_MISMATCH, d.reason)
    }

    @Test fun wrong_last_digits_is_account_mismatch() {
        assertEquals(TxReason.ACCOUNT_MISMATCH, run(pay(acc = "****9999"), order()).reason)
    }

    @Test fun missing_account_in_notification_checks_bank_only() {
        assertEquals(TxStatus.AUTO_PAID, run(pay(acc = null), order()).status)
        assertEquals(TxStatus.AUTO_PAID, run(pay(acc = "TK"), order()).status)
    }

    @Test fun unsupported_bank_bin_never_auto_pays() {
        assertEquals(TxReason.ACCOUNT_MISMATCH, run(pay(), order(bin = "999999")).reason)
    }

    @Test fun session_mismatch_goes_to_review() {
        val d = run(pay(text = "BMS13D345"), order(session = 12))
        assertEquals(TxStatus.MANUAL_REVIEW, d.status)
        assertEquals(TxReason.SESSION_MISMATCH, d.reason)
    }

    @Test fun mismatch_on_order_already_in_review_does_not_change_status() {
        assertNull(run(pay(amount = 999_999), order(status = OrderStatus.MANUAL_REVIEW)).newOrderStatus)
    }

    // ------------------------------------------------ QR hết hạn – phương án B

    @Test fun late_exact_payment_after_all_qrs_expired_is_still_paid_and_flagged() {
        val d = run(pay(at = NOW), order(expiries = listOf(NOW - 60_000, NOW - 1)))
        assertEquals(TxStatus.AUTO_PAID, d.status)
        assertEquals(OrderStatus.PAID, d.newOrderStatus)
        assertTrue(d.late)
    }

    @Test fun not_late_if_any_qr_still_valid_or_never_expires() {
        assertFalse(Reconciler.isLate(listOf(NOW - 1, NOW + 60_000), NOW))
        assertFalse(Reconciler.isLate(listOf(NOW - 1, null), NOW))
        assertFalse(Reconciler.isLate(emptyList(), NOW))
        assertTrue(Reconciler.isLate(listOf(NOW - 1), NOW))
    }

    @Test fun late_underpaid_is_still_underpaid() {
        assertEquals(TxStatus.UNDERPAID, run(pay(amount = 1_000), order(expiries = listOf(NOW - 1))).status)
    }

    @Test fun qr_expiry_config() {
        assertNull("0 = không hết hạn (mặc định)", OrderQr.expiresAt(NOW, 0))
        assertEquals(NOW + 15 * 60_000L, OrderQr.expiresAt(NOW, 15))
        assertFalse(OrderQr.isExpired(null, Long.MAX_VALUE))
        assertTrue(OrderQr.isExpired(NOW, NOW))
        assertFalse(OrderQr.isExpired(NOW + 1, NOW))
    }

    // ------------------------------------------------ Thao tác OWNER (BRD 7.2)

    private fun tx(status: TxStatus = TxStatus.MANUAL_REVIEW, orderId: Long? = 1L) = TxState(50, status, orderId)

    @Test fun confirm_paid_marks_order_paid_once() {
        val r = OwnerActions.confirmPaid(tx(), OrderState(1, OrderStatus.MANUAL_REVIEW))
        assertEquals(TxStatus.RESOLVED_PAID, r.tx.status)
        assertEquals(OrderStatus.PAID, r.orders.single().status)
        assertEquals(1L to 50L, r.paidTransactionForOrder)
        expectError { OwnerActions.confirmPaid(tx(), OrderState(1, OrderStatus.PAID)) }
    }

    @Test fun confirm_underpaid_is_allowed_by_owner() {
        val r = OwnerActions.confirmPaid(tx(TxStatus.UNDERPAID), OrderState(1, OrderStatus.PENDING))
        assertEquals(OrderStatus.PAID, r.orders.single().status)
    }

    @Test fun confirm_requires_linked_order_and_open_exception() {
        expectError { OwnerActions.confirmPaid(tx(TxStatus.UNMATCHED, null), null) }
        expectError { OwnerActions.confirmPaid(tx(TxStatus.AUTO_PAID), OrderState(1, OrderStatus.PENDING)) }
        expectError { OwnerActions.confirmPaid(tx(TxStatus.REJECTED), OrderState(1, OrderStatus.PENDING)) }
        expectError { OwnerActions.confirmPaid(tx(orderId = 2), OrderState(1, OrderStatus.PENDING)) }
    }

    @Test fun reject_releases_order_only_when_no_other_open_exception() {
        val r = OwnerActions.reject(tx(), OrderState(1, OrderStatus.MANUAL_REVIEW), otherOpenOnOrder = 0)
        assertEquals(TxStatus.REJECTED, r.tx.status)
        assertEquals(OrderStatus.PENDING, r.orders.single().status)
        val r2 = OwnerActions.reject(tx(), OrderState(1, OrderStatus.MANUAL_REVIEW), otherOpenOnOrder = 1)
        assertTrue("còn GD chờ -> đơn giữ MANUAL_REVIEW", r2.orders.isEmpty())
        val r3 = OwnerActions.reject(tx(TxStatus.UNMATCHED, null), null, 0)
        assertEquals(TxStatus.REJECTED, r3.tx.status)
        expectError { OwnerActions.reject(tx(TxStatus.RESOLVED_PAID), null, 0) }
    }

    @Test fun reject_does_not_unpay_a_paid_order() {
        val r = OwnerActions.reject(tx(), OrderState(1, OrderStatus.PAID), 0)
        assertTrue(r.orders.isEmpty())
    }

    @Test fun link_moves_transaction_to_target_and_needs_confirmation() {
        val r = OwnerActions.link(tx(TxStatus.UNMATCHED, null), null, 0, OrderState(7, OrderStatus.PENDING))
        assertEquals(7L, r.tx.orderId)
        assertEquals(TxStatus.MANUAL_REVIEW, r.tx.status)
        assertEquals(OrderStatus.MANUAL_REVIEW, r.orders.single { it.id == 7L }.status)
    }

    @Test fun link_releases_old_order_and_refuses_paid_target() {
        val r = OwnerActions.link(tx(), OrderState(1, OrderStatus.MANUAL_REVIEW), 0, OrderState(7, OrderStatus.PENDING))
        assertEquals(OrderStatus.PENDING, r.orders.single { it.id == 1L }.status)
        expectError { OwnerActions.link(tx(), null, 0, OrderState(7, OrderStatus.PAID)) }
        expectError { OwnerActions.link(tx(orderId = 7), null, 0, OrderState(7, OrderStatus.PENDING)) }
        expectError { OwnerActions.link(tx(TxStatus.AUTO_PAID), null, 0, OrderState(7, OrderStatus.PENDING)) }
    }

    @Test fun full_exception_flow_link_then_confirm() {
        val linked = OwnerActions.link(tx(TxStatus.UNMATCHED, null), null, 0, OrderState(7, OrderStatus.PENDING))
        val target = linked.orders.single()
        val paid = OwnerActions.confirmPaid(linked.tx, target)
        assertEquals(OrderStatus.PAID, paid.orders.single().status)
        assertEquals(TxStatus.RESOLVED_PAID, paid.tx.status)
        assertFalse(paid.tx.status.isException)
    }

    // ------------------------------------------------ Phân quyền (BRD 8 + quyết định "hạn chế tối đa")

    @Test fun staff_permissions_are_minimal() {
        val allowed = Permission.entries.filter { Rbac.can(Role.STAFF, it) }.toSet()
        assertEquals(setOf(Permission.CREATE_ORDER, Permission.GENERATE_QR, Permission.VIEW_OPEN_SESSION_ORDERS), allowed)
        listOf(Permission.MANAGE_SESSIONS, Permission.HANDLE_EXCEPTIONS, Permission.VIEW_TRANSACTIONS,
            Permission.MANAGE_USERS, Permission.MANAGE_BANK_ACCOUNTS, Permission.VIEW_AUDIT).forEach {
            assertFalse("STAFF không được $it", Rbac.can(Role.STAFF, it))
        }
        expectError { Rbac.require(Role.STAFF, Permission.HANDLE_EXCEPTIONS) }
    }

    @Test fun owner_has_every_permission() {
        Permission.entries.forEach { assertTrue(Rbac.can(Role.OWNER, it)) }
    }

    // ------------------------------------------------ PIN

    @Test fun pin_hash_verifies_and_never_stores_plain_pin() {
        val salt = PinHasher.newSalt()
        val h = PinHasher.hash("2468", salt)
        assertFalse(h.contains("2468"))
        assertTrue(PinHasher.verify("2468", salt, h))
        assertFalse(PinHasher.verify("2469", salt, h))
        assertFalse("salt khác -> hash khác", h == PinHasher.hash("2468", PinHasher.newSalt()))
    }

    @Test fun pin_format() {
        assertTrue(PinHasher.isValidPin("0000"))
        assertTrue(PinHasher.isValidPin("12345678"))
        assertFalse(PinHasher.isValidPin("123"))
        assertFalse(PinHasher.isValidPin("123456789"))
        assertFalse(PinHasher.isValidPin("12a4"))
    }

    @Test fun pin_lockout_after_five_failures() {
        val l = PinLockout()
        repeat(4) { assertFalse(l.record(false, NOW)) }
        assertTrue(l.record(false, NOW))
        assertEquals(30_000L, l.remainingLockMillis(NOW))
        assertEquals(0L, l.remainingLockMillis(NOW + 30_000))
        l.record(true, NOW + 30_000)
        assertFalse(l.record(false, NOW + 30_001))
    }

    @Test fun paid_speech_text() {
        assertEquals("Đơn hàng số 345 đã thanh toán một trăm năm mươi nghìn đồng", PosSpeech.paidText(345, 150_000))
    }

    private fun expectError(block: () -> Unit) {
        try { block(); fail("phải báo lỗi") } catch (_: ActionError) { }
    }

    // ------------------------------------------------ Đơn còn chờ khi phiên đã đóng (QR thừa)

    private val pending = OrderState(9, OrderStatus.PENDING)

    @Test fun leftover_actions_only_for_pending_orders_of_closed_session_without_transactions() {
        assertTrue(OwnerActions.canResolveLeftover(SessionStatus.CLOSED, OrderStatus.PENDING, 0))
        assertFalse("phiên đang mở", OwnerActions.canResolveLeftover(SessionStatus.OPEN, OrderStatus.PENDING, 0))
        assertFalse("đã thanh toán", OwnerActions.canResolveLeftover(SessionStatus.CLOSED, OrderStatus.PAID, 0))
        assertFalse("đang chờ kiểm tra", OwnerActions.canResolveLeftover(SessionStatus.CLOSED, OrderStatus.MANUAL_REVIEW, 0))
        assertFalse("đã có giao dịch (vd. thiếu tiền)", OwnerActions.canResolveLeftover(SessionStatus.CLOSED, OrderStatus.PENDING, 1))
        assertFalse("đã huỷ", OwnerActions.canResolveLeftover(SessionStatus.CLOSED, OrderStatus.CANCELLED, 0))
    }

    @Test fun confirm_leftover_paid_uses_order_amount_or_entered_amount() {
        val (o, amt) = OwnerActions.confirmLeftoverPaid(SessionStatus.CLOSED, pending, 150_000, 0, enteredAmount = 999)
        assertEquals(OrderStatus.PAID, o.status)
        assertEquals("đơn có số tiền: dùng số tiền đơn", 150_000L, amt)
        assertEquals(42_000L, OwnerActions.confirmLeftoverPaid(SessionStatus.CLOSED, pending, 0, 0, 42_000).second)
        expectError { OwnerActions.confirmLeftoverPaid(SessionStatus.CLOSED, pending, 0, 0, null) }
        expectError { OwnerActions.confirmLeftoverPaid(SessionStatus.CLOSED, pending, 0, 0, 0) }
    }

    @Test fun leftover_actions_rejected_outside_conditions() {
        expectError { OwnerActions.confirmLeftoverPaid(SessionStatus.OPEN, pending, 150_000, 0, null) }
        expectError { OwnerActions.confirmLeftoverPaid(SessionStatus.CLOSED, pending, 150_000, 1, null) }
        expectError { OwnerActions.confirmLeftoverPaid(SessionStatus.CLOSED, OrderState(9, OrderStatus.PAID), 150_000, 0, null) }
        expectError { OwnerActions.cancelLeftover(SessionStatus.OPEN, pending, 0) }
        expectError { OwnerActions.cancelLeftover(SessionStatus.CLOSED, pending, 1) }
        expectError { OwnerActions.cancelLeftover(SessionStatus.CLOSED, OrderState(9, OrderStatus.CANCELLED), 0) }
    }

    @Test fun cancel_leftover_marks_order_cancelled() {
        assertEquals(OrderStatus.CANCELLED, OwnerActions.cancelLeftover(SessionStatus.CLOSED, pending, 0).status)
    }

    @Test fun payment_for_cancelled_order_goes_to_owner_and_order_stays_cancelled() {
        val d = run(pay(), order(status = OrderStatus.CANCELLED))
        assertEquals(TxStatus.MANUAL_REVIEW, d.status)
        assertEquals(TxReason.ORDER_CANCELLED, d.reason)
        assertNull(d.newOrderStatus)
        assertEquals(1345L, d.orderId)
    }

    @Test fun cannot_link_to_cancelled_order() {
        expectError { OwnerActions.link(tx(TxStatus.UNMATCHED, null), null, 0, OrderState(7, OrderStatus.CANCELLED)) }
    }

}

class PosOpenAmountTest {
    private val NOW = 1_800_000_000_000L
    private fun open(status: OrderStatus = OrderStatus.PENDING, others: Int = 0, expiries: List<Long?> = listOf(null)) =
        OrderSnapshot(9, "201226S1D7", "201226S1", 7, 1, OrderQr.OPEN_AMOUNT, status, "970436", "0011001234567", expiries, others)
    private fun pay(amount: Long, text: String = "MBVCB.1.BMS1D7") = IncomingPayment("vietcombank", "****4567", amount, NOW, text)
    private fun run(p: IncomingPayment, o: OrderSnapshot) = Reconciler.reconcile(p, lookup(o))

    @Test fun open_amount_order_is_paid_by_any_single_amount() {
        listOf(1L, 10_000L, 2_500_000L).forEach { amt ->
            val d = run(pay(amt), open())
            assertEquals(TxStatus.AUTO_PAID, d.status)
            assertEquals(TxReason.OPEN_AMOUNT, d.reason)
            assertEquals(OrderStatus.PAID, d.newOrderStatus)
        }
    }

    @Test fun open_amount_order_still_single_payment() {
        assertEquals(TxReason.SECOND_PAYMENT, run(pay(5_000), open(OrderStatus.PAID, others = 1)).reason)
        assertEquals(TxReason.SECOND_PAYMENT, run(pay(5_000), open(others = 1)).reason)
    }

    @Test fun open_amount_still_needs_reference_and_account() {
        assertEquals(TxStatus.UNMATCHED, run(pay(5_000, "chuyen tien"), open()).status)
        assertEquals(TxReason.ACCOUNT_MISMATCH, Reconciler.reconcile(IncomingPayment("vietcombank", "****9999", 5_000, NOW, "BMS1D7")) { open() }.reason)
    }

    @Test fun open_amount_late_after_closed_qrs_is_paid_and_flagged() {
        val d = run(pay(5_000), open(expiries = listOf(NOW - 1)))
        assertEquals(TxStatus.AUTO_PAID, d.status)
        assertTrue(d.late)
    }

    @Test fun open_amount_qr_has_no_amount_tag() {
        val p = VietQr.buildPayload(TransferInfo("970436", "0011001234567", null, null, OrderRef.Legacy(1, 7).text))
        assertTrue("QR tĩnh (khách tự nhập)", p.startsWith("000201010211"))
        assertFalse("không có tag 54", VietQr.parseTlv(p).containsKey("54"))
        assertTrue(p.contains("BMS1D7"))
    }
}
