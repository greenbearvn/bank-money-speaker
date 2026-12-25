package vn.bankmoneyspeaker.ui.cashflow

import androidx.compose.foundation.Canvas
import androidx.compose.material3.SegmentedButton
import kotlinx.coroutines.flow.first
import vn.bankmoneyspeaker.cashflow.CashFlowTimeline
import androidx.compose.ui.text.drawText
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import vn.bankmoneyspeaker.cashflow.CashFlowReports
import vn.bankmoneyspeaker.cashflow.MonthRange
import vn.bankmoneyspeaker.cashflow.OutSlice
import vn.bankmoneyspeaker.cashflow.SliceValue
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.theme.CreditColor
import vn.bankmoneyspeaker.ui.theme.DebitColor

/** Navigation of the Báo cáo menu. */
class ReportNav(val business: () -> Unit, val compare: () -> Unit, val overview: () -> Unit, val timeline: () -> Unit, val suppliers: () -> Unit, val supplier: (Long) -> Unit,
    val expenses: () -> Unit, val expenseCategory: (String) -> Unit,
    val personal: () -> Unit, val personalCategory: (String) -> Unit, val unclassified: () -> Unit, val cashFlow: () -> Unit, val purchases: () -> Unit)

/** Same colour for a slice in the chart and its dot in the list. */
fun sliceColor(s: OutSlice): Color = when (s) {
    OutSlice.PURCHASE -> Color(0xFF4F8EF7)
    OutSlice.EXPENSE -> Color(0xFF5DBB7A)
    OutSlice.PERSONAL -> Color(0xFFEE8A4E)
    OutSlice.INTERNAL -> Color(0xFF90A4AE)
    OutSlice.LOAN -> Color(0xFF9575CD)
    OutSlice.UNCLASSIFIED -> Color(0xFFF5C84C)
}

// ================================================================== Báo cáo (menu)

@Composable
fun ReportsHomeScreen(nav: ReportNav, unclassifiedCount: Int = 0) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { ReportItem("Tổng quan", "Tiền vào, tiền ra, dòng tiền ròng và cơ cấu tiền ra theo tháng", nav.overview) }
        item {
            ReportItem("Dòng tiền kinh doanh", "Thu bán hàng − nhập hàng − chi phí: tiền thật cửa hàng làm ra, tách khỏi chi tiêu cá nhân và tiền vay",
                nav.business, highlight = true)
        }
        item {
            ReportItem("Giao dịch chưa phân loại",
                if (unclassifiedCount > 0) "$unclassifiedCount giao dịch cần xử lý · phân loại để báo cáo chính xác hơn" else "Đã phân loại hết",
                nav.unclassified, warn = unclassifiedCount > 0)
        }
        item { ReportItem("Dòng tiền theo thời gian", "Biểu đồ tiền vào/ra theo ngày, tuần, tháng, quý, năm hoặc khoảng tuỳ chọn", nav.timeline) }
        item { ReportItem("Nhập hàng theo nhà cung cấp", "Xếp hạng nhà cung cấp theo tiền nhập, chi tiết và công nợ từng nhà cung cấp", nav.suppliers) }
        item { ReportItem("Chi phí kinh doanh", "Thuê mặt bằng, lương, điện nước, vận chuyển… và giao dịch của từng khoản", nav.expenses) }
        item { ReportItem("Chi tiêu cá nhân", "Mua sắm, ăn uống, gia đình… tách riêng khỏi chi phí cửa hàng", nav.personal) }
        item { ReportItem("So sánh kỳ", "Kỳ này so với kỳ trước hoặc cùng kỳ năm trước: doanh thu, nhập hàng, chi phí, dòng tiền", nav.compare) }
        item { ReportItem("Thu chi chi tiết", "Danh sách giao dịch theo loại, phân loại giao dịch", nav.cashFlow) }
        item { ReportItem("Công nợ nhập hàng", "Đơn nhập hàng, đã trả, còn nợ theo nhà cung cấp", nav.purchases) }
    }
}

@Composable
private fun ReportItem(title: String, subtitle: String, onClick: () -> Unit, warn: Boolean = false, highlight: Boolean = false) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = when {
            warn -> androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onSurface)
            highlight -> androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSurface)
            else -> androidx.compose.material3.CardDefaults.cardColors()
        }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                // Light cards keep dark text in dark mode too.
                Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.headlineSmall)
        }
    }
}

// ================================================================== Tổng quan

