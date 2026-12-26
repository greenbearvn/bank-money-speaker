package vn.bankmoneyspeaker.ui.pos

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.data.db.PosSessionEntity
import vn.bankmoneyspeaker.data.db.SessionStats
import vn.bankmoneyspeaker.data.roleEnum
import vn.bankmoneyspeaker.data.statusEnum
import vn.bankmoneyspeaker.pos.Permission
import vn.bankmoneyspeaker.pos.Rbac
import vn.bankmoneyspeaker.pos.SessionStatus
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.qr.GradientButton
import vn.bankmoneyspeaker.ui.qr.OutlineAction
import vn.bankmoneyspeaker.ui.qr.TopHeader
import vn.bankmoneyspeaker.ui.settings.DesignSwitch
import vn.bankmoneyspeaker.ui.settings.RoundIconButton
import vn.bankmoneyspeaker.ui.settings.SColors
import vn.bankmoneyspeaker.ui.settings.SType
import vn.bankmoneyspeaker.ui.settings.cardBox

/*
 * "Phiên bán hàng" (tabs, time filter, search, filter sheet, load more), "Kho lưu trữ" and "Quản lý lưu trữ"
 * (design "Bán hàng — phiên"). Archiving only hides a session from the lists: orders, payments, reconciliation and
 * reports are untouched, and it can be restored at any time.
 */

private val R16 = RoundedCornerShape(16.dp)
private val R20 = RoundedCornerShape(20.dp)
private val R24 = RoundedCornerShape(24.dp)
private val Gradient = Brush.horizontalGradient(listOf(Color(0xFF1755D1), Color(0xFF183B8C)))

