package vn.bankmoneyspeaker.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.SpeechStatus
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.speech.TextToSpeechManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Format {
    private val vi = Locale.forLanguageTag("vi-VN")

    /** 1500000 -> "1.500.000 đ" */
    fun money(amount: Long): String {
        val s = String.format(Locale.US, "%,d", amount).replace(',', '.')
        return "$s đ"
    }

    fun signedMoney(amount: Long, type: TransactionType): String = when (type) {
        TransactionType.CREDIT -> "+" + money(amount)
        TransactionType.DEBIT -> "-" + money(amount)
        TransactionType.UNKNOWN -> money(amount)
    }

    fun dateTime(millis: Long): String = SimpleDateFormat("HH:mm:ss dd/MM/yyyy", vi).format(Date(millis))
    fun time(millis: Long): String = SimpleDateFormat("HH:mm:ss", vi).format(Date(millis))
    /** "22:30 · 20/12/2026" (home screen). */
    fun timeDate(millis: Long): String = SimpleDateFormat("HH:mm · dd/MM/yyyy", vi).format(Date(millis))
    fun date(millis: Long): String = SimpleDateFormat("dd/MM/yyyy", vi).format(Date(millis))

    fun type(t: TransactionType) = when (t) {
        TransactionType.CREDIT -> "Nhận tiền (CREDIT)"
        TransactionType.DEBIT -> "Chuyển đi (DEBIT)"
        TransactionType.UNKNOWN -> "Không xác định"
    }

    fun source(s: TransactionSource) = when (s) {
        TransactionSource.NOTIFICATION -> "Notification"
        TransactionSource.SMS -> "SMS"
    }

    fun speech(s: SpeechStatus) = when (s) {
        SpeechStatus.PENDING -> "Đang chờ đọc"
        SpeechStatus.SPOKEN -> "Đã đọc"
        SpeechStatus.FAILED -> "Đọc lỗi"
        SpeechStatus.SKIPPED_SPEAKER_OFF -> "Không đọc (loa tắt)"
        SpeechStatus.SKIPPED_DEBIT -> "Không đọc (chuyển đi)"
        SpeechStatus.SKIPPED_DUPLICATE -> "Không đọc (trùng)"
        SpeechStatus.SKIPPED_SUSPECTED -> "Không đọc (nghi trùng)"
        SpeechStatus.SKIPPED_NEEDS_REVIEW -> "Không đọc (cần kiểm tra)"
        SpeechStatus.SKIPPED_STALE -> "Không đọc (thông báo cũ)"
        SpeechStatus.SKIPPED_QUIET -> "Không đọc (giờ im lặng)"
        SpeechStatus.SKIPPED_CREDIT_OFF -> "Không đọc (tắt báo tiền vào)"
    }

    fun duplicate(s: DuplicateStatus) = when (s) {
        DuplicateStatus.UNIQUE -> "Không trùng"
        DuplicateStatus.DUPLICATE -> "Trùng"
        DuplicateStatus.SUSPECTED -> "Nghi trùng"
    }

    fun tts(s: TextToSpeechManager.Status) = when (s) {
        TextToSpeechManager.Status.READY -> "Sẵn sàng"
        TextToSpeechManager.Status.INITIALIZING -> "Đang khởi tạo"
        TextToSpeechManager.Status.NOT_INITIALIZED -> "Chưa khởi tạo"
        TextToSpeechManager.Status.LANGUAGE_MISSING_DATA -> "Thiếu dữ liệu giọng tiếng Việt"
        TextToSpeechManager.Status.LANGUAGE_NOT_SUPPORTED -> "Engine không hỗ trợ tiếng Việt"
        TextToSpeechManager.Status.NO_ENGINE -> "Máy chưa có engine giọng nói"
        TextToSpeechManager.Status.ERROR -> "Lỗi khởi tạo TTS"
    }
}

object DayRange {
    fun startOfDay(millis: Long = System.currentTimeMillis()): Long =
        Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    fun endOfDay(start: Long): Long =
        Calendar.getInstance().apply { timeInMillis = start; add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis - 1
}

/** Các màn hình cài đặt hệ thống. */
object SystemSettings {
    fun openNotificationAccess(context: Context) = start(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    fun openAppDetails(context: Context) = start(
        context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )

    /** Mở danh sách tối ưu hóa pin (không dùng REQUEST_IGNORE_BATTERY_OPTIMIZATIONS để tuân thủ chính sách Play). */
    fun openBatteryOptimization(context: Context) = start(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun start(context: Context, intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
