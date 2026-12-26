package vn.bankmoneyspeaker.ui.qr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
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
import java.time.LocalDate
import java.time.ZoneId
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.data.db.QrHistoryEntity
import vn.bankmoneyspeaker.qr.QrAccounts
import vn.bankmoneyspeaker.qr.QrText
import vn.bankmoneyspeaker.qr.QrValidation.Field
import vn.bankmoneyspeaker.qr.SavedQrAccount
import vn.bankmoneyspeaker.qr.VietQr
import vn.bankmoneyspeaker.qr.VietQrBank
import vn.bankmoneyspeaker.ui.common.BankLogo
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.settings.DesignSwitch
import vn.bankmoneyspeaker.ui.settings.GroupCard
import vn.bankmoneyspeaker.ui.settings.RoundIconButton
import vn.bankmoneyspeaker.ui.settings.SColors
import vn.bankmoneyspeaker.ui.settings.SType
import vn.bankmoneyspeaker.ui.settings.SectionTitle
import vn.bankmoneyspeaker.ui.settings.cardBox

/*
 * "Tạo QR thanh toán" redesign (design "Loa Báo Tiền — Tạo QR", 8 screens): create (customer enters the amount /
 * fixed amount), "Chọn tài khoản nhận", "Nội dung chuyển khoản", "Sổ tài khoản", "Thêm tài khoản", "Chọn ngân hàng",
 * "Lịch sử QR". Banks show their real logos (BankLogo).
 */

private val R16 = RoundedCornerShape(16.dp)
private val R20 = RoundedCornerShape(20.dp)
private val R24 = RoundedCornerShape(24.dp)
private val GradientBlue = Brush.horizontalGradient(listOf(Color(0xFF1755D1), Color(0xFF183B8C)))

@Composable
internal fun TopHeader(title: String, back: (() -> Unit)?, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        back?.let { RoundIconButton(R.drawable.ic_arrow_back, "Quay lại", it); Spacer(Modifier.width(12.dp)) }
        Text(title, Modifier.weight(1f), style = SType.HeadlineLg, color = SColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        action?.invoke()
    }
}

/** Big gradient button of the design ("Tạo mã QR", "Lưu tài khoản"). */
@Composable
internal fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(R20)
            .then(if (enabled) Modifier.background(GradientBlue) else Modifier.background(SColors.elevated))
            .border(1.dp, if (enabled) SColors.blue else SColors.border, R20)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        val c = if (enabled) SColors.heroText else SColors.muted
        icon?.let { Icon(painterResource(it), null, tint = c, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = SType.TitleMd, color = c)
    }
}

/** Search box of the design (rounded, magnifier, placeholder). */
@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, elevated: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(R20).background(if (elevated) SColors.elevated else SColors.card)
            .border(1.dp, if (focused) SColors.blue else SColors.border, R20).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_search), null, tint = SColors.muted)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = SType.BodyMd, color = SColors.muted, maxLines = 1)
            BasicTextField(value, onChange, singleLine = true, textStyle = SType.BodyMd.copy(color = SColors.text),
                cursorBrush = SolidColor(SColors.blue),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = placeholder })
        }
        if (value.isNotEmpty()) Icon(painterResource(R.drawable.ic_close), "Xóa tìm kiếm", tint = SColors.muted,
            modifier = Modifier.size(20.dp).clickable { onChange("") })
    }
}

/** Input box of "Thêm tài khoản" (rounded, blue border when focused, placeholder). */
@Composable
internal fun DesignInput(
    value: String, onChange: (String) -> Unit, placeholder: String, error: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text, style: TextStyle = SType.TitleMd, description: String = placeholder
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(R20).background(SColors.card)
            .border(1.dp, when { error -> SColors.coral; focused -> SColors.blue; else -> SColors.border }, R20)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) Text(placeholder, style = style.copy(fontWeight = FontWeight.Normal), color = SColors.muted)
        BasicTextField(value, onChange, singleLine = true, textStyle = style.copy(color = SColors.text),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard), cursorBrush = SolidColor(SColors.blue),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = description })
    }
}

