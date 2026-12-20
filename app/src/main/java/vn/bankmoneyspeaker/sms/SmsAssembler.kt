package vn.bankmoneyspeaker.sms

import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.domain.IncomingMessage
import vn.bankmoneyspeaker.parser.BankParser

/** Một phần của SMS (SMS dài bị nhà mạng chia thành nhiều phần). */
data class SmsPart(val sender: String, val body: String)

/** SMS hoàn chỉnh sau khi ghép các phần. */
data class AssembledSms(val sender: String, val body: String)

/**
 * Logic thuần (không phụ thuộc Android) cho module SMS để unit test được:
 *  - Ghép SMS nhiều phần theo sender, giữ đúng thứ tự.
 *  - Lọc sender: chỉ giữ SMS từ brandname của ngân hàng được chọn, khi nguồn SMS đang bật.
 */
object SmsAssembler {

    fun assemble(parts: List<SmsPart>): List<AssembledSms> {
        val grouped = LinkedHashMap<String, StringBuilder>()
        for (p in parts) {
            val sender = p.sender.trim()
            if (sender.isEmpty()) continue
            grouped.getOrPut(sender) { StringBuilder() }.append(p.body)
        }
        return grouped.map { (sender, body) -> AssembledSms(sender, body.toString()) }
            .filter { it.body.isNotBlank() }
    }

    /**
     * Lọc theo cấu hình. [settings] = null (chưa tải xong cấu hình) -> giữ lại, vì
     * TransactionProcessor sẽ lọc lại bằng cấu hình đầy đủ.
     */
    fun filterMonitored(messages: List<AssembledSms>, settings: AppSettings?): List<AssembledSms> {
        if (settings == null) return messages
        if (!settings.smsSourceEnabled) return emptyList()
        return messages.filter { sms ->
            val s = BankParser.normalizeSender(sms.sender)
            settings.monitoredBanks.any { bank -> bank.smsSenders.any { BankParser.normalizeSender(it) == s } }
        }
    }

    fun toIncoming(sms: AssembledSms, receivedAt: Long, simulated: Boolean = false) = IncomingMessage(
        source = TransactionSource.SMS,
        origin = sms.sender,
        title = null,
        text = sms.body,
        // Dùng thời điểm nhận trên máy (không dùng giờ SMSC, có thể lệch) để so trùng với Notification.
        receivedAt = receivedAt,
        simulated = simulated
    )
}
