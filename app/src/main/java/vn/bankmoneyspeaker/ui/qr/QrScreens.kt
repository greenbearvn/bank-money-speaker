package vn.bankmoneyspeaker.ui.qr

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.data.db.QrHistoryEntity
import vn.bankmoneyspeaker.qr.QrAccounts
import vn.bankmoneyspeaker.qr.QrFiles
import vn.bankmoneyspeaker.qr.QrImage
import vn.bankmoneyspeaker.qr.QrText
import vn.bankmoneyspeaker.qr.QrValidation.Field
import vn.bankmoneyspeaker.qr.VietQr
import vn.bankmoneyspeaker.ui.common.BankLogo
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.settings.RoundIconButton
import vn.bankmoneyspeaker.ui.settings.SColors
import vn.bankmoneyspeaker.ui.settings.SType
import vn.bankmoneyspeaker.ui.settings.SectionTitle
import vn.bankmoneyspeaker.ui.settings.cardBox

/*
 * "Mã QR thanh toán" (design: open amount / fixed amount), "Chi tiết mã QR", "Chia sẻ mã QR", "Chỉnh sửa mã QR" and the
 * feedback states of "Trạng thái phản hồi QR" (snackbars with "Thử lại").
 */

private val R16 = RoundedCornerShape(16.dp)
private val R20 = RoundedCornerShape(20.dp)
private val R24 = RoundedCornerShape(24.dp)

// ============================================================ Feedback (snackbars)

/** Kind of feedback: icon + colours of the snackbar (design "Trạng thái phản hồi QR"). */
internal enum class QrFeedback { SAVED_IMAGE, COPIED, SAVED_BOOK, INFO, ERROR }

internal class QrSnack(
    override val message: String,
    val kind: QrFeedback,
    override val actionLabel: String? = null,
    override val withDismissAction: Boolean = false,
    override val duration: SnackbarDuration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
) : SnackbarVisuals

private class SnackLook(val icon: Int, val tint: Color, val bg: Color, val border: Color)

@Composable
internal fun QrSnackbar(data: SnackbarData) {
    val v = data.visuals
    val kind = (v as? QrSnack)?.kind ?: QrFeedback.INFO
    val look = when (kind) {
        QrFeedback.SAVED_IMAGE -> SnackLook(R.drawable.ic_download_done, SColors.green, SColors.elevated, SColors.border)
        QrFeedback.COPIED -> SnackLook(R.drawable.ic_copy, SColors.blue, SColors.elevated, SColors.border)
        QrFeedback.SAVED_BOOK -> SnackLook(R.drawable.ic_bookmark_added, SColors.green, SColors.elevated, SColors.border)
        QrFeedback.INFO -> SnackLook(R.drawable.ic_info, SColors.amber, MaterialTheme.colorScheme.tertiaryContainer, SColors.amber.copy(alpha = 0.4f))
        QrFeedback.ERROR -> SnackLook(R.drawable.ic_warning, SColors.coral, SColors.coralContainer, SColors.coral.copy(alpha = 0.4f))
    }
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(R20).background(look.bg).border(1.dp, look.border, R20)
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(look.icon), null, tint = look.tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(v.message, Modifier.weight(1f), style = SType.BodyMd, color = SColors.text)
        v.actionLabel?.let { label ->
            Text(label, style = SType.LabelLg, color = when (kind) { QrFeedback.ERROR -> SColors.coral; QrFeedback.INFO -> SColors.amber; else -> SColors.blue },
                modifier = Modifier.heightIn(min = 44.dp).clip(R16).clickable(role = Role.Button) { data.performAction() }.padding(horizontal = 8.dp, vertical = 13.dp))
        }
    }
}

/** Shows [snack] (replacing the one on screen); runs [onAction] if its button is pressed. */
internal fun CoroutineScope.show(host: SnackbarHostState, snack: QrSnack, onAction: (() -> Unit)? = null) {
    launch {
        host.currentSnackbarData?.dismiss()
        if (host.showSnackbar(snack) == SnackbarResult.ActionPerformed) onAction?.invoke()
    }
}

