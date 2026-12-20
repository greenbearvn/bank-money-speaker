package vn.bankmoneyspeaker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.domain.IncomingMessage
import vn.bankmoneyspeaker.domain.TransactionProcessor
import vn.bankmoneyspeaker.parser.ParseResult

class StaleNotificationTest {
    private val now = 1_766_000_000_000L
    private val parse = ParseResult(ParseStatus.OK, TransactionType.CREDIT, amount = 10_000)
    private fun msg(postedAt: Long?) = IncomingMessage(TransactionSource.NOTIFICATION, "com.VCB", null, "x", now, "k", postedAt)

    @Test fun `fresh notification is not stale`() {
        assertFalse(TransactionProcessor.isStale(msg(now - 5_000), parse))
        assertFalse(TransactionProcessor.isStale(msg(null), parse))
    }

    @Test fun `notification created long ago is stale`() {
        assertTrue(TransactionProcessor.isStale(msg(now - 30 * 60_000L), parse))
    }

    @Test fun `old transaction time in content is stale`() {
        assertTrue(TransactionProcessor.isStale(msg(now), parse.copy(transactionTime = now - 60 * 60_000L)))
        assertFalse(TransactionProcessor.isStale(msg(now), parse.copy(transactionTime = now - 60_000L)))
    }
}