internal fun copy(context: Context, label: String, text: String, toast: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun DefaultPill() {
    Text("Tài khoản mặc định", style = SType.LabelMd, color = SColors.heroText,
        modifier = Modifier.background(SColors.heroStart, CircleShape).padding(horizontal = 8.dp, vertical = 3.dp), maxLines = 1)
}

// ============================================================ Tạo QR thanh toán

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QrCreateScreen(
    vm: QrViewModel,
    onHistory: () -> Unit,
    onCreated: (Long) -> Unit,
    onAddAccount: () -> Unit,
    onManageAccounts: () -> Unit
) {
    val f by vm.form.collectAsState()
    val accounts by vm.accounts.collectAsState()
    LaunchedEffect(Unit) { vm.created.collect { onCreated(it) } }
    val host = remember { androidx.compose.material3.SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // "Không thể tạo mã QR" + "Thử lại" (design "Trạng thái phản hồi QR").
    LaunchedEffect(Unit) { vm.failures.collect { msg -> scope.show(host, QrSnack(msg, QrFeedback.ERROR, "Thử lại")) { vm.create() } } }
    var pickAccount by remember { mutableStateOf(false) }
    var editNote by remember { mutableStateOf(false) }
    val fixed = f.withAmount
    val amount = f.parsedAmount
    val selected = accounts?.firstOrNull { it.id == f.accountId }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (fixed) 12.dp else 16.dp)) {
            TopHeader("Tạo QR thanh toán", back = null) { RoundIconButton(R.drawable.ic_history, "Lịch sử QR", onHistory) }
            if (f.editingId != null) Row(Modifier.fillMaxWidth().background(SColors.heroStart.copy(alpha = 0.25f), R16).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Đang sửa mã QR đã tạo", Modifier.weight(1f), style = SType.BodyMd, color = SColors.text)
                Text("Hủy sửa", style = SType.LabelLg, color = SColors.blue, modifier = Modifier.clickable { vm.clearForm() }.padding(4.dp))
            }

            // ---- Tài khoản nhận tiền
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!fixed) SectionTitle("Tài khoản nhận tiền")
                val accError = f.errors[Field.BANK] ?: f.errors[Field.ACCOUNT]
                if (f.bank == null && f.account.isEmpty()) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).cardBox(R24).clickable(onClick = onAddAccount).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).background(SColors.heroStart, R16), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_add), null, tint = SColors.heroText)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Thêm tài khoản nhận tiền", style = SType.TitleMd, color = SColors.text)
                            Text("Ngân hàng, số tài khoản và tên chủ tài khoản", style = SType.BodySm, color = SColors.muted)
                        }
                    }
                } else if (fixed) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).cardBox(R20).clickable { pickAccount = true }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BankLogo(f.bank?.code, width = 52.dp, height = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(f.bank?.shortName ?: "", style = SType.TitleMd, color = SColors.text, maxLines = 1)
                        Spacer(Modifier.width(8.dp))
                        Text(QrAccounts.masked(f.account), Modifier.weight(1f), style = SType.BodyMd, color = SColors.muted, maxLines = 1)
                        Icon(painterResource(R.drawable.ic_expand_more), "Chọn tài khoản nhận", tint = SColors.muted)
                    }
                } else {
                    Row(Modifier.fillMaxWidth().cardBox(R24).clickable { pickAccount = true }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BankLogo(f.bank?.code, width = 72.dp, height = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(f.bank?.shortName ?: "", style = SType.TitleMd, color = SColors.text)
                                if (selected?.isDefault == true) DefaultPill()
                            }
                            Text(QrAccounts.masked(f.account), style = SType.TitleLg, color = SColors.text)
                        }
                        Icon(painterResource(R.drawable.ic_expand_more), "Chọn tài khoản nhận", tint = SColors.muted, modifier = Modifier.size(28.dp))
                    }
                }
                accError?.let { Text(it, style = SType.BodySm, color = SColors.coral) }
            }

            // ---- Chế độ thanh toán
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!fixed) SectionTitle("Chế độ thanh toán")
                Row(Modifier.fillMaxWidth().cardBox(R24).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeButton("Khách nhập tiền", R.drawable.ic_person, !fixed, Modifier.weight(1f)) { vm.setWithAmount(false) }
                    ModeButton("Nhập số tiền", R.drawable.ic_payments, fixed, Modifier.weight(1f)) { vm.setWithAmount(true) }
                }
                if (!fixed) Text("Khách hàng tự nhập số tiền cần chuyển khi quét mã VietQR.", style = SType.BodySm, color = SColors.muted)
            }

            // ---- Số tiền
            if (fixed) AmountCard(f.amount, f.errors[Field.AMOUNT], onChange = vm::setAmount)

            // ---- Nội dung
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).cardBox(R24).clickable { editNote = true }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(SColors.elevated, R16).border(1.dp, SColors.border, R16), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_description), null, tint = SColors.blue)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Nội dung chuyển khoản", style = SType.TitleMd, color = SColors.text)
                    Text(f.description.ifBlank { "Không bắt buộc" }, style = SType.BodySm,
                        color = if (f.description.isBlank()) SColors.muted else SColors.blue, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.muted)
            }
            f.errors[Field.DESCRIPTION]?.let { Text(it, style = SType.BodySm, color = SColors.coral) }
            Spacer(Modifier.height(8.dp))
        }
        Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            val label = when {
                f.editingId != null -> "Lưu thay đổi"
                fixed && amount != null -> "Tạo QR · ${Format.money(amount)}"
                fixed -> "Tạo QR"
                else -> "Tạo mã QR"
            }
            GradientButton(label, vm::create, enabled = !fixed || amount != null, icon = R.drawable.ic_qr)
        }
    }
    androidx.compose.material3.SnackbarHost(host, Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp)) { d -> QrSnackbar(d) }
    }

    if (pickAccount) AccountPickerSheet(vm, accounts.orEmpty(), f.accountId,
        onDismiss = { pickAccount = false },
        onAdd = { pickAccount = false; onAddAccount() },
        onManage = { pickAccount = false; onManageAccounts() })
    if (editNote) NoteSheet(f.description, onDismiss = { editNote = false }, onConfirm = { vm.setDescription(it); editNote = false })
}