private fun copyText(context: Context, label: String, text: String) =
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))

/** Lines printed under the QR in the saved / shared image. */
internal fun imageLines(it: QrHistoryEntity, holder: Boolean = true, amount: Boolean = true, note: Boolean = true): List<String> = listOfNotNull(
    "${it.bankShortName} · ${QrAccounts.groupNumber(it.accountNumber)}",
    it.accountName?.uppercase()?.takeIf { holder },
    it.amount?.let { a -> Format.money(a) }?.takeIf { amount },
    it.description?.takeIf { note }
)

// ============================================================ Mã QR thanh toán

@Composable
fun QrDetailScreen(vm: QrViewModel, id: Long, onBack: () -> Unit, onDisplay: () -> Unit, onEdit: () -> Unit, onNewQr: () -> Unit, onBook: () -> Unit) {
    val context = LocalContext.current
    val item by remember(id) { vm.observe(id) }.collectAsState(initial = null)
    val accounts by vm.accounts.collectAsState()
    val host = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    val it = item ?: run {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            TopHeader("Mã QR thanh toán", onBack)
            Text("Không tìm thấy mã QR (có thể đã bị xóa khỏi lịch sử).", style = SType.BodyMd, color = SColors.muted)
        }
        return
    }
    val payload = remember(it) { VietQr.buildPayload(it.toTransferInfo()) }
    val inBook = accounts.orEmpty().any { a -> a.sameAs(it.bankBin, it.accountNumber) }
    val saver = rememberQrImageSaver(it, payload, host)
    val copyAccount = {
        copyText(context, "Số tài khoản", it.accountNumber)
        scope.show(host, QrSnack("Đã sao chép số tài khoản", QrFeedback.COPIED))
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopHeader("Mã QR thanh toán", onBack) {
                Box {
                    RoundIconButton(R.drawable.ic_more_vert, "Tùy chọn khác", { menu = true })
                    DropdownMenu(menu, { menu = false }, containerColor = SColors.elevated) {
                        MenuRow(R.drawable.ic_copy, "Sao chép số tài khoản") { menu = false; copyAccount() }
                        MenuRow(R.drawable.ic_edit, "Sửa thông tin") { menu = false; vm.startEdit(it); onEdit() }
                        MenuRow(R.drawable.ic_bookmark_add, "Lưu vào sổ tài khoản") {
                            menu = false
                            if (inBook) scope.show(host, QrSnack("Tài khoản đã được lưu", QrFeedback.INFO, "Xem sổ tài khoản"), onBook)
                            else { vm.saveToBook(it); scope.show(host, QrSnack("Đã lưu vào sổ tài khoản", QrFeedback.SAVED_BOOK)) }
                        }
                        MenuRow(R.drawable.ic_info, "Chi tiết mã QR") { menu = false; details = true }
                        MenuRow(R.drawable.ic_add_circle, "Tạo QR mới") { menu = false; vm.clearForm(); onNewQr() }
                    }
                }
            }
            // Amount above the QR (or "Khách tự nhập số tiền").
            if (it.amount != null) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Số tiền thanh toán", style = SType.BodySm, color = SColors.muted)
                Text(Format.money(it.amount), style = TextStyle(fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.75).sp),
                    color = SColors.text)
            } else Text("Khách tự nhập số tiền", Modifier.fillMaxWidth(), style = SType.TitleMd, color = SColors.text, textAlign = TextAlign.Center)
            QrPaper(payload, Modifier.fillMaxWidth(if (it.amount != null) 0.75f else 0.84f).aspectRatio(1f).align(Alignment.CenterHorizontally),
                pad = 16.dp, description = "Mã QR ${it.bankShortName}" + (it.amount?.let { a -> " ${Format.money(a)}" } ?: " khách tự nhập số tiền"))
            // Receiving account.
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BankLogo(it.bankCode, width = 44.dp, height = 28.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(it.bankShortName, style = SType.TitleLg, color = SColors.text)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(QrAccounts.groupNumber(it.accountNumber), style = if (it.amount != null) SType.TitleLg else SType.HeadlineLg, color = SColors.text)
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = copyAccount).semantics { contentDescription = "Sao chép số tài khoản" },
                        contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_copy), null, tint = SColors.blue) }
                }
                it.accountName?.let { n -> Text(n.uppercase(), style = SType.BodyMd.copy(letterSpacing = 0.6.sp), color = SColors.muted) }
            }
            it.description?.let { d ->
                Row(Modifier.fillMaxWidth().cardBox(R20).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Nội dung chuyển khoản", style = SType.BodySm, color = SColors.muted)
                    Spacer(Modifier.width(8.dp))
                    Text(d, Modifier.weight(1f), style = SType.LabelLg, color = SColors.text, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            GradientButton("Hiển thị cho khách", onDisplay, icon = R.drawable.ic_fullscreen)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineAction("Lưu ảnh", R.drawable.ic_download, Modifier.weight(1f), enabled = !saver.working) { saver.save(imageLines(it)) }
                OutlineAction("Chia sẻ", R.drawable.ic_share, Modifier.weight(1f)) { sharing = true }
            }
        }
        SnackbarHost(host, Modifier.align(Alignment.BottomCenter)) { d -> QrSnackbar(d) }
    }

    if (sharing) ShareSheet(it, payload, saver, host, onCopy = { copyAccount() }, onDismiss = { sharing = false })
    if (details) DetailsSheet(it, host, onCopy = {
        copyText(context, "Thông tin QR", imageLines(it).joinToString("\n") + "\nTạo lúc: " + Format.dateTime(it.createdAt))
        scope.show(host, QrSnack("Đã sao chép thông tin", QrFeedback.COPIED))
    }, onDismiss = { details = false })
}

