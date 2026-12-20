package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.parser.TransactionParser

/** E-wallets (MoMo, ZaloPay, Viettel Money...) push many promo / cashback messages with amounts: never announce them. */
class WalletPromoTest {
    private val parser = TransactionParser()

    private fun notCredit(text: String) {
        val r = parser.parse(text)
        assertNotEquals("must not be read as money in: $text", ParseStatus.OK to TransactionType.CREDIT, r.status to r.type)
    }

    @Test fun promos_and_cashback_are_ignored() {
        notCredit("Nhận ngay voucher 50.000đ khi thanh toán hóa đơn điện")
        notCredit("Bạn được tặng 20.000đ hoàn tiền vào ví. Hạn dùng 31/12")
        notCredit("Hoàn tiền 10.000đ đã được cộng vào Ví")
        notCredit("Ưu đãi: giảm 30.000đ cho đơn từ 100.000đ")
        notCredit("Khuyến mãi: Nạp 100.000đ nhận ngay 20.000đ")
        notCredit("Cashback +15.000đ cho giao dịch của bạn")
        notCredit("Bạn có 5.000 điểm thưởng mới")
    }

    @Test fun real_transfers_into_wallet_are_still_read() {
        val a = parser.parse("Bạn vừa nhận được 200.000đ từ NGUYEN VAN A. Lời nhắn: tien hang")
        assertEquals(ParseStatus.OK, a.status); assertEquals(TransactionType.CREDIT, a.type); assertEquals(200_000L, a.amount)
        val b = parser.parse("Nhận tiền thành công +150.000đ từ TRAN THI B")
        assertEquals(ParseStatus.OK, b.status); assertEquals(150_000L, b.amount)
    }

    @Test fun customer_note_saying_refund_does_not_block_a_real_transfer() {
        val r = parser.parse("TK 0011xxx123 +500.000 VND. SD 2.000.000 VND. ND: hoan tien don hang 123")
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(TransactionType.CREDIT, r.type)
        assertEquals(500_000L, r.amount)
    }
}
