package vn.bankmoneyspeaker.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.core.SpeechStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.speech.TextToSpeechManager
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.common.SystemSettings
import vn.bankmoneyspeaker.ui.theme.LocalIsDark

/** Where the home screen can send the user. */
class HomeNav(
    val history: () -> Unit,
    val qr: () -> Unit,
    val reports: () -> Unit,
    val settings: () -> Unit
)

/**
 * Colours of the "Bold Smart POS" home design (stitch_loa_b_o_ti_n_dashboard): fixed navy palette in dark mode,
 * light palette otherwise. Not taken from the wallpaper (dynamic colours) so the screen always looks like the design.
 */
private data class HomeColors(
    val page: Color, val card: Color, val elevated: Color, val border: Color,
    val text: Color, val textSecondary: Color, val blue: Color, val heroStart: Color, val heroEnd: Color,
    val heroText: Color, val heroTextSecondary: Color, val heroBorder: Color, val green: Color, val coral: Color,
    val amber: Color, val greenContainer: Color, val onGreenContainer: Color, val coralContainer: Color,
    val amberContainer: Color, val onAmberContainer: Color
)

private val DarkHome = HomeColors(
    page = Color(0xFF070D18), card = Color(0xFF151F32), elevated = Color(0xFF1D2A40), border = Color(0xFF293750),
    text = Color(0xFFF4F7FC), textSecondary = Color(0xFF9AAAC1), blue = Color(0xFF397BFF),
    heroStart = Color(0xFF1755D1), heroEnd = Color(0xFF0B1220), heroText = Color(0xFFF4F7FC),
    heroTextSecondary = Color(0xD9F4F7FC), heroBorder = Color(0x66397BFF), green = Color(0xFF29D9A0), coral = Color(0xFFFF747C),
    amber = Color(0xFFFBBF24), greenContainer = Color(0xFF103D34), onGreenContainer = Color(0xFF29D9A0),
    coralContainer = Color(0xFF3B1A24), amberContainer = Color(0xFF3B2B12), onAmberContainer = Color(0xFFFDE68A)
)

private val LightHome = HomeColors(
    page = Color(0xFFF4F7FC), card = Color(0xFFFFFFFF), elevated = Color(0xFFEDF2FA), border = Color(0xFFCBD5E1),
    text = Color(0xFF0F172A), textSecondary = Color(0xFF475569), blue = Color(0xFF0054CB),
    heroStart = Color(0xFF246DF1), heroEnd = Color(0xFF183B8C), heroText = Color(0xFFFFFFFF),
    heroTextSecondary = Color(0xD9FFFFFF), heroBorder = Color(0x66246DF1), green = Color(0xFF006C4D), coral = Color(0xFFC81E32),
    amber = Color(0xFFB45309), greenContainer = Color(0xFFD1FAE5), onGreenContainer = Color(0xFF005139),
    coralContainer = Color(0xFFFFE4E6), amberContainer = Color(0xFFFEF3C7), onAmberContainer = Color(0xFF78350F)
)

// Type scale of the design (Inter in the mock-up; the system font here).
private val DisplayLg = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.5).sp, fontWeight = FontWeight.Bold)
private val HeadlineMd = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.SemiBold)
private val TitleMd = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp, fontWeight = FontWeight.SemiBold)
private val BodyMd = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
private val BodySm = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
private val LabelLg = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
private val LabelMd = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.1.sp, fontWeight = FontWeight.Medium)

