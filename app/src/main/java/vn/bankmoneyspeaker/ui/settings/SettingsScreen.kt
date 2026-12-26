package vn.bankmoneyspeaker.ui.settings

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.parser.BankConfig
import vn.bankmoneyspeaker.sms.SmsFeature
import vn.bankmoneyspeaker.ui.theme.ThemeMode

/** Routes of the settings screens (design "Loa Báo Tiền — Cài đặt" and its sub-screens). */
object SettingsRoutes {
    const val HOME = "settings"
    const val SOURCE = "settings/source"
    const val VOICE = "settings/voice"
    const val TEMPLATES = "settings/templates"
    const val BLUETOOTH = "settings/bluetooth"
    const val QUIET = "settings/quiet"
    const val THEME = "settings/theme"
    const val DATA = "settings/data"
}

class SettingsNav(val open: (String) -> Unit, val back: () -> Unit, val history: () -> Unit)

/** Shows the spinner until settings are loaded, then [content]. */
@Composable
internal fun WithSettings(vm: SettingsViewModel, content: @Composable (AppSettings) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings
    if (s == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    else content(s)
}

// ================================================================== Cài đặt (home)

/** One row of the home list, also used by the search. */
private class HomeRow(val group: String, val icon: Int, val tint: @Composable () -> androidx.compose.ui.graphics.Color,
                      val title: String, val subtitle: String, val keywords: String, val route: String)

@Composable
fun SettingsScreen(nav: SettingsNav, vm: SettingsViewModel = viewModel()) = WithSettings(vm) { s ->
    val output by vm.audioOutput.collectAsStateWithLifecycle()
    val voices by vm.voices.collectAsStateWithLifecycle()
    val txCount by vm.transactionCount.collectAsStateWithLifecycle()
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.refreshAudioOutput() }

    val voiceLabel = voices.firstOrNull { it.name == s.ttsVoice }?.label ?: "Mặc định của máy"
    val rows = listOf(
        HomeRow("Nhận giao dịch", R.drawable.ic_notifications, { SColors.blue }, "Nguồn giao dịch",
            SettingsText.source(s.notificationSourceEnabled, s.smsSourceEnabled, SmsFeature.isBuiltIn),
            "ngân hàng sms thông báo tiền vào tiền ra ví", SettingsRoutes.SOURCE),
        HomeRow("Nhận giao dịch", R.drawable.ic_copy, { SColors.green }, "Chống trùng giao dịch",
            SettingsText.duplicate(s.duplicateWindowMinutes), "trùng nghi trùng phút", SettingsRoutes.SOURCE),
        HomeRow("Âm thanh", R.drawable.ic_graphic_eq, { SColors.blue }, "Giọng đọc", SettingsText.voice(voiceLabel, s.speechRate),
            "tốc độ âm lượng cao độ mẫu câu ting ting", SettingsRoutes.VOICE),
        HomeRow("Âm thanh", R.drawable.ic_bluetooth, { SColors.blue }, "Loa Bluetooth", "Đang phát qua ${output.label.replaceFirstChar { it.lowercase() }}",
            "bluetooth loa ngoài", SettingsRoutes.BLUETOOTH),
        HomeRow("Âm thanh", R.drawable.ic_dark_mode, { SColors.amber }, "Giờ im lặng",
            SettingsText.quiet(s.quietEnabled, s.quietStart, s.quietEnd, s.quietDays), "im lặng ban đêm rung", SettingsRoutes.QUIET),
        HomeRow("Cá nhân hóa", R.drawable.ic_palette, { SColors.blue }, "Giao diện", SettingsText.theme(ThemeMode.fromName(s.themeMode)),
            "sáng tối màu hình nền", SettingsRoutes.THEME),
        HomeRow("Dữ liệu", R.drawable.ic_storage, { SColors.muted }, "Lịch sử giao dịch",
            "Quản lý dữ liệu đã lưu · ${SettingsText.count(txCount)} giao dịch", "xoá sao lưu dung lượng", SettingsRoutes.DATA)
    )
    val shown = rows.filter { SettingsSearch.matches(query, it.title, it.subtitle, it.keywords, it.group) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            MainHeader("Cài đặt", R.drawable.ic_settings_gear) {
                RoundIconButton(R.drawable.ic_search, "Tìm kiếm cài đặt", { searching = !searching; if (!searching) query = "" }, highlighted = searching)
            }
            if (searching) SearchBox(query, { query = it }, "Tìm cài đặt...")
        }
        item { SpeakerPanel(s.speakerEnabled, vm::setSpeakerEnabled) }
        shown.groupBy { it.group }.forEach { (group, list) ->
            item(key = group) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(group)
                    GroupCard(list.map { r -> { NavRow(r.icon, r.tint(), r.title, r.subtitle) { nav.open(r.route) } } })
                }
            }
        }
        if (SettingsSearch.matches(query, "Tài khoản", "đăng xuất")) item(key = "account") {
            val session by vm.session.collectAsStateWithLifecycle()
            val acc = (session as? vn.bankmoneyspeaker.auth.Session.LoggedIn)?.account
            var confirmLogout by remember { mutableStateOf(false) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Tài khoản")
                GroupCard(listOf {
                    NavRow(R.drawable.ic_person, SColors.blue, acc?.name ?: "Tài khoản",
                        (acc?.phone?.let { vn.bankmoneyspeaker.auth.PhoneNumbers.display(it) } ?: "") + " · Đăng xuất") { confirmLogout = true }
                })
            }
            if (confirmLogout) AlertDialog(
                onDismissRequest = { confirmLogout = false },
                title = { Text("Đăng xuất?") },
                text = { Text("Loa vẫn báo tiền khi đã đăng xuất. Mở app lần sau cần đăng nhập lại.") },
                confirmButton = { TextButton(onClick = { confirmLogout = false; vm.logout() }) { Text("Đăng xuất", color = SColors.coral) } },
                dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Hủy") } }
            )
        }
        if (shown.isEmpty()) item {
            Text("Không có cài đặt nào khớp \"$query\".", style = SType.BodyMd, color = SColors.muted, modifier = Modifier.padding(8.dp))
        }
        item { Spacer(Modifier.size(8.dp)) }
    }
}