@Composable
private fun ClosedPill(text: String = "Đã đóng", @DrawableRes icon: Int? = null) {
    Row(Modifier.background(SColors.elevated, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(painterResource(it), null, tint = SColors.muted, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
        Text(text, style = SType.LabelMd, color = SColors.muted)
    }
}

/** One session card of the lists: status, opener, code, time, received money and transactions. */
@Composable
private fun SessionCard(
    s: PosSessionEntity, st: SessionStats?, opener: String?, archived: Boolean = false,
    onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null
) {
    val open = s.statusEnum == SessionStatus.OPEN
    Row(
        Modifier.fillMaxWidth().clip(R24).background(SColors.card)
            .border(1.dp, if (open) SColors.blue.copy(alpha = 0.5f) else SColors.border, R24)
            .clickable(onClick = onClick).padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = if (trailing != null) 4.dp else 16.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    archived -> ClosedPill("Đã lưu trữ", R.drawable.ic_inventory)
                    open -> OpenPill()
                    else -> ClosedPill()
                }
                opener?.let {
                    Spacer(Modifier.width(8.dp))
                    Text("Người mở: $it", style = SType.LabelMd, color = SColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text("Phiên ${s.code}", style = SType.TitleMd, color = SColors.text, modifier = Modifier.padding(top = 8.dp))
            Text(PosSessions.timeLine(s), style = SType.BodySm, color = SColors.muted)
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
            Text(Format.money(st?.received ?: 0), style = SType.TitleLg, color = SColors.green, maxLines = 1)
            Text("${st?.transactions ?: 0} giao dịch" + ((st?.openExceptions ?: 0).takeIf { it > 0 }?.let { " · $it cần xử lý" } ?: ""),
                style = SType.LabelMd, color = if ((st?.openExceptions ?: 0) > 0) SColors.coral else SColors.muted)
        }
        trailing?.invoke()
    }
}

// ============================================================ Phiên bán hàng

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PosSessionsScreen(vm: PosViewModel, nav: PosNav) {
    val user by vm.currentUser.collectAsState()
    val role = user?.roleEnum ?: return
    val sessions by vm.sessions.collectAsState()
    val stats by vm.sessionStats.collectAsState()
    val users by vm.users.collectAsState()
    val settings by vm.settings.collectAsState()
    val f by vm.sessionFilter.collectAsState()
    val archived = settings?.posArchivedSessions.orEmpty()
    val names = users.associate { it.id to it.name }
    val owner = Rbac.can(role, Permission.VIEW_CLOSED_SESSIONS)
    // Staff only ever see open sessions (Rbac).
    val effective = if (owner) f else f.copy(tab = SessionTab.OPEN)
    val list = PosSessions.filter(sessions, archived, effective, { names[it] }, LocalDate.now())
    var pages by remember(effective) { mutableIntStateOf(1) }
    var searching by remember { mutableStateOf(f.query.isNotEmpty()) }
    var filterSheet by remember { mutableStateOf(false) }
    var dateMenu by remember { mutableStateOf(false) }
    var openDialog by remember { mutableStateOf(false) }
    val shown = list.take(pages * PosSessions.PAGE)

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TopHeader("Phiên bán hàng", nav.back) {
                    RoundIconButton(R.drawable.ic_search, "Tìm kiếm phiên", { searching = !searching; if (!searching) vm.sessionFilter.value = f.copy(query = "") },
                        highlighted = searching)
                    if (owner) {
                        Spacer(Modifier.width(8.dp))
                        Box {
                            RoundIconButton(R.drawable.ic_tune, "Lọc phiên", { filterSheet = true }, highlighted = f.activeCount > 0)
                            if (f.activeCount > 0) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(8.dp).background(SColors.blue, CircleShape))
                        }
                    }
                }
            }
            if (searching) item {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(R20).background(SColors.elevated).border(1.dp, SColors.blue, R20).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_search), null, tint = SColors.muted)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (f.query.isEmpty()) Text("Tìm mã phiên, người mở phiên...", style = SType.BodyMd, color = SColors.muted)
                        BasicTextField(f.query, { vm.sessionFilter.value = f.copy(query = it.take(40)) }, singleLine = true,
                            textStyle = SType.BodyMd.copy(color = SColors.text), cursorBrush = SolidColor(SColors.blue),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Tìm phiên" })
                    }
                    if (f.query.isNotEmpty()) Icon(painterResource(R.drawable.ic_close), "Xóa từ khóa", tint = SColors.muted,
                        modifier = Modifier.size(22.dp).clickable { vm.sessionFilter.value = f.copy(query = "") })
                }
            }
            if (owner) item {
                // Status tabs.
                Row(Modifier.fillMaxWidth().clip(R20).background(SColors.card).border(1.dp, SColors.border, R20).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SessionTab.entries.forEach { t ->
                        val sel = f.tab == t
                        Text(t.label, style = SType.LabelLg, color = if (sel) SColors.heroText else SColors.muted, textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp).clip(R16)
                                .then(if (sel) Modifier.background(Gradient) else Modifier)
                                .clickable(role = Role.Tab) { vm.sessionFilter.value = f.copy(tab = t) }.padding(vertical = 13.dp))
                    }
                }
            }
            if (owner) item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        Row(Modifier.heightIn(min = 48.dp).clip(R20).background(SColors.elevated).border(1.dp, if (f.range != SessionRange.ALL) SColors.blue else SColors.border, R20)
                            .clickable { dateMenu = true }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_calendar), null, tint = SColors.blue, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(f.range.label, style = SType.LabelLg, color = SColors.text)
                            Icon(painterResource(R.drawable.ic_expand_more), null, tint = SColors.muted)
                        }
                        DropdownMenu(dateMenu, { dateMenu = false }, containerColor = SColors.elevated) {
                            SessionRange.entries.forEach { r ->
                                DropdownMenuItem(text = { Text(r.label, style = SType.LabelLg, color = if (r == f.range) SColors.blue else SColors.text) },
                                    onClick = { dateMenu = false; vm.sessionFilter.value = f.copy(range = r) })
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.heightIn(min = 48.dp).clip(R20).background(SColors.card).border(1.dp, SColors.border, R20)
                        .clickable(onClick = nav.archive).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_inventory), null, tint = SColors.blue, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kho lưu trữ" + if (archived.isNotEmpty()) " (${archived.size})" else "", style = SType.LabelLg, color = SColors.text)
                    }
                }
            }
            if (list.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(top = 24.dp).cardBox(R24).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(56.dp).background(SColors.elevated, R20), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_search_off), null, tint = SColors.blue, modifier = Modifier.size(30.dp))
                    }
                    Text("Không tìm thấy phiên", style = SType.TitleLg, color = SColors.text)
                    Text(if (sessions.isEmpty()) "Chưa có phiên bán hàng nào." else "Thử thay đổi từ khóa hoặc bộ lọc.", style = SType.BodyMd, color = SColors.muted, textAlign = TextAlign.Center)
                    if (effective != SessionFilter(tab = effective.tab)) OutlineAction("Xóa bộ lọc", null, Modifier.padding(top = 8.dp)) {
                        vm.sessionFilter.value = SessionFilter(tab = f.tab)
                    }
                }
            }
            items(shown, key = { it.id }) { s -> SessionCard(s, stats[s.id], names[s.openedBy], onClick = { nav.session(s.id) }) }
            if (list.isNotEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Đã hiển thị ${shown.size}/${list.size} phiên", style = SType.BodySm, color = SColors.muted)
                    if (shown.size < list.size) OutlineAction("Tải thêm", null, Modifier.fillMaxWidth()) { pages++ }
                }
            }
        }
        if (Rbac.can(role, Permission.MANAGE_SESSIONS)) Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
            Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { GradientButton("Mở phiên mới", { openDialog = true }, icon = R.drawable.ic_add_circle) }
        }
    }

    if (filterSheet) {
        var range by remember { mutableStateOf(f.range) }
        var tab by remember { mutableStateOf(f.tab) }
        var opener by remember { mutableStateOf(f.openerId) }
        ModalBottomSheet(onDismissRequest = { filterSheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Lọc phiên bán hàng", Modifier.weight(1f), style = SType.TitleLg, color = SColors.text)
                    RoundIconButton(R.drawable.ic_close, "Đóng bộ lọc", { filterSheet = false })
                }
                FilterGroup("Khoảng thời gian") {
                    SessionRange.entries.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { r -> Choice(r.label, range == r, Modifier.weight(1f)) { range = r } }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                FilterGroup("Trạng thái") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SessionTab.entries.forEach { t -> Choice(t.label, tab == t, Modifier.weight(1f)) { tab = t } } }
                }
                FilterGroup("Người mở phiên") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice("Tất cả nhân viên", opener == null) { opener = null }
                        users.forEach { u -> Choice("${u.name} (${u.roleEnum.label})", opener == u.id) { opener = u.id } }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlineAction("Đặt lại", null, Modifier.weight(1f)) { range = SessionRange.ALL; tab = SessionTab.ALL; opener = null }
                    GradientButton("Áp dụng", { vm.sessionFilter.value = f.copy(range = range, tab = tab, openerId = opener); filterSheet = false }, Modifier.weight(1f))
                }
            }
        }
    }
    if (openDialog) OpenSessionDialog(vm, nav) { openDialog = false }
}