@Composable
fun HomeScreen(nav: HomeNav, vm: HomeViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Follow the app's own theme setting (Cài đặt › Giao diện), like the rest of the app.
    val c = if (LocalIsDark.current) DarkHome else LightHome
    var showHealth by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    val health = HealthInput(
        speakerEnabled = state.settings.speakerEnabled,
        notificationAccess = state.permissions.notificationAccess,
        listenerConnected = state.listenerConnected,
        tts = state.ttsStatus,
        smsWanted = state.smsBuiltIn && state.settings.smsSourceEnabled,
        smsGranted = state.permissions.sms,
        ignoringBatteryOptimization = state.permissions.ignoringBatteryOptimization,
        monitoredBanks = state.settings.selectedBanks.size
    )
    val issues = HomeStatus.issues(health)
    val speaker = HomeStatus.speaker(health)

    Column(
        Modifier
            .fillMaxSize()
            .background(c.page)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Header(c, onBell = nav.history)
        HeroCard(c, speaker, state.settings.speakerEnabled, vm::setSpeakerEnabled, vm::testSpeak)

        // Today's total (3/5) + Tạo QR (2/5)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(3f).fillMaxHeight()
                    .clip20(c.card, c.border)
                    .clickable(onClick = nav.history)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Hôm nay · Tổng tiền nhận", Modifier.weight(1f), style = LabelMd, color = c.textSecondary, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Icon(painterResource(R.drawable.ic_arrow_down), null, tint = c.green, modifier = Modifier.size(16.dp))
                }
                Text(Format.money(state.todayTotal), style = DisplayLg, color = c.green, maxLines = 1,
                    fontSize = if (state.todayTotal >= 100_000_000) 24.sp else if (state.todayTotal >= 1_000_000) 28.sp else 32.sp)
                Spacer(Modifier.weight(1f))
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(HomeStatus.todayLine(state.todayCount, state.todayBanks), Modifier.weight(1f), style = BodySm, color = c.text)
                    Icon(painterResource(R.drawable.ic_arrow_forward), null, tint = c.blue, modifier = Modifier.size(16.dp))
                }
            }
            Column(
                Modifier.weight(2f).fillMaxHeight()
                    .background(c.heroStart, RoundedCornerShape(20.dp))
                    .border(1.dp, c.blue, RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button, onClick = nav.qr)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                Box(Modifier.size(48.dp).background(Color(0x590B1220), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_qr), null, tint = Color(0xFFF4F7FC), modifier = Modifier.size(32.dp))
                }
                Text("Tạo QR", style = TitleMd, color = Color(0xFFF4F7FC))
            }
        }

        // 3 quick actions
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickTile(c, R.drawable.ic_history, c.blue, "Lịch sử", nav.history, Modifier.weight(1f))
            QuickTile(c, R.drawable.ic_bar_chart, c.green, "Thống kê", nav.reports, Modifier.weight(1f))
            QuickTile(c, R.drawable.ic_settings_gear, c.textSecondary, "Cài đặt", nav.settings, Modifier.weight(1f))
        }

        // Latest transaction
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Giao dịch gần nhất", Modifier.weight(1f), style = HeadlineMd, color = c.text)
                TextButton(onClick = nav.history, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Xem tất cả", style = LabelLg, color = c.blue)
                }
            }
            LatestCard(c, state, nav.history)
        }

        // Banks being watched (installed bank apps of the catalog) + system health
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val banks = state.settings.selectedBanks
                if (banks.isEmpty()) Chip(c, "Chưa có ngân hàng", c.amber)
                banks.forEach { Chip(c, it.displayName, c.green) }
            }
            TextButton(onClick = nav.settings, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (state.settings.selectedBanks.isEmpty()) "Xem" else "+ Thêm", style = LabelLg, color = c.blue)
            }
        }

        Column(Modifier.fillMaxWidth().clip16(c.card, if (issues.isEmpty()) c.border else c.amber.copy(alpha = 0.6f))) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable { showHealth = !showHealth }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .semantics { contentDescription = HomeStatus.healthTitle(issues) + ". Bấm để xem chi tiết" },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(if (issues.isEmpty()) R.drawable.ic_check_circle else R.drawable.ic_warning_round), null,
                    tint = if (issues.isEmpty()) c.green else c.amber, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(HomeStatus.healthTitle(issues), Modifier.weight(1f), style = BodyMd, color = c.text)
                Icon(painterResource(R.drawable.ic_chevron_right), null, tint = c.textSecondary,
                    modifier = Modifier.size(24.dp).then(if (showHealth) Modifier.rotate90() else Modifier))
            }
            AnimatedVisibility(showHealth) { HealthDetails(c, state, issues, vm) }
        }
    }
}

// ------------------------------------------------------------------ pieces

private fun Modifier.clip20(bg: Color, border: Color) =
    this.background(bg, RoundedCornerShape(20.dp)).border(1.dp, border, RoundedCornerShape(20.dp))

private fun Modifier.clip16(bg: Color, border: Color) =
    this.background(bg, RoundedCornerShape(16.dp)).border(1.dp, border, RoundedCornerShape(16.dp))

private fun Modifier.rotate90() = this.then(Modifier.rotate(90f))