@Composable
internal fun ModeButton(text: String, @DrawableRes icon: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).clip(R20)
            .background(if (selected) SColors.heroStart else Color.Transparent)
            .border(1.dp, if (selected) SColors.blue else Color.Transparent, R20)
            .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp)
            .semantics { contentDescription = text + if (selected) ", đang chọn" else "" },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        val c = if (selected) SColors.heroText else SColors.muted
        Icon(painterResource(icon), null, tint = c, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = SType.LabelLg, color = c, maxLines = 1)
    }
}

@Composable
private fun AmountCard(digits: String, error: String?, onChange: (String) -> Unit) {
    var tf by remember { mutableStateOf(TextFieldValue(QrText.formatAmountInput(digits))) }
    LaunchedEffect(digits) {
        val formatted = QrText.formatAmountInput(digits)
        if (formatted != tf.text) tf = TextFieldValue(formatted, TextRange(formatted.length))
    }
    val amountValue = digits.toLongOrNull() ?: 0L
    Column(Modifier.fillMaxWidth().cardBox(R24).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Số tiền thanh toán", style = SType.LabelLg, color = SColors.muted)
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) {
                if (tf.text.isEmpty()) Text("0", style = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold), color = SColors.muted)
                BasicTextField(
                    tf, { v ->
                        val d = v.text.filter(Char::isDigit).take(13)
                        val formatted = QrText.formatAmountInput(d)
                        tf = TextFieldValue(formatted, TextRange(formatted.length))
                        onChange(d)
                    },
                    singleLine = true, cursorBrush = SolidColor(SColors.blue),
                    textStyle = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = SColors.text),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Số tiền thanh toán" }
                )
            }
            Text("đ", style = SType.HeadlineLg, color = SColors.muted)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
        if (error != null || (digits.isNotEmpty() && amountValue <= 0)) Text(error ?: "Vui lòng nhập số tiền hợp lệ lớn hơn 0 đ.", style = SType.BodySm, color = SColors.coral)
        QrText.QUICK_AMOUNTS.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { a ->
                    Text(Format.money(a).removeSuffix(" đ"), style = SType.LabelMd, color = SColors.text, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp).clip(R16).background(SColors.elevated).border(1.dp, SColors.border, R16)
                            .clickable(role = Role.Button) { onChange(a.toString()) }.padding(vertical = 13.dp))
                }
            }
        }
    }
}

