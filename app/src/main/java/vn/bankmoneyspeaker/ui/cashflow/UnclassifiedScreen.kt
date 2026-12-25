package vn.bankmoneyspeaker.ui.cashflow

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.CashGroup
import vn.bankmoneyspeaker.cashflow.ClassifiedTx
import vn.bankmoneyspeaker.cashflow.Counterparty
import vn.bankmoneyspeaker.cashflow.CounterpartySuggestion
import vn.bankmoneyspeaker.cashflow.UnclassifiedFilter
import vn.bankmoneyspeaker.cashflow.UnclassifiedReport
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.TxWithClass
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.theme.CreditColor
import vn.bankmoneyspeaker.ui.theme.DebitColor

// Follow the app theme (design palette): error = alert, secondary = done.
private val AlertRed: Color @Composable get() = MaterialTheme.colorScheme.error
private val AlertBg: Color @Composable get() = MaterialTheme.colorScheme.errorContainer
private val AlertBorder: Color @Composable get() = MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
private val DoneGreen: Color @Composable get() = MaterialTheme.colorScheme.secondary
private val DoneBg: Color @Composable get() = MaterialTheme.colorScheme.secondaryContainer
private val Strong: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

/** Báo cáo › Giao dịch chưa phân loại (docs/REPORTS_DESIGN.md §8). */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun UnclassifiedScreen(vm: CashFlowViewModel) {
    Messages(vm)
    val all by vm.unclassifiedTxs.collectAsState()
    val suggestions by vm.unclassifiedSuggestions.collectAsState()
    var filter by remember { mutableStateOf(UnclassifiedFilter.ALL) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var classifying by remember { mutableStateOf<Pair<TxWithClass, CashCategory?>?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    fun quick(ids: List<Long>, label: String, pick: (TransactionType) -> CashCategory?) {
        vm.quick(ids, label, pick) { r ->
            selected = emptySet()
            val msg = "Đã xếp ${r.applied} giao dịch vào $label" + if (r.skipped > 0) " (bỏ qua ${r.skipped} không hợp lệ)" else ""
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                if (r.applied > 0 && snackbar.showSnackbar(msg, actionLabel = "Hoàn tác", withDismissAction = true, duration = SnackbarDuration.Short) ==
                    SnackbarResult.ActionPerformed
                ) vm.run("Đã hoàn tác") { vm.repo.undoQuick(r) }
                else if (r.applied == 0) snackbar.showSnackbar(msg, withDismissAction = true)
            }
        }
    }

    val list = all
    val classified = list.orEmpty().map { ClassifiedTx(it.tx.id, it.tx.type, it.tx.amount, CashCategory.UNCLASSIFIED, null, it.tx.receivedAt) }
    val summary = UnclassifiedReport.summary(classified)
    val shownIds = UnclassifiedReport.filter(classified, filter).map { it.id }.toSet()
    val byId = list.orEmpty().associateBy { it.tx.id }
    val days = UnclassifiedReport.byDay(classified.filter { it.id in shownIds }, zone)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (selected.isEmpty()) 24.dp else 140.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { SummaryCard(summary, list == null, UnclassifiedReport.ageText(summary.oldestAt, System.currentTimeMillis(), zone)) }
            if (list != null && !summary.done) {
                item { QuickActions(onApplyRules = vm::applyRules, selecting = selected.isNotEmpty(),
                    onSelectAll = { selected = shownIds }, onClearSelection = { selected = emptySet() }) }
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val counts = mapOf(UnclassifiedFilter.ALL to summary.count, UnclassifiedFilter.OUT to summary.outCount,
                            UnclassifiedFilter.IN to summary.inCount)
                        UnclassifiedFilter.entries.forEachIndexed { i, f ->
                            SegmentedButton(selected = filter == f, onClick = { filter = f; selected = emptySet() },
                                shape = SegmentedButtonDefaults.itemShape(i, UnclassifiedFilter.entries.size)) {
                                Text("${f.label} (${counts.getValue(f)})", maxLines = 1)
                            }
                        }
                    }
                }
                days.forEach { (day, txs) ->
                    item(key = "d$day") {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(UnclassifiedReport.dayLabel(day, today), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${txs.size} giao dịch", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(txs, key = { it.id }) { c ->
                        val t = byId.getValue(c.id)
                        val isSelected = c.id in selected
                        WaitingCard(
                            t = t, suggestion = suggestions[c.id], selected = isSelected, selecting = selected.isNotEmpty(),
                            onTap = {
                                if (selected.isNotEmpty()) selected = if (isSelected) selected - c.id else selected + c.id
                                else classifying = t to null
                            },
                            onLongPress = { selected = selected + c.id },
                            onApplySuggestion = { cat -> quick(listOf(c.id), cat.label) { type -> cat.takeIf { it.allows(type) } } },
                            onLinkSupplier = { classifying = t to CashCategory.SUPPLIER_PAYMENT },
                            onInternal = { quick(listOf(c.id), CashCategory.INTERNAL_TRANSFER.label) { CashCategory.INTERNAL_TRANSFER } }
                        )
                    }
                }
                if (days.isEmpty()) item {
                    Text("Không có giao dịch ${filter.label.lowercase()} nào chờ phân loại.", Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter)) {
            SnackbarHost(snackbar)
            if (selected.isNotEmpty()) {
                val types = selected.mapNotNull { byId[it]?.tx?.type }.toSet()
                BulkBar(selected.size, types,
                    onGroup = { group, label ->
                        quick(selected.toList(), label) { type -> CashCategory.defaultFor(group, type)?.takeIf { it.allows(type) } }
                    },
                    onInternal = { quick(selected.toList(), CashCategory.INTERNAL_TRANSFER.label) { CashCategory.INTERNAL_TRANSFER } },
                    onCancel = { selected = emptySet() })
            }
        }
    }

    classifying?.let { (t, preset) ->
        ClassifyDialog(vm, t, suggestion = suggestions[t.tx.id], preset = preset, onDismiss = { classifying = null })
    }
}

