package vn.bankmoneyspeaker.ui.history

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.SpeechStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.settings.MainHeader
import vn.bankmoneyspeaker.ui.settings.PrimaryButton
import vn.bankmoneyspeaker.ui.settings.RoundIconButton
import vn.bankmoneyspeaker.ui.settings.SColors
import vn.bankmoneyspeaker.ui.settings.SType
import vn.bankmoneyspeaker.ui.settings.SecondaryButton
import vn.bankmoneyspeaker.ui.settings.cardBox

/** Routes of the history screens. */
object HistoryRoutes {
    const val HOME = "history"
    const val SEARCH = "history/search"
}

private val Emerald = Color(0xFF29D9A0)
private val Coral = Color(0xFFFF747C)

// ================================================================== Lịch sử giao dịch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(onSearch: () -> Unit, vm: HistoryViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<TransactionEntity?>(null) }
    var customDates by remember { mutableStateOf(false) }
    val today = LocalDate.now()

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            MainHeader("Lịch sử giao dịch", R.drawable.ic_history) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoundIconButton(R.drawable.ic_search, "Tìm kiếm giao dịch", onSearch)
                    Box {
                        RoundIconButton(R.drawable.ic_tune, if (st.filter.activeCount > 0) "Bộ lọc giao dịch, đang lọc ${st.filter.activeCount} mục" else "Bộ lọc giao dịch",
                            { sheet = true }, highlighted = st.filter.activeCount > 0)
                        if (st.filter.activeCount > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(8.dp).background(SColors.blue, CircleShape))
                    }
                }
            }
        }
        item { OverviewCard(st, today, onDate = { p -> if (p == DatePreset.CUSTOM) customDates = true else vm.setDate(p) }) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickFilter.entries.forEach { q ->
                        Chip(q.label, st.filter.quick == q, dot = when (q) { QuickFilter.IN -> Emerald; QuickFilter.OUT -> Coral; else -> null }) { vm.setQuick(q) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateSelector(st.filter, today, Modifier.weight(1f)) { p -> if (p == DatePreset.CUSTOM) customDates = true else vm.setDate(p) }
                    BankSelector(st, Modifier.weight(1f), vm::setBank)
                }
            }
        }
        if (st.loaded && st.items.isEmpty()) item { EmptyState(if (st.filter.isDefault) "Chưa có giao dịch nào" else "Không có giao dịch nào khớp bộ lọc",
            if (st.filter.isDefault) "Khi app ngân hàng báo tiền, giao dịch sẽ hiện ở đây." else "Thử đổi khoảng thời gian, ngân hàng hoặc loại giao dịch.",
            if (st.filter.isDefault) null else ("Xóa bộ lọc" to { vm.setFilter(HistoryFilter()) })) }
        st.days.forEach { day ->
            stickyHeader(key = "h${day.date}") { DayHeader(day, today) }
            item(key = "d${day.date}") {
                Column(Modifier.fillMaxWidth().cardBox()) {
                    day.items.forEachIndexed { i, t ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                        TxRow(t, st.bankName(t.bankId)) { detail = t }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }

    if (sheet) FilterSheet(st, onDismiss = { sheet = false }) { f -> vm.setFilter(f); sheet = false }
    if (customDates) DateRangeDialog(st.filter, onDismiss = { customDates = false }) { a, b -> vm.setDate(DatePreset.CUSTOM, a, b); customDates = false }
    detail?.let { t -> TxDetailSheet(t, st.bankName(t.bankId), { detail = null }, vm::replay) }
}

@Composable
private fun OverviewCard(st: HistoryUiState, today: LocalDate, onDate: (DatePreset) -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF1755D1), Color(0xFF0B1220))))
            .border(1.dp, Color(0x66397BFF), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val text = Color(0xFFF4F7FC)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tổng quan", Modifier.weight(1f), style = SType.TitleMd, color = text)
            Box {
                Row(
                    Modifier.clip(CircleShape).background(Color(0x800B1220)).border(1.dp, text.copy(alpha = 0.15f), CircleShape)
                        .clickable { menu = true }.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(st.filter.dateLabel(today), style = SType.LabelMd, color = text)
                    Icon(painterResource(R.drawable.ic_expand_more), null, tint = text, modifier = Modifier.size(18.dp))
                }
                DatePresetMenu(menu, { menu = false }, onDate)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Amount("Tiền vào", if (st.loaded) HistoryText.signed(st.overview.credit, true) else "…", R.drawable.ic_south_west, Emerald, Modifier.weight(1f))
            Amount("Tiền ra", if (st.loaded) HistoryText.signed(st.overview.debit, false) else "…", R.drawable.ic_north_east, Coral, Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(text.copy(alpha = 0.15f)))
        Row {
            Text(if (st.loaded) "${st.overview.count} giao dịch" else "Đang tải…", Modifier.weight(1f), style = SType.BodySm, color = text.copy(alpha = 0.85f))
            Text(if (st.speakerOn) "Loa đang hoạt động" else "Loa đang tắt", style = SType.LabelMd, color = if (st.speakerOn) Emerald else Color(0xFF9AAAC1))
        }
    }
}

