package vn.bankmoneyspeaker.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.parser.BankConfig

/**
 * Debug-only fake bank notification (Kiểm thử › Giả lập giao dịch). The message goes through the real
 * [TransactionProcessor] (speech, dedup, POS reconcile, cash flow) and is stored with the "[Giả lập]" label.
 */
object SimulatedTransaction {

    /** Notification text in the common Vietnamese bank format; a unique Ref keeps two equal amounts apart. */
    fun text(type: TransactionType, amount: Long, description: String?, at: Long, ref: String): String {
        require(amount > 0) { "amount" }
        val sign = if (type == TransactionType.DEBIT) "-" else "+"
        val time = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh") }
            .format(Date(at))
        val money = "%,d".format(Locale.US, amount)
        val nd = description?.trim()?.replace('\n', ' ')?.takeIf { it.isNotEmpty() } ?: "Giao dich gia lap"
        return "TK 0011xxx999 ${sign}${money}VND luc $time. Ref $ref. ND: $nd"
    }

    fun message(bank: BankConfig, type: TransactionType, amount: Long, description: String?, at: Long): IncomingMessage? {
        val pkg = bank.packageNames.firstOrNull() ?: return null
        val ref = "SIM$at"
        return IncomingMessage(
            source = TransactionSource.NOTIFICATION,
            origin = pkg,
            title = bank.displayName,
            text = text(type, amount, description, at, ref),
            receivedAt = at,
            notificationKey = "sim:$ref",
            postedAt = at,
            simulated = true
        )
    }
}