@Composable
internal fun SearchBox(value: String, onChange: (String) -> Unit, placeholder: String, autoFocus: Boolean = true) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus) runCatching { focus.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 4.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(SColors.card)
            .border(1.dp, SColors.blue, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_search), null, tint = SColors.blue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = SType.BodyMd, color = SColors.muted)
            BasicTextField(value, onChange, singleLine = true, textStyle = SType.BodyMd.copy(color = SColors.text),
                cursorBrush = SolidColor(SColors.blue), modifier = Modifier.fillMaxWidth().focusRequester(focus))
        }
        if (value.isNotEmpty()) Icon(painterResource(R.drawable.ic_close), "Xoá tìm kiếm", tint = SColors.muted,
            modifier = Modifier.size(20.dp).clickable { onChange("") })
    }
}

/** "Loa báo tiền · Đang hoạt động" panel with the master switch. */
@Composable
private fun SpeakerPanel(enabled: Boolean, onChange: (Boolean) -> Unit) {
    HeroCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).background(SColors.navy.copy(alpha = 0.6f), CircleShape)
                    .border(1.dp, androidx.compose.ui.graphics.Color(0x66397BFF), CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(painterResource(R.drawable.ic_volume_up), null, tint = androidx.compose.ui.graphics.Color(0xFF29D9A0), modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Loa báo tiền", style = SType.TitleMd, color = SColors.heroText)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val c = if (enabled) androidx.compose.ui.graphics.Color(0xFF29D9A0) else androidx.compose.ui.graphics.Color(0xFF9AAAC1)
                    Box(Modifier.size(8.dp).background(c, CircleShape))
                    Spacer(Modifier.width(4.dp))
                    Text(if (enabled) "Đang hoạt động" else "Đang tắt", style = SType.BodySm, color = c)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SColors.navy.copy(alpha = 0.45f))
                .border(1.dp, SColors.heroText.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                .clickable(role = Role.Switch) { onChange(!enabled) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Bật loa báo tiền", Modifier.weight(1f), style = SType.TitleMd, color = SColors.heroText)
            DesignSwitch(enabled, onChange, description = "Bật loa báo tiền")
        }
    }
}