@Composable
private fun Amount(label: String, value: String, icon: Int, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x730B1220)).border(1.dp, Color(0x1AF4F7FC), RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = SType.BodySm, color = Color(0xD9F4F7FC))
        }
        // Shrinks for big amounts so "đ" is never cut ("-228.487.000 đ").
        val size = when { value.length <= 10 -> 24; value.length <= 12 -> 20; value.length <= 14 -> 17; else -> 15 }
        Text(value, style = SType.HeadlineLg.copy(fontSize = size.sp, lineHeight = (size + 6).sp), color = color, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun DatePresetMenu(open: Boolean, onDismiss: () -> Unit, onPick: (DatePreset) -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = onDismiss) {
        DatePreset.entries.forEach { p -> DropdownMenuItem(text = { Text(p.label) }, onClick = { onDismiss(); onPick(p) }) }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, dot: Color? = null, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (selected) Color(0xFF1755D1) else SColors.card)
            .border(1.dp, if (selected) SColors.blue else SColors.border, CircleShape)
            .clickable(role = Role.Tab, onClick = onClick).semantics { this.selected = selected }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        dot?.let { Box(Modifier.size(8.dp).background(it, CircleShape)); Spacer(Modifier.width(4.dp)) }
        Text(label, style = SType.LabelLg, color = if (selected) Color(0xFFF4F7FC) else SColors.text)
    }
}

@Composable
private fun SelectorBox(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(SColors.card).border(1.dp, SColors.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), null, tint = SColors.blue, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, Modifier.weight(1f), style = SType.BodySm, color = SColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(painterResource(R.drawable.ic_expand_more), null, tint = SColors.muted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun DateSelector(f: HistoryFilter, today: LocalDate, modifier: Modifier, onPick: (DatePreset) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        SelectorBox(R.drawable.ic_calendar, f.dateLabel(today), Modifier.fillMaxWidth()) { open = true }
        DatePresetMenu(open, { open = false }, onPick)
    }
}

@Composable
private fun BankSelector(st: HistoryUiState, modifier: Modifier, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        SelectorBox(R.drawable.ic_bank, st.filter.bankId?.let { st.bankName(it) } ?: "Tất cả ngân hàng", Modifier.fillMaxWidth()) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Tất cả ngân hàng") }, onClick = { open = false; onPick(null) })
            st.banks.forEach { b -> DropdownMenuItem(text = { Text(b.displayName) }, onClick = { open = false; onPick(b.id) }) }
        }
    }
}

@Composable
private fun DayHeader(day: DayGroup, today: LocalDate) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(HistoryText.dayTitle(day.date, today), style = SType.TitleMd, color = SColors.text)
            Text(HistoryText.daySubtitle(day.date, day.items.size), style = SType.BodySm, color = SColors.muted)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (day.creditTotal > 0) Text("+" + HistoryText.vnd(day.creditTotal), style = SType.LabelMd, color = SColors.green)
            if (day.debitTotal > 0) Text("-" + HistoryText.vnd(day.debitTotal), style = SType.LabelMd, color = SColors.coral)
        }
    }
}

/** One transaction: direction tile, bank, time · account, content; amount and speech status on the right. */
@Composable
internal fun TxRow(t: TransactionEntity, bank: String, onClick: () -> Unit) {
    val credit = t.type == TransactionType.CREDIT
    val debit = t.type == TransactionType.DEBIT
    val accent = when { credit -> SColors.green; debit -> SColors.coral; else -> SColors.amber }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
            .background(when { credit -> SColors.greenContainer; debit -> SColors.coralContainer; else -> SColors.elevated }),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(if (debit) R.drawable.ic_north_east else R.drawable.ic_south_west), null, tint = accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(bank, style = SType.TitleMd, color = SColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(Format.time(t.receivedAt).take(5), HistoryText.account(t.accountMasked)).joinToString(" · "),
                style = SType.BodySm, color = SColors.muted)
            Text(HistoryText.line3(t), style = SType.BodySm, color = SColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text((if (debit) "-" else if (credit) "+" else "") + HistoryText.vnd(t.amount), style = SType.TitleLg, color = accent, maxLines = 1, softWrap = false)
            SpeechBadge(t.speech)
            if (t.duplicate == DuplicateStatus.DUPLICATE) Text("Trùng", style = SType.LabelMd, color = SColors.amber)
        }
    }
}