@Composable
private fun MenuRow(@DrawableRes icon: Int, text: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text, style = SType.LabelLg, color = SColors.text) },
        leadingIcon = { Icon(painterResource(icon), null, tint = SColors.blue) }, onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp))
}

@Composable
internal fun OutlineAction(text: String, @DrawableRes icon: Int?, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 52.dp).clip(R20).background(SColors.card).border(1.dp, SColors.border, R20)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let { Icon(painterResource(it), null, tint = if (enabled) SColors.blue else SColors.muted, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, style = SType.LabelLg, color = if (enabled) SColors.text else SColors.muted)
    }
}

/** Saving / sharing the QR image off the main thread, with the design's feedback and "Thử lại". */
private class QrImageSaver(val save: (List<String>) -> Unit, val share: (List<String>) -> Unit, private val busy: androidx.compose.runtime.State<Boolean>) {
    val working: Boolean get() = busy.value
}

@Composable
private fun rememberQrImageSaver(item: QrHistoryEntity, payload: String, host: SnackbarHostState): QrImageSaver {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy = remember { mutableStateOf(false) }
    val pending = remember { mutableStateOf<List<String>?>(null) }
    val fileName = "VietQR_${item.bankCode}_${item.accountNumber}_${item.id}"
    val saveRef = remember { arrayOfNulls<(List<String>) -> Unit>(1) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val lines = pending.value
        pending.value = null
        if (ok && lines != null) saveRef[0]?.invoke(lines)
        else if (!ok) scope.show(host, QrSnack("Không thể lưu ảnh: cần quyền lưu ảnh", QrFeedback.ERROR))
    }
    fun doSave(lines: List<String>) {
        if (QrFiles.needsLegacyWritePermission && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pending.value = lines; permLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE); return
        }
        if (busy.value) return
        busy.value = true
        scope.launch {
            val uri = withContext(Dispatchers.Default) {
                runCatching {
                    val bmp = QrImage.shareImage(payload, lines)
                    try { QrFiles.saveToGallery(context, bmp, fileName) } finally { bmp.recycle() }
                }.getOrNull()
            }
            busy.value = false
            if (uri != null) scope.show(host, QrSnack("Đã lưu ảnh QR", QrFeedback.SAVED_IMAGE))
            else scope.show(host, QrSnack("Không thể lưu ảnh", QrFeedback.ERROR, "Thử lại")) { doSave(lines) }
        }
    }
    fun doShare(lines: List<String>) {
        if (busy.value) return
        busy.value = true
        scope.launch {
            val intent = withContext(Dispatchers.Default) {
                runCatching {
                    val bmp = QrImage.shareImage(payload, lines)
                    try { QrFiles.shareIntent(context, bmp, lines.joinToString("\n")) } finally { bmp.recycle() }
                }.getOrNull()
            }
            busy.value = false
            val started = intent != null && runCatching { context.startActivity(intent) }.isSuccess
            if (!started) scope.show(host, QrSnack("Không thể chia sẻ mã QR", QrFeedback.ERROR, "Thử lại")) { doShare(lines) }
        }
    }
    saveRef[0] = ::doSave
    return QrImageSaver(::doSave, ::doShare, busy)
}

