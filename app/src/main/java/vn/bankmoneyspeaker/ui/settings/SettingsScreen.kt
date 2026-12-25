package vn.bankmoneyspeaker.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import vn.bankmoneyspeaker.ui.theme.ThemeMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import vn.bankmoneyspeaker.domain.QuietHours
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import vn.bankmoneyspeaker.ui.common.StatusRow
import androidx.compose.runtime.LaunchedEffect
import vn.bankmoneyspeaker.speech.VoiceCatalog
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.parser.BankConfig
import vn.bankmoneyspeaker.sms.SmsFeature
import vn.bankmoneyspeaker.speech.TextToSpeechManager
import vn.bankmoneyspeaker.ui.common.SectionCard
import vn.bankmoneyspeaker.ui.common.SwitchRow
import java.util.Locale

@Composable
fun SettingsScreen(vm: SettingsViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings
    if (s == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    SettingsContent(s, vm)
}

@Composable
private fun SettingsContent(s: AppSettings, vm: SettingsViewModel) {
    val context = LocalContext.current
    var editingBank by remember { mutableStateOf<BankConfig?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var editingQuiet by remember { mutableStateOf<QuietField?>(null) }

    val smsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setSmsSource(granted)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---------- Chung
        SectionCard(stringResource(R.string.settings_general)) {
            SwitchRow(stringResource(R.string.settings_speaker), s.speakerEnabled, onChange = vm::setSpeakerEnabled)
            SwitchRow(stringResource(R.string.settings_notification_source), s.notificationSourceEnabled, onChange = vm::setNotificationSource)
            if (SmsFeature.isBuiltIn) {
                val hasPerm = SmsFeature.hasPermission(context)
                SwitchRow(
                    label = stringResource(R.string.settings_sms_source),
                    checked = s.smsSourceEnabled && hasPerm,
                    supporting = if (!hasPerm) stringResource(R.string.settings_sms_need_permission)
                    else if (s.smsSourceEnabled) stringResource(R.string.settings_sms_help) else null
                ) { enable ->
                    if (enable && !hasPerm) smsPermissionLauncher.launch(SmsFeature.PERMISSION)
                    else vm.setSmsSource(enable)
                }
            }
            SwitchRow(stringResource(R.string.settings_announce_debit), s.announceDebit, onChange = vm::setAnnounceDebit)
            SwitchRow(stringResource(R.string.settings_speak_suspected), s.speakSuspectedDuplicates, onChange = vm::setSpeakSuspected)

            var window by remember(s.duplicateWindowMinutes) { mutableFloatStateOf(s.duplicateWindowMinutes.toFloat()) }
            Text("${stringResource(R.string.settings_dup_window)}: ${window.toInt()}")
            Slider(
                value = window, onValueChange = { window = it }, valueRange = 1f..30f, steps = 28,
                onValueChangeFinished = { vm.setDuplicateWindow(window.toInt()) }
            )
        }

        // ---------- Giao diện
        SectionCard("Giao diện") {
            val mode = ThemeMode.fromName(s.themeMode)
            ThemeMode.entries.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().selectable(selected = m == mode, role = Role.RadioButton) { vm.setThemeMode(m.name) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = m == mode, onClick = null)
                    Text(m.label, Modifier.padding(start = 8.dp))
                }
            }
            if (mode == ThemeMode.AUTO_TIME) {
                Text("Giao diện tối trong khoảng:", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editingQuiet = QuietField.DARK_START }) { Text("Từ " + QuietHours.format(s.darkStart)) }
                    OutlinedButton(onClick = { editingQuiet = QuietField.DARK_END }) { Text("Đến " + QuietHours.format(s.darkEnd)) }
                }
                if (s.darkStart == s.darkEnd) {
                    Text("Giờ bắt đầu trùng giờ kết thúc: giao diện luôn sáng.", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                SwitchRow("Màu theo hình nền (Android 12+)", s.dynamicColor,
                    supporting = if (s.dynamicColor) "Đang dùng màu lấy từ hình nền" else "Đang dùng màu của app (xanh navy)",
                    onChange = vm::setDynamicColor)
            }
        }

        // ---------- Giờ im lặng
        SectionCard(stringResource(R.string.settings_quiet)) {
            SwitchRow(
                label = stringResource(R.string.settings_quiet_enable),
                checked = s.quietEnabled,
                supporting = stringResource(R.string.settings_quiet_hint)
            ) { vm.setQuietEnabled(it) }
            if (s.quietEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { editingQuiet = QuietField.START }) {
                        Text(stringResource(R.string.settings_quiet_from) + " " + QuietHours.format(s.quietStart))
                    }
                    OutlinedButton(onClick = { editingQuiet = QuietField.END }) {
                        Text(stringResource(R.string.settings_quiet_to) + " " + QuietHours.format(s.quietEnd))
                    }
                }
                if (s.quietStart == s.quietEnd) {
                    Text(stringResource(R.string.settings_quiet_same), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                } else if (s.quietStart > s.quietEnd) {
                    Text(stringResource(R.string.settings_quiet_overnight), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // ---------- Ngân hàng
        SectionCard(stringResource(R.string.settings_banks)) {
            LaunchedEffect(Unit) { vm.refreshInstalledBanks() }
            Text(stringResource(R.string.settings_banks_hint), style = MaterialTheme.typography.bodySmall)
            if (s.banksEditable) {
                SwitchRow(
                    label = "Tự nhận app ngân hàng đã cài",
                    checked = s.bankAuto,
                    supporting = "Chỉ hiện ở bản nhà phát triển. Tắt để chọn tay và sửa cấu hình bên dưới."
                ) { vm.setBankAuto(it) }
            }
            if (s.bankAuto) {
                val (installed, others) = s.banks.partition { it.id in s.installedBankIds }
                installed.forEach { bank -> StatusRow(bank.displayName, "Đang theo dõi", true) }
                var showOthers by remember { mutableStateOf(false) }
                TextButton(onClick = { showOthers = !showOthers }) {
                    Text((if (showOthers) "Ẩn" else "Xem") + " ${others.size} ngân hàng / ví khác được hỗ trợ")
                }
                if (showOthers) Text(
                    others.joinToString(" · ") { it.displayName } + "\nCài app của ngân hàng nào thì ngân hàng đó tự được theo dõi.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (s.installedBankIds.isEmpty()) Text(
                    "Chưa thấy app ngân hàng nào trong danh sách trên. Ngân hàng của bạn chưa có? Liên hệ nhà phát triển để được bổ sung.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
                )
            } else {
                s.banks.forEach { bank ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(checked = bank.id in s.selectedBankIds, onCheckedChange = { vm.setBankSelected(bank.id, it) })
                        Column(Modifier.weight(1f)) {
                            Text(bank.displayName)
                            Text(
                                (bank.packageNames.joinToString().ifEmpty { "—" }) +
                                    if (!bank.verified) " · " + stringResource(R.string.bank_unverified) else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { editingBank = bank }) { Text(stringResource(R.string.action_edit)) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        editingBank = BankConfig(id = "custom_" + System.currentTimeMillis(), displayName = "", custom = true)
                    }) { Text(stringResource(R.string.settings_add_bank)) }
                    TextButton(onClick = vm::resetBanks) { Text(stringResource(R.string.settings_reset_banks)) }
                }
            }
        }

        // ---------- Loa Bluetooth
        BluetoothSection(vm, s.bluetoothWake)

        // ---------- Giọng đọc
        SectionCard(stringResource(R.string.settings_voice)) {
            var rate by remember(s.speechRate) { mutableFloatStateOf(s.speechRate) }
            var volume by remember(s.volume) { mutableFloatStateOf(s.volume) }
            var credit by remember(s.creditTemplate) { mutableStateOf(s.creditTemplate) }
            var debit by remember(s.debitTemplate) { mutableStateOf(s.debitTemplate) }

            SwitchRow("Phát \"ting ting\" trước khi đọc", s.chimeEnabled, onChange = vm::setChimeEnabled)
            SwitchRow(
                label = "Tăng âm lượng tối đa khi báo",
                checked = s.boostVolume,
                supporting = "Tạm đẩy âm lượng nhạc/media lên mức cao nhất, đọc xong trả lại như cũ"
            ) { vm.setBoostVolume(it) }

            Text("${stringResource(R.string.settings_rate)}: ${String.format(Locale.US, "%.1f", rate)}x")
            Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.5f..2.0f, steps = 14,
                onValueChangeFinished = { vm.setSpeechRate(rate) })
            Text("${stringResource(R.string.settings_volume)}: ${(volume * 100).toInt()}%")
            Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..1f,
                onValueChangeFinished = { vm.setVolume(volume) })

            VoicePicker(vm, s.ttsVoice, s.ttsPitch)

            SwitchRow(stringResource(R.string.settings_read_description), s.readDescription, onChange = vm::setReadDescription)
            SwitchRow(stringResource(R.string.settings_read_bank), s.readBankName, onChange = vm::setReadBankName)

            OutlinedTextField(
                value = credit, onValueChange = { credit = it },
                label = { Text(stringResource(R.string.settings_credit_template)) },
                supportingText = { Text(stringResource(R.string.settings_template_hint)) },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = debit, onValueChange = { debit = it },
                label = { Text(stringResource(R.string.settings_debit_template)) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.setTemplates(credit, debit) }) { Text(stringResource(R.string.action_save)) }
                OutlinedButton(onClick = { vm.previewSpeech(rate, volume, credit) }) { Text(stringResource(R.string.home_test_sound)) }
            }
            TextButton(onClick = { TextToSpeechManager.openTtsSettings(context) }) {
                Text(stringResource(R.string.settings_tts_settings))
            }
        }

        // ---------- Dữ liệu
        SectionCard(stringResource(R.string.settings_data)) {
            OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.settings_clear_history), color = MaterialTheme.colorScheme.error)
            }
        }
    }

    editingBank?.let { bank ->
        BankEditDialog(
            bank = bank,
            onDismiss = { editingBank = null },
            onSave = { vm.saveBank(it); editingBank = null },
            onDelete = if (bank.custom) ({ vm.deleteBank(bank.id); editingBank = null }) else null
        )
    }

    editingQuiet?.let { field ->
        QuietTimeDialog(
            initialMinute = when (field) {
                QuietField.START -> s.quietStart
                QuietField.END -> s.quietEnd
                QuietField.DARK_START -> s.darkStart
                QuietField.DARK_END -> s.darkEnd
            },
            onDismiss = { editingQuiet = null },
            onConfirm = { m ->
                when (field) {
                    QuietField.START -> vm.setQuietStart(m)
                    QuietField.END -> vm.setQuietEnd(m)
                    QuietField.DARK_START -> vm.setDarkStart(m)
                    QuietField.DARK_END -> vm.setDarkEnd(m)
                }
                editingQuiet = null
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            text = { Text(stringResource(R.string.settings_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = { vm.clearHistory(); confirmClear = false }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@Composable
private fun BankEditDialog(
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

private enum class QuietField { START, END, DARK_START, DARK_END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuietTimeDialog(initialMinute: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = initialMinute / 60, initialMinute = initialMinute % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        text = { TimePicker(state = state) }
    )
}

/**
 * Chọn giọng đọc tiếng Việt có trên máy + cao độ. Engine không cho biết giọng nam hay nữ,
 * nên mỗi giọng có nút Nghe thử để người dùng tự chọn.
 */
@Composable
private fun VoicePicker(vm: SettingsViewModel, savedVoice: String, savedPitch: Float) {
    val voices by vm.voices.collectAsState()
    var pitch by remember(savedPitch) { mutableFloatStateOf(savedPitch) }
    val selected = savedVoice.takeIf { v -> voices.any { it.name == v } }

    Text("Giọng đọc", fontWeight = FontWeight.SemiBold)
    if (voices.isEmpty()) {
        Text(
            "Chưa lấy được danh sách giọng (giọng đọc tiếng Việt chưa sẵn sàng). Kiểm tra ở Trang chủ.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Text(
            "Bấm vào một giọng để chọn và nghe thử, chọn giọng nam hay nữ tuỳ ý. Chỉ liệt kê giọng chạy trên máy, không cần mạng.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        VoiceRow("Mặc định của máy", null, selected == null) { vm.selectVoice(null, pitch) }
        voices.forEach { v ->
            VoiceRow(v.label, if (v.needsDownload) "Chưa tải dữ liệu giọng, bấm Tải" else null, selected == v.name) {
                if (v.needsDownload) vm.openVoiceDownload() else vm.selectVoice(v.name, pitch)
            }
        }
    }

    Text("Cao độ: ${String.format(Locale.US, "%.1f", pitch)} (thấp = trầm, cao = thanh)")
    Slider(
        value = pitch, onValueChange = { pitch = it },
        valueRange = VoiceCatalog.MIN_PITCH..VoiceCatalog.MAX_PITCH, steps = 14,
        onValueChangeFinished = { vm.setPitch(pitch); vm.previewVoice(pitch) }
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { vm.previewVoice(pitch) }) { Text("Nghe thử") }
        if (pitch != VoiceCatalog.DEFAULT_PITCH) TextButton(onClick = {
            pitch = VoiceCatalog.DEFAULT_PITCH; vm.setPitch(pitch); vm.previewVoice(pitch)
        }) { Text("Cao độ mặc định") }
    }
}

@Composable
private fun VoiceRow(label: String, supporting: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 8.dp)) {
            Text(label)
            supporting?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** Loa Bluetooth: Android tự phát qua loa đã kết nối (luồng Media); ở đây chỉ hiện trạng thái, mở kết nối, thử loa. */
@Composable
private fun BluetoothSection(vm: SettingsViewModel, bluetoothWake: Boolean) {
    val output by vm.audioOutput.collectAsState()
    LaunchedEffect(Unit) { vm.refreshAudioOutput() }
    SectionCard("Loa Bluetooth") {
        StatusRow("Đang phát qua", output.label, if (output.isBluetooth) true else null)
        Text(
            if (output.isBluetooth) "Tiếng báo tiền đang phát qua loa Bluetooth. Tắt loa hoặc ngắt kết nối thì tự phát lại qua loa điện thoại."
            else "Kết nối điện thoại với loa Bluetooth trong Cài đặt Bluetooth của máy, tiếng báo sẽ tự phát qua loa đó. Không cần cấp thêm quyền.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::openBluetoothSettings) { Text(if (output.isBluetooth) "Đổi loa Bluetooth" else "Kết nối loa Bluetooth") }
            OutlinedButton(onClick = { vm.previewVoice(vm.settings.value?.ttsPitch ?: VoiceCatalog.DEFAULT_PITCH) }) { Text("Thử loa") }
        }
        SwitchRow(
            label = "Đánh thức loa trước khi đọc",
            checked = bluetoothWake,
            supporting = "Chỉ khi phát qua Bluetooth: phát 0,7 giây im lặng để loa bật lại, tránh mất chữ đầu \"Bạn vừa…\""
        ) { vm.setBluetoothWake(it) }
    }
}
