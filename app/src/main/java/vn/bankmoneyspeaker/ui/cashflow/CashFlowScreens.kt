package vn.bankmoneyspeaker.ui.cashflow

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.cashflow.QuickClassify
import vn.bankmoneyspeaker.cashflow.Counterparty
import vn.bankmoneyspeaker.cashflow.CounterpartySuggestion
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.CashFlowClassifier
import vn.bankmoneyspeaker.cashflow.CashGroup
import vn.bankmoneyspeaker.cashflow.ClassifyMethod
import vn.bankmoneyspeaker.cashflow.MonthRange
import vn.bankmoneyspeaker.cashflow.PurchaseStatus
import vn.bankmoneyspeaker.cashflow.SummaryRow
import vn.bankmoneyspeaker.cashflow.maskAccount
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.CashFlowRepository
import vn.bankmoneyspeaker.data.db.SupplierEntity
import vn.bankmoneyspeaker.data.db.TxWithClass
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.common.SectionCard
import vn.bankmoneyspeaker.ui.theme.CreditColor
import vn.bankmoneyspeaker.ui.theme.DebitColor

/** Navigation inside Thu chi. */
class CashFlowNav(val suppliers: () -> Unit, val purchases: () -> Unit, val purchase: (Long) -> Unit)

private val WarnColor: Color @Composable get() = MaterialTheme.colorScheme.tertiary

@Composable
internal fun Messages(vm: CashFlowViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
}

/** Thu chi is owner-only: other roles (or nobody logged in) see a short explanation. */
@Composable
fun OwnerOnly(isOwner: Boolean, content: @Composable () -> Unit) {
    if (isOwner) content() else Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Chỉ chủ cửa hàng", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Thu chi có cả chi tiêu cá nhân nên chỉ tài khoản chủ cửa hàng xem được. Đăng nhập ở menu Bán hàng bằng PIN chủ cửa hàng.")
    }
}

@Composable
private fun MoneyField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value, { v -> onChange(v.filter(Char::isDigit).take(13)) }, label = { Text(label) }, singleLine = true, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        supportingText = { value.toLongOrNull()?.let { Text(Format.money(it)) } }
    )
}

@Composable
private fun <T> Picker(label: String, items: List<T>, selected: T?, text: (T) -> String, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(selected?.let(text) ?: label) }
        DropdownMenu(open, { open = false }) {
            items.forEach { i -> DropdownMenuItem(text = { Text(text(i)) }, onClick = { onPick(i); open = false }) }
        }
    }
}

@Composable
internal fun groupColor(c: CashCategory) = when (c.group) {
    CashGroup.REVENUE -> CreditColor
    CashGroup.PURCHASE -> Color(0xFF1565C0)
    CashGroup.EXPENSE -> Color(0xFF6A1B9A)
    CashGroup.PERSONAL -> Color(0xFFAD1457)
    CashGroup.OTHER -> if (c == CashCategory.UNCLASSIFIED) WarnColor else Color(0xFF546E7A)
}