// ================================================================== Nguồn giao dịch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceScreen(nav: SettingsNav, vm: SettingsViewModel = viewModel()) = WithSettings(vm) { s ->
    val context = LocalContext.current
    var bankSheet by remember { mutableStateOf(false) }
    var dupSheet by remember { mutableStateOf(false) }
    var editingBank by remember { mutableStateOf<BankConfig?>(null) }
    var smsGranted by remember { mutableStateOf(SmsFeature.hasPermission(context)) }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        smsGranted = granted
        vm.setSmsSource(granted)
    }
    LaunchedEffect(Unit) { vm.refreshInstalledBanks() }
    val watched = s.selectedBanks

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SubHeader("Nguồn giao dịch", nav.back)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("Nguồn thông báo")
            GroupCard(listOfNotNull(
                { SwitchLine("Thông báo ứng dụng ngân hàng", "Nhận giao dịch từ thông báo ngân hàng", s.notificationSourceEnabled, vm::setNotificationSource) },
                {
                    SwitchLine("Ẩn thông báo biến động số dư",
                        if (s.hideBankNotifications) "Khi loa đang bật: gỡ ngay thông báo tiền vào/ra của app ngân hàng (pop-up, thanh thông báo, màn hình khoá) để người khác không đọc được số dư. Giao dịch vẫn lưu trong Lịch sử. Mã OTP và thông báo khác không bị ẩn."
                        else "Đang tắt: thông báo của app ngân hàng hiện như bình thường",
                        s.hideBankNotifications && s.notificationSourceEnabled, vm::setHideBankNotifications, enabled = s.notificationSourceEnabled)
                },
                if (SmsFeature.isBuiltIn) ({
                    Column {
                        SwitchLine("SMS ngân hàng", "Đọc tin nhắn biến động số dư", s.smsSourceEnabled && smsGranted, { on ->
                            if (on && !smsGranted) smsLauncher.launch(SmsFeature.PERMISSION) else vm.setSmsSource(on)
                        })
                        if (s.smsSourceEnabled || !smsGranted) Row(
                            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(SColors.elevated).border(1.dp, SColors.border, RoundedCornerShape(16.dp)).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Quyền đọc SMS", Modifier.weight(1f), style = SType.BodySm, color = SColors.text)
                            Text(if (smsGranted) "Đã cấp quyền" else "Chưa cấp quyền", style = SType.LabelMd,
                                color = if (smsGranted) SColors.green else SColors.coral)
                        }
                    }
                }) else null
            ))
            if (!SmsFeature.isBuiltIn) Text("Bản cài từ Google Play không đọc SMS (chính sách của Google), chỉ nhận từ thông báo ứng dụng.",
                style = SType.BodySm, color = SColors.muted)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("Ngân hàng đang theo dõi")
            val rows = mutableListOf<@Composable () -> Unit>()
            watched.take(5).forEach { b -> rows += { BankLine(b.displayName, tracked = true) } }
            if (watched.isEmpty()) rows += {
                Text("Chưa thấy app ngân hàng nào được hỗ trợ trên máy. Cài app ngân hàng của bạn, hoặc liên hệ nhà phát triển để được bổ sung.",
                    style = SType.BodySm, color = SColors.coral, modifier = Modifier.padding(16.dp))
            }
            rows += {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { bankSheet = true }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (watched.size > 5) "Xem tất cả ngân hàng (${watched.size} đang theo dõi)" else "Xem tất cả ngân hàng",
                        Modifier.weight(1f), style = SType.LabelLg, color = SColors.text)
                    Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.blue)
                }
            }
            GroupCard(rows)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("Loại giao dịch")
            GroupCard(listOf(
                { SwitchLine("Thông báo tiền vào", if (s.announceCredit) "Đọc to khi có tiền vào" else "Chỉ lưu lịch sử, không đọc", s.announceCredit, vm::setAnnounceCredit) },
                { SwitchLine("Thông báo tiền ra", if (s.announceDebit) "Đọc to cả khi chuyển tiền đi" else "Chỉ lưu lịch sử, không đọc", s.announceDebit, vm::setAnnounceDebit) }
            ))
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("Chống trùng")
            GroupCard(listOf(
                { SwitchLine("Đọc cả giao dịch nghi trùng", "Giao dịch giống hệt trong thời gian kiểm tra", s.speakSuspectedDuplicates, vm::setSpeakSuspected) },
                { ValueRow("Khoảng thời gian kiểm tra", "${s.duplicateWindowMinutes} phút", { dupSheet = true }) }
            ))
        }
    }

    if (bankSheet) ModalBottomSheet(onDismissRequest = { bankSheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SColors.card) {
        BankSheet(s, vm, onEdit = { editingBank = it }, onClose = { bankSheet = false })
    }
    if (dupSheet) ModalBottomSheet(onDismissRequest = { dupSheet = false }, containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Khoảng thời gian kiểm tra", style = SType.HeadlineMd, color = SColors.text)
            Text("Hai giao dịch cùng số tiền, cùng ngân hàng trong khoảng này được coi là nghi trùng.", style = SType.BodySm, color = SColors.muted)
            DuplicateWindows.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { m ->
                        val sel = m == s.duplicateWindowMinutes
                        Box(
                            Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (sel) SColors.heroStart else SColors.elevated)
                                .border(1.dp, if (sel) SColors.blue else SColors.border, RoundedCornerShape(12.dp))
                                .clickable(role = Role.RadioButton) { vm.setDuplicateWindow(m); dupSheet = false },
                            contentAlignment = Alignment.Center
                        ) { Text("$m phút", style = SType.LabelLg, color = if (sel) SColors.heroText else SColors.text) }
                    }
                }
            }
        }
    }
    editingBank?.let { bank ->
        BankEditDialog(bank = bank, onDismiss = { editingBank = null }, onSave = { vm.saveBank(it); editingBank = null },
            onDelete = if (bank.custom) ({ vm.deleteBank(bank.id); editingBank = null }) else null)
    }
}