// ============================================================ Chia sẻ mã QR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSheet(it: QrHistoryEntity, payload: String, saver: QrImageSaver, host: SnackbarHostState, onCopy: () -> Unit, onDismiss: () -> Unit) {
    var holder by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf(true) }
    val lines = imageLines(it, holder, amount, note)
    val navy = Color(0xFF0B1220)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Chia sẻ mã QR", Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                RoundIconButton(R.drawable.ic_close, "Đóng", onDismiss)
            }
            // Preview of the exported white image.
            Column(Modifier.fillMaxWidth().clip(R24).background(Color(0xFFF4F7FC)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(144.dp).background(Color.White).padding(4.dp)) {
                    vn.bankmoneyspeaker.ui.common.QrCodeView(payload, "Xem trước ảnh QR xuất", Modifier.fillMaxSize())
                }
                Text("${it.bankShortName} · ${QrAccounts.groupNumber(it.accountNumber)}", style = SType.TitleMd, color = navy, textAlign = TextAlign.Center)
                if (holder) it.accountName?.let { n -> Text(n.uppercase(), style = SType.LabelMd, color = navy.copy(alpha = 0.8f)) }
                if (amount) it.amount?.let { a -> Text(Format.money(a), style = SType.TitleMd, color = Color(0xFF1755D1)) }
                if (note) it.description?.let { d -> Text(d, style = SType.BodySm, color = navy.copy(alpha = 0.75f)) }
            }
            Column(Modifier.fillMaxWidth().clip(R20).background(SColors.elevated).border(1.dp, SColors.border, R20)) {
                CheckLine("Hiển thị tên chủ tài khoản", holder, enabled = it.accountName != null) { v -> holder = v }
                Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                CheckLine("Hiển thị số tiền", amount, enabled = it.amount != null) { v -> amount = v }
                Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                CheckLine("Hiển thị nội dung chuyển khoản", note, enabled = it.description != null) { v -> note = v }
            }
            ShareRow(R.drawable.ic_download, "Lưu ảnh vào thiết bị") { saver.save(lines) }
            ShareRow(R.drawable.ic_copy, "Sao chép số tài khoản", onCopy)
            GradientButton("Chia sẻ", { saver.share(lines) }, enabled = !saver.working, icon = R.drawable.ic_share)
            // Feedback (saved, copied, errors) shown inside the sheet: the screen's own snackbar is behind it.
            SnackbarHost(host) { d -> QrSnackbar(d) }
        }
    }
}

@Composable
private fun CheckLine(text: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Checkbox) { onChange(!checked) }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = SType.BodyMd, color = if (enabled) SColors.text else SColors.muted)
        Checkbox(checked && enabled, onCheckedChange = null, enabled = enabled,
            colors = CheckboxDefaults.colors(checkedColor = SColors.heroStart, checkmarkColor = Color.White))
    }
}

