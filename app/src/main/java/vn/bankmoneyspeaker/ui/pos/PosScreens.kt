package vn.bankmoneyspeaker.ui.pos

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import vn.bankmoneyspeaker.data.db.PosBankAccountEntity
import vn.bankmoneyspeaker.data.db.PosOrderEntity
import vn.bankmoneyspeaker.data.db.PosTransactionEntity
import vn.bankmoneyspeaker.data.db.PosUserEntity
import vn.bankmoneyspeaker.data.roleEnum
import vn.bankmoneyspeaker.data.statusEnum
import vn.bankmoneyspeaker.pos.OrderQr
import vn.bankmoneyspeaker.pos.OrderStatus
import vn.bankmoneyspeaker.pos.Permission
import vn.bankmoneyspeaker.pos.PinHasher
import vn.bankmoneyspeaker.pos.Rbac
import vn.bankmoneyspeaker.pos.Role
import vn.bankmoneyspeaker.pos.SessionStatus
import vn.bankmoneyspeaker.pos.TxReason
import vn.bankmoneyspeaker.pos.TxStatus
import vn.bankmoneyspeaker.pos.enumOr
import vn.bankmoneyspeaker.qr.QrImage
import vn.bankmoneyspeaker.qr.VietQr
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.common.SectionCard
import vn.bankmoneyspeaker.ui.common.SwitchRow
import vn.bankmoneyspeaker.ui.qr.CustomerQrDisplay
import vn.bankmoneyspeaker.ui.qr.displayCaption
import vn.bankmoneyspeaker.ui.qr.groupDigits
import vn.bankmoneyspeaker.ui.theme.CreditColor
import vn.bankmoneyspeaker.ui.theme.DebitColor

/** Điều hướng trong menu Bán hàng. */
class PosNav(
    val session: (Long) -> Unit,
    val order: (Long) -> Unit,
    val display: (Long) -> Unit,
    val exceptions: () -> Unit,
    val tx: (Long) -> Unit,
    val accounts: () -> Unit,
    val users: () -> Unit,
    val audit: () -> Unit,
    val back: () -> Unit,
    /** Thu chi (docs/CASHFLOW_DESIGN.md). */
    val cashFlow: () -> Unit = {},
    /** Báo cáo (docs/REPORTS_DESIGN.md), owner only. */
    val reports: () -> Unit = {}
)

@Composable
private fun Messages(vm: PosViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
}

/** "Khách tự nhập" cho đơn không định số tiền chưa thanh toán. */
private fun orderMoney(o: PosOrderEntity) = if (o.amount == 0L) "Khách tự nhập tiền" else Format.money(o.amount)

