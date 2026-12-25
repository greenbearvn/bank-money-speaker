package vn.bankmoneyspeaker.ui.test

import vn.bankmoneyspeaker.core.TransactionType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.common.SectionCard
import vn.bankmoneyspeaker.ui.common.StatusRow

@Composable
fun TestScreen(vm: TestViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var bankMenu by remember { mutableStateOf(false) }
    var sampleMenu by remember { mutableStateOf(false) }
    val banks = settings?.banks.orEmpty()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.test_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.test_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                OutlinedButton(onClick = { bankMenu = true }) {
                    Text(banks.firstOrNull { it.id == state.bankId }?.displayName ?: stringResource(R.string.test_bank))
                }
                DropdownMenu(expanded = bankMenu, onDismissRequest = { bankMenu = false }) {
                    banks.forEach { b ->
                        DropdownMenuItem(text = { Text(b.displayName) }, onClick = { vm.setBank(b.id); bankMenu = false })
                    }
                }
            }
            Box {
                OutlinedButton(onClick = { sampleMenu = true }) { Text(stringResource(R.string.test_samples)) }
                DropdownMenu(expanded = sampleMenu, onDismissRequest = { sampleMenu = false }) {
                    TestViewModel.SAMPLES.forEach { sample ->
                        DropdownMenuItem(
                            text = { Text(sample.lineSequence().first().take(40), maxLines = 1) },
                            onClick = { vm.setText(sample); sampleMenu = false }
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TransactionSource.entries.forEach { src ->
                FilterChip(
                    selected = state.source == src,
                    onClick = { vm.setSource(src) },
                    label = { Text(Format.source(src)) }
                )
            }
        }

        OutlinedTextField(
            value = state.title, onValueChange = vm::setTitle,
            label = { Text(stringResource(R.string.test_input_title)) },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = state.text, onValueChange = vm::setText,
            label = { Text(stringResource(R.string.test_input_text)) },
            minLines = 4, modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = vm::runTest, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.test_run)) }

        if (vn.bankmoneyspeaker.BuildConfig.DEBUG) SimulateCard(vm, state.simMessage,
            banks.firstOrNull { it.id == state.bankId }?.displayName ?: settings?.selectedBanks?.firstOrNull()?.displayName)

        state.result?.let { r ->
            SectionCard(stringResource(R.string.test_result)) {
                StatusRow("Trạng thái phân tích", r.status.name, r.status.name == "OK")
                StatusRow("Loại giao dịch", Format.type(r.type), null)
                StatusRow("Số tiền", r.amount?.let(Format::money) ?: "—", r.amount != null)
                state.amountWords?.let { StatusRow("Bằng chữ", it, null) }
                StatusRow("Số dư", r.balance?.let(Format::money) ?: "—", null)
                StatusRow("Tài khoản", r.accountMasked ?: "—", null)
                StatusRow("Mã giao dịch", r.transactionId ?: "—", null)
                StatusRow("Thời gian GD", r.transactionTime?.let(Format::dateTime) ?: "—", null)
                StatusRow("Nội dung", r.description ?: "—", null)
                r.reason?.let { StatusRow("Lý do", it, false) }
                state.dedup?.let { d ->
                    StatusRow("Chống trùng", Format.duplicate(d.status), d.status.name == "UNIQUE")
                    Text(d.reason, style = MaterialTheme.typography.bodySmall)
                }
                state.speechText?.let { Text("Câu đọc: \"$it\"", style = MaterialTheme.typography.bodyMedium) }
                    ?: Text("Không phát âm thanh cho nội dung này.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Debug only: fake a transfer so it shows up in History (and goes through speech, POS, cash flow). */
@Composable
private fun SimulateCard(vm: TestViewModel, message: String?, bankName: String?) {
    var credit by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf("500000") }
    var nd by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    SectionCard("Giả lập giao dịch (ghi vào Lịch sử)") {
        Text("Chỉ có ở bản debug. Giao dịch đi qua đúng luồng thật: đọc loa, chống trùng, đối soát QR bán hàng, phân loại thu chi. " +
            "Lịch sử gắn nhãn [Giả lập].", style = MaterialTheme.typography.bodySmall)
        Text("Ngân hàng: ${bankName ?: "—"} (đổi ở nút chọn ngân hàng phía trên)", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.FilterChip(selected = credit, onClick = { credit = true }, label = { Text("Tiền vào (+)") })
            androidx.compose.material3.FilterChip(selected = !credit, onClick = { credit = false }, label = { Text("Tiền ra (−)") })
        }
        OutlinedTextField(
            amount, { v -> amount = v.filter(Char::isDigit).take(12) }, label = { Text("Số tiền (VND)") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            supportingText = { amount.toLongOrNull()?.let { Text(Format.money(it)) } }
        )
        OutlinedTextField(nd, { nd = it }, label = { Text("Nội dung chuyển khoản (VD mã đơn BMS201226S1D3)") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(50_000L, 200_000L, 1_500_000L).forEach { v ->
                OutlinedButton(onClick = { amount = v.toString() }) { Text(Format.money(v)) }
            }
        }
        Button(
            enabled = (amount.toLongOrNull() ?: 0) > 0,
            onClick = { vm.simulate(if (credit) TransactionType.CREDIT else TransactionType.DEBIT, amount.toLong(), nd) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Tạo giao dịch giả lập") }
        OutlinedButton(onClick = vm::seedSuggestionDemo, modifier = Modifier.fillMaxWidth()) { Text("Tạo dữ liệu mẫu: gợi ý thu chi") }
        OutlinedButton(onClick = vm::seedSupplierDemo, modifier = Modifier.fillMaxWidth()) { Text("Tạo dữ liệu mẫu: nhập hàng theo nhà cung cấp") }
        OutlinedButton(onClick = vm::seedExpenseDemo, modifier = Modifier.fillMaxWidth()) { Text("Tạo dữ liệu mẫu: chi phí kinh doanh") }
        OutlinedButton(onClick = vm::seedPersonalDemo, modifier = Modifier.fillMaxWidth()) { Text("Tạo dữ liệu mẫu: chi tiêu cá nhân") }
        Text("Tạo lịch sử chuyển tiền cho Nguyen Van A (nhập hàng), Tran Van B (vận chuyển), Pham Thi D (lẫn lộn), Le Thi C (chưa có) " +
            "và 5 giao dịch đang chờ phân loại. Không đọc loa.", style = MaterialTheme.typography.bodySmall)
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        androidx.compose.material3.TextButton(onClick = { confirmDelete = true }) { Text("Xoá tất cả giao dịch giả lập") }
    }
    if (confirmDelete) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Xoá giao dịch giả lập?") },
        text = { Text("Chỉ xoá các giao dịch có nhãn [Giả lập] trong Lịch sử. Giao dịch thật giữ nguyên.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { confirmDelete = false; vm.deleteSimulated() }) { Text("Xoá") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmDelete = false }) { Text("Huỷ") } }
    )
}

