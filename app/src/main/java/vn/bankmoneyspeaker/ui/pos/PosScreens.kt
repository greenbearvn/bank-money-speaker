package vn.bankmoneyspeaker.ui.pos

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import vn.bankmoneyspeaker.ui.settings.cardBox
import vn.bankmoneyspeaker.ui.settings.RoundIconButton
import vn.bankmoneyspeaker.ui.settings.SType
import vn.bankmoneyspeaker.ui.settings.SColors
import vn.bankmoneyspeaker.R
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
    val reports: () -> Unit = {},
    /** "Thu chi chưa phân loại" (design "Bán hàng"). */
    val unclassified: () -> Unit = {},
    /** "Cài đặt QR". */
    val qrSettings: () -> Unit = {},
    /** "Tài khoản của tôi". */
    val myAccount: () -> Unit = {},
    /** "Phiên bán hàng" (session list), "Kho lưu trữ", "Quản lý lưu trữ". */
    val sessions: () -> Unit = {},
    val archive: () -> Unit = {},
    val archiveSettings: () -> Unit = {}
)

@Composable
private fun Messages(vm: PosViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
}

/** "Khách tự nhập" cho đơn không định số tiền chưa thanh toán. */
internal fun orderMoney(o: PosOrderEntity) = if (o.amount == 0L) "Khách tự nhập tiền" else Format.money(o.amount)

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

internal val PosTransactionEntity.reasonEnum get() = enumOr(TxReason.entries.toTypedArray(), reason, TxReason.NO_REFERENCE)

// ================================================================== Cổng vào: thiết lập / đăng nhập / trang chính