// ============================================================ Chọn tài khoản nhận

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountPickerSheet(
    vm: QrViewModel, accounts: List<SavedQrAccount>, selectedId: Long?,
    onDismiss: () -> Unit, onAdd: () -> Unit, onManage: () -> Unit
) {
    var q by remember { mutableStateOf("") }
    val shown = QrAccounts.search(accounts, q)
    val def = shown.firstOrNull { it.isDefault }
    val others = shown.filter { !it.isDefault }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Chọn tài khoản nhận", Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                RoundIconButton(R.drawable.ic_close, "Đóng", onDismiss)
            }
            if (accounts.size > 3) SearchField(q, { q = it }, "Tìm ngân hàng, số tài khoản...", elevated = true)
            def?.let { a ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Tài khoản mặc định", style = SType.LabelMd, color = SColors.muted)
                    AccountPickRow(a, a.id == selectedId, standalone = true) { vm.selectAccount(a); onDismiss() }
                }
            }
            if (others.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Tài khoản đã lưu", style = SType.LabelMd, color = SColors.muted)
                Column(Modifier.fillMaxWidth().clip(R20).background(SColors.elevated).border(1.dp, SColors.border, R20)) {
                    others.forEachIndexed { i, a ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                        AccountPickRow(a, a.id == selectedId, standalone = false) { vm.selectAccount(a); onDismiss() }
                    }
                }
            }
            if (shown.isEmpty()) Text(if (accounts.isEmpty()) "Chưa có tài khoản nào." else "Không tìm thấy tài khoản.",
                style = SType.BodyMd, color = SColors.muted)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(R20).border(1.dp, SColors.border, R20).clickable(role = Role.Button, onClick = onAdd).padding(12.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_add), null, tint = SColors.blue)
                Spacer(Modifier.width(4.dp))
                Text("Thêm tài khoản", style = SType.LabelLg, color = SColors.text)
            }
            if (accounts.isNotEmpty()) Text("Quản lý sổ tài khoản", style = SType.LabelLg, color = SColors.blue, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onManage).padding(8.dp))
        }
    }
}

@Composable
private fun AccountPickRow(a: SavedQrAccount, selected: Boolean, standalone: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (standalone) Modifier.clip(R20).background(SColors.elevated).border(if (selected) 2.dp else 1.dp, if (selected) SColors.blue else SColors.border, R20) else Modifier)
            .clickable(role = Role.RadioButton, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BankLogo(a.bankCode, width = 56.dp, height = 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${a.bankShortName} · ${QrAccounts.masked(a.accountNumber)}", style = SType.TitleMd, color = SColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            a.accountName?.let { Text(it, style = SType.BodySm, color = SColors.muted, maxLines = 1) }
        }
        Icon(painterResource(if (selected) R.drawable.ic_check_circle else R.drawable.ic_radio_off), if (selected) "Đang chọn" else null,
            tint = if (selected) SColors.blue else SColors.muted)
    }
}

