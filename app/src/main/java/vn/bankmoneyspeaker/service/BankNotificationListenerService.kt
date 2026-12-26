package vn.bankmoneyspeaker.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.domain.BankFilter
import vn.bankmoneyspeaker.domain.IncomingMessage
import vn.bankmoneyspeaker.domain.NotificationHiding
import vn.bankmoneyspeaker.util.AppLog

/** Trạng thái kết nối của NotificationListenerService (để hiển thị ở Home). */
object ListenerStatus {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()
    internal fun set(v: Boolean) { _connected.value = v }

    fun isPermissionGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
}

/**
 * Nhận thông báo từ hệ thống. Hệ thống Android tự bind/ unbind service này
 * (event-driven: không foreground service, không polling, không vòng lặp).
 *
 * - Main thread chỉ làm việc nhẹ: lọc theo package, đọc vài chuỗi trong extras, rồi [TransactionProcessor.submit].
 *   Phân tích, chống trùng, ghi Room, đọc loa chạy nền trong application scope, tuần tự.
 * - Service không tạo CoroutineScope riêng: không có gì để huỷ, không giao dịch nào bị cắt ngang khi hệ thống unbind.
 * - Không giữ Context/Service ở đâu: [ListenerStatus] chỉ giữ một Boolean; container là của Application.
 *
 * Bảo mật: thông báo của app KHÔNG thuộc danh sách ngân hàng được chọn bị bỏ qua ngay,
 * không đọc nội dung, không lưu, không log. Khi cài đặt chưa nạp xong, chỉ app trong danh mục ngân hàng được đi tiếp.
 */
class BankNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        ListenerStatus.set(true)
        AppLog.d("Notification listener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        ListenerStatus.set(false)
        AppLog.w("Notification listener disconnected, requesting rebind")
        // Yêu cầu hệ thống kết nối lại (API 24+).
        runCatching { requestRebind(ComponentName(this, BankNotificationListenerService::class.java)) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return

        val container = (application as BankMoneySpeakerApp).container
        // Lọc nhanh theo package bằng cấu hình đã cache (chưa đọc nội dung thông báo).
        if (!BankFilter.passesPackageFilter(container.settingsSnapshot.value, sbn.packageName)) return

        val notification = sbn.notification ?: return
        // Bỏ qua notification tổng hợp của group -> tránh đọc trùng với notification con.
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString() }
            ?.filter { it.isNotBlank() }
            .orEmpty()

        // bigText thường là bản đầy đủ của text (text hay bị cắt ngắn).
        val body = when {
            !bigText.isNullOrBlank() && bigText.length >= (text?.length ?: 0) -> bigText
            !text.isNullOrBlank() -> text
            lines.isNotEmpty() -> lines.joinToString("\n")
            else -> return
        }

        val msg = IncomingMessage(
            source = TransactionSource.NOTIFICATION,
            origin = sbn.packageName,
            title = title,
            text = body,
            receivedAt = System.currentTimeMillis(),
            notificationKey = sbn.key,
            postedAt = notification.`when`.takeIf { it > 0 } ?: sbn.postTime
        )
        container.processor.submit(msg)
        hideIfBalanceChange(sbn, notification, title, body)
    }

    /**
     * "Ẩn thông báo biến động số dư": removes the bank's notification right away (pop-up, shade, lock screen) so people
     * around cannot read the amount / balance. The parse here is the same cheap, in-memory one the processor does;
     * nothing is stored. OTP and non-transaction notifications are never removed (docs: NotificationHiding).
     */
    private fun hideIfBalanceChange(sbn: StatusBarNotification, notification: Notification, title: String?, body: String) {
        val settings = (application as BankMoneySpeakerApp).container.settingsSnapshot.value
        if (!NotificationHiding.enabled(settings)) return
        val ongoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0 || !sbn.isClearable
        val parse = runCatching {
            BankFilter.findBankParser(settings!!, TransactionSource.NOTIFICATION, sbn.packageName)?.parse(title, body, TransactionSource.NOTIFICATION)
        }.getOrNull()
        if (NotificationHiding.shouldHide(settings, parse, ongoing)) {
            runCatching { cancelNotification(sbn.key) }
                .onFailure { AppLog.w("Could not hide a bank notification") }
        }
    }

    override fun onDestroy() {
        ListenerStatus.set(false)
        super.onDestroy()
    }
}
