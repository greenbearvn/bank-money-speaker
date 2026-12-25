package vn.bankmoneyspeaker.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.speech.SpeechTextBuilder
import vn.bankmoneyspeaker.speech.TextToSpeechManager
import vn.bankmoneyspeaker.speech.VoiceCatalog
import vn.bankmoneyspeaker.ui.settings.SettingsViewModel.VoiceDraft

// ================================================================== Giọng đọc

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceScreen(nav: SettingsNav, vm: SettingsViewModel = viewModel()) = WithSettings(vm) { s ->
    val voices by vm.voices.collectAsStateWithLifecycle()
    val saved = remember(s) { VoiceDraft.of(s) }
    var d by remember(saved) { mutableStateOf(saved) }
    var sheet by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    val dirty = d != saved
    val back = rememberGuardedBack(dirty, nav.back, onDiscard = vm::restoreSavedVoice)
    val context = androidx.compose.ui.platform.LocalContext.current

    fun voiceName(n: String) = voices.firstOrNull { it.name == n }?.label ?: "Mặc định của máy"
    fun pick(name: String) { d = d.copy(voice = name); vm.previewDraft(d.copy(voice = name)) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SubHeader("Giọng đọc", back)

            HeroCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Giọng đang chọn", style = SType.LabelMd, color = SColors.heroText.copy(alpha = 0.8f))
                        Text(voiceName(d.voice), style = SType.HeadlineMd, color = SColors.heroText)
                    }
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(Color(0xFF29D9A0))
                            .clickable(role = Role.Button) { vm.previewDraft(d) }
                            .semantics { contentDescription = "Nghe thử" },
                        contentAlignment = Alignment.Center
                    ) { Icon(painterResource(R.drawable.ic_play), null, tint = SColors.navy, modifier = Modifier.size(32.dp)) }
                }
                Waveform()
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SColors.navy.copy(alpha = 0.5f))
                    .border(1.dp, SColors.heroText.copy(alpha = 0.15f), RoundedCornerShape(16.dp)).padding(12.dp)) {
                    Text("“Bạn vừa nhận được 20.000 đồng.”", style = SType.BodyMd, color = SColors.heroText)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Chọn giọng đọc", Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                    if (voices.size > 2) TextButton(onClick = { sheet = true }) { Text("Xem tất cả", style = SType.LabelLg, color = SColors.text) }
                }
                val shown = listOf("" to "Mặc định của máy") + voices.filter { !it.needsDownload }.take(2).map { it.name to it.label }
                GroupCard(shown.map { (name, label) -> { VoiceLine(label, d.voice == name || (name == "" && voices.none { it.name == d.voice }), { pick(name) }) { vm.previewDraft(d.copy(voice = name)) } } })
                if (voices.isEmpty()) Text("Chưa lấy được danh sách giọng (giọng đọc tiếng Việt chưa sẵn sàng). Kiểm tra ở Trang chủ.",
                    style = SType.BodySm, color = SColors.muted)
                Text("Android không cho biết giọng nam hay nữ: bấm ▶ để nghe rồi chọn. Chỉ liệt kê giọng chạy trên máy, không cần mạng.",
                    style = SType.BodySm, color = SColors.muted)
            }

            Column(Modifier.fillMaxWidth().cardBox().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SliderLine("Tốc độ đọc", SettingsText.rate(d.rate), d.rate, 0.5f..2.0f, 14, { d = d.copy(rate = it) }) { vm.previewDraft(d) }
                SliderLine("Âm lượng", "${(d.volume * 100).toInt()}%", d.volume, 0f..1f, 19, { d = d.copy(volume = it) }) { vm.previewDraft(d) }
                SliderLine("Cao độ", SettingsText.rate(d.pitch), d.pitch, VoiceCatalog.MIN_PITCH..VoiceCatalog.MAX_PITCH, 14,
                    { d = d.copy(pitch = it) }) { vm.previewDraft(d) }
                if (d.pitch != VoiceCatalog.DEFAULT_PITCH || d.rate != 1f) TextButton(onClick = { d = d.copy(pitch = VoiceCatalog.DEFAULT_PITCH, rate = 1f) }) {
                    Text("Đặt lại tốc độ và cao độ mặc định", color = SColors.blue)
                }
            }

            Column(Modifier.fillMaxWidth().cardBox()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { advanced = !advanced }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Tuỳ chỉnh nâng cao", Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
                    Icon(painterResource(R.drawable.ic_expand_more), null, tint = SColors.muted,
                        modifier = Modifier.rotate(if (advanced) 180f else 0f))
                }
                AnimatedVisibility(advanced) {
                    Column {
                        listOf<Triple<String, Boolean, (Boolean) -> Unit>>(
                            Triple("Phát âm báo \"ting ting\" trước khi đọc", d.chime) { v -> d = d.copy(chime = v) },
                            Triple("Đánh thức loa trước khi đọc", d.bluetoothWake) { v -> d = d.copy(bluetoothWake = v) },
                            Triple("Tăng âm lượng tối đa khi báo", d.boost) { v -> d = d.copy(boost = v) },
                            Triple("Đọc nội dung chuyển khoản", d.readDescription) { v -> d = d.copy(readDescription = v) },
                            Triple("Đọc tên ngân hàng", d.readBank) { v -> d = d.copy(readBank = v) }
                        ).forEach { (label, on, set) ->
                            Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                            SwitchLine(label, null, on, set)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
                        Row(Modifier.fillMaxWidth().clickable { TextToSpeechManager.openTtsSettings(context) }.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Cài đặt giọng nói của hệ thống", Modifier.weight(1f), style = SType.BodyMd, color = SColors.blue)
                            Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.muted)
                        }
                    }
                }
            }

            Column(Modifier.fillMaxWidth().cardBox()) {
                NavRow(R.drawable.ic_volume_up, SColors.blue, "Mẫu câu thông báo", "Tùy chỉnh lời đọc tiền vào, tiền ra") { nav.open(SettingsRoutes.TEMPLATES) }
            }
        }
        SaveBar(dirty, { vm.saveVoice(d) })
    }

    if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Chọn giọng đọc", Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                RoundIconButton(R.drawable.ic_close, "Đóng", { sheet = false })
            }
            (listOf(Triple("", "Mặc định của máy", false)) + voices.map { Triple(it.name, it.label, it.needsDownload) }).forEach { (name, label, needsDownload) ->
                val sel = d.voice == name || (name == "" && voices.none { it.name == d.voice })
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                        if (needsDownload) vm.openVoiceDownload() else { pick(name); sheet = false }
                    }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = SType.TitleMd, color = SColors.text)
                        if (needsDownload) Text("Chưa tải dữ liệu giọng · bấm để tải", style = SType.BodySm, color = SColors.coral)
                    }
                    Icon(painterResource(if (sel) R.drawable.ic_check_circle else R.drawable.ic_play), null,
                        tint = if (sel) SColors.blue else SColors.muted,
                        modifier = Modifier.clickable(enabled = !sel && !needsDownload) { vm.previewDraft(d.copy(voice = name)) })
                }
            }
        }
    }
}

