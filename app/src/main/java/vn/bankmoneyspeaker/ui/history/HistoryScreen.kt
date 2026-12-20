package vn.bankmoneyspeaker.ui.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.theme.CreditColor
import vn.bankmoneyspeaker.ui.theme.DebitColor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(vm: HistoryViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var bankMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = { showDatePicker = true }) {
                Text(state.dayStart?.let { Format.date(it) } ?: stringResource(R.string.history_all_dates))
            }
            Box {
                OutlinedButton(onClick = { bankMenu = true }) {
                    Text(state.banks.firstOrNull { it.id == state.bankId }?.displayName
                        ?: stringResource(R.string.history_all_banks))
                }
                DropdownMenu(expanded = bankMenu, onDismissRequest = { bankMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_all_banks)) },
                        onClick = { vm.setBank(null); bankMenu = false }
                    )
                    state.banks.forEach { b ->
                        DropdownMenuItem(text = { Text(b.displayName) }, onClick = { vm.setBank(b.id); bankMenu = false })
                    }
                }
            }
            if (state.dayStart != null || state.bankId != null) {
                TextButton(onClick = vm::clearFilters) { Text(stringResource(R.string.history_clear_filter)) }
            }
        }

        if (state.items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.days.forEach { day ->
                    stickyHeader(key = "day-${day.date}") { DayHeader(day) }
                    items(day.items, key = { it.id }) { tx ->
                        val bankName = state.banks.firstOrNull { it.id == tx.bankId }?.displayName ?: tx.bankId
                        TransactionItem(tx, bankName)
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    vm.setDayFromPicker(pickerState.selectedDateMillis)
                    showDatePicker = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/** Day title + money in / out of that day; stays pinned at the top while scrolling the day. */
@Composable
private fun DayHeader(day: DayGroup) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(day.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${day.items.size} giao dịch", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (day.creditTotal > 0) Text(Format.signedMoney(day.creditTotal, TransactionType.CREDIT), color = CreditColor, fontWeight = FontWeight.SemiBold)
            if (day.debitTotal > 0) Text(Format.signedMoney(day.debitTotal, TransactionType.DEBIT), color = DebitColor, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun TransactionItem(tx: TransactionEntity, bankName: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(bankName, fontWeight = FontWeight.SemiBold)
                Text(
                    Format.signedMoney(tx.amount, tx.type),
                    fontWeight = FontWeight.Bold,
                    color = when (tx.type) {
                        TransactionType.CREDIT -> CreditColor
                        TransactionType.DEBIT -> DebitColor
                        TransactionType.UNKNOWN -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }
            Text(Format.time(tx.receivedAt), style = MaterialTheme.typography.bodySmall)
            tx.description?.let { Text("ND: $it", style = MaterialTheme.typography.bodyMedium) }
            tx.accountMasked?.let { Text("TK: $it", style = MaterialTheme.typography.bodySmall) }
            tx.transactionId?.let { Text("Mã GD: $it", style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(onClick = {}, label = { Text(Format.source(tx.sourceEnum)) })
                AssistChip(onClick = {}, label = { Text(Format.speech(tx.speech)) })
                if (tx.duplicate != DuplicateStatus.UNIQUE) {
                    AssistChip(onClick = {}, label = { Text(Format.duplicate(tx.duplicate)) })
                }
            }
            if (tx.parse == ParseStatus.NEEDS_REVIEW) {
                Text(
                    "Cần kiểm tra: ${tx.note ?: "nội dung không rõ ràng"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (tx.note != null) {
                Text(tx.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
