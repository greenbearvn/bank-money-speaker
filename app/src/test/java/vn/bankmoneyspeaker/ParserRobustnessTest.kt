package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.domain.BankFilter
import vn.bankmoneyspeaker.parser.TransactionParser

/** Audit of the notification pipeline: missing data, balance vs amount, money formats, filter and caching. */
class ParserRobustnessTest {
    private val parser = TransactionParser()

    private fun ok(text: String, type: TransactionType, amount: Long, title: String? = null) {
        val r = parser.parse(title, text)
        assertEquals("status for: $text (${r.reason})", ParseStatus.OK, r.status)
        assertEquals("type for: $text", type, r.type)
        assertEquals("amount for: $text", amount, r.amount)
    }

    private fun notSpeakable(text: String?, title: String? = null) {
        val r = parser.parse(title, text)
        assertFalse("must not be read aloud: $text -> ${r.status} ${r.amount}", r.isSpeakable)
    }

    // ------------------------------------------------------------ missing / broken data

    @Test fun `nothing at all`() {
        assertEquals(ParseStatus.NOT_TRANSACTION, parser.parse(null, null).status)
        assertEquals(ParseStatus.NOT_TRANSACTION, parser.parse("   ", "").status)
    }

    @Test fun `amount only in the title`() = ok("TK 0011xxx999", TransactionType.CREDIT, 200_000, title = "Biến động số dư +200.000 VND")

    @Test fun `bien dong so du is the change not the balance`() {
        ok("Biến động số dư: -350.000 VND. Số dư: 2.000.000 VND", TransactionType.DEBIT, 350_000)
        val r = parser.parse("Biến động số dư: -350.000 VND. Số dư: 2.000.000 VND")
        assertEquals(2_000_000L, r.balance)
    }

    @Test fun `sign or currency without a number`() {
        notSpeakable("TK 0011xxx999 + VND luc 25-12-2026 10:00")
        notSpeakable("Ghi co VND")
    }

    @Test fun `zero and absurdly long amounts`() {
        notSpeakable("TK 0011xxx999 +0 VND")
        notSpeakable("TK 0011xxx999 +9999999999999999 VND")
    }

    @Test fun `notification cut in the middle of the balance`() {
        val r = parser.parse("TK 0011xxx999 +1.500.000 VND luc 25-12-2026 10:00:00. SD 2.0")
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(1_500_000L, r.amount)
    }

    @Test fun `missing account id and time still parse`() {
        val r = parser.parse("Ghi co +300.000 VND")
        assertEquals(ParseStatus.OK, r.status)
        assertNull(r.accountMasked)
        assertNull(r.transactionId)
        assertNull(r.transactionTime)
    }

    @Test fun `amount without direction is never spoken`() = notSpeakable("Giao dich 450.000 VND tai cua hang")

    // ------------------------------------------------------------ balance vs amount

    @Test fun `signed balance alone is not a transaction`() {
        val r = parser.parse("So du kha dung: +5.000.000 VND")
        assertEquals(ParseStatus.NOT_TRANSACTION, r.status)
        assertEquals(5_000_000L, r.balance)
    }

    /** Vietcombank: "Số dư TK ... +50,000VND" is the change; the balance comes after "SD". */
    @Test fun `vietcombank style change after so du tk`() {
        val r = parser.parse("So du TK VCB 0011001234567 +50,000VND luc 25-12-2026 10:00:00. So du 1,050,000VND")
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(50_000L, r.amount)
        assertEquals(1_050_000L, r.balance)
    }

    @Test fun `amount and balance with the same currency are told apart`() {
        val r = parser.parse("GD: +200.000VND. SD: 5.000.000VND")
        assertEquals(200_000L, r.amount)
        assertEquals(5_000_000L, r.balance)
        val r2 = parser.parse("SD cuoi 7.000.000 VND. Ghi no 150.000 VND")
        assertEquals(TransactionType.DEBIT, r2.type)
        assertEquals(150_000L, r2.amount)
        assertEquals(7_000_000L, r2.balance)
    }

    // ------------------------------------------------------------ money formats (Long, no Double)

    @Test fun `bank money formats`() {
        ok("TK 0011xxx999 +500 000 VND", TransactionType.CREDIT, 500_000)
        ok("Ghi co 1 500 000 VND", TransactionType.CREDIT, 1_500_000)
        ok("TK 0011xxx999 -2 000 000d", TransactionType.DEBIT, 2_000_000)
        ok("TK 0011xxx999 +500.000,00 VND", TransactionType.CREDIT, 500_000)
        ok("Ghi co VND 1,250,000", TransactionType.CREDIT, 1_250_000)
        ok("Ban vua nhan 75.000đ", TransactionType.CREDIT, 75_000)
        ok("TK 0011xxx999 +100.000.000.000 VND", TransactionType.CREDIT, 100_000_000_000)
    }

    @Test fun `space grouping only for money`() {
        assertEquals("+1.500.000 vnd", TransactionParser.joinSpaceGroupedAmounts("+1 500 000 vnd"))
        assertEquals("tk 1234 567 luc 10:00", TransactionParser.joinSpaceGroupedAmounts("tk 1234 567 luc 10:00"))
        assertEquals("ma otp 123 456 het han", TransactionParser.joinSpaceGroupedAmounts("ma otp 123 456 het han"))
        // Indexes must stay aligned with the original text.
        val s = "so tien 12 345 678 dong"
        assertEquals(s.length, TransactionParser.joinSpaceGroupedAmounts(s).length)
    }

    @Test fun `ambiguous decimal amounts are rejected, not guessed`() {
        assertNull(TransactionParser.parseAmountNumber("2.5"))
        assertNull(TransactionParser.parseAmountNumber("1.500,000"))
        assertNull(TransactionParser.parseAmountNumber("500.000.00"))
    }

    // ------------------------------------------------------------ filter and caching

    private val settings = AppSettings(bankAuto = false, selectedBankIds = setOf("mbbank"))

    @Test fun `package filter before reading content`() {
        assertTrue(BankFilter.passesPackageFilter(settings, "com.mbmobile"))
        assertFalse(BankFilter.passesPackageFilter(settings, "com.facebook.orca"))
        assertFalse(BankFilter.passesPackageFilter(settings.copy(notificationSourceEnabled = false), "com.mbmobile"))
        // Settings not loaded yet: only the bank catalog passes, never chat apps.
        assertTrue(BankFilter.passesPackageFilter(null, "com.VCB"))
        assertFalse(BankFilter.passesPackageFilter(null, "com.facebook.orca"))
        assertFalse(BankFilter.passesPackageFilter(null, "com.zing.zalo"))
    }

    @Test fun `parsers are built once per bank list, not per notification`() {
        val a = BankFilter.findBankParser(settings, TransactionSource.NOTIFICATION, "com.mbmobile")
        val b = BankFilter.findBankParser(settings.copy(), TransactionSource.NOTIFICATION, "com.mbmobile")
        assertSame(a, b)
        val other = BankFilter.findBankParser(settings.copy(selectedBankIds = setOf("mbbank", "vietcombank")),
            TransactionSource.NOTIFICATION, "com.mbmobile")
        assertEquals("mbbank", other?.bank?.id)
    }
}
