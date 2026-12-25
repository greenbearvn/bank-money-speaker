package vn.bankmoneyspeaker.ui.settings

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.domain.QuietHours
import vn.bankmoneyspeaker.ui.theme.ThemeMode

// ================================================================== Loa Bluetooth

/**
 * Android always plays media through the connected Bluetooth speaker and falls back to the phone speaker on its own;
 * third-party apps cannot pick the output, list or connect paired speakers without extra permissions. So this screen
 * shows the real output, opens the system Bluetooth settings and keeps the options the app does control.
 */
@Composable
fun BluetoothScreen(nav: SettingsNav, vm: SettingsViewModel = viewModel()) = WithSettings(vm) { s ->
    val output by vm.audioOutput.collectAsStateWithLifecycle()
    var testing by remember { mutableStateOf(false) }
    var refreshed by remember { mutableIntStateOf(0) }
    LaunchedEffect(refreshed) { vm.refreshAudioOutput() }
    LaunchedEffect(testing) { if (testing) { kotlinx.coroutines.delay(1800); testing = false } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SubHeader("Loa Bluetooth", nav.back)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Thiết bị đang phát", Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable { refreshed++ }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_refresh), null, tint = SColors.blue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Kiểm tra lại", style = SType.LabelLg, color = SColors.text)
                }
            }
            HeroCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).background(Color(0xFF151F32), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        Icon(painterResource(if (output.isBluetooth) R.drawable.ic_bluetooth else R.drawable.ic_speaker), null,
                            tint = Color(0xFF397BFF), modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (output.isBluetooth) output.name ?: "Loa Bluetooth" else output.label, style = SType.TitleLg, color = SColors.heroText)
                        if (output.isBluetooth) StatusPill("Đã kết nối", Color(0xFF29D9A0), Color(0xFF103D34))
                        else StatusPill("Chưa có loa Bluetooth", Color(0xFF9AAAC1), Color(0xFF1D2A40))
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF293750)))
                SwitchLine("Đánh thức loa trước khi đọc", "Phát 0,7 giây im lặng để loa kịp bật, không mất chữ đầu \"Bạn vừa…\"",
                    s.bluetoothWake, vm::setBluetoothWake, titleColor = SColors.heroText, subtitleColor = SColors.heroText.copy(alpha = 0.85f))
                PrimaryButton(if (testing) "Đang phát thử âm thanh..." else "Phát thử âm thanh", {
                    testing = true; vm.previewVoice(s.ttsPitch)
                }, icon = R.drawable.ic_volume_up, container = Color(0xFF151F32), content = SColors.heroText)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("Kết nối loa")
            GroupCard(listOf {
                NavRow(R.drawable.ic_bluetooth, SColors.blue, if (output.isBluetooth) "Đổi loa Bluetooth" else "Kết nối loa Bluetooth",
                    "Ghép nối và kết nối trong Cài đặt Bluetooth của máy", vm::openBluetoothSettings)
            })
        }
        Row(Modifier.fillMaxWidth().cardBox().padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(painterResource(R.drawable.ic_info), null, tint = SColors.blue)
            Spacer(Modifier.width(12.dp))
            Text("Khi điện thoại đã kết nối loa Bluetooth, tiếng báo tự phát qua loa đó. Nếu loa bị ngắt kết nối hoặc hết pin, " +
                "ứng dụng tự phát qua loa điện thoại để không bỏ sót giao dịch. Không cần cấp thêm quyền.",
                style = SType.BodySm, color = SColors.muted)
        }
    }
}

// ================================================================== Giờ im lặng

