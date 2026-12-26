package vn.bankmoneyspeaker.domain

import vn.bankmoneyspeaker.parser.ParseResult
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.data.AppSettings

/**
 * "Ẩn thông báo biến động số dư": which bank notifications the listener removes right after reading them, so the
 * pop-up does not stay on screen for people around (amount and balance are private).
 *
 * Only balance changes are removed, and only while the speaker is on (the shop then hears the amount instead):
 * OTP, promotions and anything the parser does not see as a transaction stay where they are.
 */
object NotificationHiding {
    fun enabled(settings: AppSettings?): Boolean =
        settings != null && settings.hideBankNotifications && settings.speakerEnabled && settings.notificationSourceEnabled

    fun isBalanceChange(parse: ParseResult): Boolean =
        parse.status == ParseStatus.OK || parse.status == ParseStatus.NEEDS_REVIEW

    /** [ongoing] notifications (e.g. a bank app's foreground service) cannot be removed and are left alone. */
    fun shouldHide(settings: AppSettings?, parse: ParseResult?, ongoing: Boolean): Boolean =
        !ongoing && enabled(settings) && parse != null && isBalanceChange(parse)
}