@Composable
fun PosRootScreen(vm: PosViewModel, nav: PosNav) {
    Messages(vm)
    // No PIN screens any more: the logged-in app account is signed in as the shop owner (PosViewModel).
    val user by vm.currentUser.collectAsState()
    val u = user
    if (u == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Đang mở bán hàng…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else PosHomeScreen(vm, u, nav)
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
        // Archive (Kho lưu trữ): owner only; a closed session with nothing left to handle can be archived from here too.
        if (!open && role == Role.OWNER) item {
            val settings by vm.settings.collectAsState()
            val stats by vm.sessionStats.collectAsState()
            val isArchived = s.id in settings?.posArchivedSessions.orEmpty()
            val canArchive = PosSessions.archivable(s, stats[s.id])
            if (isArchived || canArchive) Row(Modifier.fillMaxWidth().cardBox(RoundedCornerShape(20.dp)).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(if (isArchived) R.drawable.ic_inventory else R.drawable.ic_archive), null, tint = SColors.blue)
                Spacer(Modifier.width(10.dp))
                Text(if (isArchived) "Phiên đang ở Kho lưu trữ" else "Phiên đã xong, có thể lưu trữ", Modifier.weight(1f), style = SType.BodyMd, color = SColors.text)
                TextButton(onClick = { if (isArchived) vm.restore(s.id, s.code) else vm.archive(listOf(s.id)) }) {
                    Text(if (isArchived) "Khôi phục" else "Lưu trữ phiên", color = SColors.blue)
                }
            }
        }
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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
    val latest = qrs.firstOrNull()
    // Ticks only until the QR expires and only while the screen is visible.
    val now by vn.bankmoneyspeaker.ui.common.rememberClockUntil(latest?.expiresAt)
    var includeAmount by remember(settings?.posQrIncludeAmount) { mutableStateOf(settings?.posQrIncludeAmount ?: true) }
    var showTxs by remember { mutableStateOf(false) }
    val a = acc
    val canTx = Rbac.can(role, Permission.VIEW_TRANSACTIONS)

    if (o.statusEnum == OrderStatus.PAID) {
        PaidOrderView(vm, o, a, latest, txs, canTx, sessionOpen = session?.statusEnum == SessionStatus.OPEN, nav = nav)
        return
    }
    val needsCheck = o.statusEnum == OrderStatus.MANUAL_REVIEW || txs.any { it.statusEnum.isException }
    val expired = latest != null && OrderQr.isExpired(latest.expiresAt, now)
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            vn.bankmoneyspeaker.ui.qr.TopHeader("Theo dõi thanh toán", nav.back)
            when {
                o.statusEnum == OrderStatus.CANCELLED -> StatusBanner(R.drawable.ic_close, "Đơn đã hủy, QR không còn dùng được", SColors.muted, SColors.elevated)
                needsCheck -> StatusBanner(R.drawable.ic_warning, "Cần kiểm tra giao dịch", SColors.coral, SColors.coralContainer)
                expired -> StatusBanner(R.drawable.ic_schedule, "QR đã hết hạn, hãy sinh QR mới", SColors.coral, SColors.coralContainer)
                else -> StatusBanner(R.drawable.ic_hourglass, "Đang chờ thanh toán", MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.tertiaryContainer)
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Đơn hàng #${o.code}", style = SType.BodySm, color = SColors.muted)
                if (o.amount > 0) Text(Format.money(o.amount), style = androidx.compose.ui.text.TextStyle(fontSize = 36.sp, lineHeight = 42.sp,
                    fontWeight = FontWeight.Bold), color = SColors.text)
                else Text("Khách tự nhập số tiền", style = SType.TitleLg, color = SColors.text)
            }
            if (o.statusEnum != OrderStatus.CANCELLED && latest != null && a != null) {
                // Rebuilt only when the QR row or the receiving account changes.
                val payload = remember(latest, a) { vm.repo.payload(latest, a) }
                vn.bankmoneyspeaker.ui.qr.QrPaper(payload, Modifier.fillMaxWidth(0.75f).widthIn(max = 420.dp).aspectRatio(1f).align(Alignment.CenterHorizontally),
                    pad = 16.dp, description = "Mã QR đơn ${o.code}")
            }
            if (a != null) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    vn.bankmoneyspeaker.ui.common.BankLogo(a.bankCode, width = 40.dp, height = 26.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("${a.bankShortName} · ${vn.bankmoneyspeaker.qr.QrAccounts.groupNumber(a.accountNumber)}", style = SType.TitleMd, color = SColors.text)
                }
                Text(listOfNotNull(a.accountName?.uppercase(), latest?.reference?.let { "Nội dung: $it" }).joinToString(" · "),
                    style = SType.BodySm, color = SColors.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                latest?.let { q ->
                    Text(q.expiresAt?.let { (if (expired) "QR đã hết hạn lúc " else "QR hết hạn lúc ") + Format.dateTime(it) } ?: "QR không hết hạn",
                        style = SType.LabelMd, color = if (expired) SColors.coral else SColors.muted)
                }
                session?.let { Text("Phiên ${it.code} · đơn thứ ${o.seq}", style = SType.LabelMd, color = SColors.muted) }
                o.note?.let { Text("Ghi chú: $it", style = SType.LabelMd, color = SColors.muted) }
            }
            if (session?.statusEnum == SessionStatus.CLOSED && o.statusEnum == OrderStatus.PENDING && Rbac.can(role, Permission.HANDLE_EXCEPTIONS)) {
                SectionCard("Phiên đã đóng, đơn vẫn chờ thanh toán") { LeftoverActions(vm, o) }
            }
            if (o.statusEnum != OrderStatus.CANCELLED && Rbac.can(role, Permission.GENERATE_QR)) {
                Column(Modifier.fillMaxWidth().cardBox(RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sinh QR mới", style = SType.TitleMd, color = SColors.text)
                    if (o.amount > 0) SwitchRow("Kèm số tiền ${Format.money(o.amount)}", includeAmount, onChange = { includeAmount = it })
                    vn.bankmoneyspeaker.ui.qr.OutlineAction("Sinh QR mới", R.drawable.ic_refresh, Modifier.fillMaxWidth()) {
                        vm.run("Đã sinh QR mới") { vm.repo.generateQr(o.id, includeAmount, settings?.posQrExpiryMinutes ?: 0) }
                    }
                    Text("QR cũ vẫn dùng được đến khi hết hạn. Màn hình luôn hiện QR mới nhất" +
                        (if (qrs.size > 1) " (đã sinh ${qrs.size} QR cho đơn này)." else "."), style = SType.BodySm, color = SColors.muted)
                }
            }
            Spacer(Modifier.size(4.dp))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val canQr = o.statusEnum != OrderStatus.CANCELLED && Rbac.can(role, Permission.GENERATE_QR)
            val newQr = { vm.run("Đã sinh QR mới") { vm.repo.generateQr(o.id, includeAmount, settings?.posQrExpiryMinutes ?: 0) } }
            val checkLabel = "Kiểm tra giao dịch" + if (txs.isNotEmpty()) " (${txs.size})" else ""
            if (expired && canQr) {
                // Expired: making a new QR is the next step; showing the old one stays possible.
                vn.bankmoneyspeaker.ui.qr.GradientButton("Sinh QR mới", newQr, icon = R.drawable.ic_refresh)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vn.bankmoneyspeaker.ui.qr.OutlineAction("Hiển thị", R.drawable.ic_fullscreen, Modifier.weight(1f)) { nav.display(o.id) }
                    if (canTx) vn.bankmoneyspeaker.ui.qr.OutlineAction(checkLabel, null, Modifier.weight(1f)) { showTxs = true }
                }
            } else {
                if (o.statusEnum != OrderStatus.CANCELLED && latest != null)
                    vn.bankmoneyspeaker.ui.qr.GradientButton("Hiển thị cho khách", { nav.display(o.id) }, icon = R.drawable.ic_fullscreen)
                if (canTx) vn.bankmoneyspeaker.ui.qr.OutlineAction(checkLabel, null, Modifier.fillMaxWidth()) { showTxs = true }
            }
        }
    }
    if (showTxs) androidx.compose.material3.ModalBottomSheet(onDismissRequest = { showTxs = false },
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Giao dịch của đơn ${o.code}", Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                RoundIconButton(R.drawable.ic_close, "Đóng", { showTxs = false })
            }
            if (txs.isEmpty()) Text("Chưa có tiền chuyển vào cho đơn này. Khi khách chuyển khoản, giao dịch sẽ hiện ở đây.",
                style = SType.BodyMd, color = SColors.muted)
            txs.forEach { t -> TxRow(t) { showTxs = false; nav.tx(t.id) } }
        }
    }
}

