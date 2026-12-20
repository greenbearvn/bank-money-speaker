package vn.bankmoneyspeaker.ui.test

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