@Composable
private fun BankLine(name: String, tracked: Boolean) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(if (tracked) SColors.greenContainer else SColors.elevated, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_bank_badge), null, tint = if (tracked) SColors.green else SColors.muted, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(name, Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
        if (tracked) StatusPill("Đang theo dõi", SColors.green, SColors.greenContainer)
    }
}

/**
 * "Chọn ngân hàng theo dõi". Release: the catalog is the developer's (BankCatalog) and banks are watched
 * automatically when their app is installed, so the list is read-only. Debug: manual choice and editing.
 */
@Composable
private fun BankSheet(s: AppSettings, vm: SettingsViewModel, onEdit: (BankConfig) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (s.bankAuto) "Ngân hàng được hỗ trợ" else "Chọn ngân hàng theo dõi", Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
            RoundIconButton(R.drawable.ic_close, "Đóng", onClose)
        }
        if (s.bankAuto) Text("Cài app của ngân hàng nào thì ngân hàng đó tự được theo dõi, không cần chọn.", style = SType.BodySm, color = SColors.muted)
        if (s.banksEditable) SwitchLine("Tự nhận app ngân hàng đã cài", "Bản nhà phát triển: tắt để chọn tay và sửa cấu hình",
            s.bankAuto, vm::setBankAuto)
        SearchBox(q, { q = it }, "Tìm ngân hàng hoặc ví...", autoFocus = false)
        val banks = s.banks.filter { SettingsSearch.matches(q, it.displayName, it.spokenName, it.id) }
            .sortedByDescending { if (s.bankAuto) it.id in s.installedBankIds else it.id in s.selectedBankIds }
        LazyColumn(Modifier.heightIn(max = 460.dp)) {
            items(banks, key = { it.id }) { b ->
                val on = if (s.bankAuto) b.id in s.installedBankIds else b.id in s.selectedBankIds
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .then(if (!s.bankAuto) Modifier.clickable { vm.setBankSelected(b.id, !on) } else Modifier)
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(b.displayName, style = SType.TitleMd, color = SColors.text)
                        if (s.bankAuto) Text(if (on) "Đã cài · đang theo dõi" else "Chưa cài app trên máy", style = SType.BodySm, color = SColors.muted)
                    }
                    if (!s.bankAuto && s.banksEditable) TextButton(onClick = { onEdit(b) }) { Text(stringResource(R.string.action_edit)) }
                    Icon(painterResource(if (on) R.drawable.ic_check_circle else R.drawable.ic_radio_off), null,
                        tint = if (on) SColors.green else SColors.muted)
                }
            }
        }
        if (!s.bankAuto && s.banksEditable) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
            SecondaryButton(stringResource(R.string.settings_add_bank), {
                onEdit(BankConfig(id = "custom_" + System.currentTimeMillis(), displayName = "", custom = true))
            }, icon = R.drawable.ic_add)
            SecondaryButton(stringResource(R.string.settings_reset_banks), vm::resetBanks, icon = R.drawable.ic_refresh)
        }
        Spacer(Modifier.size(8.dp))
    }
}