@Composable
fun QuietScreen(nav: SettingsNav, vm: SettingsViewModel = viewModel()) = WithSettings(vm) { s ->
    var on by remember(s.quietEnabled) { mutableStateOf(s.quietEnabled) }
    var start by remember(s.quietStart) { mutableIntStateOf(s.quietStart) }
    var end by remember(s.quietEnd) { mutableIntStateOf(s.quietEnd) }
    var days by remember(s.quietDays) { mutableStateOf(s.quietDays) }
    var vibrate by remember(s.quietVibrate) { mutableStateOf(s.quietVibrate) }
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = start, false = end
    val dirty = on != s.quietEnabled || start != s.quietStart || end != s.quietEnd || days != s.quietDays || vibrate != s.quietVibrate
    val back = rememberGuardedBack(dirty, nav.back)
    val context = LocalContext.current

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SubHeader("Giờ im lặng", back)
            Column(Modifier.fillMaxWidth().cardBox()) {
                SwitchLine("Bật giờ im lặng", "Tự động tắt tiếng vào khung giờ đã chọn", on, { on = it }, icon = R.drawable.ic_dark_mode)
            }
            Column(Modifier.alpha(if (on) 1f else 0.5f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Khung giờ áp dụng")
                    GroupCard(listOf(
                        { ValueRow("Giờ bắt đầu", QuietHours.format(start), { picking = true }, "Bắt đầu tạm ngưng đọc thông báo",
                            R.drawable.ic_dark_mode, SColors.blue, SType.TitleLg) },
                        { ValueRow("Giờ kết thúc", QuietHours.format(end), { picking = false }, "Mở lại loa báo tiền",
                            R.drawable.ic_sun, SColors.amber, SType.TitleLg) }
                    ))
                    when {
                        start == end -> Text("Giờ bắt đầu trùng giờ kết thúc: không có giờ im lặng.", style = SType.BodySm, color = SColors.coral)
                        start > end -> Text("Khoảng qua nửa đêm: tính theo ngày bắt đầu (vd 22:00 thứ Sáu → ${QuietHours.format(end)} thứ Bảy).",
                            style = SType.BodySm, color = SColors.muted)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Lặp lại hàng tuần")
                    Row(Modifier.fillMaxWidth().cardBox().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEachIndexed { i, label ->
                            val d = i + 1
                            val sel = d in days
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(if (sel) SColors.heroStart else SColors.elevated)
                                    .border(1.dp, if (sel) SColors.blue else SColors.border, CircleShape)
                                    .clickable(role = Role.Checkbox) { days = if (sel) days - d else days + d }
                                    .semantics { this.selected = sel; contentDescription = if (d == 7) "Chủ nhật" else "Thứ ${d + 1}" },
                                contentAlignment = Alignment.Center
                            ) { Text(label, style = SType.LabelMd, color = if (sel) SColors.heroText else SColors.muted) }
                        }
                    }
                    Text(QuietHours.daysLabel(days), style = SType.BodySm, color = if (days.isEmpty()) SColors.coral else SColors.muted)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Khi có giao dịch mới")
                    GroupCard(listOf(
                        { SwitchLine("Vẫn lưu lịch sử giao dịch", "Luôn bật: tiền vào trong giờ im lặng vẫn được ghi đầy đủ", true, {}, enabled = false) },
                        { SwitchLine("Rung nhẹ khi nhận tiền", "Báo rung điện thoại thay cho phát âm thanh", vibrate, { vibrate = it }) }
                    ))
                }
            }
        }
        SaveBar(dirty, {
            vm.saveQuiet(on, start, end, days, vibrate)
            Toast.makeText(context, "Đã lưu giờ im lặng", Toast.LENGTH_SHORT).show()
        })
    }
    picking?.let { isStart ->
        TimeSheet(if (isStart) "Chọn giờ bắt đầu" else "Chọn giờ kết thúc", if (isStart) start else end, { picking = null }) { m ->
            if (isStart) start = m else end = m
            picking = null
        }
    }
}

