package vn.bankmoneyspeaker.ui.qr

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.qr.QrAccounts
import vn.bankmoneyspeaker.qr.VietQr
import vn.bankmoneyspeaker.ui.common.Format

/** What the customer sees under / around the QR. */
data class CustomerDisplayInfo(
    val amount: Long?,
    val bankName: String,
    val accountNumber: String,
    val holder: String?,
    val note: String? = null,
    val orderCode: String? = null
)

@Composable
fun QrDisplayScreen(vm: QrViewModel, id: Long, onClose: () -> Unit) {
    val item by remember(id) { vm.observe(id) }.collectAsState(initial = null)
    val it = item
    CustomerQrDisplay(
        payload = it?.let { x -> remember(x) { VietQr.buildPayload(x.toTransferInfo()) } },
        info = it?.let { x -> CustomerDisplayInfo(x.amount, x.bankShortName, x.accountNumber, x.accountName, x.description) },
        onClose = onClose
    )
}

private val Navy = Color(0xFF0B1220)
private val Paper = Color(0xFFF4F7FC)
private val HeroBlue = Color(0xFF1755D1)

/**
 * Customer display (design "Hiển thị QR cho khách", portrait and landscape): white page, brand header with a discreet
 * close button, amount, large QR, bank / holder / account, scan instruction. Full brightness, screen kept on, system
 * bars hidden. Follows how the phone is held; the rotate button turns it (for a phone standing on the counter).
 * [paidBanner] != null covers it with the "Đã nhận tiền" message (sales orders).
 */
@Composable
fun CustomerQrDisplay(payload: String?, info: CustomerDisplayInfo?, onClose: () -> Unit, paidBanner: String? = null) {
    val context = LocalContext.current
    val window = rememberCustomerWindow(context)
    BackHandler(onBack = onClose)

    BoxWithConstraints(Modifier.fillMaxSize().background(Paper)) {
        val landscape = maxWidth > maxHeight
        Column(Modifier.fillMaxSize().padding(horizontal = if (landscape) 24.dp else 16.dp, vertical = 8.dp)) {
            // Header: brand + rotate + close.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).background(HeroBlue, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_volume_up), null, tint = Paper, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("Loa Báo Tiền", Modifier.weight(1f), color = Navy, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                HeaderButton(R.drawable.ic_screen_rotation, if (landscape) "Xoay dọc" else "Xoay ngang") { window.toggle(landscape) }
                Spacer(Modifier.width(8.dp))
                HeaderButton(R.drawable.ic_close, "Đóng chế độ hiển thị cho khách", onClose)
            }
            if (payload == null || info == null) return@Column
            val amountText = info.amount?.let { Format.money(it) }
            if (landscape) {
                // QR centred with the big bold text right below (design "Ngang"); QR shrinks to leave room for the text.
                Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    val qrSize = (this@BoxWithConstraints.maxHeight - 216.dp).coerceIn(140.dp, 320.dp)
                    QrPaper(payload, Modifier.size(qrSize), pad = 10.dp)
                    Spacer(Modifier.size(8.dp))
                    Text(amountText ?: "Khách tự nhập số tiền", color = Navy, fontSize = if (amountText != null) 36.sp else 24.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text("${info.bankName} · ${QrAccounts.groupNumber(info.accountNumber)}", color = Navy, fontSize = 22.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(info.holder?.uppercase(), info.note?.let { "Nội dung: $it" }).joinToString("  ·  "),
                        color = Navy.copy(alpha = 0.85f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    ScanHint(Modifier.padding(top = 6.dp))
                }
            } else {
                Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (amountText != null) "Số tiền thanh toán" else "Khách tự nhập số tiền khi chuyển khoản", color = Navy.copy(alpha = 0.75f), fontSize = 14.sp)
                        if (amountText != null) Text(amountText, color = Navy, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold)
                    }
                    QrPaper(payload, Modifier.fillMaxWidth(0.92f).aspectRatio(1f), pad = 18.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(info.bankName, color = Navy, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        info.holder?.let { Text(it.uppercase(), color = Navy.copy(alpha = 0.85f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp) }
                        Text(QrAccounts.groupNumber(info.accountNumber), color = Navy, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        info.note?.let { Text("Nội dung: $it", color = Navy.copy(alpha = 0.75f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    ScanHint()
                }
            }
        }
        paidBanner?.let { msg ->
            Box(Modifier.fillMaxSize().background(Color(0xF2103D34)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(96.dp).clip(CircleShape).background(Color(0xFF29D9A0)), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_check), null, tint = Navy, modifier = Modifier.size(64.dp))
                    }
                    Spacer(Modifier.size(16.dp))
                    Text(msg, color = Color.White, fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun HeaderButton(icon: Int, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Navy.copy(alpha = 0.05f)).border(1.dp, Navy.copy(alpha = 0.15f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { Icon(painterResource(icon), null, tint = Navy, modifier = Modifier.size(22.dp)) }
}

/** The QR on a white rounded sheet with a soft shadow (always white, whatever the app theme). */
@Composable
internal fun QrPaper(payload: String, modifier: Modifier, pad: Dp = 16.dp, description: String = "Mã QR chuyển khoản") {
    Box(
        modifier.shadow(10.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(Color.White)
            .border(1.dp, Navy.copy(alpha = 0.08f), RoundedCornerShape(24.dp)).padding(pad),
        contentAlignment = Alignment.Center
    ) { vn.bankmoneyspeaker.ui.common.QrCodeView(payload, description, Modifier.fillMaxSize()) }
}

@Composable
private fun ScanHint(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_qr_scanner), null, tint = HeroBlue, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        Text("Mở ứng dụng ngân hàng và quét mã QR", color = Navy.copy(alpha = 0.75f), fontSize = 14.sp)
    }
}

/** Dòng thông tin nhỏ dưới QR: "Vietcombank · 0011 0012 3456 7 · NGUYEN VAN A · 500.000 đ". */
fun displayCaption(bank: String, account: String, name: String?, amount: String?): String =
    listOfNotNull(bank, groupDigits(account), name?.uppercase(), amount).joinToString("  ·  ")

/** Nhóm số tài khoản 4 số một cho dễ đọc ("0011001234567" -> "0011 0012 3456 7"). Giữ nguyên số 0 đầu. */
fun groupDigits(account: String): String = account.chunked(4).joinToString(" ")

/** Full brightness + screen kept on + system bars hidden while the customer display is open; [toggle] rotates it. */
private class CustomerWindow(private val activity: Activity?) {
    fun toggle(landscapeNow: Boolean) {
        activity?.requestedOrientation =
            if (landscapeNow) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
}

@Composable
private fun rememberCustomerWindow(context: Context): CustomerWindow {
    val activity = remember(context) { context.findActivity() }
    DisposableEffect(activity) {
        val a = activity ?: return@DisposableEffect onDispose {}
        val window = a.window
        val oldOrientation = a.requestedOrientation
        val oldBrightness = window.attributes.screenBrightness
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = 1f }
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            insets.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes = window.attributes.apply { screenBrightness = oldBrightness }
            a.requestedOrientation = oldOrientation
        }
    }
    return remember(activity) { CustomerWindow(activity) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