// ================================================================== Overview

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CashFlowScreen(vm: CashFlowViewModel, nav: CashFlowNav) {
    Messages(vm)
    val month by vm.month.collectAsState()
    val summary by vm.summary.collectAsState()
    val txs by vm.monthTx.collectAsState()
    val suppliers by vm.suppliers.collectAsState()
    val rules by vm.rules.collectAsState()
    val suggestionGroups by vm.suggestionGroups.collectAsState()
    val suggestionsByTx by vm.suggestions.collectAsState()
    var filter by remember { mutableStateOf(0) } // 0 chưa phân loại, 1 tiền ra, 2 tiền vào, 3 tất cả
    var classifying by remember { mutableStateOf<TxWithClass?>(null) }
    var viewing by remember { mutableStateOf<TxWithClass?>(null) }
    val selected = remember { mutableStateListOf<Long>() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val names = suppliers.associate { it.id to it.name }
    BackHandler(enabled = selected.isNotEmpty()) { selected.clear() }

    fun quick(ids: List<Long>, label: String, pick: (TransactionType) -> CashCategory?) {
        vm.quick(ids, label, pick) { r ->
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

    val shown = when (filter) {
        0 -> txs.filter { it.category == CashCategory.UNCLASSIFIED }
        1 -> txs.filter { it.tx.type == TransactionType.DEBIT }
        2 -> txs.filter { it.tx.type == TransactionType.CREDIT }
        else -> txs
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (selected.isNotEmpty()) 160.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = vm::prevMonth) { Text("‹ Trước") }
                Text(MonthRange.label(month), Modifier.weight(1f), fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                TextButton(onClick = vm::nextMonth, enabled = month < java.time.YearMonth.now()) { Text("Sau ›") }
            }
        }
        item {
            SectionCard("Tiền chuyển đi") {
                Text("-" + Format.money(summary.totalOut), color = DebitColor, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineSmall)
                summary.outRows.forEach { SummaryLine(it, summary.totalOut) }
            }
        }
        item {
            SectionCard("Tiền vào") {
                Text("+" + Format.money(summary.totalIn), color = CreditColor, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge)
                summary.inRows.filter { it.amount > 0 }.forEach { SummaryLine(it, summary.totalIn) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = nav.suppliers, modifier = Modifier.weight(1f)) { Text("Nhà cung cấp") }
                OutlinedButton(onClick = nav.purchases, modifier = Modifier.weight(1f)) { Text("Đơn nhập hàng") }
            }
        }
        if (suggestionGroups.isNotEmpty()) item {
            SectionCard("Gợi ý phân loại") {
                Text("Dựa trên các giao dịch trước với cùng người. Chỉ là gợi ý: bấm Xác nhận mới lưu.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                suggestionGroups.forEachIndexed { i, g ->
                    if (i > 0) HorizontalDivider()
                    SuggestionRow(g,
                        onConfirm = { cat ->
                            quick(g.txs.map { it.tx.id }, g.suggestion.label) { type -> cat.takeIf { it.allows(type) } }
                        },
                        onOther = { classifying = g.txs.first() })
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Chưa phân loại (${summary.unclassifiedCount})", "Tiền ra", "Tiền vào", "Tất cả").forEachIndexed { i, l ->
                    FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(l) })
                }
            }
        }
        if (shown.isEmpty()) item {
            Text(if (filter == 0) "Không có giao dịch nào chờ phân loại trong tháng." else "Không có giao dịch.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (shown.any { it.tx.type == TransactionType.DEBIT }) item {
            Text("Vuốt trái: Nhập hàng · Vuốt phải: Chi tiêu cá nhân · Nhấn giữ: chọn nhiều · Chạm: xem chi tiết",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(shown, key = { it.tx.id }) { t ->
            val isSelected = t.tx.id in selected
            SwipeTxCard(
                t, names, suggestion = suggestionsByTx[t.tx.id], selected = isSelected, selectionMode = selected.isNotEmpty(),
                onTap = { if (selected.isNotEmpty()) { if (isSelected) selected.remove(t.tx.id) else selected.add(t.tx.id) } else viewing = t },
                onLongPress = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (!isSelected) selected.add(t.tx.id)
                },
                onSwipe = { sw ->
                    val cat = QuickClassify.forSwipe(sw, t.tx.type)
                    if (cat != null) quick(listOf(t.tx.id), cat.group.label) { QuickClassify.forSwipe(sw, it) }
                }
            )
        }
        if (rules.isNotEmpty()) item {
            SectionCard("Quy tắc đã ghi nhớ") {
                rules.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("\"${r.keyword}\" → ${CashCategory.of(r.category).label}", fontWeight = FontWeight.SemiBold)
                            r.supplierId?.let { names[it] }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                        TextButton(onClick = { vm.run("Đã xoá quy tắc") { vm.repo.deleteRule(r.id) } }) { Text("Xoá") }
                    }
                }
            }
        }
    }
    if (selected.isNotEmpty()) SelectionBar(
        modifier = Modifier.align(Alignment.BottomCenter),
        count = selected.size,
        groups = QuickClassify.groupsFor(txs.filter { it.tx.id in selected }.map { it.tx.type }),
        onAll = { shown.forEach { if (it.tx.id !in selected) selected.add(it.tx.id) } },
        onClear = { selected.clear() },
        onGroup = { g ->
            val ids = selected.toList()
            selected.clear()
            quick(ids, g.label) { CashCategory.defaultFor(g, it) }
        }
    )
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = if (selected.isNotEmpty()) 150.dp else 8.dp))
    }
    viewing?.let { t ->
        TxDetailDialog(vm, t, names, onDismiss = { viewing = null }, onClassify = { viewing = null; classifying = t })
    }
    classifying?.let { t -> ClassifyDialog(vm, t, suggestion = suggestionsByTx[t.tx.id], onDismiss = { classifying = null }) }
}

