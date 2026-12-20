package vn.bankmoneyspeaker.ui.qr

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.bankmoneyspeaker.qr.QrImage
import vn.bankmoneyspeaker.qr.VietQr
import vn.bankmoneyspeaker.ui.common.Format

/**
 * Màn hiển thị cho khách (như "loa nhận tiền" tại quầy): xoay ngang, toàn màn hình, sáng tối đa,
 * giữ màn hình luôn bật. QR to ở chính giữa, thông tin một dòng chữ nhỏ bên dưới.
 * Luôn nền trắng chữ đen (kể cả giao diện tối) để khách dễ đọc và dễ quét. Chạm vào màn hình để thoát.
 */
@Composable
fun QrDisplayScreen(vm: QrViewModel, id: Long, onClose: () -> Unit) {
    val item by remember(id) { vm.observe(id) }.collectAsState(initial = null)
    val it = item
    CustomerQrDisplay(
        payload = it?.let { x -> VietQr.buildPayload(x.toTransferInfo()) },
        caption = it?.let { x -> displayCaption(x.bankShortName, x.accountNumber, x.accountName, x.amount?.let { a -> Format.money(a) }) }.orEmpty(),
        subCaption = it?.description?.let { d -> "Nội dung: $d" },
        onClose = onClose
    )
}

/**
 * Màn hiển thị cho khách dùng chung: xoay ngang, toàn màn hình, sáng tối đa, giữ màn hình bật,
 * QR to ở giữa + một dòng chữ nhỏ. [paidBanner] != null -> phủ thông báo đã thanh toán lên trên.
 */
@Composable
fun CustomerQrDisplay(payload: String?, caption: String, subCaption: String?, onClose: () -> Unit, paidBanner: String? = null) {
    val context = LocalContext.current
    CustomerDisplayWindow(context)

    Box(
        Modifier.fillMaxSize().background(Color.White).clickable(onClick = onClose),
        contentAlignment = Alignment.Center
    ) {
        if (payload == null) return@Box
        var bitmap by remember(payload) { mutableStateOf<android.graphics.Bitmap?>(null) }
        LaunchedEffect(payload) { bitmap = withContext(Dispatchers.Default) { QrImage.qrBitmap(payload, 1400) } }

        Column(
            Modifier.fillMaxSize().padding(vertical = 8.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // QR chiếm gần hết chiều cao, nằm chính giữa.
            Box(Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true), contentAlignment = Alignment.Center) {
                bitmap?.let { bmp ->
                    Image(bmp.asImageBitmap(), "Mã QR chuyển khoản", Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
                }
            }
            Text(
                caption, color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
            subCaption?.let { d ->
                Text(d, color = Color(0xFF555555), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        paidBanner?.let { msg ->
            Box(Modifier.fillMaxSize().background(Color(0xEE0B8F5A)), contentAlignment = Alignment.Center) {
                Text(msg, color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Dòng thông tin nhỏ dưới QR: "Vietcombank · 0011 0012 3456 7 · NGUYEN VAN A · 500.000 đ". */
fun displayCaption(bank: String, account: String, name: String?, amount: String?): String =
    listOfNotNull(bank, groupDigits(account), name?.uppercase(), amount).joinToString("  ·  ")

/** Nhóm số tài khoản 4 số một cho dễ đọc ("0011001234567" -> "0011 0012 3456 7"). Giữ nguyên số 0 đầu. */
fun groupDigits(account: String): String = account.chunked(4).joinToString(" ")

/** Xoay ngang + ẩn thanh hệ thống + sáng tối đa + giữ màn hình bật; trả lại như cũ khi rời màn. */
@Composable
private fun CustomerDisplayWindow(context: Context) {
    DisposableEffect(Unit) {
        val activity = context.findActivity() ?: return@DisposableEffect onDispose {}
        val window = activity.window
        val oldOrientation = activity.requestedOrientation
        val oldBrightness = window.attributes.screenBrightness
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = 1f }
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            insets.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes = window.attributes.apply { screenBrightness = oldBrightness }
            activity.requestedOrientation = oldOrientation
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