// ============================================================ Nội dung chuyển khoản

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NoteSheet(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Nội dung chuyển khoản", Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                RoundIconButton(R.drawable.ic_close, "Đóng", onDismiss)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Nội dung (không dấu để tương thích mọi ngân hàng)", Modifier.weight(1f), style = SType.LabelMd, color = SColors.muted)
                    Text("${text.length}/${VietQr.MAX_DESCRIPTION_LENGTH}", style = SType.LabelMd,
                        color = if (text.length >= VietQr.MAX_DESCRIPTION_LENGTH) SColors.amber else SColors.muted)
                }
                Box(Modifier.fillMaxWidth().clip(R20).background(SColors.elevated)) {
                    DesignInput(text, { text = QrText.cleanDescriptionInput(it) }, "Ví dụ: Thanh toan don hang", style = SType.BodyMd,
                        description = "Nội dung chuyển khoản")
                }
                Text("Nội dung này sẽ được điền sẵn khi khách quét mã. Dấu tiếng Việt và ký tự đặc biệt được tự bỏ.",
                    style = SType.BodySm, color = SColors.muted)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Gợi ý nhanh", style = SType.LabelMd, color = SColors.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QrText.DESCRIPTION_SUGGESTIONS.forEach { s ->
                        Text(s, style = SType.LabelMd, color = SColors.text,
                            modifier = Modifier.heightIn(min = 44.dp).clip(R16).background(SColors.elevated)
                                .border(1.dp, if (text == s) SColors.blue else SColors.border, R16).clickable { text = s }
                                .padding(horizontal = 12.dp, vertical = 14.dp))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Xóa nội dung", style = SType.LabelLg, color = SColors.text, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).clip(R20).background(SColors.elevated).border(1.dp, SColors.border, R20)
                        .clickable(role = Role.Button) { text = "" }.padding(vertical = 16.dp))
                GradientButton("Xác nhận", { onConfirm(text.trim()) }, Modifier.weight(1f))
            }
        }
    }
}

// ============================================================ Sổ tài khoản

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrAccountBookScreen(vm: QrViewModel, onBack: () -> Unit, onAdd: () -> Unit, onEdit: (SavedQrAccount) -> Unit, onUse: () -> Unit) {
    val context = LocalContext.current
    val accounts by vm.accounts.collectAsState()
    val history by vm.history.collectAsState()
    var q by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<SavedQrAccount?>(null) }
    var deleting by remember { mutableStateOf<SavedQrAccount?>(null) }
    val all = accounts.orEmpty()
    val shown = QrAccounts.search(all, q)
    val today = LocalDate.now()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            TopHeader("Sổ tài khoản", onBack) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(SColors.heroStart).border(1.dp, SColors.blue, CircleShape)
                    .clickable(role = Role.Button, onClick = onAdd).semantics { contentDescription = "Thêm tài khoản" }, contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_add), null, tint = SColors.heroText)
                }
            }
        }
        if (accounts != null && all.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(80.dp).clip(CircleShape).background(SColors.card).border(1.dp, SColors.border, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_bank), null, tint = SColors.muted, modifier = Modifier.size(36.dp))
                }
                Text("Chưa có tài khoản", style = SType.HeadlineMd, color = SColors.text)
                Text("Thêm tài khoản ngân hàng để tạo QR nhanh hơn.", style = SType.BodyMd, color = SColors.muted, textAlign = TextAlign.Center)
                GradientButton("Thêm tài khoản", onAdd, Modifier.width(220.dp))
            }
        }
        if (all.isNotEmpty()) item { SearchField(q, { q = it }, "Tìm ngân hàng, số tài khoản, tên...") }
        shown.firstOrNull { it.isDefault }?.let { a ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Mặc định")
                    Row(Modifier.fillMaxWidth().clip(R24).background(SColors.card).border(2.dp, SColors.blue, R24).padding(start = 16.dp, top = 16.dp, bottom = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BankLogo(a.bankCode, width = 72.dp, height = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(a.bankShortName, style = SType.TitleMd, color = SColors.text)
                            DefaultPill()
                            Text(QrAccounts.groupNumber(a.accountNumber), style = SType.TitleMd, color = SColors.text)
                            Text(QrAccounts.usageLine(a, QrAccounts.usage(a, history), today), style = SType.BodySm, color = SColors.muted)
                        }
                        MoreButton("Tùy chọn tài khoản") { menuFor = a }
                    }
                }
            }
        }
        val others = shown.filter { !it.isDefault }
        if (others.isNotEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Tài khoản đã lưu")
                GroupCard(others.map { a ->
                    @Composable {
                        Row(Modifier.fillMaxWidth().clickable { menuFor = a }.padding(start = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            BankLogo(a.bankCode, width = 56.dp, height = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${a.bankShortName} · ${QrAccounts.groupNumber(a.accountNumber)}", style = SType.TitleMd, color = SColors.text)
                                Text(QrAccounts.usageLine(a, QrAccounts.usage(a, history), today), style = SType.BodySm, color = SColors.muted)
                            }
                            MoreButton("Tùy chọn ${a.bankShortName}") { menuFor = a }
                        }
                    }
                })
            }
        }
        if (all.isNotEmpty() && shown.isEmpty()) item { Text("Không tìm thấy tài khoản khớp \"$q\".", style = SType.BodyMd, color = SColors.muted) }
    }

    menuFor?.let { a ->
        ModalBottomSheet(onDismissRequest = { menuFor = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tùy chọn tài khoản", style = SType.HeadlineMd, color = SColors.text)
                        Text("${a.bankShortName} · ${QrAccounts.groupNumber(a.accountNumber)}", style = SType.BodySm, color = SColors.muted)
                    }
                    RoundIconButton(R.drawable.ic_close, "Đóng", { menuFor = null })
                }
                MenuItem("Dùng để tạo QR") { menuFor = null; vm.selectAccount(a); onUse() }
                if (!a.isDefault) MenuItem("Đặt làm mặc định") { menuFor = null; vm.setDefaultAccount(a.id) }
                MenuItem("Sao chép số tài khoản") { menuFor = null; copy(context, "Số tài khoản", a.accountNumber, "Đã sao chép số tài khoản") }
                MenuItem("Chỉnh sửa") { menuFor = null; onEdit(a) }
                MenuItem("Xóa tài khoản", danger = true) { menuFor = null; deleting = a }
            }
        }
    }
    deleting?.let { a ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Xóa tài khoản?") },
            text = { Text("${a.bankShortName} · ${QrAccounts.groupNumber(a.accountNumber)} sẽ bị xóa khỏi sổ tài khoản. Lịch sử QR đã tạo vẫn được giữ lại.") },
            confirmButton = { TextButton(onClick = { deleting = null; vm.removeAccount(a.id) }) { Text("Xóa tài khoản", color = SColors.coral) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Hủy") } }
        )
    }
}