@Composable
private fun Header(c: HomeColors, onBell: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).background(c.heroStart, RoundedCornerShape(12.dp))
                .border(1.dp, c.blue.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) { Image(painterResource(R.drawable.ic_app_logo), null, Modifier.size(22.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Loa Báo Tiền", style = TitleMd, color = c.text)
            Text("Tổng quan cửa hàng", style = BodySm, color = c.textSecondary)
        }
        Box(
            Modifier.size(48.dp).background(c.card, CircleShape).border(1.dp, c.border, CircleShape)
                .clickable(role = Role.Button, onClick = onBell)
                .semantics { contentDescription = "Thông báo giao dịch" },
            contentAlignment = Alignment.Center
        ) { Icon(painterResource(R.drawable.ic_notifications), null, tint = c.text, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
private fun HeroCard(c: HomeColors, speaker: SpeakerState, enabled: Boolean, onToggle: (Boolean) -> Unit, onTest: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(c.heroStart, c.heroEnd)), shape)
            .border(1.dp, c.heroBorder, shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_graphic_eq), null, tint = Color(0xFF29D9A0), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("Loa báo tiền", Modifier.weight(1f), style = HeadlineMd, color = c.heroText)
            val (bg, fg, dot) = when (speaker) {
                SpeakerState.ACTIVE -> Triple(Color(0xFF103D34), Color(0xFF29D9A0), Color(0xFF29D9A0))
                SpeakerState.OFF -> Triple(Color(0xFF1D2A40), Color(0xFF9AAAC1), Color(0xFF9AAAC1))
                SpeakerState.NEEDS_ATTENTION -> Triple(Color(0xFF3B2B12), Color(0xFFFDE68A), Color(0xFFFBBF24))
            }
            Row(
                Modifier.background(bg, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).background(dot, CircleShape))
                Spacer(Modifier.width(4.dp))
                Text(speaker.label, style = LabelMd, color = fg)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_speaker_ring), null, Modifier.size(112.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text("Tự động phát thông báo", style = TitleMd, color = c.heroText)
                    Text("Đọc khi có giao dịch mới", style = BodySm, color = c.heroTextSecondary)
                }
                Switch(
                    checked = enabled, onCheckedChange = onToggle,
                    modifier = Modifier.semantics { contentDescription = "Tự động phát thông báo" },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = Color(0xFF29D9A0), checkedThumbColor = Color(0xFF0B1220), checkedBorderColor = Color(0xFF29D9A0),
                        uncheckedTrackColor = Color(0xFF1D2A40), uncheckedThumbColor = Color(0xFF9AAAC1), uncheckedBorderColor = Color(0xFF5E708A)
                    )
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .background(Color(0xFF1D2A40), RoundedCornerShape(12.dp))
                .border(1.dp, Color(0xFF293750), RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onTest)
                .padding(12.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.ic_volume_up), null, tint = Color(0xFFF4F7FC), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Phát thử âm thanh", style = LabelLg, color = Color(0xFFF4F7FC))
        }
    }
}

@Composable
private fun QuickTile(c: HomeColors, @DrawableRes icon: Int, tint: Color, label: String, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier.heightIn(min = 56.dp).clip16(c.card, c.border).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = LabelLg, color = c.text, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun LatestCard(c: HomeColors, state: HomeUiState, onClick: () -> Unit) {
    val latest = state.latest
    Column(
        Modifier.fillMaxWidth().clip16(c.card, c.border).clickable(onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (latest == null) {
            Text("Chưa có giao dịch nào. Khi app ngân hàng báo tiền, giao dịch sẽ hiện ở đây.", style = BodyMd, color = c.textSecondary)
            return@Column
        }
        val credit = latest.type == TransactionType.CREDIT
        val bankName = state.settings.banks.firstOrNull { it.id == latest.bankId }?.displayName ?: latest.bankId
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(if (credit) c.greenContainer else c.coralContainer, CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_bank_badge), null, tint = if (credit) c.green else c.coral, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(bankName, style = TitleMd, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                latest.accountMasked?.let { Text("•••• " + it.takeLast(4), style = BodySm, color = c.textSecondary) }
            }
            Text(Format.signedMoney(latest.amount, latest.type), style = HeadlineMd, color = if (credit) c.green else c.coral)
        }
        latest.description?.takeIf { it.isNotBlank() }?.let {
            Text("ND: $it", style = BodySm, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Format.timeDate(latest.receivedAt), Modifier.weight(1f), style = BodySm, color = c.textSecondary)
            val spoken = latest.speech == SpeechStatus.SPOKEN
            Row(
                Modifier.background(if (spoken) c.greenContainer else c.elevated, CircleShape).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(if (spoken) R.drawable.ic_volume_up else R.drawable.ic_volume_off), null,
                    tint = if (spoken) c.onGreenContainer else c.textSecondary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(homeSpeechLabel(latest.speech), style = LabelMd, color = if (spoken) c.onGreenContainer else c.textSecondary)
            }
        }
    }
}

/** Short chip text: "Đã phát âm thanh" / "Không phát âm thanh" / the reason. */
private fun homeSpeechLabel(s: SpeechStatus): String = when (s) {
    SpeechStatus.SPOKEN -> "Đã phát âm thanh"
    SpeechStatus.PENDING -> "Đang chờ phát"
    SpeechStatus.FAILED -> "Phát lỗi"
    SpeechStatus.SKIPPED_DEBIT -> "Không phát âm thanh"
    else -> Format.speech(s).replace("Không đọc", "Không phát")
}

@Composable
private fun Chip(c: HomeColors, label: String, dot: Color) {
    Row(
        Modifier.background(c.card, CircleShape).border(1.dp, c.border, CircleShape).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).background(dot, CircleShape))
        Spacer(Modifier.width(4.dp))
        Text(label, style = LabelMd, color = c.text, maxLines = 1)
    }
}