@Composable
internal fun BankEditDialog(
    bank: BankConfig,
    onDismiss: () -> Unit,
    onSave: (BankConfig) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(bank.displayName) }
    var spoken by remember { mutableStateOf(bank.spokenName) }
    var packages by remember { mutableStateOf(bank.packageNames.joinToString(", ")) }
    var senders by remember { mutableStateOf(bank.smsSenders.joinToString(", ")) }
    var creditKw by remember { mutableStateOf(bank.extraCreditKeywords.joinToString(", ")) }
    var debitKw by remember { mutableStateOf(bank.extraDebitKeywords.joinToString(", ")) }
    var regex by remember { mutableStateOf(bank.customAmountRegex.orEmpty()) }
    var verified by remember { mutableStateOf(bank.verified) }

    val regexError = regex.isNotBlank() && runCatching { Regex(regex) }.isFailure

    fun split(v: String) = v.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bank_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.bank_name)) }, singleLine = true)
                OutlinedTextField(spoken, { spoken = it }, label = { Text(stringResource(R.string.bank_spoken_name)) }, singleLine = true)
                OutlinedTextField(packages, { packages = it }, label = { Text(stringResource(R.string.bank_packages)) })
                OutlinedTextField(senders, { senders = it }, label = { Text(stringResource(R.string.bank_senders)) })
                OutlinedTextField(creditKw, { creditKw = it }, label = { Text(stringResource(R.string.bank_credit_keywords)) })
                OutlinedTextField(debitKw, { debitKw = it }, label = { Text(stringResource(R.string.bank_debit_keywords)) })
                OutlinedTextField(
                    regex, { regex = it }, label = { Text(stringResource(R.string.bank_regex)) },
                    isError = regexError, singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(verified, { verified = it })
                    Text(stringResource(R.string.bank_verified))
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.bank_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && !regexError,
                onClick = {
                    onSave(
                        bank.copy(
                            displayName = name.trim(),
                            spokenName = spoken.trim().ifEmpty { name.trim() },
                            packageNames = split(packages),
                            smsSenders = split(senders),
                            extraCreditKeywords = split(creditKw),
                            extraDebitKeywords = split(debitKw),
                            customAmountRegex = regex.trim().ifEmpty { null },
                            verified = verified
                        )
                    )
                }
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

