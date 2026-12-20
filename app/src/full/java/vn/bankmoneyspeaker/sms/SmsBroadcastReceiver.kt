package vn.bankmoneyspeaker.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.util.AppLog

/**
 * Nhận SMS mới (chỉ quyền RECEIVE_SMS, KHÔNG dùng READ_SMS / không đọc lịch sử SMS).
 *  - Chỉ xử lý SMS từ sender thuộc ngân hàng được chọn; SMS khác bị bỏ qua ngay, không đọc nội dung.
 *  - Ghép SMS nhiều phần (multipart) theo sender ([SmsAssembler]).
 *  - SMS OTP bị TransactionParser loại bỏ (không lưu, không đọc).
 */
class SmsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val container = (context.applicationContext as BankMoneySpeakerApp).container

        val rawParts = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }
            .getOrNull()
            ?.filterNotNull()
            .orEmpty()
        if (rawParts.isEmpty()) return

        // Lọc sender TRƯỚC khi đọc nội dung: SMS cá nhân / app khác không bị đọc.
        val cached = container.settingsSnapshot.value
        val senders = rawParts.map { it.displayOriginatingAddress ?: it.originatingAddress ?: "" }.distinct()
        val allowed = SmsAssembler.filterMonitored(senders.map { AssembledSms(it, "x") }, cached).map { it.sender }.toSet()
        if (allowed.isEmpty()) return

        val parts = rawParts.mapNotNull { m ->
            val sender = m.displayOriginatingAddress ?: m.originatingAddress ?: return@mapNotNull null
            if (sender !in allowed) null else SmsPart(sender, m.messageBody.orEmpty())
        }
        val messages = SmsAssembler.assemble(parts)
        if (messages.isEmpty()) return

        val pending = goAsync()
        container.appScope.launch {
            try {
                withTimeoutOrNull(9_000) {
                    val now = System.currentTimeMillis()
                    for (sms in messages) container.processor.process(SmsAssembler.toIncoming(sms, now))
                }
            } catch (t: Throwable) {
                AppLog.e("Process SMS failed", t)
            } finally {
                pending.finish()
            }
        }
    }
}
