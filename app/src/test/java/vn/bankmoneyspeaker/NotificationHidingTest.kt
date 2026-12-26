package vn.bankmoneyspeaker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.domain.NotificationHiding
import vn.bankmoneyspeaker.parser.ParseResult

class NotificationHidingTest {
    private val on = AppSettings(hideBankNotifications = true, speakerEnabled = true, notificationSourceEnabled = true)
    private val credit = ParseResult(ParseStatus.OK, TransactionType.CREDIT, 500_000, balance = 1_200_000)

    @Test fun hidesOnlyBalanceChangesWhileSpeakerIsOn() {
        assertTrue(NotificationHiding.shouldHide(on, credit, ongoing = false))
        assertTrue(NotificationHiding.shouldHide(on, ParseResult(ParseStatus.NEEDS_REVIEW, TransactionType.UNKNOWN, null), ongoing = false))
        // Never: OTP, not a transaction, nothing parsed, ongoing (cannot be removed).
        assertFalse(NotificationHiding.shouldHide(on, ParseResult(ParseStatus.IGNORED_OTP), ongoing = false))
        assertFalse(NotificationHiding.shouldHide(on, ParseResult(ParseStatus.NOT_TRANSACTION), ongoing = false))
        assertFalse(NotificationHiding.shouldHide(on, null, ongoing = false))
        assertFalse(NotificationHiding.shouldHide(on, credit, ongoing = true))
        // Switched off, speaker off, notification source off, settings not loaded.
        assertFalse(NotificationHiding.shouldHide(on.copy(hideBankNotifications = false), credit, false))
        assertFalse(NotificationHiding.shouldHide(on.copy(speakerEnabled = false), credit, false))
        assertFalse(NotificationHiding.shouldHide(on.copy(notificationSourceEnabled = false), credit, false))
        assertFalse(NotificationHiding.shouldHide(null, credit, false))
    }
}