@Composable
private fun StatusChip(text: String, color: Color) {
    Text(
        text, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(color, MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun orderColor(s: OrderStatus) = when (s) {
    OrderStatus.PAID -> CreditColor
    OrderStatus.PENDING -> Color(0xFF6D7A85)
    OrderStatus.MANUAL_REVIEW -> Color(0xFFF59E0B)
    OrderStatus.CANCELLED -> Color(0xFF9AA4AD)
}

@Composable
private fun txColor(s: TxStatus) = when (s) {
    TxStatus.AUTO_PAID, TxStatus.RESOLVED_PAID -> CreditColor
    TxStatus.REJECTED -> Color(0xFF6D7A85)
    TxStatus.UNMATCHED -> DebitColor
    TxStatus.UNDERPAID, TxStatus.MANUAL_REVIEW -> Color(0xFFF59E0B)
}

private val PosTransactionEntity.reasonEnum get() = enumOr(TxReason.entries.toTypedArray(), reason, TxReason.NO_REFERENCE)

// ================================================================== Cổng vào: thiết lập / đăng nhập / trang chính

@Composable
fun PosRootScreen(vm: PosViewModel, nav: PosNav) {
    Messages(vm)
    val count by vm.userCount.collectAsState()
    val user by vm.currentUser.collectAsState()
    when {
        count == null -> Unit
        count == 0 -> SetupOwnerScreen(vm)
        user == null -> LoginScreen(vm)
        else -> PosHomeScreen(vm, user!!, nav)
    }
}

@Composable
private fun SetupOwnerScreen(vm: PosViewModel) {
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Thiết lập bán hàng", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Tạo tài khoản CHỦ CỬA HÀNG (OWNER). Chủ cửa hàng mở/đóng phiên, quản lý tài khoản nhận tiền, nhân viên và xử lý giao dịch ngoại lệ. Mọi dữ liệu chỉ nằm trên máy này.",
            style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(name, { name = it }, label = { Text("Tên chủ cửa hàng") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        PinField(pin, { pin = it }, "Mã PIN (4–8 số)")
        PinField(pin2, { pin2 = it }, "Nhập lại mã PIN")
        val mismatch = pin2.isNotEmpty() && pin != pin2
        if (mismatch) Text("Hai mã PIN không khớp", color = MaterialTheme.colorScheme.error)
        Button(
            onClick = { vm.run("Đã thiết lập chủ cửa hàng") { vm.repo.setupOwner(name, pin) } },
            enabled = name.isNotBlank() && PinHasher.isValidPin(pin) && pin == pin2,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Tạo chủ cửa hàng") }
    }
}

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value, { onChange(it.filter(Char::isDigit).take(8)) }, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun LoginScreen(vm: PosViewModel) {
    var users by remember { mutableStateOf<List<PosUserEntity>>(emptyList()) }
    LaunchedEffect(Unit) { vm.activeUsers { users = it } }
    var selected by remember { mutableStateOf<PosUserEntity?>(null) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Đăng nhập bán hàng", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Chọn người dùng:")
        users.forEach { u ->
            val sel = selected?.id == u.id
            Card(
                Modifier.fillMaxWidth().clickable { selected = u; pin = ""; error = null },
                colors = if (sel) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors()
            ) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(u.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(u.roleEnum.label, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        selected?.let { u ->
            PinField(pin, { pin = it; error = null }, "Mã PIN của ${u.name}")
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { vm.login(u.id, pin) { e -> error = e; pin = "" } }, enabled = pin.length >= 4, modifier = Modifier.fillMaxWidth()) {
                Text("Đăng nhập")
            }
        }
    }
}

@Composable
private fun PosHomeScreen(vm: PosViewModel, user: PosUserEntity, nav: PosNav) {
    val role = user.roleEnum
    val sessions by vm.sessions.collectAsState()
    val exceptions by vm.exceptions.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val settings by vm.settings.collectAsState()
    var openDialog by remember { mutableStateOf(false) }
    var changePin by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(user.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(role.label, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { changePin = true }) { Text("Đổi PIN") }
                OutlinedButton(onClick = { vm.run { vm.repo.logout() } }) { Text("Đăng xuất") }
            }
        }
        if (role == Role.OWNER) {
            item {
                Card(Modifier.fillMaxWidth().clickable(onClick = nav.exceptions),
                    colors = CardDefaults.cardColors(containerColor = if (exceptions.isNotEmpty()) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Giao dịch cần xử lý", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Text("${exceptions.size}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (Rbac.can(role, Permission.VIEW_REPORTS)) item {
                Card(Modifier.fillMaxWidth().clickable(onClick = nav.reports),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Báo cáo", fontWeight = FontWeight.SemiBold)
                            Text("Tổng quan dòng tiền tháng: tiền vào, tiền ra, cơ cấu chi", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("›", style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
            item {
                val unclassified by vm.unclassifiedCashFlow.collectAsState()
                Card(Modifier.fillMaxWidth().clickable(onClick = nav.cashFlow),
                    colors = CardDefaults.cardColors(containerColor = if (unclassified > 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Thu chi", fontWeight = FontWeight.SemiBold)
                            Text(if (unclassified > 0) "$unclassified giao dịch chưa phân loại" else "Nhập hàng, chi phí, công nợ nhà cung cấp",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Text("›", style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = nav.accounts, modifier = Modifier.weight(1f)) { Text("Tài khoản nhận") }
                    OutlinedButton(onClick = nav.users, modifier = Modifier.weight(1f)) { Text("Nhân viên") }
                    OutlinedButton(onClick = nav.audit, modifier = Modifier.weight(1f)) { Text("Nhật ký") }
                }
            }
            if (accounts.none { it.active }) item {
                Text("Chưa có tài khoản nhận tiền. Vào \"Tài khoản nhận\" để thêm trước khi tạo đơn.", color = MaterialTheme.colorScheme.error)
            }
            item {
                val s = settings
                if (s != null) SectionCard("Cài đặt QR bán hàng") {
                    var exp by remember(s.posQrExpiryMinutes) { mutableStateOf(if (s.posQrExpiryMinutes == 0) "" else s.posQrExpiryMinutes.toString()) }
                    OutlinedTextField(
                        exp, { v -> exp = v.filter(Char::isDigit).take(4); vm.setExpiry(exp.toIntOrNull() ?: 0) },
                        label = { Text("Thời hạn QR (phút)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = { Text(if ((exp.toIntOrNull() ?: 0) == 0) "Để trống hoặc 0: QR không hết hạn" else "QR hết hạn sau $exp phút; tiền đúng đến muộn vẫn được xác nhận") }
                    )
                    SwitchRow("QR kèm sẵn số tiền của đơn", s.posQrIncludeAmount, onChange = vm::setIncludeAmount)
                    SwitchRow("Thanh toán xong tự sinh QR mới (khách tự nhập tiền) và hiện toàn màn hình", s.posAutoNext, onChange = vm::setAutoNext)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Phiên bán hàng", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (Rbac.can(role, Permission.MANAGE_SESSIONS)) Button(onClick = { openDialog = true }) { Text("Mở phiên mới") }
            }
        }
        val visible = sessions.filter { it.statusEnum == SessionStatus.OPEN || Rbac.can(role, Permission.VIEW_CLOSED_SESSIONS) }
        if (visible.isEmpty()) item {
            Text(if (role == Role.OWNER) "Chưa có phiên nào." else "Chưa có phiên đang mở. Hãy nhờ chủ cửa hàng mở phiên.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(visible, key = { it.id }) { s ->
            Card(Modifier.fillMaxWidth().clickable { nav.session(s.id) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Phiên ${s.code}", fontWeight = FontWeight.SemiBold)
                        Text("Mở lúc ${Format.dateTime(s.openedAt)}" + (s.closedAt?.let { " · đóng ${Format.dateTime(it)}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    StatusChip(s.statusEnum.label, if (s.statusEnum == SessionStatus.OPEN) CreditColor else Color(0xFF6D7A85))
                }
            }
        }
    }

    if (openDialog) {
        AlertDialog(
            onDismissRequest = { openDialog = false },
            title = { Text("Mở phiên bán hàng") },
            text = {
                Text("Mã phiên tự sinh theo ngày, ví dụ 201226S1 = phiên 1 ngày 20/12/26. " +
                    "Đơn trong phiên đánh số lại từ 1: 201226S1D1, 201226S1D2, ...")
            },
            confirmButton = {
                TextButton(onClick = { openDialog = false; vm.runFor(nav.session) { vm.repo.openSession() } }) { Text("Mở phiên") }
            },
            dismissButton = { TextButton(onClick = { openDialog = false }) { Text("Huỷ") } }
        )
    }
    if (changePin) {
        var p1 by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { changePin = false },
            title = { Text("Đổi mã PIN") },
            text = { PinField(p1, { p1 = it }, "PIN mới (4–8 số)") },
            confirmButton = {
                TextButton(enabled = PinHasher.isValidPin(p1), onClick = {
                    changePin = false; vm.run("Đã đổi PIN") { vm.repo.resetPin(user.id, p1) }
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { changePin = false }) { Text("Huỷ") } }
        )
    }
}

// ================================================================== Phiên

@Composable
fun PosSessionScreen(vm: PosViewModel, sessionId: Long, nav: PosNav) {
    Messages(vm)
    val user by vm.currentUser.collectAsState()
    val role = user?.roleEnum ?: return
    val session by remember(sessionId) { vm.repo.observeSession(sessionId) }.collectAsState(initial = null)
    val orders by remember(sessionId) { vm.repo.observeOrders(sessionId) }.collectAsState(initial = emptyList())
    val accounts by vm.accounts.collectAsState()
    val s = session ?: return
    val open = s.statusEnum == SessionStatus.OPEN
    if (!open && !Rbac.can(role, Permission.VIEW_CLOSED_SESSIONS)) { Text("Phiên đã đóng", Modifier.padding(16.dp)); return }
    var create by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Phiên ${s.code}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${orders.size} đơn · đã thu ${Format.money(orders.filter { it.statusEnum == OrderStatus.PAID }.sumOf { it.amount })}",
                        style = MaterialTheme.typography.bodySmall)
                }
                StatusChip(s.statusEnum.label, if (open) CreditColor else Color(0xFF6D7A85))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (open && Rbac.can(role, Permission.CREATE_ORDER)) Button(onClick = { create = true }, modifier = Modifier.weight(1f)) { Text("Tạo đơn") }
                if (open && Rbac.can(role, Permission.MANAGE_SESSIONS)) OutlinedButton(onClick = { confirmClose = true }) { Text("Đóng phiên") }
            }
        }
        val leftovers = if (!open && Rbac.can(role, Permission.HANDLE_EXCEPTIONS)) orders.filter { it.statusEnum == OrderStatus.PENDING } else emptyList()
        if (!open) item {
            Text(
                if (leftovers.isEmpty()) "Phiên đã đóng. Đơn chưa thanh toán vẫn được giữ và vẫn đối soát khi tiền về."
                else "Phiên đã đóng nhưng còn ${leftovers.size} đơn có QR đang chờ thanh toán. Nếu khách đã chuyển khoản (đã kiểm tra trong app ngân hàng) " +
                    "hãy chọn \"Đã chuyển khoản\"; nếu QR sinh thừa, không ai chuyển thì chọn \"Xoá đơn (QR thừa)\".",
                style = MaterialTheme.typography.bodySmall,
                color = if (leftovers.isEmpty()) MaterialTheme.colorScheme.onSurface else Color(0xFFF59E0B)
            )
        }
        items(orders, key = { it.id }) { o ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OrderRow(o, accounts.firstOrNull { it.id == o.bankAccountId }) { nav.order(o.id) }
                if (o in leftovers) LeftoverActions(vm, o)
            }
        }
    }

    if (create) CreateOrderDialog(vm, accounts.filter { it.active }, onDismiss = { create = false }) { amount, accId, note ->
        create = false
        vm.runFor(nav.order) {
            val id = vm.repo.createOrder(s.id, amount, accId, note)
            val st = vm.settings.value
            vm.repo.generateQr(id, st?.posQrIncludeAmount ?: true, st?.posQrExpiryMinutes ?: 0)
            id
        }
    }
    if (confirmClose) AlertDialog(
        onDismissRequest = { confirmClose = false },
        title = { Text("Đóng phiên ${s.code}?") },
        text = { Text("Không tạo được đơn mới trong phiên này. Đơn chưa thanh toán KHÔNG bị huỷ.") },
        confirmButton = { TextButton(onClick = { confirmClose = false; vm.run("Đã đóng phiên") { vm.repo.closeSession(s.id) } }) { Text("Đóng phiên") } },
        dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("Huỷ") } }
    )
}

@Composable
private fun OrderRow(o: PosOrderEntity, acc: PosBankAccountEntity?, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Đơn ${o.code} · ${orderMoney(o)}", fontWeight = FontWeight.SemiBold)
                Text(listOfNotNull(acc?.let { "${it.bankShortName} ${it.accountNumber}" }, o.note, Format.dateTime(o.createdAt)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall)
            }
            StatusChip(o.statusEnum.label, orderColor(o.statusEnum))
        }
    }
}

/**
 * Đơn còn chờ thanh toán của phiên đã đóng (OWNER): xác nhận khách đã chuyển khoản, hoặc xoá vì QR sinh thừa.
 * Đơn đã có giao dịch gắn vào thì repo từ chối và báo xử lý ở mục Giao dịch cần xử lý.
 */
@Composable
private fun LeftoverActions(vm: PosViewModel, o: PosOrderEntity) {
    var confirm by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(onClick = { confirm = true }, modifier = Modifier.weight(1f)) { Text("Đã chuyển khoản") }
        OutlinedButton(onClick = { cancel = true }, modifier = Modifier.weight(1f)) {
            Text("Xoá đơn (QR thừa)", color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirm) {
        var amount by remember { mutableStateOf("") }
        val needAmount = o.amount == 0L
        val parsed = VietQr.parseAmount(amount)?.takeIf { it > 0 }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Xác nhận đơn ${o.code} đã chuyển khoản?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Chỉ xác nhận khi đã thấy tiền về trong app ngân hàng. Loa chưa nhận được giao dịch nào cho đơn này; " +
                        "nếu sau đó giao dịch mới về, nó sẽ vào mục Giao dịch cần xử lý.", style = MaterialTheme.typography.bodySmall)
                    if (needAmount) OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(13) },
                        label = { Text("Số tiền khách đã chuyển") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = { Text(parsed?.let { Format.money(it) } ?: "Đơn không định số tiền: nhập số tiền thực nhận") })
                    else Text("Số tiền: ${Format.money(o.amount)}", fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                TextButton(enabled = !needAmount || parsed != null, onClick = {
                    confirm = false
                    vm.run("Đã xác nhận đơn ${o.code} đã thanh toán") { vm.repo.confirmLeftoverPaid(o.id, parsed) }
                }) { Text("Xác nhận") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Huỷ") } }
        )
    }
    if (cancel) AlertDialog(
        onDismissRequest = { cancel = false },
        title = { Text("Xoá đơn ${o.code}?") },
        text = { Text("Đơn chuyển sang \"Đã huỷ\", mọi QR của đơn không dùng được nữa. Nhật ký vẫn giữ lại thao tác này. " +
            "Nếu sau đó vẫn có tiền về theo mã đơn, giao dịch sẽ vào mục Giao dịch cần xử lý.") },
        confirmButton = {
            TextButton(onClick = { cancel = false; vm.run("Đã xoá đơn ${o.code}") { vm.repo.cancelLeftover(o.id) } }) {
                Text("Xoá đơn", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { cancel = false }) { Text("Không") } }
    )
}

@Composable
private fun CreateOrderDialog(
    vm: PosViewModel, accounts: List<PosBankAccountEntity>, onDismiss: () -> Unit, onCreate: (Long, Long, String?) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var acc by remember { mutableStateOf(accounts.firstOrNull()) }
    var menu by remember { mutableStateOf(false) }
    // Số tiền không bắt buộc: để trống = khách tự nhập khi quét.
    val parsed = VietQr.parseAmount(amount)?.takeIf { it > 0 }
    val amountOk = amount.isBlank() || parsed != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo đơn hàng") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(13) }, label = { Text("Số tiền (không bắt buộc)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { Text(parsed?.let { Format.money(it) } ?: if (amount.isBlank()) "Để trống: khách tự nhập số tiền" else "Số tiền không hợp lệ") })
                Box {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(acc?.let { "${it.bankShortName} · ${it.accountNumber}" } ?: "Chưa có tài khoản nhận tiền")
                    }
                    DropdownMenu(menu, { menu = false }) {
                        accounts.forEach { a -> DropdownMenuItem(text = { Text("${a.bankShortName} · ${a.accountNumber}") }, onClick = { acc = a; menu = false }) }
                    }
                }
                OutlinedTextField(note, { note = it.take(100) }, label = { Text("Ghi chú (tuỳ chọn)") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(enabled = amountOk && acc != null, onClick = { onCreate(parsed ?: OrderQr.OPEN_AMOUNT, acc!!.id, note) }) { Text("Tạo đơn + QR") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}

// ================================================================== Đơn hàng

@Composable
fun PosOrderScreen(vm: PosViewModel, orderId: Long, nav: PosNav) {
    val watched by remember(orderId) { vm.repo.observeOrder(orderId) }.collectAsState(initial = null)
    val autoNext = vm.settings.collectAsState().value?.posAutoNext != false
    // Đơn vừa chuyển sang PAID khi đang xem -> tự tạo QR mới (khách tự nhập tiền) và mở toàn màn hình.
    var seenUnpaid by remember(orderId) { mutableStateOf(false) }
    LaunchedEffect(watched?.status) {
        val st = watched?.statusEnum ?: return@LaunchedEffect
        if (st != OrderStatus.PAID) seenUnpaid = true
        else if (seenUnpaid && autoNext) { delay(PAID_BANNER_MS); vm.nextAfterPaid(orderId, nav.display) }
    }
    Messages(vm)
    val user by vm.currentUser.collectAsState()
    val role = user?.roleEnum ?: return
    val order by remember(orderId) { vm.repo.observeOrder(orderId) }.collectAsState(initial = null)
    val qrs by remember(orderId) { vm.repo.observeQrs(orderId) }.collectAsState(initial = emptyList())
    val txs by remember(orderId) { vm.repo.observeTxForOrder(orderId) }.collectAsState(initial = emptyList())
    val settings by vm.settings.collectAsState()
    val o = order ?: return
    val acc by produceState<PosBankAccountEntity?>(null, o.bankAccountId) { value = vm.repo.account(o.bankAccountId) }
    val session by produceState<vn.bankmoneyspeaker.data.db.PosSessionEntity?>(null, o.sessionId) { value = vm.repo.session(o.sessionId) }
    if (role == Role.STAFF && session?.statusEnum == SessionStatus.CLOSED) { Text("Phiên đã đóng", Modifier.padding(16.dp)); return }
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(15_000); value = System.currentTimeMillis() } }
    val latest = qrs.firstOrNull()
    var includeAmount by remember(settings?.posQrIncludeAmount) { mutableStateOf(settings?.posQrIncludeAmount ?: true) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Đơn ${o.code}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(orderMoney(o), style = MaterialTheme.typography.titleMedium, color = CreditColor, fontWeight = FontWeight.Bold)
                session?.let { Text("Phiên ${it.code} · đơn thứ ${o.seq}", style = MaterialTheme.typography.bodySmall) }
                o.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            StatusChip(o.statusEnum.label, orderColor(o.statusEnum))
        }
        val a = acc
        if (o.statusEnum == OrderStatus.PAID) {
            Box(Modifier.fillMaxWidth().background(CreditColor, MaterialTheme.shapes.medium).padding(24.dp), contentAlignment = Alignment.Center) {
                Text("ĐÃ THANH TOÁN", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            }
        } else if (o.statusEnum == OrderStatus.CANCELLED) {
            Text("Đơn đã huỷ, QR của đơn không còn dùng được.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (latest != null && a != null) {
            val payload = remember(latest.id) { vm.repo.payload(latest, a) }
            var bmp by remember(payload) { mutableStateOf<android.graphics.Bitmap?>(null) }
            LaunchedEffect(payload) { bmp = withContext(Dispatchers.Default) { QrImage.qrBitmap(payload) } }
            Box(Modifier.fillMaxWidth().widthIn(max = 420.dp).aspectRatio(1f).background(Color.White).align(Alignment.CenterHorizontally)) {
                bmp?.let { Image(it.asImageBitmap(), "QR đơn ${o.code}", Modifier.fillMaxSize(), filterQuality = FilterQuality.None) }
            }
            val expired = OrderQr.isExpired(latest.expiresAt, now)
            Text(
                listOf(
                    "${a.bankShortName} · ${groupDigits(a.accountNumber)}",
                    "Nội dung: ${latest.reference}",
                    if (latest.includeAmount) "QR kèm số tiền" else "Khách tự nhập số tiền",
                    latest.expiresAt?.let { (if (expired) "ĐÃ HẾT HẠN lúc " else "Hết hạn lúc ") + Format.dateTime(it) } ?: "Không hết hạn"
                ).joinToString("\n"),
                style = MaterialTheme.typography.bodyMedium,
                color = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            Button(onClick = { nav.display(o.id) }, modifier = Modifier.fillMaxWidth()) { Text("Hiển thị cho khách (toàn màn hình)") }
        }
        if (session?.statusEnum == SessionStatus.CLOSED && o.statusEnum == OrderStatus.PENDING && Rbac.can(role, Permission.HANDLE_EXCEPTIONS)) {
            SectionCard("Phiên đã đóng, đơn vẫn chờ thanh toán") { LeftoverActions(vm, o) }
        }
        if (o.statusEnum != OrderStatus.PAID && o.statusEnum != OrderStatus.CANCELLED && Rbac.can(role, Permission.GENERATE_QR)) {
            SectionCard("Sinh QR mới") {
                if (o.amount > 0) SwitchRow("Kèm số tiền ${Format.money(o.amount)}", includeAmount, onChange = { includeAmount = it })
                OutlinedButton(onClick = {
                    vm.run("Đã sinh QR mới") { vm.repo.generateQr(o.id, includeAmount, settings?.posQrExpiryMinutes ?: 0) }
                }, modifier = Modifier.fillMaxWidth()) { Text("Sinh QR mới") }
                Text("QR cũ vẫn dùng được đến khi hết hạn. Màn hình luôn hiện QR mới nhất.", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (qrs.size > 1) Text("Đã sinh ${qrs.size} QR cho đơn này.", style = MaterialTheme.typography.bodySmall)
        if (Rbac.can(role, Permission.VIEW_TRANSACTIONS)) {
            Text("Giao dịch liên quan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (txs.isEmpty()) Text("Chưa có", style = MaterialTheme.typography.bodySmall)
            txs.forEach { t -> TxRow(t) { nav.tx(t.id) } }
        }
    }
}

@Composable
fun PosOrderDisplayScreen(vm: PosViewModel, orderId: Long, onClose: () -> Unit, onNext: (Long) -> Unit) {
    val order by remember(orderId) { vm.repo.observeOrder(orderId) }.collectAsState(initial = null)
    val settings by vm.settings.collectAsState()
    val paid = order?.statusEnum == OrderStatus.PAID
    // Thanh toán xong: hiện "ĐÃ THANH TOÁN" vài giây rồi tự chuyển sang QR mới (khách tự nhập tiền).
    LaunchedEffect(orderId, paid, settings?.posAutoNext) {
        if (paid && settings?.posAutoNext != false) {
            delay(PAID_BANNER_MS)
            vm.nextAfterPaid(orderId, onNext)
        }
    }
    val qrs by remember(orderId) { vm.repo.observeQrs(orderId) }.collectAsState(initial = emptyList())
    val o = order
    val latest = qrs.firstOrNull()
    val acc by produceState<PosBankAccountEntity?>(null, o?.bankAccountId) { value = o?.let { vm.repo.account(it.bankAccountId) } }
    val a = acc
    CustomerQrDisplay(
        payload = if (latest != null && a != null && o?.statusEnum != OrderStatus.CANCELLED) vm.repo.payload(latest, a) else null,
        caption = if (o != null && a != null) displayCaption(a.bankShortName, a.accountNumber, a.accountName, o.amount.takeIf { it > 0 }?.let { Format.money(it) }) else "",
        subCaption = o?.let { "Đơn ${it.code} · Nội dung: ${latest?.reference.orEmpty()}" },
        onClose = onClose,
        paidBanner = if (o?.statusEnum == OrderStatus.PAID) "ĐÃ THANH TOÁN\n${Format.money(o.amount)}" else null
    )
}

private const val PAID_BANNER_MS = 3_000L

// ================================================================== Giao dịch / ngoại lệ

@Composable
private fun TxRow(t: PosTransactionEntity, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("+${Format.money(t.amount)}" + (t.reference?.let { " · $it" } ?: ""), fontWeight = FontWeight.SemiBold)
                Text(t.reasonEnum.label + (if (t.late) " · đến muộn" else "") + " · " + Format.dateTime(t.receivedAt), style = MaterialTheme.typography.bodySmall)
            }
            StatusChip(t.statusEnum.label, txColor(t.statusEnum))
        }
    }
}

@Composable
fun PosExceptionsScreen(vm: PosViewModel, nav: PosNav) {
    Messages(vm)
    val exceptions by vm.exceptions.collectAsState()
    val all by vm.allTransactions.collectAsState()
    var showAll by remember { mutableStateOf(false) }
    val list = if (showAll) all else exceptions
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { showAll = false }, label = { Text("Cần xử lý (${exceptions.size})", fontWeight = if (!showAll) FontWeight.Bold else null) })
                AssistChip(onClick = { showAll = true }, label = { Text("Tất cả giao dịch", fontWeight = if (showAll) FontWeight.Bold else null) })
            }
        }
        if (list.isEmpty()) item { Text(if (showAll) "Chưa có giao dịch" else "Không có giao dịch cần xử lý", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(list, key = { it.id }) { t -> TxRow(t) { nav.tx(t.id) } }
    }
}

@Composable
fun PosTxScreen(vm: PosViewModel, txId: Long, nav: PosNav) {
    Messages(vm)
    val tx by remember(txId) { vm.repo.observeTx(txId) }.collectAsState(initial = null)
    val t = tx ?: return
    val order by produceState<PosOrderEntity?>(null, t.orderId, t.status) { value = t.orderId?.let { vm.repo.order(it) } }
    var reject by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("+${Format.money(t.amount)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = CreditColor, modifier = Modifier.weight(1f))
            StatusChip(t.statusEnum.label, txColor(t.statusEnum))
        }
        Info("Lý do", t.reasonEnum.label + if (t.late) " · đến muộn (QR hết hạn)" else "")
        Info("Nhận lúc", Format.dateTime(t.receivedAt))
        Info("Ngân hàng", t.bankId + (t.accountMasked?.let { " · TK $it" } ?: ""))
        Info("Mã trong nội dung", t.reference ?: "Không có")
        t.description?.let { Info("Nội dung", it) }
        HorizontalDivider()
        val o = order
        if (o != null) {
            Text("Đơn liên quan", fontWeight = FontWeight.Bold)
            OrderRow(o, null) { nav.order(o.id) }
            if (o.amount > 0 && t.amount != o.amount) Text(
                if (t.amount < o.amount) "Thiếu ${Format.money(o.amount - t.amount)} so với đơn" else "Thừa ${Format.money(t.amount - o.amount)} so với đơn",
                color = MaterialTheme.colorScheme.error
            )
        } else Text("Chưa gắn với đơn nào.", color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (t.statusEnum.isException) {
            HorizontalDivider()
            Text("Xử lý (chủ cửa hàng)", fontWeight = FontWeight.Bold)
            Button(
                onClick = { vm.confirmPaid(t.id) },
                enabled = o != null && o.statusEnum != OrderStatus.PAID,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (o == null) "Xác nhận đã thanh toán (cần liên kết đơn trước)" else "Xác nhận đơn ${o.code} đã thanh toán") }
            OutlinedButton(onClick = { link = true }, modifier = Modifier.fillMaxWidth()) { Text("Liên kết với đơn khác") }
            OutlinedButton(onClick = { reject = true }, modifier = Modifier.fillMaxWidth()) { Text("Từ chối xác nhận", color = MaterialTheme.colorScheme.error) }
        }
    }

    if (reject) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reject = false },
            title = { Text("Từ chối xác nhận giao dịch?") },
            text = { OutlinedTextField(reason, { reason = it.take(200) }, label = { Text("Lý do (tuỳ chọn)") }) },
            confirmButton = { TextButton(onClick = { reject = false; vm.run("Đã từ chối") { vm.repo.reject(t.id, reason) } }) { Text("Từ chối") } },
            dismissButton = { TextButton(onClick = { reject = false }) { Text("Huỷ") } }
        )
    }
    if (link) LinkDialog(vm, onDismiss = { link = false }) { target ->
        link = false; vm.run("Đã liên kết với ${target.code}") { vm.repo.link(t.id, target.id) }
    }
}

@Composable
private fun Info(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(0.4f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.6f), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LinkDialog(vm: PosViewModel, onDismiss: () -> Unit, onLink: (PosOrderEntity) -> Unit) {
    var unpaid by remember { mutableStateOf<List<PosOrderEntity>>(emptyList()) }
    LaunchedEffect(Unit) { vm.runFor({ unpaid = it }) { vm.repo.unpaidOrders() } }
    var q by remember { mutableStateOf("") }
    val filtered = unpaid.filter { q.isBlank() || it.code.contains(q.trim(), ignoreCase = true) || it.amount.toString().contains(q.filter(Char::isDigit).ifEmpty { "x" }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Liên kết với đơn") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(q, { q = it }, label = { Text("Tìm mã đơn (201226S1D3) hoặc số tiền") }, singleLine = true)
                Text("Chọn đúng đơn: app KHÔNG tự ghép theo số tiền.", style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.fillMaxWidth().padding(top = 4.dp).widthIn(max = 400.dp)) {
                    items(filtered.take(50), key = { it.id }) { o ->
                        Text("${o.code} · ${orderMoney(o)} · ${o.statusEnum.label}",
                            Modifier.fillMaxWidth().clickable { onLink(o) }.padding(vertical = 10.dp))
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}

// ================================================================== Tài khoản nhận tiền

@Composable
fun PosAccountsScreen(vm: PosViewModel) {
    Messages(vm)
    val accounts by vm.accounts.collectAsState()
    var editing by remember { mutableStateOf<PosBankAccountEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Thêm tài khoản nhận tiền") }
            Text("Chỉ các ngân hàng loa đã đọc được thông báo mới đối soát tự động được.", style = MaterialTheme.typography.bodySmall)
        }
        items(accounts, key = { it.id }) { a ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${a.bankShortName} · ${groupDigits(a.accountNumber)}", fontWeight = FontWeight.SemiBold)
                        a.accountName?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        if (!a.active) Text("Đã ngừng dùng", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { editing = a }) { Text("Sửa") }
                    TextButton(onClick = { vm.run { vm.repo.setAccountActive(a.id, !a.active) } }) { Text(if (a.active) "Ngừng" else "Dùng lại") }
                }
            }
        }
    }
    if (adding || editing != null) AccountDialog(vm, editing, onDismiss = { adding = false; editing = null })
}

@Composable
private fun AccountDialog(vm: PosViewModel, existing: PosBankAccountEntity?, onDismiss: () -> Unit) {
    val banks = vm.supportedBanks
    var bank by remember { mutableStateOf(banks.firstOrNull { it.bin == existing?.bankBin } ?: banks.firstOrNull()) }
    var number by remember { mutableStateOf(existing?.accountNumber.orEmpty()) }
    var name by remember { mutableStateOf(existing?.accountName.orEmpty()) }
    var menu by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Thêm tài khoản nhận tiền" else "Sửa tài khoản") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(bank?.let { "${it.shortName} (${it.code})" } ?: "Chọn ngân hàng") }
                    DropdownMenu(menu, { menu = false }) {
                        banks.forEach { b -> DropdownMenuItem(text = { Text("${b.shortName} (${b.code})") }, onClick = { bank = b; menu = false }) }
                    }
                }
                OutlinedTextField(number, { number = it }, label = { Text("Số tài khoản") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(name, { name = it }, label = { Text("Tên chủ tài khoản (tuỳ chọn)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = bank != null && number.isNotBlank(), onClick = {
                val b = bank!!
                vm.run("Đã lưu tài khoản", onOk = { onDismiss() }) { vm.repo.saveAccount(existing?.id, b.bin, b.code, b.shortName, number, name) }
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}

// ================================================================== Nhân viên

@Composable
fun PosUsersScreen(vm: PosViewModel) {
    Messages(vm)
    val users by vm.users.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var resetFor by remember { mutableStateOf<PosUserEntity?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Thêm nhân viên") } }
        items(users, key = { it.id }) { u ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(u.name, fontWeight = FontWeight.SemiBold)
                        Text(u.roleEnum.label + if (!u.active) " · đã khoá" else "", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { resetFor = u }) { Text("Đặt PIN") }
                    TextButton(onClick = { vm.run { vm.repo.setUserActive(u.id, !u.active) } }) { Text(if (u.active) "Khoá" else "Mở khoá") }
                }
            }
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var pin by remember { mutableStateOf("") }
        var owner by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Thêm người dùng") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it.take(40) }, label = { Text("Tên") }, singleLine = true)
                    PinField(pin, { pin = it }, "PIN (4–8 số)")
                    SwitchRow("Là chủ cửa hàng (OWNER)", owner, onChange = { owner = it })
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && PinHasher.isValidPin(pin), onClick = {
                    vm.run("Đã thêm", onOk = { adding = false }) { vm.repo.addStaff(name, pin, if (owner) Role.OWNER else Role.STAFF) }
                }) { Text("Thêm") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Huỷ") } }
        )
    }
    resetFor?.let { u ->
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { resetFor = null },
            title = { Text("Đặt PIN mới cho ${u.name}") },
            text = { PinField(pin, { pin = it }, "PIN mới (4–8 số)") },
            confirmButton = { TextButton(enabled = PinHasher.isValidPin(pin), onClick = { resetFor = null; vm.run("Đã đặt PIN") { vm.repo.resetPin(u.id, pin) } }) { Text("Lưu") } },
            dismissButton = { TextButton(onClick = { resetFor = null }) { Text("Huỷ") } }
        )
    }
}

// ================================================================== Nhật ký

@Composable
fun PosAuditScreen(vm: PosViewModel) {
    val logs by vm.audit.collectAsState()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (logs.isEmpty()) item { Text("Chưa có nhật ký") }
        items(logs, key = { it.id }) { l ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("${Format.dateTime(l.at)} · ${l.actorName} (${l.actorRole})", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(PosAuditLabels.label(l.action), fontWeight = FontWeight.SemiBold)
                l.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            HorizontalDivider()
        }
    }
}

object PosAuditLabels {
    private val MAP = mapOf(
        "SETUP_OWNER" to "Thiết lập chủ cửa hàng", "LOGIN" to "Đăng nhập", "LOGIN_FAILED" to "Đăng nhập sai PIN",
        "LOGOUT" to "Đăng xuất", "ADD_USER" to "Thêm người dùng", "ENABLE_USER" to "Mở khoá người dùng",
        "DISABLE_USER" to "Khoá người dùng", "CHANGE_PIN" to "Đổi PIN", "ADD_BANK_ACCOUNT" to "Thêm tài khoản nhận tiền",
        "EDIT_BANK_ACCOUNT" to "Sửa tài khoản nhận tiền", "ENABLE_BANK_ACCOUNT" to "Dùng lại tài khoản",
        "DISABLE_BANK_ACCOUNT" to "Ngừng dùng tài khoản", "OPEN_SESSION" to "Mở phiên", "CLOSE_SESSION" to "Đóng phiên",
        "CREATE_ORDER" to "Tạo đơn", "GENERATE_QR" to "Sinh QR", "AUTO_RECONCILE" to "Đối soát tự động",
        "CONFIRM_PAID" to "Xác nhận đã thanh toán", "REJECT" to "Từ chối xác nhận", "LINK_TRANSACTION" to "Liên kết giao dịch",
        "CF_CLASSIFY" to "Phân loại thu chi", "CF_QUICK_CLASSIFY" to "Phân loại nhanh", "CF_UNDO_CLASSIFY" to "Hoàn tác phân loại", "CF_AUTO_ALLOCATE" to "Tự trừ công nợ theo mã đơn", "CF_DELETE_RULE" to "Xoá quy tắc phân loại", "CF_APPLY_RULES" to "Áp dụng quy tắc tự động",
        "CF_ADD_SUPPLIER" to "Thêm nhà cung cấp", "CF_EDIT_SUPPLIER" to "Sửa nhà cung cấp", "CF_ENABLE_SUPPLIER" to "Dùng lại nhà cung cấp",
        "CF_DISABLE_SUPPLIER" to "Ngưng nhà cung cấp", "CF_CREATE_PURCHASE" to "Tạo đơn nhập hàng", "CF_CANCEL_PURCHASE" to "Huỷ đơn nhập hàng",
        "CF_ADD_PAYMENT" to "Thanh toán đơn nhập", "CF_DELETE_PAYMENT" to "Xoá thanh toán đơn nhập"
    )
    fun label(action: String) = MAP[action] ?: action
}