@Composable
private fun MoreButton(description: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_more_vert), null, tint = SColors.muted) }
}

@Composable
private fun MenuItem(text: String, danger: Boolean = false, onClick: () -> Unit) {
    Text(text, style = SType.TitleMd, color = if (danger) SColors.coral else SColors.text,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(R20)
            .background(if (danger) SColors.coralContainer else SColors.elevated)
            .then(if (danger) Modifier.border(1.dp, SColors.coral, R20) else Modifier)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 15.dp))
}

// ============================================================ Thêm / sửa tài khoản

@Composable
fun QrAccountEditScreen(vm: QrViewModel, onBack: () -> Unit, onPickBank: () -> Unit) {
    val d by vm.draft.collectAsState()
    var asking by remember { mutableStateOf(false) }
    val back = { if (d.dirty) asking = true else onBack() }
    BackHandler(enabled = d.dirty) { asking = true }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TopHeader(if (d.id == null) "Thêm tài khoản" else "Sửa tài khoản", back)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Ngân hàng", style = SType.LabelLg, color = SColors.text)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(R20).background(SColors.card)
                    .border(1.dp, if (d.errors[Field.BANK] != null) SColors.coral else SColors.border, R20)
                    .clickable(role = Role.Button, onClick = onPickBank).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (d.bank != null) {
                        BankLogo(d.bank?.code, width = 56.dp, height = 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(d.bank!!.shortName, Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
                    } else Text("Chọn ngân hàng", Modifier.weight(1f), style = SType.TitleMd.copy(fontWeight = FontWeight.Normal), color = SColors.muted)
                    Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.muted)
                }
                d.errors[Field.BANK]?.let { Text("Vui lòng chọn ngân hàng.", style = SType.BodySm, color = SColors.coral) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Số tài khoản", style = SType.LabelLg, color = SColors.text)
                DesignInput(d.number, vm::draftNumber, "Nhập số tài khoản", error = d.errors[Field.ACCOUNT] != null, keyboard = KeyboardType.Number,
                    description = "Số tài khoản")
                d.errors[Field.ACCOUNT]?.let { Text(it, style = SType.BodySm, color = SColors.coral) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Tên chủ tài khoản", style = SType.LabelLg, color = SColors.text)
                DesignInput(d.name, vm::draftName, "Nhập tên hiển thị", error = d.errors[Field.NAME] != null, description = "Tên chủ tài khoản")
                Text(d.errors[Field.NAME] ?: "Tên dùng để nhận biết tài khoản, chưa được ngân hàng xác minh.", style = SType.BodySm,
                    color = if (d.errors[Field.NAME] != null) SColors.coral else SColors.muted)
            }
            Row(Modifier.fillMaxWidth().cardBox(R20).clickable(role = Role.Switch) { vm.draftDefault(!d.makeDefault) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Đặt làm tài khoản mặc định", Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
                DesignSwitch(d.makeDefault, vm::draftDefault, description = "Đặt làm tài khoản mặc định")
            }
        }
        Column(Modifier.fillMaxWidth().background(SColors.card)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
            Box(Modifier.padding(16.dp)) { GradientButton("Lưu tài khoản", { vm.saveDraft(onBack) }) }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Chưa lưu thay đổi") },
        text = { Text("Bạn có muốn bỏ các thay đổi đang nhập không?") },
        confirmButton = { TextButton(onClick = { asking = false; onBack() }) { Text("Bỏ thay đổi", color = SColors.coral) } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Tiếp tục chỉnh sửa") } }
    )
}

// ============================================================ Chọn ngân hàng

@Composable
fun BankPickerScreen(vm: QrViewModel, onBack: () -> Unit) {
    val q by vm.query.collectAsState()
    val banks by vm.filteredBanks.collectAsState()
    val d by vm.draft.collectAsState()
    val done = { vm.setQuery(""); onBack() }
    BackHandler { done() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { TopHeader("Chọn ngân hàng", done) }
        item { Box(Modifier.padding(bottom = 4.dp)) { SearchField(q, vm::setQuery, "Tìm tên ngân hàng...") } }
        if (banks.isEmpty() && q.isNotBlank()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_bank), null, tint = SColors.muted, modifier = Modifier.size(36.dp))
                Text("Không tìm thấy ngân hàng phù hợp.", style = SType.BodyMd, color = SColors.muted)
            }
        }
        items(banks, key = { it.bin + it.code }) { b -> BankRow(b, b.bin == d.bank?.bin) { vm.draftBank(b); done() } }
    }
}