/** Hour / minute steppers in a bottom sheet (design "Chọn giờ bắt đầu"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeSheet(title: String, initial: Int, onDismiss: () -> Unit, onDone: (Int) -> Unit) {
    var h by remember { mutableIntStateOf(initial / 60) }
    var m by remember { mutableIntStateOf(initial % 60) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                RoundIconButton(R.drawable.ic_close, "Đóng", onDismiss)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stepper("Giờ", "%02d".format(h), Modifier.weight(1f), { h = (h + 23) % 24 }, { h = (h + 1) % 24 })
                Stepper("Phút", "%02d".format(m), Modifier.weight(1f), { m = (m + 55) % 60 }, { m = (m + 5) % 60 })
            }
            PrimaryButton("Xong", { onDone(h * 60 + m) })
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, modifier: Modifier, onMinus: () -> Unit, onPlus: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(SColors.elevated).border(1.dp, SColors.border, RoundedCornerShape(20.dp)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = SType.LabelMd, color = SColors.muted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StepButton(R.drawable.ic_remove, "Giảm $label", onMinus)
            Text(value, style = SType.DisplaySm, color = SColors.text)
            StepButton(R.drawable.ic_add, "Tăng $label", onPlus)
        }
    }
}

@Composable
private fun StepButton(icon: Int, description: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(SColors.card).border(1.dp, SColors.border, RoundedCornerShape(12.dp))
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, tint = SColors.text, modifier = Modifier.size(20.dp))
    }
}

// ================================================================== Giao diện

@Composable
fun ThemeScreen(nav: SettingsNav, vm: SettingsViewModel = viewModel()) = WithSettings(vm) { s ->
    var mode by remember(s.themeMode) { mutableStateOf(ThemeMode.fromName(s.themeMode)) }
    var darkStart by remember(s.darkStart) { mutableIntStateOf(s.darkStart) }
    var darkEnd by remember(s.darkEnd) { mutableIntStateOf(s.darkEnd) }
    var dynamic by remember(s.dynamicColor) { mutableStateOf(s.dynamicColor) }
    var picking by remember { mutableStateOf<Boolean?>(null) }
    val dirty = mode != ThemeMode.fromName(s.themeMode) || darkStart != s.darkStart || darkEnd != s.darkEnd || dynamic != s.dynamicColor
    val back = rememberGuardedBack(dirty, nav.back)
    val context = LocalContext.current

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SubHeader("Giao diện", back)
            SectionTitle("Chế độ hiển thị")
            val cards = listOf(
                Triple(ThemeMode.DARK, "Chế độ tối", "Mặc định"), Triple(ThemeMode.LIGHT, "Chế độ sáng", "Rõ ngoài trời"),
                Triple(ThemeMode.SYSTEM, "Theo hệ thống", "Đồng bộ máy"), Triple(ThemeMode.AUTO_TIME, "Theo lịch hẹn", "Tự đổi sáng/tối")
            )
            cards.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (m, title, sub) -> ThemeCard(m, title, sub, m == mode, darkStart, darkEnd, Modifier.weight(1f)) { mode = m } }
                }
            }
            if (mode == ThemeMode.AUTO_TIME) GroupCard(listOf(
                { ValueRow("Chuyển sang tối lúc", QuietHours.format(darkStart), { picking = true }, icon = R.drawable.ic_dark_mode, valueStyle = SType.TitleMd) },
                { ValueRow("Chuyển sang sáng lúc", QuietHours.format(darkEnd), { picking = false }, icon = R.drawable.ic_sun,
                    iconTint = SColors.amber, valueStyle = SType.TitleMd) }
            ))
            if (mode == ThemeMode.AUTO_TIME && darkStart == darkEnd) Text("Hai giờ trùng nhau: giao diện luôn sáng.", style = SType.BodySm, color = SColors.coral)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SectionTitle("Tùy chỉnh màu sắc")
                Column(Modifier.fillMaxWidth().cardBox()) {
                    SwitchLine("Màu theo hình nền", "Đồng bộ màu nhấn theo giao diện điện thoại (tắt = màu xanh navy của app)", dynamic,
                        { dynamic = it }, icon = R.drawable.ic_palette)
                }
            }
        }
        SaveBar(dirty, {
            vm.saveTheme(mode.name, darkStart, darkEnd, dynamic)
            Toast.makeText(context, "Đã áp dụng giao diện", Toast.LENGTH_SHORT).show()
        })
    }
    picking?.let { isStart ->
        TimeSheet(if (isStart) "Chuyển sang tối lúc" else "Chuyển sang sáng lúc", if (isStart) darkStart else darkEnd, { picking = null }) { m ->
            if (isStart) darkStart = m else darkEnd = m
            picking = null
        }
    }
}

@Composable
private fun ThemeCard(mode: ThemeMode, title: String, sub: String, selected: Boolean, darkStart: Int, darkEnd: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val navy = Color(0xFF0B1220); val card = Color(0xFF151F32); val elevated = Color(0xFF1D2A40); val light = Color(0xFFF4F7FC)
    Column(
        modifier.clip(shape).background(SColors.card).border(if (selected) 2.dp else 1.dp, if (selected) SColors.blue else SColors.border, shape)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { this.selected = selected }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val pv = Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, Color(0xFF293750), RoundedCornerShape(16.dp))
        when (mode) {
            ThemeMode.DARK -> MiniPreview(pv.background(navy), Color(0xFF397BFF), card, elevated)
            ThemeMode.LIGHT -> MiniPreview(pv.background(light), Color(0xFF1755D1), Color(0xFF9AAAC1), Color(0xFF293750).copy(alpha = 0.4f))
            ThemeMode.SYSTEM -> Row(pv) {
                MiniPreview(Modifier.weight(1f).height(96.dp).background(navy), Color(0xFF397BFF), card, elevated, dot = false)
                MiniPreview(Modifier.weight(1f).height(96.dp).background(light), Color(0xFF1755D1), Color(0xFF9AAAC1), Color(0xFFCBD5E1), dot = false)
            }
            ThemeMode.AUTO_TIME -> Column(pv.background(elevated), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(painterResource(R.drawable.ic_schedule), null, tint = Color(0xFFF59E0B), modifier = Modifier.size(28.dp))
                Text("${QuietHours.format(darkStart)} · ${QuietHours.format(darkEnd)}", style = SType.LabelMd, color = Color(0xFFF4F7FC))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = SType.TitleMd, color = SColors.text)
                Text(sub, style = SType.BodySm, color = SColors.muted)
            }
            Icon(painterResource(if (selected) R.drawable.ic_check_circle else R.drawable.ic_radio_off), null,
                tint = if (selected) SColors.blue else SColors.muted)
        }
    }
}

@Composable
private fun MiniPreview(modifier: Modifier, accent: Color, bar1: Color, bar2: Color, dot: Boolean = true) {
    Column(modifier.padding(8.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.width(32.dp).height(8.dp).background(accent, CircleShape))
            if (dot) Box(Modifier.size(12.dp).background(Color(0xFF29D9A0), CircleShape))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.fillMaxWidth().height(16.dp).background(bar1, RoundedCornerShape(4.dp)))
            Box(Modifier.fillMaxWidth(0.66f).height(12.dp).background(bar2, RoundedCornerShape(4.dp)))
        }
    }
}

// ================================================================== Quản lý dữ liệu

@Composable
fun DataScreen(nav: SettingsNav, vm: SettingsViewModel = viewModel()) = WithSettings(vm) { s ->
    val context = LocalContext.current
    val count by vm.transactionCount.collectAsStateWithLifecycle()
    var storage by remember { mutableStateOf(vm.storage()) }
    LaunchedEffect(count) { storage = vm.storage() }
    var confirmDelete by remember { mutableStateOf(false) }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    val now = { java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportVoice(uri) { ok -> backupStatus = if (ok) "Đã sao lưu thành công lúc ${now()}" else "Sao lưu không thành công" }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importVoice(uri) { ok ->
            backupStatus = if (ok) "Đã khôi phục cài đặt giọng đọc lúc ${now()}" else "Tệp không phải bản sao lưu giọng đọc của app"
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SubHeader("Quản lý dữ liệu", nav.back)
        SectionTitle("Dung lượng lưu trữ")
        Column(Modifier.fillMaxWidth().cardBox().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(R.drawable.ic_storage, SColors.blue, 48)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Tổng dữ liệu trên máy", style = SType.BodySm, color = SColors.muted)
                    Text(SettingsText.bytes(storage.total), style = SType.DisplaySm, color = SColors.text)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Giao dịch đã lưu", style = SType.BodySm, color = SColors.muted)
                    Text("${SettingsText.count(count)} giao dịch", style = SType.TitleMd, color = SColors.text)
                }
                Column(Modifier.weight(1f)) {
                    Text("Cài đặt & mẫu câu", style = SType.BodySm, color = SColors.muted)
                    Text(SettingsText.bytes(storage.settings), style = SType.TitleMd, color = SColors.text)
                }
            }
        }
        SectionTitle("Lịch sử & sao lưu")
        GroupCard(listOf(
            { NavRow(R.drawable.ic_history, SColors.blue, "Xem lịch sử giao dịch", "Kiểm tra lại toàn bộ giao dịch đã ghi nhận", nav.history) },
            { NavRow(R.drawable.ic_cloud_upload, SColors.green, "Sao lưu cài đặt giọng đọc", backupStatus ?: "Lưu giọng, tốc độ, mẫu câu ra một tệp trên máy") {
                exportLauncher.launch("loa-bao-tien-giong-doc-${LocalDate.now()}.json")
            } },
            { NavRow(R.drawable.ic_cloud_download, SColors.blue, "Khôi phục cài đặt giọng đọc", "Chọn tệp đã sao lưu trước đó") {
                importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            } }
        ))
        SectionTitle("Vùng nguy hiểm", SColors.coral)
        Column(Modifier.fillMaxWidth().clip(CardShape).background(SColors.coralContainer).border(1.dp, SColors.coral, CardShape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(painterResource(R.drawable.ic_warning), null, tint = SColors.coral)
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Xóa toàn bộ lịch sử giao dịch", style = SType.TitleMd, color = SColors.text)
                    Text("Thao tác này sẽ xóa vĩnh viễn toàn bộ danh sách giao dịch đã lưu trên thiết bị (kèm phân loại thu chi của chúng) và không thể khôi phục.",
                        style = SType.BodySm, color = SColors.muted)
                }
            }
            PrimaryButton("Xóa toàn bộ lịch sử", { confirmDelete = true }, enabled = count > 0, icon = R.drawable.ic_delete,
                container = SColors.coral, content = SColors.navy)
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        icon = { Icon(painterResource(R.drawable.ic_delete), null, tint = SColors.coral) },
        title = { Text("Xóa toàn bộ lịch sử?") },
        text = { Text("Bạn chắc chắn muốn xóa toàn bộ ${SettingsText.count(count)} giao dịch đã lưu? Dữ liệu sau khi xóa sẽ không thể khôi phục lại.") },
        confirmButton = {
            TextButton(onClick = {
                vm.clearHistory(); confirmDelete = false
                Toast.makeText(context, "Đã xóa toàn bộ lịch sử", Toast.LENGTH_SHORT).show()
            }) { Text("Xóa vĩnh viễn", color = SColors.coral) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Hủy") } }
    )
}
