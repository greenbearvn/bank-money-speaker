package vn.bankmoneyspeaker.util

import android.util.Log
import vn.bankmoneyspeaker.BuildConfig

/**
 * Wrapper log. Nguyên tắc:
 *  - [d] chỉ ghi khi build DEBUG. Bản release còn bị ProGuard xóa hoàn toàn lệnh Log.d.
 *  - [sensitive] dùng cho nội dung tài chính (số tiền, nội dung CK): chỉ ghi ở DEBUG.
 *  - [w]/[e] không bao giờ được chứa dữ liệu tài chính.
 */
object AppLog {
    const val TAG = "BankMoneySpeaker"

    fun d(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    fun sensitive(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, "[debug-only] $message")
    }

    fun w(message: String, t: Throwable? = null) {
        Log.w(TAG, message, t)
    }

    fun e(message: String, t: Throwable? = null) {
        Log.e(TAG, message, t)
    }
}