@Composable
private fun BankRow(b: VietQrBank, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(R24).background(SColors.card)
            .border(1.dp, if (selected) SColors.blue else SColors.border, R24)
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BankLogo(b.code, width = 72.dp, height = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(b.shortName, style = SType.TitleMd, color = SColors.text)
            Text(b.name, style = SType.BodySm, color = SColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected) Icon(painterResource(R.drawable.ic_check_circle), "Đang chọn", tint = SColors.blue)
    }
}

// ============================================================ Lịch sử QR

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QrHistoryScreen(vm: QrViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit, onReuse: () -> Unit) {
    val items by vm.history.collectAsState()
    val q by vm.historyQuery.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }
    var confirmOne by remember { mutableStateOf<QrHistoryEntity?>(null) }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val groups = remember(items, q) { QrText.groupHistory(items, q, zone) }
    val timeFmt = remember { java.time.format.DateTimeFormatter.ofPattern("HH:mm") }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            TopHeader("Lịch sử QR", onBack) {
                Box {
                    RoundIconButton(R.drawable.ic_more_vert, "Tùy chọn khác", { menu = true })
                    DropdownMenu(menu, { menu = false }, containerColor = SColors.elevated) {
                        DropdownMenuItem(
                            text = { Text("Xóa toàn bộ lịch sử", color = SColors.coral, style = SType.LabelLg) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_delete), null, tint = SColors.coral) },
                            enabled = items.isNotEmpty(),
                            onClick = { menu = false; confirmAll = true })
                    }
                }
            }
        }
        if (items.isNotEmpty()) item { Box(Modifier.padding(bottom = 8.dp)) { SearchField(q, vm::setHistoryQuery, "Tìm ngân hàng, số tài khoản, nội dung...") } }
        if (groups.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(64.dp).clip(R16).background(SColors.card).border(1.dp, SColors.border, R16), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_qr), null, tint = SColors.muted, modifier = Modifier.size(32.dp))
                }
                Text(if (items.isEmpty()) "Chưa có lịch sử QR" else "Không tìm thấy mã QR", style = SType.HeadlineMd, color = SColors.text)
                Text(if (items.isEmpty()) "Các mã QR bạn tạo cho khách quét sẽ được lưu lại tại đây để tạo lại nhanh hơn." else "Thử từ khóa khác: tên ngân hàng, 4 số cuối tài khoản, số tiền hoặc nội dung.",
                    style = SType.BodyMd, color = SColors.muted, textAlign = TextAlign.Center)
                if (items.isEmpty()) GradientButton("Tạo mã QR mới", { vm.clearForm(); onReuse() }, Modifier.width(220.dp), icon = R.drawable.ic_add)
            }
        }
        groups.forEach { (day, list) ->
            item(key = "h$day") {
                Text(QrText.dayHeader(day, today).uppercase(), style = SType.LabelMd.copy(letterSpacing = 0.8.sp), color = SColors.muted,
                    modifier = Modifier.padding(top = 8.dp))
            }
            items(list, key = { it.id }) { h ->
                Column(
                    Modifier.fillMaxWidth().cardBox(R24)
                        .combinedClickable(onClick = { onOpen(h.id) }, onLongClick = { confirmOne = h }, onLongClickLabel = "Xóa mã QR này")
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        BankLogo(h.bankCode, width = 56.dp, height = 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(h.bankShortName, style = SType.TitleMd, color = SColors.text, maxLines = 1)
                                Spacer(Modifier.width(8.dp))
                                Text(QrAccounts.masked(h.accountNumber), style = SType.BodySm, color = SColors.muted, maxLines = 1)
                            }
                            Text(h.description?.let { "Nội dung: $it" } ?: "Không có nội dung", style = SType.BodySm, color = SColors.muted,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(java.time.Instant.ofEpochMilli(h.createdAt).atZone(zone).format(timeFmt), style = SType.LabelMd, color = SColors.muted)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(h.amount?.let { Format.money(it) } ?: "Khách tự nhập", Modifier.weight(1f),
                            style = if (h.amount != null) SType.TitleLg else SType.TitleMd, color = if (h.amount != null) SColors.text else SColors.muted)
                        Row(Modifier.heightIn(min = 44.dp).clip(R20).background(SColors.elevated).border(1.dp, SColors.border, R20)
                            .clickable(role = Role.Button) { vm.fillFrom(h); onReuse() }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_refresh), null, tint = SColors.blue, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tạo lại", style = SType.LabelLg, color = SColors.text)
                        }
                    }
                }
            }
        }
    }

    if (confirmAll) AlertDialog(
        onDismissRequest = { confirmAll = false },
        icon = { Icon(painterResource(R.drawable.ic_delete), null, tint = SColors.coral) },
        title = { Text("Xóa toàn bộ lịch sử QR?") },
        text = { Text("Tất cả mã QR đã tạo trước đây sẽ bị xóa khỏi danh sách này và không thể khôi phục. Sổ tài khoản vẫn được giữ.") },
        confirmButton = { TextButton(onClick = { confirmAll = false; vm.deleteAll() }) { Text("Xóa tất cả", color = SColors.coral) } },
        dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Hủy") } }
    )
    confirmOne?.let { h ->
        AlertDialog(
            onDismissRequest = { confirmOne = null },
            title = { Text("Xóa mã QR này?") },
            text = { Text("${h.bankShortName} · ${QrAccounts.masked(h.accountNumber)} · ${h.amount?.let { Format.money(it) } ?: "Khách tự nhập"}") },
            confirmButton = { TextButton(onClick = { confirmOne = null; vm.delete(h.id) }) { Text("Xóa", color = SColors.coral) } },
            dismissButton = { TextButton(onClick = { confirmOne = null }) { Text("Hủy") } }
        )
    }
}