@Composable
private fun VoiceLine(label: String, selected: Boolean, onPick: () -> Unit, onPlay: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.RadioButton, onClick = onPick), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(if (selected) R.drawable.ic_radio_on else R.drawable.ic_radio_off), null,
                tint = if (selected) SColors.blue else SColors.muted)
            Spacer(Modifier.width(12.dp))
            Text(label, style = SType.TitleMd, color = SColors.text)
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(SColors.elevated).clickable(role = Role.Button, onClick = onPlay)
            .semantics { contentDescription = "Nghe thử $label" }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_play), null, tint = SColors.text, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Waveform() {
    val bars = listOf(12, 24, 32, 20, 36, 16, 28, 20, 32, 16, 24, 12)
    val colors = listOf(0.4f, -1f, 1f, -2f, -1f, 0.6f, 1f, -2f, -1f, 0.5f, 1f, 0.4f)
    Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        bars.forEachIndexed { i, h ->
            val c = when (colors[i]) { -1f -> Color(0xFF29D9A0); -2f -> Color(0xFF397BFF); else -> SColors.heroText.copy(alpha = colors[i]) }
            Box(Modifier.width(6.dp).height(h.dp).background(c, CircleShape))
        }
        Text("Nghe thử", style = SType.LabelMd, color = SColors.heroText, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun SliderLine(label: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, steps: Int,
                       onChange: (Float) -> Unit, onDone: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
            Text(value, style = SType.LabelLg, color = SColors.green)
        }
        Slider(value = v, onValueChange = onChange, valueRange = range, steps = steps, onValueChangeFinished = onDone,
            modifier = Modifier.semantics { contentDescription = label },
            colors = SliderDefaults.colors(thumbColor = SColors.blue, activeTrackColor = SColors.blue, inactiveTrackColor = SColors.elevated,
                activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
    }
}

// ================================================================== Mẫu câu thông báo

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplatesScreen(nav: SettingsNav, vm: SettingsViewModel = viewModel()) = WithSettings(vm) { s ->
    var credit by remember(s.creditTemplate) { mutableStateOf(TextFieldValue(s.creditTemplate, TextRange(s.creditTemplate.length))) }
    var debit by remember(s.debitTemplate) { mutableStateOf(TextFieldValue(s.debitTemplate, TextRange(s.debitTemplate.length))) }
    var focused by remember { mutableStateOf(TransactionType.CREDIT) }
    val dirty = credit.text != s.creditTemplate || debit.text != s.debitTemplate
    val back = rememberGuardedBack(dirty, nav.back)
    val bank = (s.selectedBanks.firstOrNull() ?: s.monitoredBanks.firstOrNull())?.displayName ?: "Vietcombank"

    fun insert(token: String) {
        fun TextFieldValue.with(t: String): TextFieldValue {
            val at = selection.start.coerceIn(0, text.length)
            val pre = text.substring(0, at); val post = text.substring(at)
            val add = (if (pre.isNotEmpty() && !pre.endsWith(" ")) " " else "") + t + (if (post.isNotEmpty() && !post.startsWith(" ")) " " else "")
            return TextFieldValue(pre + add + post, TextRange(pre.length + add.length))
        }
        if (focused == TransactionType.DEBIT) debit = debit.with(token) else credit = credit.with(token)
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SubHeader("Mẫu câu thông báo", back)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Chạm để chèn biến vào mẫu câu (${if (focused == TransactionType.DEBIT) "Tiền ra" else "Tiền vào"})",
                    style = SType.BodySm, color = SColors.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("{amount}" to "số tiền", "{bank}" to "tên ngân hàng", "{description}" to "nội dung").forEachIndexed { i, (t, hint) ->
                        Box(
                            Modifier.heightIn(min = 48.dp).clip(CircleShape).background(SColors.elevated)
                                .border(1.dp, if (i == 0) SColors.blue.copy(alpha = 0.5f) else SColors.border, CircleShape)
                                .clickable(role = Role.Button) { insert(t) }.padding(horizontal = 16.dp)
                                .semantics { contentDescription = "Chèn $hint" },
                            contentAlignment = Alignment.Center
                        ) { Text(t, style = SType.LabelLg, color = SColors.text) }
                    }
                }
                Text("{bank} chỉ đọc khi bật \"Đọc tên ngân hàng\", {description} chỉ đọc khi bật \"Đọc nội dung chuyển khoản\" (Giọng đọc › Tuỳ chỉnh nâng cao).",
                    style = SType.BodySm, color = SColors.muted)
            }
            TemplateCard("Tiền vào", R.drawable.ic_arrow_down, SColors.green, SColors.greenContainer, credit, {
                credit = it; focused = TransactionType.CREDIT
            }, SettingsText.previewTemplate(credit.text.ifBlank { SpeechTextBuilder.DEFAULT_CREDIT_TEMPLATE }, "20.000", bank, "Thanh toán đơn hàng"),
                { focused = TransactionType.CREDIT }) { vm.previewTemplate(TransactionType.CREDIT, credit.text) }
            TemplateCard("Tiền ra", R.drawable.ic_arrow_up, SColors.coral, SColors.coralContainer, debit, {
                debit = it; focused = TransactionType.DEBIT
            }, SettingsText.previewTemplate(debit.text.ifBlank { SpeechTextBuilder.DEFAULT_DEBIT_TEMPLATE }, "30.000", bank, "Thanh toán đơn hàng"),
                { focused = TransactionType.DEBIT }) { vm.previewTemplate(TransactionType.DEBIT, debit.text) }
            TextButton(onClick = {
                credit = TextFieldValue(SpeechTextBuilder.DEFAULT_CREDIT_TEMPLATE); debit = TextFieldValue(SpeechTextBuilder.DEFAULT_DEBIT_TEMPLATE)
            }) { Text("Khôi phục mẫu câu mặc định", color = SColors.blue) }
        }
        SaveBar(dirty, { vm.setTemplates(credit.text, debit.text) })
    }
}

@Composable
private fun TemplateCard(title: String, icon: Int, accent: Color, accentBg: Color, value: TextFieldValue, onChange: (TextFieldValue) -> Unit,
                         preview: String, onFocus: () -> Unit, onPlay: () -> Unit) {
    Column(Modifier.fillMaxWidth().cardBox().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(title, style = SType.TitleMd, color = SColors.text)
        }
        BasicTextField(
            value, onChange, textStyle = SType.BodyMd.copy(color = SColors.text), cursorBrush = SolidColor(SColors.blue), minLines = 2,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SColors.elevated)
                .border(1.dp, SColors.border, RoundedCornerShape(12.dp)).padding(12.dp)
                .onFocusChanged { if (it.isFocused) onFocus() }.semantics { contentDescription = "Mẫu câu $title" }
        )
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(accentBg.copy(alpha = 0.6f))
                .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onPlay).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Nghe thử trực tiếp", style = SType.LabelMd, color = accent)
                Text("“$preview”", style = SType.BodySm, color = SColors.text)
            }
            Icon(painterResource(R.drawable.ic_volume_up), "Nghe thử $title", tint = accent)
        }
    }
}
