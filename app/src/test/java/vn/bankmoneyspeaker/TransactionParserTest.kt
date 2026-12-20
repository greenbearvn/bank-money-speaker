package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.parser.TransactionParser

class TransactionParserTest {

    private val parser = TransactionParser()

    private fun credit(text: String, expected: Long) {
        val r = parser.parse(text)
        assertEquals("status for: $text (${r.reason})", ParseStatus.OK, r.status)
        assertEquals("type for: $text", TransactionType.CREDIT, r.type)
        assertEquals("amount for: $text", expected, r.amount)
    }

    // ---------------------------------------------------------------- Parse số tiền

    @Test fun `parse plus with comma separators`() = credit("+500,000 VND", 500_000)
    @Test fun `parse plus with dot separators`() = credit("+500.000 VND", 500_000)
    @Test fun `parse millions with commas`() = credit("+1,500,000 VND", 1_500_000)
    @Test fun `parse millions with dots`() = credit("+1.500.000 VND", 1_500_000)
    @Test fun `parse ghi co`() = credit("Ghi có 500.000 VND", 500_000)
    @Test fun `parse nhan duoc dong`() = credit("Nhận được 500.000 đồng", 500_000)
    @Test fun `parse so tien plain number`() = credit("So tien: +500000 VND", 500_000)
    @Test fun `parse dong suffix d`() = credit("TK cua ban +250.000d", 250_000)
    @Test fun `parse amount without space before currency`() = credit("+1,500,000VND", 1_500_000)
    @Test fun `parse amount with decimals`() = credit("+500,000.00 VND", 500_000)

    @Test
    fun `parse full notification with description`() {
        val r = parser.parse("+500.000 VND\nND: Thanh toan don hang 123")
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(500_000L, r.amount)
        assertEquals(TransactionType.CREDIT, r.type)
        assertEquals("Thanh toan don hang 123", r.description)
    }

    @Test
    fun `amount stored as Long supports large values`() {
        val r = parser.parse("+12.345.678.900 VND")
        assertEquals(12_345_678_900L, r.amount)
    }

    @Test
    fun `parseAmountNumber handles separators`() {
        assertEquals(500_000L, TransactionParser.parseAmountNumber("500.000"))
        assertEquals(500_000L, TransactionParser.parseAmountNumber("500,000"))
        assertEquals(1_500_000L, TransactionParser.parseAmountNumber("1.500.000"))
        assertEquals(500_000L, TransactionParser.parseAmountNumber("500000"))
        assertNull(TransactionParser.parseAmountNumber("2.5"))
        assertNull(TransactionParser.parseAmountNumber("1.500,000"))
        assertNull(TransactionParser.parseAmountNumber("abc"))
    }

    // ---------------------------------------------------------------- CREDIT / DEBIT

    @Test
    fun `minus sign is debit`() {
        val r = parser.parse("-500.000 VND")
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(TransactionType.DEBIT, r.type)
        assertEquals(500_000L, r.amount)
    }

    @Test
    fun `ghi no is debit`() {
        val r = parser.parse("Ghi nợ 500.000 VND")
        assertEquals(TransactionType.DEBIT, r.type)
        assertEquals(500_000L, r.amount)
    }

    @Test
    fun `ghi co is credit`() {
        assertEquals(TransactionType.CREDIT, parser.parse("Ghi có 500.000 VND").type)
    }

    @Test
    fun `amount without direction needs review and is not speakable`() {
        val r = parser.parse("Giao dịch 500.000 VND thành công")
        assertEquals(ParseStatus.NEEDS_REVIEW, r.status)
        assertEquals(TransactionType.UNKNOWN, r.type)
        assertFalse(r.isSpeakable)
    }

    @Test
    fun `conflicting sign and keyword needs review`() {
        val r = parser.parse("Ghi nợ +500.000 VND")
        assertEquals(ParseStatus.NEEDS_REVIEW, r.status)
        assertFalse(r.isSpeakable)
    }

