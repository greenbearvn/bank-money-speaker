package vn.bankmoneyspeaker.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import vn.bankmoneyspeaker.BuildConfig

/**
 * Cờ tính năng SMS. Module SMS chỉ có trong flavor "full" (BuildConfig.SMS_FEATURE = true).
 * Flavor "play" không khai báo quyền RECEIVE_SMS và không có SmsBroadcastReceiver.
 */
object SmsFeature {
    val isBuiltIn: Boolean = BuildConfig.SMS_FEATURE

    const val PERMISSION = Manifest.permission.RECEIVE_SMS

    fun hasPermission(context: Context): Boolean =
        isBuiltIn && ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED
}