@Composable
private fun SuggestionRow(g: SuggestionGroup, onConfirm: (CashCategory) -> Unit, onOther: () -> Unit) {
    val s = g.suggestion
    val cat = s.category
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Counterparty.display(s.counterparty), Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text(s.label, fontWeight = FontWeight.SemiBold, color = if (cat == null) WarnColor else groupColor(cat))
        }
        Text(s.reason + if (s.level == CounterpartySuggestion.Level.WEAK) " · chưa chắc chắn" else "",
            style = MaterialTheme.typography.bodySmall)
        Text("${g.txs.size} giao dịch đang chờ · ${Format.signedMoney(g.total, g.txs.first().tx.type)}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cat != null) Button(onClick = { onConfirm(cat) }) {
                Text("Xác nhận" + if (g.txs.size > 1) " (${g.txs.size})" else "")
            }
            if (cat != null) TextButton(onClick = onOther) { Text("Chọn loại khác") }
            else OutlinedButton(onClick = onOther) { Text("Phân loại") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionBar(
    modifier: Modifier, count: Int, groups: List<CashGroup>, onAll: () -> Unit, onClear: () -> Unit, onGroup: (CashGroup) -> Unit
) {
    Surface(modifier.fillMaxWidth(), tonalElevation = 6.dp, shadowElevation = 8.dp) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Đã chọn $count giao dịch", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                TextButton(onClick = onAll) { Text("Chọn hết") }
                TextButton(onClick = onClear) { Text("Bỏ chọn") }
            }
            Text("Xếp tất cả vào:", style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                groups.forEach { g -> Button(onClick = { onGroup(g) }) { Text(g.label) } }
            }
        }
    }
}

