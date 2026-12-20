package vn.bankmoneyspeaker.domain

import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.parser.BankParser
import vn.bankmoneyspeaker.parser.BankParserRegistry

/** Lọc nguồn: chỉ ngân hàng được người dùng chọn và nguồn (Notification/SMS) đang bật. Thuần Kotlin. */
object BankFilter {

    /** Trả về parser nếu [origin] (packageName/ SMS sender) thuộc ngân hàng được chọn, ngược lại null. */
    fun findBankParser(settings: AppSettings, source: TransactionSource, origin: String): BankParser? {
        if (source == TransactionSource.NOTIFICATION && !settings.notificationSourceEnabled) return null
        if (source == TransactionSource.SMS && !settings.smsSourceEnabled) return null
        val registry = BankParserRegistry(settings.selectedBanks)
        return when (source) {
            TransactionSource.NOTIFICATION -> registry.forPackage(origin)
            TransactionSource.SMS -> registry.forSmsSender(origin)
        }
    }
}