@Composable
private fun FilterGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = SType.LabelLg, color = SColors.text)
        content()
    }
}

@Composable
private fun Choice(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(text, style = SType.LabelLg, color = if (selected) SColors.text else SColors.muted, textAlign = TextAlign.Center,
        modifier = modifier.heightIn(min = 48.dp).clip(R20).background(SColors.elevated)
            .border(1.dp, if (selected) SColors.blue else SColors.border, R20)
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp, vertical = 15.dp))
}

// ============================================================ Kho lưu trữ

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosArchiveScreen(vm: PosViewModel, nav: PosNav) {
    val sessions by vm.sessions.collectAsState()
    val stats by vm.sessionStats.collectAsState()
    val users by vm.users.collectAsState()
    val settings by vm.settings.collectAsState()
    val archived = settings?.posArchivedSessions.orEmpty()
    val names = users.associate { it.id to it.name }
    var q by remember { mutableStateOf("") }
    var year by remember { mutableStateOf<Int?>(null) }
    var yearMenu by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<PosSessionEntity?>(null) }
    var restoring by remember { mutableStateOf<PosSessionEntity?>(null) }
    val groups = PosSessions.archiveGroups(sessions, archived, q, year)
    val years = PosSessions.archiveYears(sessions, archived)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(R.drawable.ic_arrow_back, "Quay lại", nav.back)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Kho lưu trữ", style = SType.HeadlineMd.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = SColors.text)
                    Text("Tra cứu các phiên bán hàng đã lưu trữ.", style = SType.BodySm, color = SColors.muted)
                }
            }
        }
        if (archived.isNotEmpty()) item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(R20).background(SColors.elevated).border(1.dp, SColors.border, R20).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_search), null, tint = SColors.muted)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (q.isEmpty()) Text("Tìm mã phiên đã lưu trữ...", style = SType.BodyMd, color = SColors.muted)
                        BasicTextField(q, { q = it.take(20) }, singleLine = true, textStyle = SType.BodyMd.copy(color = SColors.text), cursorBrush = SolidColor(SColors.blue),
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Tìm mã phiên đã lưu trữ" })
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box {
                    Row(Modifier.heightIn(min = 48.dp).clip(R20).background(SColors.elevated).border(1.dp, if (year != null) SColors.blue else SColors.border, R20)
                        .clickable { yearMenu = true }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_calendar), null, tint = SColors.blue, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(year?.toString() ?: "Tất cả", style = SType.LabelLg, color = SColors.text)
                    }
                    DropdownMenu(yearMenu, { yearMenu = false }, containerColor = SColors.elevated) {
                        DropdownMenuItem(text = { Text("Tất cả các năm", style = SType.LabelLg, color = SColors.text) }, onClick = { year = null; yearMenu = false })
                        years.forEach { y -> DropdownMenuItem(text = { Text("$y", style = SType.LabelLg, color = SColors.text) }, onClick = { year = y; yearMenu = false }) }
                    }
                }
            }
        }
        if (groups.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(top = 24.dp).cardBox(R24).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(56.dp).background(SColors.elevated, R20), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_inventory), null, tint = SColors.blue, modifier = Modifier.size(30.dp))
                }
                Text(if (archived.isEmpty()) "Chưa có phiên lưu trữ" else "Không tìm thấy phiên", style = SType.TitleLg, color = SColors.text)
                Text(if (archived.isEmpty()) "Các phiên đã đóng và đối soát xong có thể chuyển vào đây để danh sách chính gọn gàng. Vào Cài đặt bán hàng › Quản lý lưu trữ phiên."
                    else "Thử mã phiên khác hoặc chọn năm khác.", style = SType.BodyMd, color = SColors.muted, textAlign = TextAlign.Center)
            }
        }
        groups.forEach { (month, list) ->
            item(key = "m$month") {
                Text(PosSessions.monthLabel(month).uppercase(), style = SType.LabelLg.copy(letterSpacing = 0.8.sp), color = SColors.muted,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            }
            items(list, key = { it.id }) { s ->
                SessionCard(s, stats[s.id], names[s.openedBy], archived = true, onClick = { nav.session(s.id) }) {
                    Box(Modifier.size(48.dp).clip(R16).clickable(role = Role.Button) { menuFor = s }.semantics { contentDescription = "Tùy chọn phiên ${s.code}" },
                        contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_more_vert), null, tint = SColors.muted) }
                }
            }
        }
    }

    menuFor?.let { s ->
        ModalBottomSheet(onDismissRequest = { menuFor = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Phiên ${s.code}", Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
                    RoundIconButton(R.drawable.ic_close, "Đóng", { menuFor = null })
                }
                SheetAction(R.drawable.ic_visibility, "Xem chi tiết") { menuFor = null; nav.session(s.id) }
                SheetAction(R.drawable.ic_unarchive, "Khôi phục khỏi lưu trữ") { menuFor = null; restoring = s }
            }
        }
    }
    restoring?.let { s ->
        AlertDialog(
            onDismissRequest = { restoring = null },
            icon = { Icon(painterResource(R.drawable.ic_unarchive), null, tint = SColors.blue) },
            title = { Text("Khôi phục phiên?") },
            text = { Text("Phiên ${s.code} sẽ được đưa trở lại danh sách Phiên bán hàng để tiếp tục tra cứu trực tiếp.") },
            confirmButton = { TextButton(onClick = { restoring = null; vm.restore(s.id, s.code) }) { Text("Khôi phục") } },
            dismissButton = { TextButton(onClick = { restoring = null }) { Text("Hủy") } }
        )
    }
}