    @Test
    fun `description keywords do not decide transaction type`() {
        // "chuyen di" nằm trong nội dung CK, không được làm đổi loại giao dịch.
        val r = parser.parse("+300.000 VND. ND: tien chuyen di cho ban")
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(TransactionType.CREDIT, r.type)
    }

    // ---------------------------------------------------------------- Số dư / TK / mã GD

    @Test
    fun `balance is not mistaken for transaction amount`() {
        val r = parser.parse("So tien: +500000 VND\nSo du: 2,000,000 VND\nND: Thanh toan don hang 123")
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(500_000L, r.amount)
        assertEquals(2_000_000L, r.balance)
        assertEquals("Thanh toan don hang 123", r.description)
    }

    @Test
    fun `balance before amount is not mistaken`() {
        val r = parser.parse("Số dư: 2.000.000 VND. Ghi có 500.000 VND")
        assertEquals(500_000L, r.amount)
        assertEquals(2_000_000L, r.balance)
        assertEquals(TransactionType.CREDIT, r.type)
    }

    @Test
    fun `balance only is not a transaction`() {
        val r = parser.parse("So du: 2,000,000 VND")
        assertEquals(ParseStatus.NOT_TRANSACTION, r.status)
        assertNull(r.amount)
        assertEquals(2_000_000L, r.balance)
    }

    @Test
    fun `account number is not mistaken for amount`() {
        val r = parser.parse("TK 1234567890 +200,000 VND. SD: 1,800,000 VND")
        assertEquals(200_000L, r.amount)
        assertEquals(TransactionType.CREDIT, r.type)
        assertEquals("****7890", r.accountMasked)
        assertEquals(1_800_000L, r.balance)
    }

    @Test
    fun `masked account and transaction id and time are extracted`() {
        val r = parser.parse(
            "TK 0011xxx123 +1,500,000VND luc 19-12-2026 10:30:00. SD 2,000,000VND. Ref FT24353123456. ND: Nguyen Van A chuyen tien"
        )
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(1_500_000L, r.amount)
        assertEquals(TransactionType.CREDIT, r.type)
        assertEquals(2_000_000L, r.balance)
        assertEquals("FT24353123456", r.transactionId)
        assertEquals("****x123", r.accountMasked)
        assertEquals("Nguyen Van A chuyen tien", r.description)
        assertNotNull(r.transactionTime)
    }

    @Test
    fun `transaction code is not mistaken for amount`() {
        val r = parser.parse("Ma GD: 987654321. Ghi co 500.000 VND")
        assertEquals(500_000L, r.amount)
        assertEquals("987654321", r.transactionId)
    }

    @Test
    fun `numbers inside description are ignored`() {
        val r = parser.parse("+100.000 VND. ND: don hang 999.000 VND so 123")
        assertEquals(100_000L, r.amount)
    }

    @Test
    fun `dates and times are not amounts`() {
        val r = parser.parse("Ngay 19/12/2026 10:30 tai khoan nhan duoc 50.000 VND")
        assertEquals(50_000L, r.amount)
        assertEquals(TransactionType.CREDIT, r.type)
    }

    @Test
    fun `fee is not mistaken for amount`() {
        val r = parser.parse("+500.000 VND. Phi 1.100 VND")
        assertEquals(500_000L, r.amount)
    }

    @Test
    fun `two different signed amounts need review`() {
        val r = parser.parse("+500.000 VND va +200.000 VND")
        assertEquals(ParseStatus.NEEDS_REVIEW, r.status)
        assertFalse(r.isSpeakable)
    }

    // ---------------------------------------------------------------- OTP

    @Test
    fun `otp message is ignored`() {
        assertEquals(ParseStatus.IGNORED_OTP, parser.parse("Ma OTP cua ban la 123456. Khong chia se ma nay.").status)
    }