/** Card with swipe left (Nhập hàng) / right (Chi tiêu cá nhân), long press to select, tap for details. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeTxCard(
    t: TxWithClass, names: Map<Long, String>, suggestion: CounterpartySuggestion?, selected: Boolean, selectionMode: Boolean,
    onTap: () -> Unit, onLongPress: () -> Unit, onSwipe: (QuickClassify.Swipe) -> Unit
) {
    val canSwipe = t.tx.type == TransactionType.DEBIT && !selectionMode
    var dx by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableStateOf<QuickClassify.Swipe?>(null) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val leftCat = QuickClassify.forSwipe(QuickClassify.Swipe.LEFT, t.tx.type)
    val rightCat = QuickClassify.forSwipe(QuickClassify.Swipe.RIGHT, t.tx.type)

    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width.toFloat() }) {
        if (dx != 0f) {
            val left = dx < 0
            val cat = if (left) leftCat else rightCat
            Box(
                Modifier.matchParentSize().background(
                    if (cat != null) groupColor(cat).copy(alpha = if (armed != null) 1f else 0.6f) else Color.Gray,
                    RoundedCornerShape(12.dp)
                ).padding(horizontal = 20.dp),
                contentAlignment = if (left) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Text(if (left) "Nhập hàng ←" else "→ Chi tiêu cá nhân", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Card(
            Modifier.fillMaxWidth()
                .offset { IntOffset(dx.roundToInt(), 0) }
                .pointerInput(canSwipe) {
                    if (!canSwipe) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val sw = QuickClassify.swipeFrom(dx, width)
                            if (sw != null) onSwipe(sw)
                            armed = null
                            scope.launch { animate(dx, 0f) { v, _ -> dx = v } }
                        },
                        onDragCancel = { armed = null; scope.launch { animate(dx, 0f) { v, _ -> dx = v } } }
                    ) { change, amount ->
                        change.consume()
                        dx = (dx + amount).coerceIn(-width, width)
                        val now = QuickClassify.swipeFrom(dx, width)
                        if (now != armed) {
                            armed = now
                            if (now != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
                .combinedClickable(onClick = onTap, onLongClick = onLongPress)
                .semantics {
                    if (canSwipe) customActions = listOf(
                        CustomAccessibilityAction("Xếp vào Nhập hàng") { onSwipe(QuickClassify.Swipe.LEFT); true },
                        CustomAccessibilityAction("Xếp vào Chi tiêu cá nhân") { onSwipe(QuickClassify.Swipe.RIGHT); true }
                    )
                },
            colors = if (selected) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectionMode) Checkbox(selected, onCheckedChange = { onTap() })
                Box(Modifier.weight(1f)) { TxCardContent(t, names, suggestion) }
            }
        }
    }
}

@Composable
private fun SummaryLine(row: SummaryRow, total: Long) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row {
            Text(row.label, Modifier.weight(1f), color = if (row.unclassified && row.amount > 0) WarnColor else Color.Unspecified)
            Text(Format.money(row.amount), fontWeight = FontWeight.SemiBold)
        }
        LinearProgressIndicator(
            progress = { if (total <= 0) 0f else row.amount.toFloat() / total },
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            color = if (row.unclassified) WarnColor else MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun TxCardContent(t: TxWithClass, names: Map<Long, String>, suggestion: CounterpartySuggestion? = null) {
    val cat = t.category
    val method = ClassifyMethod.of(t.cfMethod)
    run {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Format.signedMoney(t.tx.amount, t.tx.type), Modifier.weight(1f), fontWeight = FontWeight.Bold,
                    color = if (t.tx.type == TransactionType.CREDIT) CreditColor else DebitColor)
                Text(Format.dateTime(t.tx.receivedAt), style = MaterialTheme.typography.bodySmall)
            }
            t.tx.description?.let { Text("ND: $it", style = MaterialTheme.typography.bodySmall, maxLines = 2) }
            Text(
                cat.label + (t.cfSupplierId?.let { names[it] }?.let { " · $it" } ?: ""),
                color = groupColor(cat), fontWeight = FontWeight.SemiBold
            )
            if (cat != CashCategory.UNCLASSIFIED && method != ClassifyMethod.MANUAL && method != ClassifyMethod.NONE) {
                Text("Tự động: ${method.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (cat == CashCategory.UNCLASSIFIED) Text("Chưa phân loại", style = MaterialTheme.typography.bodySmall, color = WarnColor)
            if (cat == CashCategory.UNCLASSIFIED && suggestion != null) Text(
                "Gợi ý: ${suggestion.label} · ${suggestion.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = suggestion.category?.let { groupColor(it) } ?: WarnColor
            )
        }
    }
}

// ================================================================== Detail

@Composable
internal fun TxDetailDialog(vm: CashFlowViewModel, t: TxWithClass, names: Map<Long, String>, onDismiss: () -> Unit, onClassify: () -> Unit) {
    val purchases by vm.purchases.collectAsState()
    val paid = purchases.flatMap { p -> p.payments.filter { it.transactionId == t.tx.id }.map { p.order.code to it.amount } }
    val method = ClassifyMethod.of(t.cfMethod)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chi tiết giao dịch") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(Format.signedMoney(t.tx.amount, t.tx.type), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall,
                    color = if (t.tx.type == TransactionType.CREDIT) CreditColor else DebitColor)
                Line("Thời gian", Format.dateTime(t.tx.receivedAt))
                Line("Ngân hàng", vn.bankmoneyspeaker.parser.BankCatalog.displayName(t.tx.bankId))
                t.tx.accountMasked?.let { Line("Tài khoản", it) }
                t.tx.balanceAfter?.let { Line("Số dư sau GD", Format.money(it)) }
                t.tx.transactionId?.let { Line("Mã GD", it) }
                Text("Nội dung: " + (t.tx.description ?: "(ngân hàng không gửi nội dung)"), style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                Line("Phân loại", t.category.label, groupColor(t.category))
                t.cfSupplierId?.let { names[it] }?.let { Line("Nhà cung cấp", it) }
                if (method != ClassifyMethod.NONE) Text(
                    if (method == ClassifyMethod.MANUAL) "Do bạn chọn" else "Tự động: ${method.label}" + (t.cfDetail?.let { " ($it)" } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (paid.isNotEmpty()) {
                    Text("Đã trừ công nợ:", fontWeight = FontWeight.SemiBold)
                    paid.forEach { (code, amount) -> Line(code, Format.money(amount)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClassify) { Text(if (t.category == CashCategory.UNCLASSIFIED) "Phân loại" else "Đổi loại") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Đóng") } }
    )
}

// ================================================================== Classify

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassifyDialog(
    vm: CashFlowViewModel, t: TxWithClass, suggestion: CounterpartySuggestion? = null,
    /** Pre-selected category (e.g. "Liên kết nhà cung cấp" opens on Nhập hàng); the user still taps Lưu. */
    preset: CashCategory? = null,
    onDismiss: () -> Unit
) {
    val suppliers by vm.suppliers.collectAsState()
    val purchases by vm.purchases.collectAsState()
    val allocated by vm.allocatedByTx.collectAsState()
    val choices = CashCategory.choicesFor(t.tx.type)
    val groups = choices.map { it.group }.distinct()
    // Current choice, else the counterparty suggestion pre-selected (the user still taps Lưu to confirm).
    val current = t.category.takeIf { it != CashCategory.UNCLASSIFIED } ?: preset?.takeIf { it.allows(t.tx.type) }
        ?: suggestion?.category?.takeIf { it.allows(t.tx.type) }
    // Nothing is highlighted until the user taps: one tap on a group already picks a category.
    var group by remember { mutableStateOf(current?.group) }
    var category by remember { mutableStateOf(current) }
    var supplier by remember { mutableStateOf(suppliers.firstOrNull { it.id == t.cfSupplierId }) }
    var rememberRule by remember { mutableStateOf(false) }
    var keyword by remember { mutableStateOf(CashFlowClassifier.suggestKeyword(t.tx.description)) }
    var payDebt by remember { mutableStateOf(true) }
    val free = t.tx.amount - (allocated[t.tx.id] ?: 0)
    val supplierDebt = supplier?.let { s -> purchases.filter { it.order.supplierId == s.id && it.remaining > 0 && !it.order.cancelled }.sumOf { it.remaining } } ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Phân loại giao dịch") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (suggestion != null && t.category == CashCategory.UNCLASSIFIED) Text(
                    "${Counterparty.display(suggestion.counterparty)}: ${suggestion.reason}" +
                        if (suggestion.category != null) ". Đã chọn sẵn ${suggestion.label}, bấm Lưu để xác nhận." else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary
                )
                Text(Format.signedMoney(t.tx.amount, t.tx.type), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge,
                    color = if (t.tx.type == TransactionType.CREDIT) CreditColor else DebitColor)
                Text(Format.dateTime(t.tx.receivedAt), style = MaterialTheme.typography.bodySmall)
                t.tx.description?.let { Text("Nội dung: $it", style = MaterialTheme.typography.bodySmall) }
                HorizontalDivider()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    groups.forEach { g ->
                        FilterChip(selected = group == g, onClick = {
                            group = g
                            if (category?.group != g) category = CashCategory.defaultFor(g, t.tx.type)
                        }, label = { Text(g.label) })
                    }
                }
                val sub = choices.filter { it.group == group }
                if (sub.size > 1) Text("Chi tiết (tuỳ chọn)", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (sub.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    sub.forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.label) })
                    }
                }
                if (category?.isPurchase == true) {
                    val active = suppliers.filter { it.active }
                    if (active.isEmpty()) Text("Chưa có nhà cung cấp. Thêm ở màn Nhà cung cấp để theo dõi công nợ.",
                        style = MaterialTheme.typography.bodySmall)
                    else Picker("Chọn nhà cung cấp (tuỳ chọn)", active, supplier, { it.name }) { supplier = it }
                    if (supplier != null && supplierDebt > 0 && free > 0 && t.tx.type == TransactionType.DEBIT) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(payDebt, { payDebt = it })
                            Text("Trừ vào công nợ (đang nợ ${Format.money(supplierDebt)}), đơn cũ trước", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(rememberRule, { rememberRule = it })
                    Text("Ghi nhớ cho lần sau", style = MaterialTheme.typography.bodyMedium)
                }
                if (rememberRule) OutlinedTextField(keyword, { keyword = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nội dung có chứa") },
                    supportingText = { Text("Giao dịch sau có nội dung chứa cụm này sẽ tự vào loại đã chọn") })
            }
        },
        confirmButton = {
            TextButton(enabled = category != null && (!rememberRule || keyword.isNotBlank()), onClick = {
                val c = category ?: return@TextButton
                vm.run("Đã phân loại", onOk = onDismiss) {
                    vm.repo.classifyManually(t.tx.id, c, supplier?.id?.takeIf { c.isPurchase }, keyword.takeIf { rememberRule }, payDebt)
                }
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}

// ================================================================== Suppliers

@Composable
fun SuppliersScreen(vm: CashFlowViewModel) {
    Messages(vm)
    val suppliers by vm.suppliers.collectAsState()
    val accounts by vm.supplierAccounts.collectAsState()
    val stats by vm.supplierStats.collectAsState()
    var editing by remember { mutableStateOf<SupplierEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    val accBy = accounts.groupBy { it.supplierId }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Thêm nhà cung cấp") }
            Text("Khai báo STK nhận tiền của đầu mối: khi nội dung chuyển khoản có STK hoặc tên chủ tài khoản, app tự xếp vào Nhập hàng.",
                style = MaterialTheme.typography.bodySmall)
        }
        if (suppliers.isEmpty()) item { Text("Chưa có nhà cung cấp.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(suppliers, key = { it.id }) { s ->
            val st = stats[s.id]
            Card(Modifier.fillMaxWidth().clickable { editing = s }) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        if (!s.active) Text("Ngưng", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    listOfNotNull(s.goodsGroup, s.phone).joinToString(" · ").takeIf { it.isNotEmpty() }
                        ?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    accBy[s.id].orEmpty().forEach { a ->
                        Text("${a.bankName} • STK ${maskAccount(a.accountNumber)}" + (a.accountName?.let { " • $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (st != null) {
                        Text("Tổng nhập: ${Format.money(st.purchased)} · Đã trả: ${Format.money(st.paid)}", style = MaterialTheme.typography.bodySmall)
                        Text("Còn nợ: ${Format.money(st.outstanding)}" + (s.debtLimit?.let { " / hạn mức ${Format.money(it)}" } ?: ""),
                            color = if (st.overLimit) MaterialTheme.colorScheme.error else Color.Unspecified,
                            fontWeight = if (st.outstanding > 0) FontWeight.SemiBold else FontWeight.Normal)
                        if (st.overLimit) Text("Vượt hạn mức công nợ", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    if (adding || editing != null) SupplierDialog(vm, editing, onDismiss = { adding = false; editing = null })
}

private class AccRow(bank: String = "", number: String = "", name: String = "") {
    var bank by mutableStateOf(bank)
    var number by mutableStateOf(number)
    var name by mutableStateOf(name)
}

@Composable
private fun SupplierDialog(vm: CashFlowViewModel, existing: SupplierEntity?, onDismiss: () -> Unit) {
    val accounts by vm.supplierAccounts.collectAsState()
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var phone by remember { mutableStateOf(existing?.phone.orEmpty()) }
    var goods by remember { mutableStateOf(existing?.goodsGroup.orEmpty()) }
    var limit by remember { mutableStateOf(existing?.debtLimit?.toString().orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    val rows = remember {
        mutableStateListOf<AccRow>().apply {
            accounts.filter { it.supplierId == existing?.id }.forEach { add(AccRow(it.bankName, it.accountNumber, it.accountName.orEmpty())) }
            if (isEmpty()) add(AccRow())
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Thêm nhà cung cấp" else "Sửa nhà cung cấp") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Tên nhà cung cấp *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' }.take(15) }, label = { Text("Số điện thoại") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                OutlinedTextField(goods, { goods = it }, label = { Text("Nhóm hàng cung cấp") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                MoneyField(limit, { limit = it }, "Hạn mức công nợ (để trống = không giới hạn)")
                Text("Tài khoản nhận tiền", fontWeight = FontWeight.SemiBold)
                rows.forEachIndexed { i, r ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Picker("Chọn ngân hàng", vm.bankNames, r.bank.ifEmpty { null }, { it }) { r.bank = it }
                            OutlinedTextField(r.number, { r.number = it.filter(Char::isDigit).take(20) }, label = { Text("Số tài khoản") },
                                singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            OutlinedTextField(r.name, { r.name = it }, label = { Text("Tên chủ tài khoản") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            if (rows.size > 1) TextButton(onClick = { rows.removeAt(i) }) { Text("Bỏ tài khoản này") }
                        }
                    }
                }
                TextButton(onClick = { rows.add(AccRow()) }) { Text("+ Thêm tài khoản") }
                OutlinedTextField(note, { note = it }, label = { Text("Ghi chú") }, modifier = Modifier.fillMaxWidth())
                if (existing != null) TextButton(onClick = {
                    vm.run(if (existing.active) "Đã ngưng nhà cung cấp" else "Đã dùng lại", onOk = onDismiss) {
                        vm.repo.setSupplierActive(existing.id, !existing.active)
                    }
                }) { Text(if (existing.active) "Ngưng dùng nhà cung cấp này" else "Dùng lại nhà cung cấp này") }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.run("Đã lưu nhà cung cấp", onOk = onDismiss) {
                    vm.repo.saveSupplier(existing?.id, name, phone, goods, limit.toLongOrNull(), note,
                        rows.map { CashFlowRepository.AccountInput(it.bank.ifEmpty { "Ngân hàng" }, it.number, it.name) })
                }
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}

// ================================================================== Purchase orders

@Composable
private fun statusColor(s: PurchaseStatus) = when (s) {
    PurchaseStatus.PAID -> CreditColor
    PurchaseStatus.PARTIAL -> WarnColor
    PurchaseStatus.UNPAID -> DebitColor
    PurchaseStatus.CANCELLED -> Color(0xFF6D7A85)
}

@Composable
fun PurchasesScreen(vm: CashFlowViewModel, nav: CashFlowNav) {
    Messages(vm)
    val list by vm.purchases.collectAsState()
    var creating by remember { mutableStateOf(false) }
    var onlyDebt by remember { mutableStateOf(false) }
    val shown = if (onlyDebt) list.filter { it.remaining > 0 && it.status != PurchaseStatus.CANCELLED } else list
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) { Text("Tạo đơn nhập hàng") }
            Text("Ghi mã đơn (VD PNH000125) vào nội dung chuyển khoản, app tự trừ công nợ của đơn.", style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = !onlyDebt, onClick = { onlyDebt = false }, label = { Text("Tất cả") })
                Text(" ")
                FilterChip(selected = onlyDebt, onClick = { onlyDebt = true }, label = { Text("Còn nợ (${list.count { it.remaining > 0 && it.status != PurchaseStatus.CANCELLED }})") })
            }
        }
        if (shown.isEmpty()) item { Text("Chưa có đơn nhập.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(shown, key = { it.order.id }) { p ->
            Card(Modifier.fillMaxWidth().clickable { nav.purchase(p.order.id) }) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.order.code, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text(p.status.label, color = statusColor(p.status), fontWeight = FontWeight.SemiBold)
                    }
                    Text("${p.supplierName} · ${Format.date(p.order.orderDate)}", style = MaterialTheme.typography.bodySmall)
                    Text("Tổng ${Format.money(p.order.total)} · Đã trả ${Format.money(p.paid)} · Còn nợ ${Format.money(p.remaining)}",
                        style = MaterialTheme.typography.bodySmall)
                    if (p.status != PurchaseStatus.CANCELLED) LinearProgressIndicator(progress = { p.percent / 100f },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = statusColor(p.status))
                }
            }
        }
    }
    if (creating) CreatePurchaseDialog(vm, onDismiss = { creating = false }, onCreated = { creating = false; nav.purchase(it) })
}

@Composable
private fun CreatePurchaseDialog(vm: CashFlowViewModel, onDismiss: () -> Unit, onCreated: (Long) -> Unit) {
    val suppliers by vm.suppliers.collectAsState()
    val stats by vm.supplierStats.collectAsState()
    val active = suppliers.filter { it.active }
    var supplier by remember { mutableStateOf(active.firstOrNull()) }
    var total by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val after = (supplier?.let { stats[it.id]?.outstanding } ?: 0) + (total.toLongOrNull() ?: 0)
    val limit = supplier?.debtLimit
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo đơn nhập hàng") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (active.isEmpty()) Text("Hãy thêm nhà cung cấp trước.", color = MaterialTheme.colorScheme.error)
                else Picker("Chọn nhà cung cấp", active, supplier, { it.name }) { supplier = it }
                MoneyField(total, { total = it }, "Tổng tiền nhập")
                OutlinedTextField(note, { note = it }, label = { Text("Ghi chú (hàng gì, số lượng...)") }, modifier = Modifier.fillMaxWidth())
                if (limit != null && limit > 0 && after > limit) Text(
                    "Sau đơn này công nợ là ${Format.money(after)}, vượt hạn mức ${Format.money(limit)}.",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(enabled = supplier != null && (total.toLongOrNull() ?: 0) > 0, onClick = {
                val s = supplier ?: return@TextButton
                var id = 0L
                vm.run("Đã tạo đơn nhập", onOk = { onCreated(id) }) { id = vm.repo.createPurchase(s.id, total.toLong(), note) }
            }) { Text("Tạo") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}

@Composable
fun PurchaseDetailScreen(vm: CashFlowViewModel, purchaseId: Long) {
    Messages(vm)
    val list by vm.purchases.collectAsState()
    val p = list.firstOrNull { it.order.id == purchaseId }
    var paying by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Long?>(null) }
    var cancelling by remember { mutableStateOf(false) }
    if (p == null) { Text("Đang tải...", Modifier.padding(16.dp)); return }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionCard(p.order.code) {
                Text(p.status.label, color = statusColor(p.status), fontWeight = FontWeight.Bold)
                Text(p.supplierName, fontWeight = FontWeight.SemiBold)
                Text("Ngày nhập ${Format.date(p.order.orderDate)}", style = MaterialTheme.typography.bodySmall)
                p.order.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                HorizontalDivider()
                Line("Tổng tiền nhập", Format.money(p.order.total))
                Line("Đã thanh toán", Format.money(p.paid))
                Line("Còn nợ", Format.money(p.remaining), if (p.remaining > 0) DebitColor else CreditColor)
                if (p.status != PurchaseStatus.CANCELLED) {
                    LinearProgressIndicator(progress = { p.percent / 100f }, modifier = Modifier.fillMaxWidth(), color = statusColor(p.status))
                    Text("${p.percent}% đã thanh toán", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (p.status != PurchaseStatus.CANCELLED) item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { paying = true }, enabled = p.remaining > 0, modifier = Modifier.weight(1f)) { Text("Thêm thanh toán") }
                if (p.paid == 0L) OutlinedButton(onClick = { cancelling = true }, modifier = Modifier.weight(1f)) { Text("Huỷ đơn") }
            }
        }
        item { Text("Lịch sử thanh toán", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
        if (p.payments.isEmpty()) item { Text("Chưa có thanh toán.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(p.payments.size) { i ->
            val pay = p.payments[i]
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Đợt ${i + 1}: ${Format.money(pay.amount)}", fontWeight = FontWeight.SemiBold)
                        Text(Format.dateTime(pay.paidAt) + if (pay.transactionId != null) " · chuyển khoản" else "",
                            style = MaterialTheme.typography.bodySmall)
                        pay.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    TextButton(onClick = { deleting = pay.id }) { Text("Xoá") }
                }
            }
        }
    }
    if (paying) AddPaymentDialog(vm, p, onDismiss = { paying = false })
    deleting?.let { id ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Xoá đợt thanh toán?") },
            text = { Text("Số tiền đợt này sẽ cộng lại vào công nợ của đơn. Giao dịch ngân hàng (nếu có) vẫn giữ nguyên.") },
            confirmButton = { TextButton(onClick = { deleting = null; vm.run("Đã xoá") { vm.repo.deletePayment(id) } }) { Text("Xoá") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Không") } })
    }
    if (cancelling) AlertDialog(onDismissRequest = { cancelling = false }, title = { Text("Huỷ đơn ${p.order.code}?") },
        text = { Text("Đơn huỷ không tính vào công nợ. Không hoàn tác được.") },
        confirmButton = { TextButton(onClick = { cancelling = false; vm.run("Đã huỷ đơn") { vm.repo.cancelPurchase(p.order.id) } }) { Text("Huỷ đơn") } },
        dismissButton = { TextButton(onClick = { cancelling = false }) { Text("Không") } })
}

@Composable
private fun Line(label: String, value: String, color: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun AddPaymentDialog(vm: CashFlowViewModel, p: PurchaseView, onDismiss: () -> Unit) {
    val debits by vm.recentDebits.collectAsState()
    val allocated by vm.allocatedByTx.collectAsState()
    // Transfers with money left to allocate; this supplier's (or unclassified) first.
    val candidates = debits.map { it to (it.tx.amount - (allocated[it.tx.id] ?: 0)) }.filter { it.second > 0 }
        .filter { (t, _) -> t.cfSupplierId == p.order.supplierId || t.category == CashCategory.UNCLASSIFIED || t.category.isPurchase }
        .sortedByDescending { (t, _) -> t.cfSupplierId == p.order.supplierId }
    var cash by remember { mutableStateOf(candidates.isEmpty()) }
    var picked by remember { mutableStateOf<Pair<TxWithClass, Long>?>(null) }
    var amount by remember { mutableStateOf(p.remaining.toString()) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thanh toán ${p.order.code}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Còn nợ ${Format.money(p.remaining)}", fontWeight = FontWeight.SemiBold)
                Row {
                    FilterChip(selected = !cash, onClick = { cash = false }, label = { Text("Từ giao dịch chuyển khoản") }, enabled = candidates.isNotEmpty())
                    Text(" ")
                    FilterChip(selected = cash, onClick = { cash = true; picked = null }, label = { Text("Tiền mặt / khác") })
                }
                if (!cash) {
                    candidates.take(30).forEach { pair ->
                        val (t, free) = pair
                        Card(
                            Modifier.fillMaxWidth().clickable { picked = pair; amount = minOf(free, p.remaining).toString() },
                            colors = CardDefaults.cardColors(containerColor = if (picked?.first?.tx?.id == t.tx.id)
                                MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(Modifier.padding(8.dp)) {
                                Text("-${Format.money(t.tx.amount)} · ${Format.dateTime(t.tx.receivedAt)}", fontWeight = FontWeight.SemiBold)
                                if (free < t.tx.amount) Text("Còn chưa phân bổ ${Format.money(free)}", style = MaterialTheme.typography.bodySmall)
                                t.tx.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
                            }
                        }
                    }
                }
                MoneyField(amount, { amount = it }, "Số tiền thanh toán")
                if (cash) OutlinedTextField(note, { note = it }, label = { Text("Ghi chú") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = (amount.toLongOrNull() ?: 0) > 0 && (cash || picked != null), onClick = {
                vm.run("Đã ghi thanh toán", onOk = onDismiss) {
                    vm.repo.addPayment(p.order.id, picked?.first?.tx?.id.takeIf { !cash }, amount.toLong(), note.takeIf { cash })
                }
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}