@Composable
private fun ShareRow(@DrawableRes icon: Int, text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(R20).background(SColors.elevated).border(1.dp, SColors.border, R20)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, tint = SColors.blue)
        Spacer(Modifier.width(8.dp))
        Text(text, Modifier.weight(1f), style = SType.LabelLg, color = SColors.text)
        Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.muted)
    }
}

// ============================================================ Chi tiết mã QR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsSheet(it: QrHistoryEntity, host: SnackbarHostState, onCopy: () -> Unit, onDismiss: () -> Unit) {
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { kotlinx.coroutines.delay(1800); copied = false } }
    val at = java.time.Instant.ofEpochMilli(it.createdAt).atZone(java.time.ZoneId.systemDefault())
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Chi tiết mã QR", Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                RoundIconButton(R.drawable.ic_close, "Đóng", onDismiss)
            }
            val rows = listOf(
                "Ngân hàng" to it.bankShortName,
                "Số tài khoản" to QrAccounts.groupNumber(it.accountNumber),
                "Tên hiển thị" to (it.accountName?.uppercase() ?: "Không có"),
                "Số tiền" to (it.amount?.let { a -> Format.money(a) } ?: "Khách tự nhập"),
                "Tạo lúc" to at.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")),
                "Ngày tạo" to at.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                "Nội dung" to (it.description ?: "Không có")
            )
            Column(Modifier.fillMaxWidth().clip(R24).background(SColors.elevated).border(1.dp, SColors.border, R24)) {
                rows.forEachIndexed { i, (k, v) ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(k, style = SType.BodySm, color = SColors.muted)
                        Spacer(Modifier.width(12.dp))
                        val empty = v == "Không có"
                        Text(v, Modifier.weight(1f), style = if (empty) SType.BodyMd else SType.TitleMd, color = if (empty) SColors.muted else SColors.text, textAlign = TextAlign.End)
                    }
                }
            }
            Text("Tên hiển thị là thông tin do cửa hàng tự nhập để khách đối chiếu khi quét mã.", style = SType.BodySm, color = SColors.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineAction(if (copied) "Đã sao chép" else "Sao chép thông tin", R.drawable.ic_copy, Modifier.weight(1f)) { onCopy(); copied = true }
                GradientButton("Đóng", onDismiss, Modifier.weight(1f))
            }
            SnackbarHost(host) { d -> QrSnackbar(d) }
        }
    }
}

// ============================================================ Chỉnh sửa mã QR