@Composable
fun OverviewReportScreen(vm: CashFlowViewModel, nav: ReportNav) {
    val month by vm.month.collectAsState()
    val r by vm.overview.collectAsState()
    var picking by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Báo cáo dòng tiền", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Text(MonthRange.label(month), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = vm::prevMonth) { Text("‹") }
                IconButton(onClick = { picking = true }) { Icon(Icons.Filled.DateRange, contentDescription = "Chọn tháng") }
                TextButton(onClick = vm::nextMonth, enabled = month < YearMonth.now()) { Text("›") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBox("Tổng tiền vào", Format.money(r.totalIn), CreditColor, Modifier.weight(1f), filled = true)
                StatBox("Tổng tiền ra", Format.money(r.totalOut), DebitColor, Modifier.weight(1f))
            }
        }
        item {
            StatBox("Dòng tiền ròng", CashFlowReports.signed(r.net), if (r.net < 0) DebitColor else CreditColor, Modifier.fillMaxWidth(), big = true)
        }
        item { HorizontalDivider() }
        item { Text("Cơ cấu tiền ra", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
        item { Donut(r.slices, r.totalOut) }
        item { Legend(r.slices) }
        items(r.slices.size) { i -> SliceRow(r.slices[i]) }
        if (r.unclassifiedCount > 0) item {
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().clickable(onClick = nav.unclassified).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ⓘ", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("${r.unclassifiedCount} giao dịch chưa phân loại", fontWeight = FontWeight.SemiBold)
                    Text("Tổng tiền ${Format.money(r.unclassifiedAmount)}", style = MaterialTheme.typography.bodySmall)
                }
                Text("›", style = MaterialTheme.typography.headlineSmall)
            }
        }
        item {
            Text("Không tính giao dịch trùng và giao dịch chưa đọc rõ số tiền. Chuyển giữa tài khoản vẫn nằm trong tổng.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (picking) AlertDialog(
        onDismissRequest = { picking = false },
        title = { Text("Chọn tháng") },
        text = {
            Column {
                CashFlowReports.pickerMonths(YearMonth.now()).forEach { m ->
                    Text(MonthRange.label(m),
                        Modifier.fillMaxWidth().clickable { vm.setMonth(m); picking = false }.padding(vertical = 10.dp),
                        fontWeight = if (m == month) FontWeight.Bold else FontWeight.Normal,
                        color = if (m == month) MaterialTheme.colorScheme.primary else Color.Unspecified)
                }
            }
        },
        confirmButton = { TextButton(onClick = { picking = false }) { Text("Đóng") } }
    )
}