/** Everything the old status card showed, with the buttons that fix each problem. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HealthDetails(c: HomeColors, state: HomeUiState, issues: List<String>, vm: HomeViewModel) {
    val context = LocalContext.current
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
        issues.forEach { Text("• $it", style = BodySm, color = c.amber) }
        StatusLine(c, "Quyền đọc thông báo", if (state.permissions.notificationAccess) "Đã cấp" else "Chưa cấp", state.permissions.notificationAccess)
        StatusLine(c, "Dịch vụ nhận thông báo", if (state.listenerConnected) "Đang kết nối" else "Chưa kết nối", state.listenerConnected)
        if (state.smsBuiltIn) StatusLine(c, "Quyền nhận SMS", if (state.permissions.sms) "Đã cấp" else "Chưa cấp",
            if (state.settings.smsSourceEnabled) state.permissions.sms else null)
        StatusLine(c, "Giọng đọc tiếng Việt", Format.tts(state.ttsStatus), when (state.ttsStatus) {
            TextToSpeechManager.Status.READY -> true
            TextToSpeechManager.Status.INITIALIZING, TextToSpeechManager.Status.NOT_INITIALIZED -> null
            else -> false
        })
        StatusLine(c, "Đang phát qua", state.output.label, if (state.output.isBluetooth) true else null)
        StatusLine(c, "Bỏ tối ưu hoá pin", if (state.permissions.ignoringBatteryOptimization) "Có" else "Chưa",
            if (state.permissions.ignoringBatteryOptimization) true else null)
        StatusLine(c, "Ngân hàng đang theo dõi", "${state.settings.selectedBanks.size}", state.settings.selectedBanks.isNotEmpty())
        if (!state.permissions.ignoringBatteryOptimization) Text(
            "Máy Xiaomi, Oppo, Samsung… có thể dừng app khi chạy nền. Hãy cho app chạy nền không giới hạn để loa không bị im.",
            style = BodySm, color = c.textSecondary
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!state.permissions.notificationAccess) FixButton(c, "Cấp quyền đọc thông báo") { SystemSettings.openNotificationAccess(context) }
            if (state.ttsStatus == TextToSpeechManager.Status.LANGUAGE_MISSING_DATA ||
                state.ttsStatus == TextToSpeechManager.Status.LANGUAGE_NOT_SUPPORTED
            ) {
                FixButton(c, "Cài giọng tiếng Việt") { TextToSpeechManager.openInstallVoiceData(context) }
                FixButton(c, "Kiểm tra lại", vm::recheckTts)
            }
            if (state.ttsStatus == TextToSpeechManager.Status.NO_ENGINE || state.ttsStatus == TextToSpeechManager.Status.ERROR) {
                FixButton(c, "Cài đặt giọng nói") { TextToSpeechManager.openTtsSettings(context) }
                FixButton(c, "Kiểm tra lại", vm::recheckTts)
            }
            if (!state.permissions.ignoringBatteryOptimization) FixButton(c, "Cài đặt pin") { SystemSettings.openBatteryOptimization(context) }
            FixButton(c, "Cài đặt ứng dụng") { SystemSettings.openAppDetails(context) }
        }
    }
}

@Composable
private fun StatusLine(c: HomeColors, label: String, value: String, ok: Boolean?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = BodySm, color = c.textSecondary)
        Text(value, style = LabelMd, color = when (ok) { true -> c.green; false -> c.coral; null -> c.text })
    }
}

@Composable
private fun FixButton(c: HomeColors, label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, border = BorderStroke(1.dp, c.border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.blue)) { Text(label, style = LabelLg) }
}