@Composable
private fun SheetAction(@DrawableRes icon: Int, text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(R20).background(SColors.elevated).border(1.dp, SColors.border, R20)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, tint = SColors.blue)
        Spacer(Modifier.width(12.dp))
        Text(text, style = SType.TitleMd, color = SColors.text)
    }
}

// ============================================================ Quản lý lưu trữ

@Composable
fun PosArchiveSettingsScreen(vm: PosViewModel, nav: PosNav) {
    val settings by vm.settings.collectAsState()
    val sessions by vm.sessions.collectAsState()
    val stats by vm.sessionStats.collectAsState()
    val s = settings ?: return
    var enabled by remember(s.posAutoArchive) { mutableStateOf(s.posAutoArchive) }
    var days by remember(s.posAutoArchiveDays) { mutableIntStateOf(s.posAutoArchiveDays) }
    var custom by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val dirty = enabled != s.posAutoArchive || days != s.posAutoArchiveDays
    val back = vn.bankmoneyspeaker.ui.settings.rememberGuardedBack(dirty, nav.back)
    val candidates = PosSessions.archiveCandidates(sessions, stats, s.posArchivedSessions)
    val waiting = sessions.count { it.statusEnum == SessionStatus.CLOSED && it.id !in s.posArchivedSessions } - candidates.size
    LaunchedEffect(saved) { if (saved) { kotlinx.coroutines.delay(2000); saved = false } }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(R.drawable.ic_arrow_back, "Quay lại", back)
                Spacer(Modifier.width(12.dp))
                Text("Quản lý lưu trữ", Modifier.weight(1f), style = SType.HeadlineMd.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = SColors.text)
                Text("Chủ cửa hàng", style = SType.LabelMd, color = SColors.text,
                    modifier = Modifier.background(SColors.elevated, CircleShape).border(1.dp, SColors.border, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp))
            }
            if (saved) Row(Modifier.fillMaxWidth().background(SColors.greenContainer, R20).border(1.dp, SColors.green, R20).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_check_circle), null, tint = SColors.green)
                Spacer(Modifier.width(8.dp))
                Text("Đã lưu cài đặt lưu trữ tự động.", style = SType.LabelLg, color = SColors.text)
            }
            // Auto archive.
            Column(Modifier.fillMaxWidth().cardBox(R24).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(role = Role.Switch) { enabled = !enabled }) {
                    Column(Modifier.weight(1f)) {
                        Text("Tự động lưu trữ", style = SType.TitleMd, color = SColors.text)
                        Text("Chuyển các phiên cũ vào kho lưu trữ để danh sách bán hàng luôn gọn nhẹ.", style = SType.BodySm, color = SColors.muted)
                    }
                    Spacer(Modifier.width(12.dp))
                    DesignSwitch(enabled, { enabled = it }, description = "Tự động lưu trữ")
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                Text("Thời gian lưu trữ tự động", style = SType.LabelLg, color = if (enabled) SColors.text else SColors.muted)
                PosSessions.ARCHIVE_PRESETS.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { d -> Choice("Sau $d ngày", enabled && days == d, Modifier.weight(1f)) { enabled = true; days = d } }
                    }
                }
                val isCustom = days !in PosSessions.ARCHIVE_PRESETS
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(R20).background(SColors.elevated)
                    .border(1.dp, if (enabled && isCustom) SColors.blue else SColors.border, R20).clickable { custom = true }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isCustom) "Tùy chỉnh: sau $days ngày" else "Tùy chỉnh số ngày", Modifier.weight(1f), style = SType.LabelLg,
                        color = if (enabled && isCustom) SColors.text else SColors.muted)
                    Icon(painterResource(R.drawable.ic_tune), null, tint = SColors.muted, modifier = Modifier.size(20.dp))
                }
                Text(if (enabled) "Phiên đã đóng quá $days ngày và đủ điều kiện sẽ tự chuyển vào kho lưu trữ khi mở app."
                    else "Đang tắt: phiên chỉ vào kho khi bạn bấm \"Lưu trữ ngay\".", style = SType.BodySm, color = SColors.muted)
            }
            // Safety notes.
            Column(Modifier.fillMaxWidth().cardBox(R24).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Note(R.drawable.ic_verified_user, "Điều kiện lưu trữ an toàn",
                    "Chỉ lưu trữ phiên đã đóng, không còn giao dịch cần xử lý và không còn đơn chờ thanh toán.")
                Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                Note(R.drawable.ic_analytics, "Toàn vẹn dữ liệu báo cáo",
                    "Lưu trữ không xóa giao dịch, đơn hàng, không làm thay đổi báo cáo. Tiền đến muộn vẫn được đối soát. Có thể khôi phục bất kỳ lúc nào.")
            }
            // Manual archive.
            Column(Modifier.fillMaxWidth().cardBox(R24).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text("Lưu trữ thủ công ngay", style = SType.TitleMd, color = SColors.text)
                    Text(if (candidates.isEmpty()) "Hiện không có phiên đã đóng nào đủ điều kiện." else "Hiện có ${candidates.size} phiên đã đóng đủ điều kiện chuyển vào kho lưu trữ." +
                        if (waiting > 0) " $waiting phiên còn việc cần xử lý nên chưa lưu trữ được." else "", style = SType.BodySm, color = SColors.muted)
                }
                OutlineAction("Lưu trữ ngay", R.drawable.ic_archive, Modifier.fillMaxWidth(), enabled = candidates.isNotEmpty()) { confirm = true }
            }
            Spacer(Modifier.size(4.dp))
        }
        vn.bankmoneyspeaker.ui.settings.SaveBar(dirty, onSave = { vm.saveArchiveSettings(enabled, days) { saved = true } }, label = "Lưu cài đặt")
    }

    if (custom) {
        var text by remember { mutableStateOf(days.toString()) }
        val v = text.toIntOrNull()
        AlertDialog(
            onDismissRequest = { custom = false },
            title = { Text("Tùy chỉnh số ngày") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Phiên đã đóng quá số ngày này sẽ được tự động lưu trữ.")
                    OutlinedTextField(text, { text = it.filter(Char::isDigit).take(4) }, singleLine = true, label = { Text("Số ngày") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = v == null || !PosSessions.validDays(v),
                        supportingText = { Text("Từ ${PosSessions.MIN_ARCHIVE_DAYS} đến ${PosSessions.MAX_ARCHIVE_DAYS} ngày") })
                }
            },
            confirmButton = { TextButton(enabled = v != null && PosSessions.validDays(v), onClick = { days = v!!; enabled = true; custom = false }) { Text("Chọn") } },
            dismissButton = { TextButton(onClick = { custom = false }) { Text("Hủy") } }
        )
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        icon = { Icon(painterResource(R.drawable.ic_archive), null, tint = SColors.blue) },
        title = { Text("Lưu trữ ${candidates.size} phiên ngay?") },
        text = { Text("Các phiên đủ điều kiện sẽ chuyển vào Kho lưu trữ. Bạn vẫn có thể xem lại hoặc khôi phục bất kỳ lúc nào.") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.archive(candidates.map { it.id }) }) { Text("Xác nhận") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Hủy") } }
    )
}

@Composable
private fun Note(@DrawableRes icon: Int, title: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(painterResource(icon), null, tint = SColors.blue, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = SType.LabelLg, color = SColors.text)
            Text(text, style = SType.BodySm, color = SColors.muted)
        }
    }
}
