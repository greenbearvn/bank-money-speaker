package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.dedup.DedupRecord
import vn.bankmoneyspeaker.dedup.DuplicateDetector
import vn.bankmoneyspeaker.domain.BankFilter
import vn.bankmoneyspeaker.parser.BankCatalog
import vn.bankmoneyspeaker.parser.ParseResult
import vn.bankmoneyspeaker.parser.TransactionParser
import vn.bankmoneyspeaker.sms.AssembledSms
import vn.bankmoneyspeaker.sms.SmsAssembler
import vn.bankmoneyspeaker.sms.SmsPart

/** Test module SMS Banking bằng SMS giả lập theo định dạng Vietcombank (toàn bộ số là số giả). */
class SmsModuleTest {

    private val parser = TransactionParser()
    private val vcbOn = AppSettings(bankAuto = false, smsSourceEnabled = true, selectedBankIds = setOf("vietcombank"), banks = BankCatalog.defaults)

    // ---------------------------------------------------------------- Lọc sender / ghép SMS

    @Test fun `multipart sms is joined in order per sender`() {
        val out = SmsAssembler.assemble(listOf(
            SmsPart("Vietcombank", "SD TK 0011001234567 +1,500,000VND luc 19-12-2026 13:05:10. SD 53,516,801VND. "),
            SmsPart("Vietcombank", "Ref MBVCB.12345678901.123456.NGUYEN VAN A chuyen tien tien hang")
        ))
        assertEquals(1, out.size)
        assertTrue(out[0].body.contains("13:05:10. SD 53,516,801VND. Ref MBVCB"))
    }

    @Test fun `parts from different senders are not mixed`() {
        val out = SmsAssembler.assemble(listOf(SmsPart("Vietcombank", "a"), SmsPart("0901234567", "b"), SmsPart("Vietcombank", "c")))
        assertEquals(listOf(AssembledSms("Vietcombank", "ac"), AssembledSms("0901234567", "b")), out)
    }

    @Test fun `only selected bank senders pass filter`() {
        val msgs = listOf(AssembledSms("Vietcombank", "x"), AssembledSms("VIETCOMBANK", "x"), AssembledSms("0901234567", "x"), AssembledSms("MBBANK", "x"))
        assertEquals(listOf("Vietcombank", "VIETCOMBANK"), SmsAssembler.filterMonitored(msgs, vcbOn).map { it.sender })
    }

    @Test fun `vietcombank short code 6167 passes filter`() {
        val msgs = listOf(AssembledSms("6167", "x"), AssembledSms("+6167", "x"), AssembledSms("61670", "x"))
        assertEquals(listOf("6167", "+6167"), SmsAssembler.filterMonitored(msgs, vcbOn).map { it.sender })
        assertEquals("vietcombank", BankFilter.findBankParser(vcbOn, TransactionSource.SMS, "6167")?.bank?.id)
    }

    @Test fun `sms source off drops everything`() {
        assertTrue(SmsAssembler.filterMonitored(listOf(AssembledSms("Vietcombank", "x")), vcbOn.copy(smsSourceEnabled = false)).isEmpty())
        assertNull(BankFilter.findBankParser(vcbOn.copy(smsSourceEnabled = false), TransactionSource.SMS, "Vietcombank"))
        assertNotNull(BankFilter.findBankParser(vcbOn, TransactionSource.SMS, "Vietcombank"))
    }

    @Test fun `incoming message is marked sms and simulated`() {
        val m = SmsAssembler.toIncoming(AssembledSms("Vietcombank", "body"), 123L, simulated = true)
        assertEquals(TransactionSource.SMS, m.source); assertEquals("Vietcombank", m.origin)
        assertNull(m.title); assertEquals(123L, m.receivedAt); assertTrue(m.simulated)
    }

    // ---------------------------------------------------------------- Phân tích SMS Vietcombank

