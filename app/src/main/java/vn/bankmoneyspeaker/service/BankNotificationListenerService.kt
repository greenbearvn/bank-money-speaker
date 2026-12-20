package vn.bankmoneyspeaker.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.domain.IncomingMessage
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
 * (không cần foreground service, không polling).
 *
 * Bảo mật: thông báo của app KHÔNG thuộc danh sách ngân hàng được chọn bị bỏ qua ngay,
 * không đọc nội dung, không lưu, không log.
 */
class BankNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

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
        val cached = container.settingsSnapshot.value
        if (cached != null) {
            if (!cached.notificationSourceEnabled) return
            val monitored = cached.monitoredBanks.any { b ->
                b.packageNames.any { it.equals(sbn.packageName, ignoreCase = true) }
            }
            if (!monitored) return
        }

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
        scope.launch {
            runCatching { container.processor.process(msg) }
                .onFailure { AppLog.e("Process notification failed", it) }
        }
    }

    override fun onDestroy() {
        ListenerStatus.set(false)
        scope.cancel()
        super.onDestroy()
    }
}