    @Test
    fun `otp with amount is still ignored`() {
        val r = parser.parse("OTP: 482913 de xac nhan chuyen 500,000 VND den TK 0123")
        assertEquals(ParseStatus.IGNORED_OTP, r.status)
        assertFalse(r.isSpeakable)
    }

    @Test
    fun `code before otp keyword is ignored`() {
        assertEquals(ParseStatus.IGNORED_OTP, parser.parse("123456 la ma xac thuc giao dich cua Quy khach").status)
    }

    @Test
    fun `security warning without code does not block real credit`() {
        val r = parser.parse("TK 0011xxx123 +500,000VND. SD 2,000,000VND. Khong cung cap OTP cho bat ky ai.")
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(500_000L, r.amount)
    }

    // ---------------------------------------------------------------- Rỗng / sai định dạng

    @Test
    fun `empty content is not a transaction`() {
        assertEquals(ParseStatus.NOT_TRANSACTION, parser.parse("").status)
        assertEquals(ParseStatus.NOT_TRANSACTION, parser.parse("   ").status)
        assertEquals(ParseStatus.NOT_TRANSACTION, parser.parse(null).status)
        assertEquals(ParseStatus.NOT_TRANSACTION, parser.parse(null, null).status)
    }

    @Test
    fun `malformed content is not a transaction`() {
        assertEquals(ParseStatus.NOT_TRANSACTION, parser.parse("Chuc mung nam moi!").status)
        assertEquals(ParseStatus.NOT_TRANSACTION, parser.parse("Ban co 3 thong bao moi").status)
        assertEquals(ParseStatus.NOT_TRANSACTION, parser.parse("+abc VND").status)
        assertEquals(ParseStatus.NOT_TRANSACTION, parser.parse("+0 VND").status)
    }

    @Test
    fun `promotion with percent is not read as amount`() {
        val r = parser.parse("Giam 50% cho don hang")
        assertEquals(ParseStatus.NOT_TRANSACTION, r.status)
    }

    // ---------------------------------------------------------------- Tùy biến ngân hàng

    @Test
    fun `custom regex and keywords from bank config`() {
        val p = TransactionParser(extraCreditKeywords = listOf("tiền về"), customAmountRegex = "tien ve:\\s*([\\d.]+)")
        val r = p.parse("Tiền về: 750.000")
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(750_000L, r.amount)
        assertEquals(TransactionType.CREDIT, r.type)
    }

    @Test
    fun `title and text are combined`() {
        val r = parser.parse("Biến động số dư", "+500.000 VND ND: abc")
        assertEquals(500_000L, r.amount)
        assertTrue(r.isSpeakable)
    }

    // ---------------------------------------------------------------- Định dạng Vietcombank (số giả)

    @Test
    fun `vietcombank debit notification`() {
        val r = parser.parse(
            "Thông báo VCB",
            "Số dư TK VCB 1234567017 -10,000 VND lúc 19-12-2026 12:51:56. Số dư 52,016,801 VND. Ref Ecom.EW12345678901278.VED.1234567864.CashIn.8757a2d84783"
        )
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(TransactionType.DEBIT, r.type)
        assertEquals(10_000L, r.amount)
        assertEquals(52_016_801L, r.balance)
        assertEquals("****7017", r.accountMasked)
        assertEquals("ECOM.EW12345678901278.VED.1234567864.CASHIN.8757A2D84783", r.transactionId)
        assertNotNull(r.transactionTime)
    }

    @Test
    fun `vietcombank credit notification`() {
        val r = parser.parse(
            "Thông báo VCB",
            "Số dư TK VCB 1234567017 +500,000 VND lúc 19-12-2026 13:05:10. Số dư 52,516,801 VND. Ref MBVCB.12345678901.123456.NGUYEN VAN A chuyen tien"
        )
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(TransactionType.CREDIT, r.type)
        assertEquals(500_000L, r.amount)
        assertEquals(52_516_801L, r.balance)
        assertTrue(r.isSpeakable)
        assertTrue(r.transactionId!!.startsWith("MBVCB.12345678901.123456"))
    }
}
