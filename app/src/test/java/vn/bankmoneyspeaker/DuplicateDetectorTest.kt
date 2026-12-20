package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.dedup.DedupRecord
import vn.bankmoneyspeaker.dedup.DuplicateDetector
import vn.bankmoneyspeaker.parser.TransactionParser

class DuplicateDetectorTest {

    private val detector = DuplicateDetector(windowMillis = 3 * 60_000L)
    private val t0 = 1_766_000_000_000L

    private fun rec(
        id: Long = 0,
        source: TransactionSource = TransactionSource.NOTIFICATION,
        txId: String? = null,
        amount: Long = 500_000,
        desc: String? = "Thanh toan don hang 123",
        balance: Long? = null,
        at: Long = t0,
        key: String? = null,
        hash: String? = null,
        account: String? = null,
        bank: String = "mbbank",
        type: TransactionType = TransactionType.CREDIT
    ) = DedupRecord(
        id = id, bankId = bank, source = source, transactionId = txId, accountMasked = account,
        amount = amount, type = type, description = desc, balance = balance, receivedAt = at,
        transactionTime = null, notificationKey = key, contentHash = hash
    )

    @Test
    fun `no history is unique`() {
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(rec(), emptyList()).status)
    }

    // -------------------------------------------------- Notification

    @Test
    fun `same notification reposted is duplicate`() {
        val existing = rec(id = 1, key = "0|com.mbmobile|1|null|10123", hash = "abc")
        val again = rec(key = "0|com.mbmobile|1|null|10123", hash = "abc", at = t0 + 2_000)
        val d = detector.evaluate(again, listOf(existing))
        assertEquals(DuplicateStatus.DUPLICATE, d.status)
        assertEquals(1L, d.matchedId)
    }

    @Test
    fun `same notification key updated with same transaction is duplicate`() {
        val existing = rec(id = 1, key = "k1", hash = "h1")
        val updated = rec(key = "k1", hash = "h2", at = t0 + 5_000)
        assertEquals(DuplicateStatus.DUPLICATE, detector.evaluate(updated, listOf(existing)).status)
    }

    @Test
    fun `same transaction id is duplicate even outside window`() {
        val existing = rec(id = 7, txId = "FT123456", at = t0)
        val later = rec(txId = "ft123456", at = t0 + 60 * 60_000L)
        assertEquals(DuplicateStatus.DUPLICATE, detector.evaluate(later, listOf(existing)).status)
    }

    // -------------------------------------------------- SMS vs Notification

    @Test
    fun `same transaction via sms and notification is duplicate`() {
        val notif = rec(id = 1, source = TransactionSource.NOTIFICATION, key = "k1", hash = "h1")
        val sms = rec(source = TransactionSource.SMS, at = t0 + 20_000)
        assertEquals(DuplicateStatus.DUPLICATE, detector.evaluate(sms, listOf(notif)).status)
    }

    @Test
    fun `sms and notification with same balance is duplicate`() {
        val notif = rec(id = 1, desc = null, balance = 2_000_000)
        val sms = rec(source = TransactionSource.SMS, desc = null, balance = 2_000_000, at = t0 + 10_000)
        assertEquals(DuplicateStatus.DUPLICATE, detector.evaluate(sms, listOf(notif)).status)
    }

    @Test
    fun `sms and notification with truncated description is duplicate`() {
        val notif = rec(id = 1, desc = "Nguyen Van A chuyen tien thanh toan don hang so 123456")
        val sms = rec(source = TransactionSource.SMS, desc = "NGUYEN VAN A chuyen tien thanh toan", at = t0 + 10_000)
        assertEquals(DuplicateStatus.DUPLICATE, detector.evaluate(sms, listOf(notif)).status)
    }

    @Test
    fun `sms and notification with only amount is only suspected`() {
        val notif = rec(id = 1, desc = null)
        val sms = rec(source = TransactionSource.SMS, desc = null, at = t0 + 10_000)
        assertEquals(DuplicateStatus.SUSPECTED, detector.evaluate(sms, listOf(notif)).status)
    }

    @Test
    fun `parsed sms and notification of the same transaction are duplicate`() {
        val parser = TransactionParser()
        val n = parser.parse("Biến động số dư", "TK 0011xxx123 +500.000 VND. SD: 2.000.000 VND. ND: Thanh toan don hang 123")
        val s = parser.parse("TK 0011xxx123 +500,000VND luc 19-12-2026 10:30. SD 2,000,000VND. ND: Thanh toan don hang 123")
        val notif = rec(id = 1, desc = n.description, balance = n.balance, account = n.accountMasked, amount = n.amount!!)
        val sms = rec(source = TransactionSource.SMS, desc = s.description, balance = s.balance, account = s.accountMasked,
            amount = s.amount!!, at = t0 + 15_000)
        assertEquals(DuplicateStatus.DUPLICATE, detector.evaluate(sms, listOf(notif)).status)
    }

    // -------------------------------------------------- Không loại nhầm

    @Test
    fun `same amount different transaction ids are unique`() {
        val a = rec(id = 1, txId = "FT0001")
        val b = rec(txId = "FT0002", at = t0 + 1_000)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `same amount different balances are unique`() {
        val a = rec(id = 1, desc = null, balance = 2_000_000)
        val b = rec(desc = null, balance = 2_500_000, at = t0 + 1_000)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `same amount different descriptions are unique`() {
        val a = rec(id = 1, desc = "Thanh toan don hang 123")
        val b = rec(desc = "Thanh toan don hang 456", at = t0 + 1_000)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `same amount same description different notifications is suspected not duplicate`() {
        val a = rec(id = 1, key = "k1", hash = "h1")
        val b = rec(key = "k2", hash = "h2", at = t0 + 30_000)
        assertEquals(DuplicateStatus.SUSPECTED, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `outside window is unique`() {
        val a = rec(id = 1)
        val b = rec(source = TransactionSource.SMS, at = t0 + 10 * 60_000L)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `different bank is unique`() {
        val a = rec(id = 1, bank = "vietcombank")
        val b = rec(source = TransactionSource.SMS, at = t0 + 1_000)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `different type is unique`() {
        val a = rec(id = 1, type = TransactionType.DEBIT)
        val b = rec(source = TransactionSource.SMS, at = t0 + 1_000)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `different accounts are unique`() {
        val a = rec(id = 1, account = "****1234")
        val b = rec(source = TransactionSource.SMS, account = "****9999", at = t0 + 1_000)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `same transaction id but different amount is not duplicate`() {
        val a = rec(id = 1, txId = "ECOM", amount = 130_000, type = TransactionType.DEBIT)
        val b = rec(txId = "ECOM", amount = 10_000, type = TransactionType.DEBIT, at = t0 + 1_000)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `vietcombank refs with same prefix are different transactions`() {
        val p = TransactionParser()
        val r1 = p.parse("So du TK VCB 1234567017 +10,000 VND luc 19-12-2026 12:51:56. So du 52,016,801 VND. Ref MBVCB.11111111111.111111.NGUYEN VAN A chuyen tien")
        val r2 = p.parse("So du TK VCB 1234567017 +10,000 VND luc 19-12-2026 12:53:10. So du 52,026,801 VND. Ref MBVCB.22222222222.222222.NGUYEN VAN A chuyen tien")
        val a = rec(id = 1, txId = r1.transactionId, amount = r1.amount!!, desc = r1.description, balance = r1.balance)
        val b = rec(txId = r2.transactionId, amount = r2.amount!!, desc = r2.description, balance = r2.balance, at = t0 + 70_000)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    // -------------------------------------------------- Ngân hàng đẩy lại thông báo cũ

    @Test
    fun `old notification reposted with new key long after is duplicate`() {
        val a = rec(id = 1, key = "k1", hash = "same", balance = 52_016_801, at = t0).copy(transactionTime = t0 - 5_000)
        val b = rec(key = "k9", hash = "same", balance = 52_016_801, at = t0 + 40 * 60_000L).copy(transactionTime = t0 - 5_000)
        assertEquals(DuplicateStatus.DUPLICATE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `same transaction time and amount outside short window is duplicate`() {
        val a = rec(id = 1, desc = null, at = t0).copy(transactionTime = t0 - 1_000)
        val b = rec(desc = null, source = TransactionSource.SMS, at = t0 + 20 * 60_000L).copy(transactionTime = t0 - 1_000)
        assertEquals(DuplicateStatus.DUPLICATE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `two real transfers same amount different time outside window are unique`() {
        val a = rec(id = 1, desc = null, balance = 1_000_000, at = t0).copy(transactionTime = t0)
        val b = rec(desc = null, balance = 1_010_000, at = t0 + 20 * 60_000L).copy(transactionTime = t0 + 20 * 60_000L)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `identical content without time or balance is not assumed duplicate across long gap`() {
        val a = rec(id = 1, desc = "chuyen tien", key = "k1", hash = "h", at = t0)
        val b = rec(desc = "chuyen tien", key = "k2", hash = "h", at = t0 + 30 * 60_000L)
        assertEquals(DuplicateStatus.UNIQUE, detector.evaluate(b, listOf(a)).status)
    }

    @Test
    fun `dedup keys`() {
        assertEquals("tx:mbbank:FT1", DuplicateDetector.buildKey(rec(txId = "ft1")))
        assertEquals("tx:mbbank:FT1:CREDIT:500000", DuplicateDetector.strongKey(rec(txId = "ft1")))
        assertEquals(null, DuplicateDetector.strongKey(rec()))
        assertEquals("fp:mbbank:CREDIT:500000::thanh toan don hang 123", DuplicateDetector.buildKey(rec()))
    }
}