@Composable
private fun StatBox(label: String, value: String, color: Color, modifier: Modifier, filled: Boolean = false, big: Boolean = false) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .then(if (filled) Modifier.background(MaterialTheme.colorScheme.surfaceVariant, shape) else Modifier)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, color = color, fontWeight = FontWeight.Bold,
            style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Donut(slices: List<SliceValue>, total: Long) {
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val desc = if (slices.isEmpty()) "Chưa có tiền ra trong tháng"
    else "Cơ cấu tiền ra: " + slices.joinToString(", ") { "${it.slice.label} ${it.percent}%" }
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(220.dp).semantics { contentDescription = desc }) {
            val stroke = size.minDimension * 0.22f
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            if (slices.isEmpty()) {
                drawArc(empty, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            } else {
                CashFlowReports.arcs(slices.map { it.fraction }).forEachIndexed { i, (start, sweep) ->
                    drawArc(sliceColor(slices[i].slice), start, sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (slices.isEmpty()) "Chưa có" else "Tiền ra", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (slices.isEmpty()) "tiền ra" else Format.money(total), fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(slices: List<SliceValue>) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
        slices.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Dot(sliceColor(s.slice))
                Spacer(Modifier.width(4.dp))
                Text(s.slice.label, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Dot(color: Color) = Box(Modifier.size(10.dp).background(color, CircleShape))

@Composable
private fun SliceRow(s: SliceValue) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(sliceColor(s.slice))
        Spacer(Modifier.width(10.dp))
        Text(s.slice.label, Modifier.weight(1f))
        Text("${s.percent}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(Format.money(s.amount), fontWeight = FontWeight.Bold)
    }
}

// ================================================================== Dòng tiền theo thời gian

private val InBar = Color(0xFF4F8EF7)
private val OutBar = Color(0xFFEF6C57)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimelineReportScreen(vm: CashFlowViewModel) {
    val period by vm.period.collectAsState()
    val t by vm.timeline.collectAsState()
    var picking by remember { mutableStateOf(false) }
    var selected by remember(period) { mutableStateOf<Int?>(null) }
    val today = java.time.LocalDate.now()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vn.bankmoneyspeaker.cashflow.PeriodKind.entries.forEach { k ->
                    androidx.compose.material3.FilterChip(
                        selected = period.kind == k,
                        onClick = { if (k == vn.bankmoneyspeaker.cashflow.PeriodKind.CUSTOM) picking = true else vm.setPeriodKind(k) },
                        label = { Text(k.label) })
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.shiftPeriod(-1) }) { Text("‹") }
                Text(period.label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                TextButton(onClick = { vm.shiftPeriod(1) }, enabled = !period.containsOrAfter(today)) { Text("›") }
            }
        }
        val tl = t
        if (tl == null) {
            item { Text("Đang tải…") }
            return@LazyColumn
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("Tiền vào", Format.money(tl.totalIn), CreditColor, Modifier.weight(1f))
                StatBox("Tiền ra", Format.money(tl.totalOut), DebitColor, Modifier.weight(1f))
            }
        }
        item {
            StatBox("Dòng tiền ròng", CashFlowReports.signed(tl.net), if (tl.net < 0) DebitColor else CreditColor, Modifier.fillMaxWidth())
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Biến động dòng tiền", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Đơn vị: ${tl.scale.unit} · chạm vào cột để xem chi tiết", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BarChart(tl, selected) { selected = if (selected == it) null else it }
                    if (tl.bars.none { it.count > 0 }) Text("Chưa có giao dịch nào trong ${tl.period.label.replaceFirstChar { it.lowercase() }}.",
                        Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else if (tl.bars.size > 16) Text("‹ Kéo ngang để xem các ngày khác ›", Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Dot(InBar); Spacer(Modifier.width(4.dp)); Text("Tiền vào", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.width(16.dp))
                        Dot(OutBar); Spacer(Modifier.width(4.dp)); Text("Tiền ra", style = MaterialTheme.typography.bodySmall)
                        if (tl.negative.isNotEmpty()) {
                            Spacer(Modifier.width(16.dp))
                            Text("● dòng tiền âm", style = MaterialTheme.typography.bodySmall, color = DebitColor)
                        }
                    }
                    selected?.let { i -> tl.bars.getOrNull(i) }?.let { b ->
                        HorizontalDivider()
                        Text(b.longLabel, fontWeight = FontWeight.SemiBold)
                        DetailLine("Tiền vào", Format.money(b.credit), CreditColor)
                        DetailLine("Tiền ra", Format.money(b.debit), DebitColor)
                        DetailLine("Ròng", CashFlowReports.signed(b.net), if (b.net < 0) DebitColor else CreditColor)
                        Text("${b.count} giao dịch", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Điểm cần chú ý", fontWeight = FontWeight.Bold)
                    DetailLine("Thu nhiều nhất", tl.topIn?.let { "${it.longLabel} · ${Format.money(it.credit)}" } ?: "Chưa có tiền vào", CreditColor)
                    DetailLine("Chi nhiều nhất", tl.topOut?.let { "${it.longLabel} · ${Format.money(it.debit)}" } ?: "Chưa có tiền ra", DebitColor)
                    if (tl.negative.isEmpty()) Text("Không có kỳ nào dòng tiền âm.", style = MaterialTheme.typography.bodySmall)
                    else {
                        Text("Dòng tiền âm (${tl.negative.size}):", color = DebitColor, fontWeight = FontWeight.SemiBold)
                        tl.negative.take(10).forEach { b ->
                            DetailLine(b.longLabel, CashFlowReports.signed(b.net), DebitColor)
                        }
                        if (tl.negative.size > 10) Text("… và ${tl.negative.size - 10} kỳ khác", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            Text("Không tính giao dịch trùng và giao dịch chưa đọc rõ số tiền. Giờ theo điện thoại.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (picking) {
        val state = androidx.compose.material3.rememberDateRangePickerState(
            initialSelectedStartDateMillis = period.start.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = period.end.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(enabled = state.selectedStartDateMillis != null, onClick = {
                    fun day(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    val s = day(state.selectedStartDateMillis!!)
                    vm.setCustomPeriod(s, state.selectedEndDateMillis?.let(::day) ?: s)
                    picking = false
                }) { Text("Xem") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Huỷ") } }
        ) {
            androidx.compose.material3.DateRangePicker(state, Modifier.weight(1f, fill = false),
                title = { Text("Chọn khoảng thời gian", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, color = color, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

/** Grouped bars (in / out) per period bucket; scrolls sideways when there are many bars. */
@Composable
private fun BarChart(t: vn.bankmoneyspeaker.cashflow.Timeline, selected: Int?, onSelect: (Int) -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val highlight = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val n = t.bars.size
    // Narrow enough that a year (12 bars) fits on a phone; a month (31) scrolls and jumps to the latest data.
    val groupDp = if (n > 12) 18.dp else 24.dp
    // Show every k-th label when they would overlap.
    val every = when { n > 24 -> 3; n > 16 -> 2; else -> 1 }
    val chartH = 220.dp
    val axisW = 34.dp
    Row(Modifier.fillMaxWidth()) {
        Canvas(Modifier.width(axisW).height(chartH)) {
            val plotH = size.height - with(density) { 22.dp.toPx() }
            t.scale.ticks.forEach { v ->
                val y = plotH - plotH * v / t.scale.max
                val lay = measurer.measure(CashFlowTimeline.axisLabel(v, t.scale.divisor), labelStyle.copy(color = labelColor))
                drawText(lay, topLeft = Offset(size.width - lay.size.width - 4, y - lay.size.height / 2))
            }
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) {
            val avail = constraints.maxWidth.toFloat()
            val group = maxOf(with(density) { groupDp.toPx() }, if (n > 0) avail / n else 0f)
            val widthDp = with(density) { (group * n).toDp() }
            val scroll = remember(t.period) { androidx.compose.foundation.ScrollState(0) }
            // Bar to show first: the last one with money, else the current hour/day/month, else the first.
            val target = t.bars.indexOfLast { it.count > 0 }.takeIf { it >= 0 } ?: 0
            androidx.compose.runtime.LaunchedEffect(t.period, target, group) {
                val px = ((target + 1) * group - avail + group / 2).toInt()
                if (px > 0) {
                    val max = androidx.compose.runtime.snapshotFlow { scroll.maxValue }.first { it in 1 until Int.MAX_VALUE }
                    scroll.scrollTo(px.coerceAtMost(max))
                }
            }
            Canvas(
                Modifier.horizontalScroll(scroll).width(widthDp).height(chartH)
                    .pointerInput(n, group) {
                        detectTapGestures { o -> if (n > 0) onSelect((o.x / group).toInt().coerceIn(0, n - 1)) }
                    }
                    .semantics {
                        contentDescription = "Biểu đồ dòng tiền ${t.period.label}: " +
                            t.bars.filter { it.count > 0 }.joinToString("; ") { "${it.longLabel} vào ${Format.money(it.credit)}, ra ${Format.money(it.debit)}" }
                    }
            ) {
                val labelH = 22.dp.toPx()
                val plotH = size.height - labelH
                t.scale.ticks.forEach { v ->
                    val y = plotH - plotH * v / t.scale.max
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                }
                val barW = group * 0.32f
                val r = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                t.bars.forEachIndexed { i, b ->
                    val x0 = i * group
                    if (selected == i) drawRect(highlight, Offset(x0, 0f), Size(group, plotH))
                    fun bar(v: Long, x: Float, c: Color) {
                        if (v <= 0) return
                        val h = maxOf(2f, plotH * v / t.scale.max)
                        drawRoundRect(c, Offset(x, plotH - h), Size(barW, h), r)
                    }
                    val mid = x0 + group / 2
                    bar(b.credit, mid - barW - 1.dp.toPx(), InBar)
                    bar(b.debit, mid + 1.dp.toPx(), OutBar)
                    if (i % every == 0 || selected == i) {
                        val lay = measurer.measure(b.label, labelStyle.copy(
                            color = if (b.net < 0) DebitColorRaw else labelColor,
                            fontWeight = if (selected == i) FontWeight.Bold else FontWeight.Normal))
                        drawText(lay, topLeft = Offset(mid - lay.size.width / 2, plotH + 4.dp.toPx()))
                    }
                    if (b.net < 0) drawCircle(DebitColorRaw, 2.5.dp.toPx(), Offset(mid, size.height - 2.dp.toPx()))
                }
            }
        }
    }
}

private val DebitColorRaw = Color(0xFFC62828)

// ================================================================== Nhập hàng theo nhà cung cấp

private val PurchaseBar = Color(0xFF2E9E5B)

/** Period chips + ‹ label › + custom range dialog, shared by the supplier reports. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PeriodBar(
    period: vn.bankmoneyspeaker.cashflow.Period,
    onKind: (vn.bankmoneyspeaker.cashflow.PeriodKind) -> Unit,
    onShift: (Int) -> Unit,
    onCustom: (java.time.LocalDate, java.time.LocalDate) -> Unit
) {
    var picking by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            vn.bankmoneyspeaker.cashflow.PeriodKind.entries.forEach { k ->
                androidx.compose.material3.FilterChip(selected = period.kind == k,
                    onClick = { if (k == vn.bankmoneyspeaker.cashflow.PeriodKind.CUSTOM) picking = true else onKind(k) },
                    label = { Text(k.label) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onShift(-1) }) { Text("‹") }
            Text(period.label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick = { onShift(1) }, enabled = !period.containsOrAfter(java.time.LocalDate.now())) { Text("›") }
        }
    }
    if (picking) {
        val state = androidx.compose.material3.rememberDateRangePickerState(
            initialSelectedStartDateMillis = period.start.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = period.end.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(enabled = state.selectedStartDateMillis != null, onClick = {
                    fun day(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    val s = day(state.selectedStartDateMillis!!)
                    onCustom(s, state.selectedEndDateMillis?.let(::day) ?: s)
                    picking = false
                }) { Text("Xem") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Huỷ") } }
        ) {
            androidx.compose.material3.DateRangePicker(state, Modifier.weight(1f, fill = false),
                title = { Text("Chọn khoảng thời gian", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

@Composable
fun SupplierPurchaseReportScreen(vm: CashFlowViewModel, nav: ReportNav) {
    val period by vm.supplierPeriod.collectAsState()
    val r by vm.supplierRanking.collectAsState()
    var showAll by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PeriodBar(period, vm::setSupplierPeriodKind, vm::shiftSupplierPeriod, vm::setSupplierCustom) }
        val rk = r ?: return@LazyColumn
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Thống kê tiền nhập hàng", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(rk.period.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    if (rk.all.isEmpty() && rk.unassigned == null) {
                        Text("Chưa có giao dịch nhập hàng trong kỳ này.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Giao dịch tiền ra được tính khi xếp vào nhóm Nhập hàng ở Thu chi.", style = MaterialTheme.typography.bodySmall)
                    }
                    val rows = if (showAll) rk.all else rk.top
                    rows.forEachIndexed { i, row ->
                        RankRow(if (row.grouped > 0) row.name else "${i + 1}. ${row.name}", row, PurchaseBar) {
                            when {
                                row.supplierId != null -> nav.supplier(row.supplierId)
                                row.grouped > 0 -> showAll = true
                            }
                        }
                    }
                    if (rk.all.size > rk.top.count { it.supplierId != null }) TextButton(onClick = { showAll = !showAll }) {
                        Text(if (showAll) "Thu gọn" else "Xem tất cả ${rk.all.size} nhà cung cấp")
                    }
                    rk.unassigned?.let { u ->
                        RankRow(u.name, u, Color(0xFFF5A623)) { nav.unclassified() }
                        Text("${u.count} giao dịch nhập hàng chưa gán nhà cung cấp · bấm để gán ở Thu chi",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Row {
                        Text("Tổng tiền nhập hàng", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text(Format.money(rk.total), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Text("Tính giao dịch chuyển khoản đã xếp vào nhóm Nhập hàng. Thanh toán tiền mặt ở đơn nhập hàng không nằm trong báo cáo này.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RankRow(title: String, row: vn.bankmoneyspeaker.cashflow.SupplierRank, color: Color, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(Format.money(row.total), fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(3.dp)) {
            Box(Modifier.fillMaxWidth(row.bar.coerceIn(0.02f, 1f)).height(3.dp).background(color, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
fun SupplierPurchaseDetailScreen(vm: CashFlowViewModel, supplierId: Long) {
    val period by vm.supplierPeriod.collectAsState()
    val detailFlow = remember(supplierId) { vm.supplierDetail(supplierId) }
    val d by detailFlow.collectAsState(initial = null)
    val suppliers by vm.suppliers.collectAsState()
    val stats by vm.supplierStats.collectAsState()
    val supplier = suppliers.firstOrNull { it.id == supplierId }
    val st = stats[supplierId]
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(supplier?.name ?: "Nhà cung cấp #$supplierId", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            supplier?.goodsGroup?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        item { PeriodBar(period, vm::setSupplierPeriodKind, vm::shiftSupplierPeriod, vm::setSupplierCustom) }
        val dt = d ?: return@LazyColumn
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBox("Tổng tiền đã chuyển", Format.money(dt.total), DebitColor, Modifier.weight(1f))
                StatBox("Số lần chuyển", "${dt.count}", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBox("Trung bình mỗi lần", if (dt.count == 0) "—" else Format.money(dt.average), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                StatBox("Lần gần nhất", dt.last?.let { Format.money(it.amount) } ?: "Chưa có", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            }
            dt.last?.let { Text("Thanh toán gần nhất: ${Format.dateTime(it.at)}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("So sánh với kỳ trước", fontWeight = FontWeight.Bold)
                    Text(dt.change.previous.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(dt.change.text, color = when {
                        dt.change.previousTotal <= 0 -> MaterialTheme.colorScheme.onSurface
                        dt.change.diff > 0 -> DebitColor
                        dt.change.diff < 0 -> CreditColor
                        else -> MaterialTheme.colorScheme.onSurface
                    })
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Công nợ", fontWeight = FontWeight.Bold)
                    if (st == null || (st.purchased == 0L && st.openOrders == 0)) Text("Chưa có đơn nhập hàng", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else {
                        DetailLine("Còn nợ", Format.money(st.outstanding), if (st.outstanding > 0) DebitColor else CreditColor)
                        DetailLine("Đơn đang nợ", "${st.openOrders}", MaterialTheme.colorScheme.onSurface)
                        DetailLine("Tổng đơn nhập / đã trả", "${Format.money(st.purchased)} / ${Format.money(st.paid)}", MaterialTheme.colorScheme.onSurface)
                        supplier?.debtLimit?.let { DetailLine("Hạn mức công nợ", Format.money(it), MaterialTheme.colorScheme.onSurface) }
                        if (st.overLimit) Text("Vượt hạn mức công nợ", color = DebitColor, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item { Text("Giao dịch trong kỳ (${dt.count})", fontWeight = FontWeight.Bold) }
        if (dt.txs.isEmpty()) item { Text("Không có giao dịch nào trong kỳ này.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(dt.txs.size) { i ->
            val x = dt.txs[i]
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row {
                        Text("−" + Format.money(x.amount), Modifier.weight(1f), color = DebitColor, fontWeight = FontWeight.Bold)
                        Text(Format.dateTime(x.at), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(x.category.label, style = MaterialTheme.typography.bodySmall)
                    x.description?.takeIf { it.isNotBlank() }?.let { Text("ND: $it", style = MaterialTheme.typography.bodySmall, maxLines = 2) }
                }
            }
        }
    }
}


// ================================================================== Chi phí kinh doanh

@Composable
fun ExpenseReportScreen(vm: CashFlowViewModel, nav: ReportNav, personalReport: Boolean = false) {
    val st = vm.tableReport(personalReport)
    val period by st.period.collectAsState()
    val r by st.report.collectAsState()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PeriodBar(period, st::setKind, st::shift, st::setCustom) }
        val rep = r?.takeIf { it.period == period } ?: return@LazyColumn
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(if (personalReport) "Báo cáo chi tiêu cá nhân" else "Báo cáo chi phí kinh doanh", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(rep.period.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.padding(vertical = 6.dp)) {
                        Text("Khoản chi", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text("Số tiền", fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider()
                    rep.rows.forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (personalReport) nav.personalCategory(row.category.name) else nav.expenseCategory(row.category.name)
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(row.label)
                                Text(if (row.count == 0) "Chưa có giao dịch" else "${row.count} giao dịch · ${row.percent}%",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(Format.money(row.total), fontWeight = if (row.total > 0) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (row.total > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("  ›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider()
                    }
                    Row(Modifier.padding(vertical = 10.dp)) {
                        Text("Tổng", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text(Format.money(rep.total), fontWeight = FontWeight.Bold)
                    }
                    Text(rep.change.text, style = MaterialTheme.typography.bodySmall, color = when {
                        rep.change.previousTotal <= 0 || rep.change.diff == 0L -> MaterialTheme.colorScheme.onSurfaceVariant
                        rep.change.diff > 0 -> DebitColor
                        else -> CreditColor
                    })
                }
            }
        }
        if (rep.unclassifiedCount > 0) item {
            Card(Modifier.fillMaxWidth().clickable(onClick = nav.unclassified),
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${rep.unclassifiedCount} giao dịch tiền ra chưa phân loại", fontWeight = FontWeight.SemiBold)
                        Text("Tổng ${Format.money(rep.unclassifiedAmount)} · " +
                            if (personalReport) "có thể còn chi tiêu cá nhân chưa được tính" else "có thể còn chi phí chưa được tính", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("›", style = MaterialTheme.typography.headlineSmall)
                }
            }
        }
        item {
            Text(if (personalReport) "Chi tiêu cá nhân không được tính vào chi phí vận hành cửa hàng. Bấm một khoản để xem danh sách giao dịch ngân hàng."
                else "Bấm một khoản chi để xem danh sách giao dịch ngân hàng. Chỉ tính giao dịch tiền ra đã xếp vào nhóm Chi phí kinh doanh. Chi tiêu cá nhân không nằm ở đây.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ExpenseCategoryScreen(vm: CashFlowViewModel, categoryName: String, personalReport: Boolean = false) {
    val category = vn.bankmoneyspeaker.cashflow.CashCategory.of(categoryName)
    val st = vm.tableReport(personalReport)
    val period by st.period.collectAsState()
    val flow = remember(category, st) { st.transactions(category) }
    val txs by flow.collectAsState(initial = null)
    val suppliers by vm.suppliers.collectAsState()
    val names = suppliers.associate { it.id to it.name }
    var viewing by remember { mutableStateOf<vn.bankmoneyspeaker.data.db.TxWithClass?>(null) }
    var classifying by remember { mutableStateOf<vn.bankmoneyspeaker.data.db.TxWithClass?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(st.table.label(category), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        }
        item { PeriodBar(period, st::setKind, st::shift, st::setCustom) }
        val list = txs ?: return@LazyColumn
        item {
            Row {
                Text("${list.size} giao dịch", Modifier.weight(1f))
                Text(Format.money(list.sumOf { it.tx.amount }), fontWeight = FontWeight.Bold, color = DebitColor)
            }
        }
        if (list.isEmpty()) item { Text("Không có giao dịch nào của khoản này trong kỳ.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(list.size) { i ->
            val t = list[i]
            Card(Modifier.fillMaxWidth().clickable { viewing = t }) {
                Column(Modifier.padding(12.dp)) {
                    Row {
                        Text(Format.signedMoney(t.tx.amount, t.tx.type), Modifier.weight(1f), color = DebitColor, fontWeight = FontWeight.Bold)
                        Text(Format.dateTime(t.tx.receivedAt), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(vn.bankmoneyspeaker.parser.BankCatalog.displayName(t.tx.bankId) + (t.tx.accountMasked?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    t.tx.description?.takeIf { it.isNotBlank() }?.let { Text("ND: $it", style = MaterialTheme.typography.bodySmall, maxLines = 2) }
                }
            }
        }
    }
    viewing?.let { t -> TxDetailDialog(vm, t, names, onDismiss = { viewing = null }, onClassify = { viewing = null; classifying = t }) }
    classifying?.let { t -> ClassifyDialog(vm, t, onDismiss = { classifying = null }) }
}


// ================================================================== Dòng tiền kinh doanh

private val Positive = Color(0xFF1E8E3E)
private val Negative = Color(0xFFD93025)

@Composable
fun BusinessCashFlowScreen(vm: CashFlowViewModel, nav: ReportNav) {
    val period by vm.businessPeriod.collectAsState()
    val r by vm.businessCashFlow.collectAsState()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PeriodBar(period, vm::setBusinessKind, vm::shiftBusiness, vm::setBusinessCustom) }
        val rep = r?.takeIf { it.period == period } ?: return@LazyColumn
        item {
            val shape = RoundedCornerShape(16.dp)
            Column(Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).padding(16.dp)) {
                Text("Dòng tiền kinh doanh", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(rep.period.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                rep.business.forEach { v -> FlowLine(v, lineClick(v.line, nav)) }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("Dòng tiền kinh doanh ròng", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(CashFlowReports.signed(rep.businessNet), fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineMedium, color = if (rep.businessNet < 0) Negative else Positive)
                Text(vn.bankmoneyspeaker.cashflow.BusinessCashFlow.changeText(rep), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                rep.outside.forEach { v -> FlowLine(v, lineClick(v.line, nav)) }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("Dòng tiền ròng toàn bộ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(CashFlowReports.signed(rep.totalNet), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge,
                    color = if (rep.totalNet < 0) Negative else MaterialTheme.colorScheme.onSurface)
                Text("= tổng tiền vào − tổng tiền ra trên tài khoản trong kỳ", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = androidx.compose.material3.CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Công thức", fontWeight = FontWeight.Bold)
                    Text("Dòng tiền kinh doanh ròng = Thu từ bán hàng − Thanh toán nhập hàng − Chi phí kinh doanh",
                        style = MaterialTheme.typography.bodyMedium)
                    Text("Không bao gồm: chi tiêu cá nhân, chuyển tiền nội bộ, giao dịch chưa phân loại, tiền vay và trả gốc vay (theo dõi riêng), thu khác.",
                        style = MaterialTheme.typography.bodySmall)
                    Text("Lưu ý: dòng tiền kinh doanh không phải lợi nhuận. Hàng đã nhập nhưng chưa bán vẫn là hàng tồn kho.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                }
            }
        }
        item {
            Text("Bấm từng dòng để xem chi tiết. Chưa phân loại còn nhiều thì số liệu chưa đầy đủ.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun lineClick(line: vn.bankmoneyspeaker.cashflow.CashFlowLine, nav: ReportNav): (() -> Unit)? = when (line) {
    vn.bankmoneyspeaker.cashflow.CashFlowLine.SALES -> nav.timeline
    vn.bankmoneyspeaker.cashflow.CashFlowLine.PURCHASE -> nav.suppliers
    vn.bankmoneyspeaker.cashflow.CashFlowLine.EXPENSE -> nav.expenses
    vn.bankmoneyspeaker.cashflow.CashFlowLine.PERSONAL -> nav.personal
    vn.bankmoneyspeaker.cashflow.CashFlowLine.UNCLASSIFIED -> nav.unclassified
    else -> null
}

@Composable
private fun FlowLine(v: vn.bankmoneyspeaker.cashflow.LineValue, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(v.line.label)
            if (v.moneyIn > 0 && v.moneyOut > 0) Text("vào ${Format.money(v.moneyIn)} · ra ${Format.money(v.moneyOut)}",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(CashFlowReports.signed(v.net), fontWeight = FontWeight.SemiBold, color = when {
            v.net > 0 -> Positive
            v.net < 0 -> Negative
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        })
        if (onClick != null) Text("  ›", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


// ================================================================== So sánh kỳ

private val BeforeBar = Color(0xFF4F8EF7)
private val NowBar = Color(0xFF5DBB7A)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ComparisonReportScreen(vm: CashFlowViewModel) {
    val period by vm.comparePeriod.collectAsState()
    val base by vm.compareBase.collectAsState()
    val r by vm.comparison.collectAsState()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PeriodBar(period, vm::setCompareKind, vm::shiftCompare, vm::setCompareCustom) }
        item {
            androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                vn.bankmoneyspeaker.cashflow.CompareBase.entries.forEachIndexed { i, b ->
                    SegmentedButton(selected = base == b, onClick = { vm.compareBase.value = b },
                        shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, vn.bankmoneyspeaker.cashflow.CompareBase.entries.size)) {
                        Text(b.label, maxLines = 1)
                    }
                }
            }
        }
        val rep = r?.takeIf { it.current == period && it.base == base } ?: return@LazyColumn
        item {
            val shape = RoundedCornerShape(16.dp)
            Column(Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("So sánh ${rep.current.kind.label.lowercase()}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(rep.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                CompareChart(rep)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Dot(BeforeBar); Spacer(Modifier.width(4.dp)); Text(rep.previous.label, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(16.dp))
                    Dot(NowBar); Spacer(Modifier.width(4.dp)); Text(rep.current.label, style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tăng trưởng dòng tiền kinh doanh", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text(rep.growth.changeText, fontWeight = FontWeight.Bold, color = goodColor(rep.growth.good))
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.padding(bottom = 6.dp)) {
                        Text("Chỉ tiêu", Modifier.weight(1.3f), style = MaterialTheme.typography.labelMedium)
                        Text("Kỳ so sánh", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        Text("Kỳ này", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        Text("Thay đổi", Modifier.weight(0.9f), style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    HorizontalDivider()
                    rep.metrics.forEach { m ->
                        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(m.metric.label, Modifier.weight(1.3f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(million(m.before), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            Text(million(m.now), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            Text(m.compactChangeText, Modifier.weight(0.9f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold,
                                color = goodColor(m.good), textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1)
                        }
                        HorizontalDivider()
                    }
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Tỷ lệ chi phí / doanh thu", Modifier.weight(1.3f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(vn.bankmoneyspeaker.cashflow.ComparisonReport.pct(rep.expenseRatio.before), Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        Text(vn.bankmoneyspeaker.cashflow.ComparisonReport.pct(rep.expenseRatio.now), Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        val pts = rep.expenseRatio.points
                        Text(vn.bankmoneyspeaker.cashflow.ComparisonReport.points(pts).replace(" điểm %", "đ%"), Modifier.weight(0.9f),
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, maxLines = 1,
                            color = goodColor(pts?.takeIf { it != 0.0 }?.let { it < 0 }), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    Text("Số tiền tính bằng triệu đồng. Màu xanh: tốt cho cửa hàng (doanh thu, dòng tiền tăng; nhập hàng, chi phí giảm). " +
                        "Tỷ lệ chi phí thay đổi tính bằng điểm % (đ%).",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun goodColor(good: Boolean?): Color = when (good) {
    true -> Color(0xFF1E8E3E)
    false -> Color(0xFFD93025)
    null -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** 150_000_000 -> "150"; 1_250_000 -> "1,25"; −2_000_000 -> "−2". */
private fun million(v: Long): String {
    val m = v / 1_000_000.0
    val s = if (m == Math.floor(m)) "%d".format(m.toLong()) else "%.2f".format(java.util.Locale.US, m).trimEnd('0').trimEnd('.')
    return s.replace('.', ',').replace("-", "−")
}

/** Two bars per metric (before / now); negative values go below the zero line. */
@Composable
private fun CompareChart(r: vn.bankmoneyspeaker.cashflow.ComparisonResult) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall
    val values = r.metrics.flatMap { listOf(it.before, it.now) }
    val top = CashFlowTimeline.scale(maxOf(0L, values.maxOrNull() ?: 0))
    val minV = minOf(0L, values.minOrNull() ?: 0)
    val step = top.ticks[1]
    val negTicks = if (minV < 0) ((-minV + step - 1) / step).toInt() else 0
    val ticks = (-negTicks..3).map { it * step }
    val lo = ticks.first().toFloat()
    val hi = ticks.last().toFloat()
    Canvas(Modifier.fillMaxWidth().height(230.dp).semantics {
        contentDescription = "So sánh ${r.title}: " + r.metrics.joinToString("; ") { "${it.metric.label} ${Format.money(it.before)} và ${Format.money(it.now)}" }
    }) {
        val axisW = 34.dp.toPx()
        val labelH = 32.dp.toPx()
        val plotH = size.height - labelH
        fun y(v: Float) = plotH - (v - lo) / (hi - lo) * plotH
        ticks.forEach { t ->
            val yy = y(t.toFloat())
            drawLine(if (t == 0L) labelColor else grid, Offset(axisW, yy), Offset(size.width, yy), strokeWidth = if (t == 0L) 1.5f else 1f)
            val lay = measurer.measure(CashFlowTimeline.axisLabel(t, top.divisor).replace("-", "−"), style.copy(color = labelColor))
            drawText(lay, topLeft = Offset(axisW - lay.size.width - 4.dp.toPx(), yy - lay.size.height / 2))
        }
        val n = r.metrics.size
        val group = (size.width - axisW) / n
        val barW = group * 0.3f
        val radius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
        r.metrics.forEachIndexed { i, m ->
            val mid = axisW + group * i + group / 2
            fun bar(v: Long, x: Float, c: Color) {
                val y0 = y(0f)
                val y1 = y(v.toFloat())
                val topY = minOf(y0, y1)
                val h = maxOf(kotlin.math.abs(y1 - y0), if (v != 0L) 2f else 0f)
                drawRoundRect(c, Offset(x, topY), Size(barW, h), radius)
            }
            bar(m.before, mid - barW - 2.dp.toPx(), BeforeBar)
            bar(m.now, mid + 2.dp.toPx(), NowBar)
            // Wrap inside its own column so neighbouring labels never overlap.
            val lay = measurer.measure(m.metric.short, style.copy(color = labelColor, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                constraints = androidx.compose.ui.unit.Constraints(maxWidth = (group - 4.dp.toPx()).toInt().coerceAtLeast(1)))
            drawText(lay, topLeft = Offset(mid - lay.size.width / 2, plotH + 4.dp.toPx()))
        }
    }
    Text("Đơn vị: ${top.unit}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