@Composable
private fun SpeechBadge(s: SpeechStatus) {
    val spoken = s == SpeechStatus.SPOKEN
    val c = if (spoken) SColors.green else SColors.muted
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(if (spoken) R.drawable.ic_volume_up else R.drawable.ic_volume_off), null, tint = c, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(HistoryText.speechShort(s), style = SType.LabelMd, color = c)
    }
}

@Composable
internal fun EmptyState(title: String, body: String, action: Pair<String, () -> Unit>?) {
    Column(Modifier.fillMaxWidth().cardBox().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(56.dp).background(SColors.elevated, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_search), null, tint = SColors.muted, modifier = Modifier.size(28.dp))
        }
        Text(title, style = SType.TitleMd, color = SColors.text, textAlign = TextAlign.Center)
        Text(body, style = SType.BodySm, color = SColors.muted, textAlign = TextAlign.Center)
        action?.let { (label, go) -> PrimaryButton(label, go, Modifier.width(200.dp)) }
    }
}

// ================================================================== Bộ lọc giao dịch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(st: HistoryUiState, onDismiss: () -> Unit, onApply: (HistoryFilter) -> Unit) {
    var f by remember { mutableStateOf(st.filter) }
    var custom by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bộ lọc giao dịch", Modifier.weight(1f), style = SType.HeadlineLg, color = SColors.text)
                RoundIconButton(R.drawable.ic_close, "Đóng bộ lọc", onDismiss)
            }
            Group("Khoảng thời gian") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DatePreset.entries.forEach { p ->
                        val label = if (p == DatePreset.CUSTOM && f.date == DatePreset.CUSTOM) f.dateLabel(today) else p.label
                        SheetChip(label, f.date == p, icon = if (p == DatePreset.CUSTOM) R.drawable.ic_calendar else null) {
                            if (p == DatePreset.CUSTOM) custom = true else f = f.copy(date = p, customFrom = null, customTo = null)
                        }
                    }
                }
            }
            Group("Ngân hàng") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetChip("Tất cả ngân hàng", f.bankId == null) { f = f.copy(bankId = null) }
                    st.banks.forEachIndexed { i, b ->
                        SheetChip(b.displayName, f.bankId == b.id, dot = if (i % 2 == 0) Emerald else Coral) { f = f.copy(bankId = b.id) }
                    }
                }
            }
            Group("Loại giao dịch") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TypeFilter.entries.forEach { t ->
                        SheetChip(t.label, f.type == t, Modifier.weight(1f), square = true,
                            icon = when (t) { TypeFilter.IN -> R.drawable.ic_south_west; TypeFilter.OUT -> R.drawable.ic_north_east; else -> null },
                            iconTint = if (t == TypeFilter.IN) Emerald else Coral) { f = f.copy(type = t) }
                    }
                }
            }
            Group("Trạng thái phát loa") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpeechFilter.entries.forEach { s ->
                        SheetChip(s.label, f.speech == s, Modifier.weight(1f), square = true,
                            icon = when (s) { SpeechFilter.SPOKEN -> R.drawable.ic_volume_up; SpeechFilter.NOT_SPOKEN -> R.drawable.ic_volume_off; else -> null },
                            iconTint = if (s == SpeechFilter.SPOKEN) Emerald else SColors.muted) { f = f.copy(speech = s) }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton("Đặt lại", { f = HistoryFilter() }, Modifier.weight(2f))
                PrimaryButton("Áp dụng", { onApply(f) }, Modifier.weight(3f))
            }
        }
    }
    if (custom) DateRangeDialog(f, onDismiss = { custom = false }) { a, b -> f = f.copy(date = DatePreset.CUSTOM, customFrom = a, customTo = b); custom = false }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = SType.TitleMd, color = SColors.text)
        content()
    }
}