@Composable
fun QrEditScreen(vm: QrViewModel, id: Long, onBack: () -> Unit) {
    val item by remember(id) { vm.observe(id) }.collectAsState(initial = null)
    val f by vm.form.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val host = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pickAccount by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val it = item
    // Opened without the form filled (e.g. after the app was restored): fill it from the record.
    LaunchedEffect(it?.id) { if (it != null && f.editingId != it.id) vm.startEdit(it) }
    LaunchedEffect(Unit) { vm.failures.collect { msg -> scope.show(host, QrSnack(msg, QrFeedback.ERROR, "Thử lại")) { vm.saveEdit(onBack) } } }
    val dirty = it != null && vm.editDirty(it)
    val leave = { vm.clearForm(); onBack() }
    BackHandler { if (dirty) asking = true else leave() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TopHeader("Chỉnh sửa mã QR", { if (dirty) asking = true else leave() })
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Tài khoản nhận tiền")
                    Row(Modifier.fillMaxWidth().cardBox(R24).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        BankLogo(f.bank?.code, width = 56.dp, height = 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.bank?.shortName ?: "Chưa chọn", style = SType.TitleMd, color = SColors.text)
                            Text(QrAccounts.groupNumber(f.account), style = SType.BodyMd, color = SColors.text)
                            if (f.name.isNotBlank()) Text(f.name.uppercase(), style = SType.BodySm, color = SColors.muted, maxLines = 1)
                        }
                        Text("Đổi tài khoản", style = SType.LabelMd, color = SColors.text,
                            modifier = Modifier.heightIn(min = 44.dp).clip(R16).background(SColors.elevated).border(1.dp, SColors.border, R16)
                                .clickable(role = Role.Button) { pickAccount = true }.padding(horizontal = 12.dp, vertical = 14.dp))
                    }
                    (f.errors[Field.BANK] ?: f.errors[Field.ACCOUNT])?.let { e -> Text(e, style = SType.BodySm, color = SColors.coral) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Chế độ thanh toán")
                    Row(Modifier.fillMaxWidth().cardBox(R24).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModeButton("Khách nhập tiền", R.drawable.ic_person, !f.withAmount, Modifier.weight(1f)) { vm.setWithAmount(false) }
                        ModeButton("Nhập số tiền", R.drawable.ic_payments, f.withAmount, Modifier.weight(1f)) { vm.setWithAmount(true) }
                    }
                }
                if (f.withAmount) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Số tiền thanh toán")
                    EditAmountField(f.amount, vm::setAmount)
                    val err = f.errors[Field.AMOUNT] ?: if (f.parsedAmount == null) "Vui lòng nhập số tiền hợp lệ lớn hơn 0 đ." else null
                    err?.let { e -> Text(e, style = SType.BodySm, color = SColors.coral) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SectionTitle("Nội dung chuyển khoản") }
                        Text("${f.description.length}/${VietQr.MAX_DESCRIPTION_LENGTH}", style = SType.LabelMd, color = SColors.muted)
                    }
                    DesignInput(f.description, { v -> vm.setDescriptionTyping(v) }, "Không bắt buộc", style = SType.BodyMd, description = "Nội dung chuyển khoản")
                    Text("Không dấu, chỉ chữ và số (tự bỏ dấu khi gõ).", style = SType.BodySm, color = SColors.muted)
                }
            }
            Box(Modifier.padding(16.dp)) {
                GradientButton("Cập nhật mã QR", { vm.saveEdit(onBack) }, enabled = it != null && (!f.withAmount || f.parsedAmount != null), icon = R.drawable.ic_qr)
            }
        }
        SnackbarHost(host, Modifier.align(Alignment.BottomCenter)) { d -> QrSnackbar(d) }
    }
    if (pickAccount) AccountPickerSheet(vm, accounts.orEmpty(), f.accountId, onDismiss = { pickAccount = false },
        onAdd = { pickAccount = false }, onManage = { pickAccount = false })
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Bỏ thay đổi?") },
        text = { Text("Thông tin QR đang chỉnh sửa chưa được lưu.") },
        confirmButton = { TextButton(onClick = { asking = false; leave() }) { Text("Bỏ thay đổi", color = SColors.coral) } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Tiếp tục chỉnh sửa") } }
    )
}

@Composable
private fun EditAmountField(digits: String, onChange: (String) -> Unit) {
    var tf by remember { mutableStateOf(TextFieldValue(QrText.formatAmountInput(digits))) }
    LaunchedEffect(digits) {
        val formatted = QrText.formatAmountInput(digits)
        if (formatted != tf.text) tf = TextFieldValue(formatted, TextRange(formatted.length))
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(R24).background(SColors.card).border(1.dp, SColors.border, R24)
        .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (tf.text.isEmpty()) Text("0", style = SType.DisplaySm, color = SColors.muted)
            BasicTextField(tf, { v ->
                val d = v.text.filter(Char::isDigit).take(13)
                val formatted = QrText.formatAmountInput(d)
                tf = TextFieldValue(formatted, TextRange(formatted.length)); onChange(d)
            }, singleLine = true, textStyle = SType.DisplaySm.copy(color = SColors.text), cursorBrush = SolidColor(SColors.blue),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Số tiền thanh toán" })
        }
        Text("đ", style = SType.TitleLg, color = SColors.muted)
    }
}
