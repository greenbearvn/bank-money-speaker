package vn.bankmoneyspeaker.ui.qr

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import vn.bankmoneyspeaker.qr.AccountEntry
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.bankmoneyspeaker.data.db.QrHistoryEntity
import vn.bankmoneyspeaker.qr.QrFiles
import vn.bankmoneyspeaker.qr.QrImage
import vn.bankmoneyspeaker.qr.QrValidation.Field
import vn.bankmoneyspeaker.qr.VietQr
import vn.bankmoneyspeaker.qr.VietQrBank
import vn.bankmoneyspeaker.speech.MoneyToVietnameseWords
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.common.SwitchRow

// ============================================================ Home: nhập thông tin

@Composable
fun QrHomeScreen(
    vm: QrViewModel,
    onPickBank: () -> Unit,
    onCreated: (Long) -> Unit,
    onHistory: () -> Unit,
    onFavorites: () -> Unit
) {
    val f by vm.form.collectAsState()
    LaunchedEffect(Unit) { vm.created.collect { onCreated(it) } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onHistory) { Text("Lịch sử QR") }
            OutlinedButton(onClick = onFavorites) {
                Icon(Icons.Filled.Star, null, Modifier.size(18.dp)); Text(" Sổ tài khoản")
            }
        }

        if (f.editingId != null) {
            Text("Đang sửa mã QR đã tạo. Bấm \"Lưu thay đổi\" để cập nhật.",
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        }
        // Ngân hàng (bắt buộc)
        OutlinedCardButton(
            label = "Ngân hàng *",
            value = f.bank?.let { "${it.shortName} (${it.code})" } ?: "Chọn ngân hàng",
            error = f.errors[Field.BANK],
            onClick = onPickBank
        )
        OutlinedTextField(
            value = f.account, onValueChange = vm::setAccount, label = { Text("Số tài khoản *") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = f.errors[Field.ACCOUNT] != null,
            supportingText = { Text(f.errors[Field.ACCOUNT] ?: "Giữ nguyên số 0 ở đầu") }
        )
        OutlinedTextField(
            value = f.name, onValueChange = vm::setName, label = { Text("Tên chủ tài khoản (tuỳ chọn)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            isError = f.errors[Field.NAME] != null,
            supportingText = { Text(f.errors[Field.NAME] ?: "Chỉ để hiển thị, app KHÔNG xác minh tên với ngân hàng") }
        )
        SwitchRow(
            label = "Nhập số tiền",
            checked = f.withAmount,
            supporting = if (f.withAmount) null else "Đang tắt: khách tự nhập số tiền khi quét"
        ) { vm.setWithAmount(it) }
        if (f.withAmount) OutlinedTextField(
            value = f.amount, onValueChange = vm::setAmount, label = { Text("Số tiền VND") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = f.errors[Field.AMOUNT] != null,
            supportingText = {
                Text(
                    f.errors[Field.AMOUNT]
                        ?: f.parsedAmount?.let { "${Format.money(it)} – ${MoneyToVietnameseWords.convert(it)} đồng" }
                        ?: "Để trống: khách tự nhập số tiền"
                )
            }
        )
        val desc = f.normalizedDescription
        OutlinedTextField(
            value = f.description, onValueChange = vm::setDescription, label = { Text("Nội dung chuyển khoản (tuỳ chọn)") },
            modifier = Modifier.fillMaxWidth(),
            isError = f.errors[Field.DESCRIPTION] != null || desc.length > VietQr.MAX_DESCRIPTION_LENGTH,
            supportingText = {
                Text(
                    f.errors[Field.DESCRIPTION]
                        ?: (if (desc.isNotEmpty() && desc != f.description.trim()) "Sẽ gửi: \"$desc\" · " else "") +
                        "${desc.length}/${VietQr.MAX_DESCRIPTION_LENGTH}"
                )
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::create, modifier = Modifier.weight(1f)) { Text(if (f.editingId != null) "Lưu thay đổi" else "Tạo QR") }
            OutlinedButton(onClick = vm::clearForm) { Text(if (f.editingId != null) "Huỷ sửa" else "Xoá form") }
        }
        Text(
            "Mã QR được tạo hoàn toàn trên máy, không cần Internet.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OutlinedCardButton(label: String, value: String, error: String?, onClick: () -> Unit) {
    Column {
        Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
            Column(Modifier.padding(12.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium,
                    color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

// ============================================================ Chọn ngân hàng

@Composable
fun BankPickerScreen(vm: QrViewModel, onPicked: () -> Unit) {
    val q by vm.query.collectAsState()
    val banks by vm.filteredBanks.collectAsState()
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = q, onValueChange = vm::setQuery, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text("Tìm theo tên, mã hoặc BIN") },
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
        if (banks.isEmpty()) {
            Text("Không tìm thấy ngân hàng", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn {
            items(banks, key = { it.bin + it.code }) { b ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.selectBank(b); vm.setQuery(""); onPicked() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BankBadge(b)
                    Column(Modifier.weight(1f)) {
                        Text("${b.shortName} · ${b.code}", fontWeight = FontWeight.SemiBold)
                        Text(b.name, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                    Text(b.bin, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
    }
}

/** Không có logo local -> vòng tròn chữ viết tắt (không dùng logo thương hiệu). */
@Composable
private fun BankBadge(b: VietQrBank) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(b.code.take(3).uppercase(), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
    }
}

// ============================================================ Chi tiết QR

@Composable
fun QrDetailScreen(vm: QrViewModel, id: Long, onNewQr: () -> Unit, onDisplay: () -> Unit, onEdit: () -> Unit) {
    val context = LocalContext.current
    val item by remember(id) { vm.observe(id) }.collectAsState(initial = null)
    val it = item ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Không tìm thấy mã QR") }
        return
    }
    // Keyed on the whole row: editing amount / content / account rebuilds the QR, recomposition does not.
    val payload = remember(it) { VietQr.buildPayload(it.toTransferInfo()) }
    val lines = remember(it) { infoLines(it) }
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var pendingSave by remember { mutableStateOf(false) }
    val fileName = "VietQR_${it.bankCode}_${it.accountNumber}_${it.id}"
    // Image file built and written off the main thread; the bitmap is freed right after.
    val doSave = {
        if (!working) {
            working = true
            scope.launch {
                val uri = withContext(Dispatchers.Default) {
                    val bmp = QrImage.shareImage(payload, lines)
                    try { QrFiles.saveToGallery(context, bmp, fileName) } finally { bmp.recycle() }
                }
                working = false
                Toast.makeText(context, if (uri != null) "Đã lưu vào thư viện ảnh (Pictures/BankMoneySpeaker)" else "Lưu ảnh thất bại", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val doShare = {
        if (!working) {
            working = true
            scope.launch {
                val intent = withContext(Dispatchers.Default) {
                    val bmp = QrImage.shareImage(payload, lines)
                    try { runCatching { QrFiles.shareIntent(context, bmp, lines.joinToString("\n")) }.getOrNull() } finally { bmp.recycle() }
                }
                working = false
                if (intent != null) context.startActivity(intent)
                else Toast.makeText(context, "Chia sẻ thất bại", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok && pendingSave) doSave() else if (!ok) Toast.makeText(context, "Cần quyền lưu ảnh", Toast.LENGTH_SHORT).show()
        pendingSave = false
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        vn.bankmoneyspeaker.ui.common.QrCodeView(payload, "Mã QR chuyển khoản", Modifier.fillMaxWidth().aspectRatio(1f))
        Button(onClick = onDisplay, modifier = Modifier.fillMaxWidth()) { Text("Hiển thị cho khách (toàn màn hình)") }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                InfoRow("Ngân hàng", it.bankShortName)
                InfoRow("Số tài khoản", it.accountNumber)
                it.accountName?.let { n -> InfoRow("Chủ tài khoản", "$n (do bạn nhập)") }
                InfoRow("Số tiền", it.amount?.let { a -> Format.money(a) } ?: "Người chuyển tự nhập")
                it.description?.let { d -> InfoRow("Nội dung", d) }
                InfoRow("Tạo lúc", Format.dateTime(it.createdAt))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (QrFiles.needsLegacyWritePermission && ContextCompat.checkSelfPermission(
                        context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) { pendingSave = true; permLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
                else doSave()
            }, modifier = Modifier.weight(1f)) { Text("Lưu ảnh") }
            Button(onClick = doShare, enabled = !working, modifier = Modifier.weight(1f)) { Text("Chia sẻ") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { copyAccount(context, it.accountNumber) }, modifier = Modifier.weight(1f)) { Text("Sao chép STK") }
            OutlinedButton(onClick = { vm.toggleFavorite(it) }, modifier = Modifier.weight(1f)) {
                Text(if (it.favorite) "Bỏ yêu thích" else "Yêu thích")
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.startEdit(it); onEdit() }, modifier = Modifier.weight(1f)) { Text("Sửa thông tin") }
            OutlinedButton(onClick = { vm.clearForm(); onNewQr() }, modifier = Modifier.weight(1f)) { Text("Tạo QR mới") }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp))
    }
}

private fun infoLines(it: QrHistoryEntity): List<String> = listOfNotNull(
    "${it.bankShortName} - ${it.accountNumber}",
    it.accountName,
    it.amount?.let { a -> Format.money(a) },
    it.description
)

private fun copyAccount(context: Context, account: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Số tài khoản", account))
    Toast.makeText(context, "Đã sao chép số tài khoản", Toast.LENGTH_SHORT).show()
}

// ============================================================ Lịch sử QR / Yêu thích

@Composable
fun QrHistoryScreen(vm: QrViewModel, onOpen: (Long) -> Unit, onReuse: () -> Unit) {
    val items by vm.history.collectAsState()
    var confirmAll by remember { mutableStateOf(false) }
    var confirmOne by remember { mutableStateOf<QrHistoryEntity?>(null) }
    Column(Modifier.fillMaxSize()) {
        if (items.isNotEmpty()) {
            TextButton(onClick = { confirmAll = true }, modifier = Modifier.align(Alignment.End).padding(end = 8.dp)) {
                Text("Xoá toàn bộ lịch sử", color = MaterialTheme.colorScheme.error)
            }
        }
        QrList(
            items, empty = "Chưa tạo mã QR nào",
            onOpen = { onOpen(it.id) },
            onReuse = { vm.fillFrom(it); onReuse() },
            trailing = { item ->
                IconButton(onClick = { confirmOne = item }) { Icon(Icons.Filled.Delete, "Xoá") }
            }
        )
    }
    if (confirmAll) ConfirmDialog("Xoá toàn bộ lịch sử QR?", "Không thể hoàn tác. Danh sách tài khoản yêu thích cũng bị xoá.",
        onConfirm = { vm.deleteAll(); confirmAll = false }, onDismiss = { confirmAll = false })
    confirmOne?.let { item ->
        ConfirmDialog("Xoá mã QR này?", "${item.bankShortName} - ${item.accountNumber}",
            onConfirm = { vm.delete(item.id); confirmOne = null }, onDismiss = { confirmOne = null })
    }
}

@Composable
fun QrAccountBookScreen(vm: QrViewModel, onUse: () -> Unit) {
    val context = LocalContext.current
    val entries by vm.accountBook.collectAsState()
    val q by vm.bookQuery.collectAsState()
    var confirmDelete by remember { mutableStateOf<AccountEntry?>(null) }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = q, onValueChange = vm::setBookQuery, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text("Tìm ngân hàng, số TK, tên") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (q.isBlank()) "Sổ trống. Tài khoản sẽ tự được ghi vào sổ khi bạn tạo QR." else "Không tìm thấy",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.bankBin + "|" + it.accountNumber }) { e ->
                Card(Modifier.fillMaxWidth().clickable { vm.fillFrom(e.latest, keepAmountAndDescription = false); onUse() }) {
                    Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(e.latest.bankShortName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(groupDigits(e.accountNumber), fontWeight = FontWeight.Bold)
                            e.latest.accountName?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            Text("Đã tạo ${e.uses} mã · gần nhất ${Format.dateTime(e.latest.createdAt)}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { vm.setFavorite(e.latest, !e.favorite) }) {
                            Icon(
                                if (e.favorite) Icons.Filled.Star else Icons.Outlined.Star,
                                if (e.favorite) "Bỏ yêu thích" else "Yêu thích",
                                tint = if (e.favorite) Color(0xFFF5B400) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { copyAccount(context, e.accountNumber) }) { Text("Chép") }
                        IconButton(onClick = { confirmDelete = e }) { Icon(Icons.Filled.Delete, "Xoá khỏi sổ") }
                    }
                }
            }
        }
    }
    confirmDelete?.let { e ->
        ConfirmDialog("Xoá tài khoản khỏi sổ?",
            "${e.latest.bankShortName} - ${e.accountNumber}\nToàn bộ ${e.uses} mã QR đã tạo cho tài khoản này cũng bị xoá khỏi lịch sử.",
            onConfirm = { vm.deleteAccount(e); confirmDelete = null }, onDismiss = { confirmDelete = null })
    }
}

@Composable
private fun QrList(
    items: List<QrHistoryEntity>,
    empty: String,
    onOpen: (QrHistoryEntity) -> Unit,
    onReuse: ((QrHistoryEntity) -> Unit)?,
    trailing: @Composable (QrHistoryEntity) -> Unit
) {
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(empty, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = { it.id }) { item ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(item) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${item.bankShortName} · ${item.accountNumber}", fontWeight = FontWeight.SemiBold)
                        item.accountName?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        Text(item.amount?.let { Format.money(it) } ?: "Không ghi số tiền", style = MaterialTheme.typography.bodyMedium)
                        Text(Format.dateTime(item.createdAt), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        onReuse?.let { reuse ->
                            TextButton(onClick = { reuse(item) }, contentPadding = PaddingValues(0.dp)) { Text("Tạo QR mới từ dữ liệu này") }
                        }
                    }
                    trailing(item)
                }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Xoá", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}