    @Test fun `vcb sms credit`() {
        val r = parser.parse("SD TK 0011001234567 +500,000VND luc 19-12-2026 13:05:10. SD 52,516,801VND. Ref MBVCB.12345678901.123456.NGUYEN VAN A chuyen tien")
        assertEquals(ParseStatus.OK, r.status); assertEquals(TransactionType.CREDIT, r.type)
        assertEquals(500_000L, r.amount); assertEquals(52_516_801L, r.balance)
        assertEquals("****4567", r.accountMasked); assertNotNull(r.transactionTime); assertTrue(r.isSpeakable)
    }

    @Test fun `vcb sms debit`() {
        val r = parser.parse("SD TK 0011001234567 -2,000,000VND luc 19-12-2026 14:00:01. SD 50,516,801VND. Ref 123456.191226.140001.Thanh toan hoa don")
        assertEquals(TransactionType.DEBIT, r.type); assertEquals(2_000_000L, r.amount); assertEquals(50_516_801L, r.balance)
    }

    @Test fun `vcb sms with spaces and VND separated`() {
        val r = parser.parse("Vietcombank: SD TK 0011001234567 +10,000 VND luc 19-12-2026 15:10:00. SD 52,526,801 VND. Ref IBFT.987654.Chuyen tien")
        assertEquals(TransactionType.CREDIT, r.type); assertEquals(10_000L, r.amount); assertEquals(52_526_801L, r.balance)
    }

    @Test fun `vcb otp sms is ignored`() {
        assertEquals(ParseStatus.IGNORED_OTP, parser.parse("Ma OTP cua Quy khach la 482913. Tuyet doi KHONG cung cap OTP cho bat ky ai. Vietcombank").status)
        assertEquals(ParseStatus.IGNORED_OTP, parser.parse("Vietcombank: 739204 la ma xac thuc OTP giao dich chuyen 5,000,000VND. KHONG chia se ma nay.").status)
    }

    @Test fun `vcb advertising sms is not a transaction`() {
        val r = parser.parse("Vietcombank tran trong thong bao: Uu dai hoan tien 10% toi da 200,000VND khi thanh toan the. Chi tiet LH 1900545413")
        assertFalse(r.isSpeakable)
    }

    // ---------------------------------------------------------------- Chống trùng SMS + Notification

    private fun rec(r: ParseResult, source: TransactionSource, at: Long) = DedupRecord(
        id = 0, bankId = "vietcombank", source = source, type = r.type, amount = r.amount ?: 0,
        balance = r.balance, description = r.description, accountMasked = r.accountMasked,
        transactionId = r.transactionId, transactionTime = r.transactionTime, receivedAt = at,
        notificationKey = null, contentHash = null
    )

    @Test fun `same transaction via sms and app notification is duplicate`() {
        val t0 = 1_766_124_310_000L
        val notif = parser.parse("Thông báo VCB", "Số dư TK VCB 0011001234567 +500,000 VND lúc 19-12-2026 13:05:10. Số dư 52,516,801 VND. Ref MBVCB.12345678901.123456.NGUYEN VAN A chuyen tien")
        val sms = parser.parse("SD TK 0011001234567 +500,000VND luc 19-12-2026 13:05:10. SD 52,516,801VND. Ref MBVCB.12345678901.123456.NGUYEN VAN A chuyen tien")
        val existing = rec(notif, TransactionSource.NOTIFICATION, t0).copy(id = 1)
        val d = DuplicateDetector().evaluate(rec(sms, TransactionSource.SMS, t0 + 4_000), listOf(existing))
        assertEquals(DuplicateStatus.DUPLICATE, d.status)
    }

    @Test fun `two different sms credits same amount are unique`() {
        val t0 = 1_766_124_310_000L
        val a = parser.parse("SD TK 0011001234567 +500,000VND luc 19-12-2026 13:05:10. SD 52,516,801VND. Ref MBVCB.11111111111.111111.A chuyen")
        val b = parser.parse("SD TK 0011001234567 +500,000VND luc 19-12-2026 13:06:20. SD 53,016,801VND. Ref MBVCB.22222222222.222222.B chuyen")
        val d = DuplicateDetector().evaluate(rec(b, TransactionSource.SMS, t0 + 70_000), listOf(rec(a, TransactionSource.SMS, t0).copy(id = 1)))
        assertEquals(DuplicateStatus.UNIQUE, d.status)
    }
}