@Composable
private fun StatusBanner(icon: Int, text: String, fg: Color, bg: Color) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(bg).border(1.dp, fg.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
        .padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, tint = fg)
        Spacer(Modifier.width(8.dp))
        Text(text, style = SType.TitleMd, color = fg)
    }
}

/** "Đã nhận tiền" (design): verified amount, receiving account, content, matched time; next order / view transaction. */
@Composable
private fun PaidOrderView(
    vm: PosViewModel, o: PosOrderEntity, a: PosBankAccountEntity?, latest: vn.bankmoneyspeaker.data.db.PosOrderQrEntity?,
    txs: List<PosTransactionEntity>, canTx: Boolean, sessionOpen: Boolean, nav: PosNav
) {
    val paidTx = txs.firstOrNull { it.id == o.paidTransactionId } ?: txs.firstOrNull { !it.statusEnum.isException && it.statusEnum != TxStatus.REJECTED }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(R.drawable.ic_close, "Đóng", nav.back)
            Text("Đơn hàng #${o.code}", Modifier.weight(1f), style = SType.TitleMd, color = SColors.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.size(48.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
            Box(Modifier.size(80.dp).clip(CircleShape).background(SColors.greenContainer).border(2.dp, SColors.green, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_check_circle), null, tint = SColors.green, modifier = Modifier.size(44.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Đã nhận tiền", style = SType.HeadlineMd, color = SColors.green)
                Text(Format.money(paidTx?.amount ?: o.amount), style = androidx.compose.ui.text.TextStyle(fontSize = 36.sp, lineHeight = 42.sp,
                    fontWeight = FontWeight.Bold), color = SColors.text)
                Text("Thanh toán đã được xác nhận", style = SType.BodyMd, color = SColors.muted)
            }
            Column(Modifier.fillMaxWidth().cardBox(RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                a?.let { PaidLine("Tài khoản nhận", "${it.bankShortName} · ${vn.bankmoneyspeaker.qr.QrAccounts.groupNumber(it.accountNumber)}") }
                PaidLine("Nội dung", paidTx?.reference ?: latest?.reference ?: "—")
                PaidLine("Thời gian khớp", vn.bankmoneyspeaker.ui.pos.PosUi.timeDate(paidTx?.receivedAt ?: o.updatedAt))
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Back to the session, where the next order is made ("Tạo đơn"); a closed session takes no new orders.
            if (sessionOpen) vn.bankmoneyspeaker.ui.qr.GradientButton("Đơn tiếp theo", nav.back, icon = R.drawable.ic_add_circle)
            else vn.bankmoneyspeaker.ui.qr.GradientButton("Quay lại phiên", nav.back)
            if (canTx && paidTx != null) vn.bankmoneyspeaker.ui.qr.OutlineAction("Xem giao dịch", null, Modifier.fillMaxWidth()) { nav.tx(paidTx.id) }
        }
    }
}

@Composable
private fun PaidLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = SType.BodySm, color = SColors.muted)
        Spacer(Modifier.width(12.dp))
        Text(value, Modifier.weight(1f), style = SType.LabelLg, color = SColors.text, textAlign = androidx.compose.ui.text.style.TextAlign.End)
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
        info = if (o != null && a != null) vn.bankmoneyspeaker.ui.qr.CustomerDisplayInfo(
            amount = o.amount.takeIf { it > 0 && latest?.includeAmount != false }, bankName = a.bankShortName, accountNumber = a.accountNumber,
            holder = a.accountName, note = latest?.reference, orderCode = o.code) else null,
        onClose = onClose,
        paidBanner = if (o?.statusEnum == OrderStatus.PAID) "Đã nhận tiền\n${Format.money(o.amount)}" else null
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
internal fun LinkDialog(vm: PosViewModel, onDismiss: () -> Unit, onLink: (PosOrderEntity) -> Unit) {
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
                if (filtered.isEmpty()) Text(if (unpaid.isEmpty()) "Không có đơn nào đang chờ thanh toán." else "Không có đơn khớp \"$q\".",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Tạm thời chưa có đăng nhập riêng cho nhân viên: tài khoản đang đăng nhập app là chủ cửa hàng. " +
                "Phân quyền theo tài khoản đăng nhập sẽ có ở bản sau.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Thêm nhân viên") } }
        items(users, key = { it.id }) { u ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(u.name, fontWeight = FontWeight.SemiBold)
                        Text(u.roleEnum.label + if (!u.active) " · đã khoá" else "", style = MaterialTheme.typography.bodySmall)
                    }
                    val me = vm.currentUser.collectAsState().value?.id == u.id
                    if (!me) TextButton(onClick = { vm.run { vm.repo.setUserActive(u.id, !u.active) } }) { Text(if (u.active) "Khoá" else "Mở khoá") }
                }
            }
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var owner by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Thêm người dùng") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it.take(40) }, label = { Text("Tên") }, singleLine = true)
                    SwitchRow("Là chủ cửa hàng (OWNER)", owner, onChange = { owner = it })
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    vm.run("Đã thêm", onOk = { adding = false }) { vm.repo.addMember(name, if (owner) Role.OWNER else Role.STAFF) }
                }) { Text("Thêm") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Huỷ") } }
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
        "CF_ADD_PAYMENT" to "Thanh toán đơn nhập", "CF_DELETE_PAYMENT" to "Xoá thanh toán đơn nhập",
        "ARCHIVE_SESSION" to "Lưu trữ phiên", "AUTO_ARCHIVE_SESSION" to "Tự động lưu trữ phiên", "RESTORE_SESSION" to "Khôi phục phiên",
        "ARCHIVE_SETTINGS" to "Cài đặt lưu trữ phiên"
    )
    fun label(action: String) = MAP[action] ?: action
}