@Composable
private fun SummaryCard(s: vn.bankmoneyspeaker.cashflow.UnclassifiedSummary, loading: Boolean, age: String?) {
    val done = !loading && s.done
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth()
            .background(if (done) DoneBg else AlertBg, shape)
            .border(1.dp, if (done) DoneGreen.copy(alpha = 0.3f) else AlertBorder, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).background((if (done) DoneGreen else AlertRed).copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(if (done) Icons.Filled.CheckCircle else Icons.Filled.Warning, contentDescription = null,
                    tint = if (done) DoneGreen else AlertRed, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(if (done) "Đã phân loại hết" else "Cần xử lý", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
                color = Strong)
        }
        if (loading) {
            Text("Đang tải…", color = Muted)
            return@Column
        }
        if (done) {
            Text("Mọi giao dịch đều đã có loại. Báo cáo dòng tiền đang dùng số liệu đầy đủ.", color = Strong,
                style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        Row(Modifier.height(IntrinsicSize.Min)) {
            Column(Modifier.weight(1f)) {
                Text("Số giao dịch", style = MaterialTheme.typography.bodySmall, color = Muted)
                Text("${s.count}", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Strong)
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(AlertBorder))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1.4f)) {
                Text("Tổng tiền", style = MaterialTheme.typography.bodySmall, color = Muted)
                Text(Format.money(s.total), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = AlertRed,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("↑ Tiền ra ${s.outCount}", Format.money(s.outTotal), DebitColor, Modifier.weight(1f))
            Pill("↓ Tiền vào ${s.inCount}", Format.money(s.inTotal), CreditColor, Modifier.weight(1f))
        }
        HorizontalDivider(color = AlertBorder)
        Text("Phân loại để báo cáo dòng tiền chính xác hơn.", style = MaterialTheme.typography.bodySmall, color = Strong)
        age?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
    }
}

@Composable
private fun Pill(title: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = Muted)
        Text(value, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickActions(onApplyRules: () -> Unit, selecting: Boolean, onSelectAll: () -> Unit, onClearSelection: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Xử lý nhanh", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalButton(onClick = onApplyRules) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Áp dụng quy tắc tự động")
                }
                if (selecting) OutlinedButton(onClick = onClearSelection) { Text("Bỏ chọn") }
                else OutlinedButton(onClick = onSelectAll) { Text("Chọn tất cả để xếp hàng loạt") }
            }
            Text("Chạm: phân loại từng giao dịch · Nhấn giữ: chọn nhiều · \"Nhập hàng\": gắn nhà cung cấp · \"Nội bộ\": loại trừ chuyển giữa tài khoản.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun WaitingCard(
    t: TxWithClass, suggestion: CounterpartySuggestion?, selected: Boolean, selecting: Boolean,
    onTap: () -> Unit, onLongPress: () -> Unit, onApplySuggestion: (CashCategory) -> Unit,
    onLinkSupplier: () -> Unit, onInternal: () -> Unit
) {
    val debit = t.tx.type == TransactionType.DEBIT
    val accent = if (debit) DebitColor else CreditColor
    Card(
        Modifier.fillMaxWidth().combinedClickable(onClick = onTap, onLongClick = onLongPress),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(accent))
            Column(Modifier.weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) Checkbox(checked = selected, onCheckedChange = { onTap() }, modifier = Modifier.size(32.dp))
                    Text(Format.signedMoney(t.tx.amount, t.tx.type), Modifier.weight(1f), color = accent,
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(Format.time(t.tx.receivedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(t.tx.description?.takeIf { it.isNotBlank() }?.let { "ND: $it" } ?: "Không có nội dung chuyển khoản",
                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (t.tx.description.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                Text(vn.bankmoneyspeaker.parser.BankCatalog.displayName(t.tx.bankId) + (t.tx.accountMasked?.let { " · $it" } ?: ""), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                suggestion?.let { s ->
                    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Gợi ý: ${s.label}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                                color = s.category?.let { groupColor(it) } ?: MaterialTheme.colorScheme.tertiary)
                            Text("${Counterparty.display(s.counterparty)} · ${s.reason}", style = MaterialTheme.typography.labelSmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (!selecting) s.category?.let { cat -> TextButton(onClick = { onApplySuggestion(cat) }) { Text("Áp dụng") } }
                    }
                }
                if (!selecting) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = onTap, label = { Text("Phân loại") })
                    if (debit) AssistChip(onClick = onLinkSupplier, label = { Text("Nhập hàng · NCC") })
                    AssistChip(onClick = onInternal, label = { Text("Nội bộ") })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BulkBar(count: Int, types: Set<TransactionType>, onGroup: (CashGroup, String) -> Unit, onInternal: () -> Unit, onCancel: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), tonalElevation = 6.dp, shadowElevation = 8.dp) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Đã chọn $count giao dịch", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onCancel) { Text("Huỷ") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (TransactionType.DEBIT in types) {
                    listOf(CashGroup.PURCHASE, CashGroup.EXPENSE, CashGroup.PERSONAL).forEach { g ->
                        FilledTonalButton(onClick = { onGroup(g, g.label) }) { Text(g.label) }
                    }
                }
                if (TransactionType.CREDIT in types) FilledTonalButton(onClick = { onGroup(CashGroup.REVENUE, "Bán hàng") }) { Text("Bán hàng") }
                OutlinedButton(onClick = onInternal) { Text("Chuyển nội bộ") }
            }
        }
    }
}