@Composable
private fun SheetChip(label: String, selected: Boolean, modifier: Modifier = Modifier, square: Boolean = false, icon: Int? = null,
                      iconTint: Color = SColors.muted, dot: Color? = null, onClick: () -> Unit) {
    val shape = if (square) RoundedCornerShape(12.dp) else CircleShape
    Row(
        modifier.heightIn(min = 48.dp).clip(shape).background(if (selected) Color(0xFF1755D1) else SColors.elevated)
            .border(1.dp, if (selected) SColors.blue else SColors.border, shape)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { this.selected = selected }
            .padding(horizontal = if (square) 6.dp else 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        dot?.let { Box(Modifier.size(8.dp).background(it, CircleShape)); Spacer(Modifier.width(4.dp)) }
        icon?.let { Icon(painterResource(it), null, tint = if (selected) Color(0xFFF4F7FC) else iconTint, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
        Text(label, style = SType.LabelLg, color = if (selected) Color(0xFFF4F7FC) else SColors.text, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeDialog(f: HistoryFilter, onDismiss: () -> Unit, onPick: (LocalDate, LocalDate) -> Unit) {
    fun utc(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val today = LocalDate.now()
    val init = f.days(today)
    val state = rememberDateRangePickerState(initialSelectedStartDateMillis = init?.first?.let(::utc), initialSelectedEndDateMillis = init?.second?.let(::utc))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = state.selectedStartDateMillis != null, onClick = {
                fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                val a = day(state.selectedStartDateMillis!!)
                onPick(a, state.selectedEndDateMillis?.let(::day) ?: a)
            }) { Text("Xem") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    ) {
        fun d(ms: Long?) = ms?.let { HistoryText.date(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: "…"
        DateRangePicker(state, Modifier.weight(1f, fill = false), showModeToggle = false,
            title = { Text("Chọn khoảng ngày", Modifier.padding(start = 24.dp, top = 16.dp)) },
            // Short dd/MM/yyyy so the two dates fit on one line.
            headline = { Text("${d(state.selectedStartDateMillis)} – ${d(state.selectedEndDateMillis)}", style = SType.TitleLg,
                modifier = Modifier.padding(start = 24.dp, bottom = 12.dp)) })
    }
}

// ================================================================== Chi tiết giao dịch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TxDetailSheet(t: TransactionEntity, bank: String, onDismiss: () -> Unit, onReplay: (TransactionEntity) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val credit = t.type == TransactionType.CREDIT
    val debit = t.type == TransactionType.DEBIT
    val accent = when { credit -> SColors.green; debit -> SColors.coral; else -> SColors.amber }
    val accentBg = when { credit -> SColors.greenContainer; debit -> SColors.coralContainer; else -> SColors.elevated }
    val at = Instant.ofEpochMilli(t.receivedAt).atZone(ZoneId.systemDefault())
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(accentBg).border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(if (debit) R.drawable.ic_north_east else R.drawable.ic_south_west), null, tint = accent, modifier = Modifier.size(32.dp))
                }
                Text((if (debit) "-" else if (credit) "+" else "") + HistoryText.vnd(t.amount), style = SType.HeadlineLg.copy(fontSize = SType.DisplaySm.fontSize),
                    color = accent)
                Text(when { credit -> "Tiền vào"; debit -> "Tiền ra"; else -> "Chưa rõ loại" }, style = SType.LabelMd, color = accent,
                    modifier = Modifier.clip(CircleShape).background(accentBg).padding(horizontal = 12.dp, vertical = 4.dp))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(SColors.elevated).border(1.dp, SColors.border, RoundedCornerShape(20.dp))) {
                val lines = buildList<@Composable () -> Unit> {
                    add { DetailLine("Ngân hàng", bank, strong = true) }
                    HistoryText.account(t.accountMasked)?.let { a -> add { DetailLine("Tài khoản", a) } }
                    add { DetailLine("Thời gian", at.toLocalTime().withNano(0).toString()) }
                    add { DetailLine("Ngày giao dịch", HistoryText.date(at.toLocalDate())) }
                    add { DetailLine("Nguồn", Format.source(t.sourceEnum)) }
                    add {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Trạng thái phát", Modifier.weight(1f), style = SType.BodySm, color = SColors.muted)
                            Icon(painterResource(if (t.speech == SpeechStatus.SPOKEN) R.drawable.ic_volume_up else R.drawable.ic_volume_off), null,
                                tint = if (t.speech == SpeechStatus.SPOKEN) SColors.green else SColors.muted, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(Format.speech(t.speech), style = SType.BodySm, color = SColors.text)
                        }
                    }
                    t.balanceAfter?.let { b -> add { DetailLine("Số dư sau giao dịch", HistoryText.vnd(b)) } }
                    if (t.duplicate != DuplicateStatus.UNIQUE) add { DetailLine("Chống trùng", Format.duplicate(t.duplicate), color = SColors.amber) }
                    t.transactionId?.let { ref ->
                        add {
                            Row(Modifier.fillMaxWidth().clickable { clipboard.setText(AnnotatedString(ref)); toast("Đã sao chép mã giao dịch") }
                                .padding(horizontal = 16.dp, vertical = 12.dp).semantics { contentDescription = "Mã giao dịch $ref, bấm để sao chép" },
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("Mã giao dịch", style = SType.BodySm, color = SColors.muted)
                                Spacer(Modifier.width(12.dp))
                                Text(ref, Modifier.weight(1f), style = SType.BodySm, color = SColors.text, textAlign = TextAlign.End,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.width(4.dp))
                                Icon(painterResource(R.drawable.ic_copy), null, tint = SColors.blue, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    t.description?.takeIf { it.isNotBlank() }?.let { d ->
                        add {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Nội dung chuyển khoản", style = SType.BodySm, color = SColors.muted)
                                Text(d, style = SType.BodyMd, color = SColors.text)
                            }
                        }
                    }
                    if (t.parse == ParseStatus.NEEDS_REVIEW || t.note != null) add {
                        Text(if (t.parse == ParseStatus.NEEDS_REVIEW) "Cần kiểm tra: ${t.note ?: "nội dung không rõ ràng"}" else t.note.orEmpty(),
                            style = SType.BodySm, color = if (t.parse == ParseStatus.NEEDS_REVIEW) SColors.coral else SColors.muted,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                    }
                }
                lines.forEachIndexed { i, line ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                    line()
                }
            }
            PrimaryButton("Phát lại thông báo", { onReplay(t); toast("Đang phát lại thông báo") }, icon = R.drawable.ic_volume_up)
            SecondaryButton("Sao chép thông tin", {
                clipboard.setText(AnnotatedString(HistoryText.copyText(t, bank, ZoneId.systemDefault()))); toast("Đã sao chép thông tin giao dịch")
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_copy)
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String, strong: Boolean = false, color: Color = SColors.text) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = SType.BodySm, color = SColors.muted)
        Spacer(Modifier.width(12.dp))
        Text(value, Modifier.weight(1f), style = if (strong) SType.TitleMd else SType.BodyMd, color = color, textAlign = TextAlign.End)
    }
}

// ================================================================== Tìm kiếm giao dịch

@Composable
fun HistorySearchScreen(onBack: () -> Unit, vm: HistoryViewModel = viewModel()) {
    val all by vm.all.collectAsStateWithLifecycle()
    val st by vm.state.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<TransactionEntity?>(null) }
    val results = remember(all, q) { if (q.isBlank()) emptyList() else all.filter { HistorySearch.matches(it, st.bankName(it.bankId), q) } }
    val suggestions = remember(all) { HistorySearch.suggestions(all) { st.bankName(it) } }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(R.drawable.ic_arrow_back, "Quay lại", onBack)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    vn.bankmoneyspeaker.ui.settings.SearchBox(q, { q = it }, "Tìm số tiền, ngân hàng, mã giao dịch...")
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { s -> Chip(s, VietnameseEq(q, s)) { q = if (s.endsWith(" đ")) s.removeSuffix(" đ") else s } }
            }
        }
        if (q.isBlank()) item {
            Text("Gõ số tiền (vd 10.000), tên ngân hàng, nội dung, mã giao dịch hoặc trạng thái (Im lặng, Đã đọc).",
                style = SType.BodySm, color = SColors.muted)
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Kết quả tìm kiếm", Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
                    Text("${results.size} giao dịch", style = SType.BodySm, color = SColors.muted)
                }
            }
            if (results.isEmpty()) item {
                EmptyState("Không tìm thấy giao dịch", "Thử tìm theo số tiền, tên ngân hàng hoặc mã giao dịch khác.", "Xóa từ khóa" to { q = "" })
            } else item {
                Column(Modifier.fillMaxWidth().cardBox()) {
                    results.take(200).forEachIndexed { i, t ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                        TxRow(t, st.bankName(t.bankId)) { detail = t }
                    }
                }
                if (results.size > 200) Text("Đang hiện 200 giao dịch mới nhất. Gõ thêm để thu hẹp kết quả.", style = SType.BodySm, color = SColors.muted)
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
    detail?.let { t -> TxDetailSheet(t, st.bankName(t.bankId), { detail = null }, vm::replay) }
}

private fun VietnameseEq(a: String, b: String) =
    vn.bankmoneyspeaker.util.VietnameseText.fold(a.trim()) == vn.bankmoneyspeaker.util.VietnameseText.fold(b.removeSuffix(" đ").trim())
