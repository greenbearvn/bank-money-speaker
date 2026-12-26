package vn.bankmoneyspeaker.ui.pos

import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloat
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.auth.PhoneNumbers
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.PosOrderEntity
import vn.bankmoneyspeaker.data.db.PosTransactionEntity
import vn.bankmoneyspeaker.data.db.PosUserEntity
import vn.bankmoneyspeaker.data.db.TxWithClass
import vn.bankmoneyspeaker.data.roleEnum
import vn.bankmoneyspeaker.data.statusEnum
import vn.bankmoneyspeaker.parser.BankCatalog
import vn.bankmoneyspeaker.pos.OrderStatus
import vn.bankmoneyspeaker.pos.Permission
import vn.bankmoneyspeaker.pos.Rbac
import vn.bankmoneyspeaker.pos.Role
import vn.bankmoneyspeaker.pos.SessionStatus
import vn.bankmoneyspeaker.ui.cashflow.CashFlowViewModel
import vn.bankmoneyspeaker.ui.cashflow.ClassifyDialog
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.settings.GroupCard
import vn.bankmoneyspeaker.ui.settings.IconTile
import vn.bankmoneyspeaker.ui.settings.MainHeader
import vn.bankmoneyspeaker.ui.settings.NavRow
import vn.bankmoneyspeaker.ui.settings.PrimaryButton
import vn.bankmoneyspeaker.ui.settings.RoundIconButton
import vn.bankmoneyspeaker.ui.settings.SColors
import vn.bankmoneyspeaker.ui.settings.SType
import vn.bankmoneyspeaker.ui.settings.SaveBar
import vn.bankmoneyspeaker.ui.settings.SecondaryButton
import vn.bankmoneyspeaker.ui.settings.SectionTitle
import vn.bankmoneyspeaker.ui.settings.StatusPill
import vn.bankmoneyspeaker.ui.settings.SubHeader
import vn.bankmoneyspeaker.ui.settings.SwitchLine
import vn.bankmoneyspeaker.ui.settings.cardBox
import vn.bankmoneyspeaker.ui.settings.rememberGuardedBack

/*
 * Redesigned "Bán hàng" (design "Loa Báo Tiền — Bán hàng", 6 screens). The PIN screens are gone: the logged-in app
 * account is the shop owner until per-account roles exist (docs/POS_DESIGN.md).
 */

private val amberBg: Color @Composable get() = MaterialTheme.colorScheme.tertiaryContainer
private val amberFg: Color @Composable get() = MaterialTheme.colorScheme.tertiary

/** Header with back button, title and a coloured count line ("2 giao dịch"). */
@Composable
private fun CountHeader(title: String, count: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(R.drawable.ic_arrow_back, "Quay lại", onBack)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = SType.HeadlineLg, color = SColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(count, style = SType.BodySm, color = amberFg)
        }
        action?.invoke()
    }
}

/** Row of "Cần xử lý": amber tile, title, count badge, chevron. */
@Composable
private fun BadgeRow(@DrawableRes icon: Int, title: String, count: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).background(if (count > 0) amberBg else SColors.elevated, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = if (count > 0) amberFg else SColors.muted, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(title, Modifier.weight(1f), style = SType.TitleMd, color = SColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$count", style = SType.LabelMd, color = if (count > 0) amberFg else SColors.muted,
            modifier = Modifier.background(if (count > 0) amberBg else SColors.elevated, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp))
        Spacer(Modifier.width(8.dp))
        Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.muted)
    }
}

@Composable
private fun Initials(name: String, size: Int, style: androidx.compose.ui.text.TextStyle) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(SColors.heroStart).border(1.dp, SColors.blue, CircleShape),
        contentAlignment = Alignment.Center
    ) { Text(PosUi.initials(name), style = style, color = SColors.heroText) }
}

/** Empty state: round icon, title, line of help. */
@Composable
private fun Empty(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(80.dp).clip(CircleShape).background(SColors.card).border(1.dp, SColors.border, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_inbox), null, tint = SColors.muted, modifier = Modifier.size(36.dp))
        }
        Text(title, style = SType.HeadlineMd, color = SColors.text, textAlign = TextAlign.Center)
        Text(text, style = SType.BodyMd, color = SColors.muted, textAlign = TextAlign.Center)
    }
}

// ================================================================== Bán hàng

/** Row of the dashboard lists: tinted tile, title + subtitle, optional count badge, chevron (design "Bán hàng — Tổng quan phiên"). */
@Composable
private fun DashRow(@DrawableRes icon: Int, tint: Color, tileBg: Color, title: String, subtitle: String?, count: Int? = null,
                    badgeFg: Color = amberFg, badgeBg: Color = amberBg, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(tileBg, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = SType.TitleMd, color = SColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = SType.BodySm, color = SColors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        count?.let { n ->
            Spacer(Modifier.width(8.dp))
            Text("$n", style = SType.LabelMd.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                color = if (n > 0) badgeFg else SColors.muted, textAlign = TextAlign.Center,
                modifier = Modifier.heightIn(min = 28.dp).background(if (n > 0) badgeBg else SColors.elevated, CircleShape).padding(horizontal = 10.dp, vertical = 6.dp))
        }
        Spacer(Modifier.width(8.dp))
        Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.muted)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), style = SType.LabelLg.copy(letterSpacing = 0.8.sp), color = SColors.muted, modifier = Modifier.padding(start = 4.dp))
}

/** Green "Đang mở" pill with a softly pulsing dot. */
@Composable
internal fun OpenPill() {
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "open")
    val a by pulse.animateFloat(1f, 0.3f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween<Float>(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "dot")
    Row(Modifier.background(SColors.greenContainer, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).graphicsLayerAlpha(a).background(SColors.green, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text("Đang mở", style = SType.LabelMd.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = SColors.green)
    }
}

private fun Modifier.graphicsLayerAlpha(a: Float) = this.then(Modifier.graphicsLayer { alpha = a })

@Composable
fun PosHomeScreen(vm: PosViewModel, user: PosUserEntity, nav: PosNav) {
    val role = user.roleEnum
    val owner = role == Role.OWNER
    val sessions by vm.sessions.collectAsState()
    val stats by vm.sessionStats.collectAsState()
    val exceptions by vm.exceptions.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val settings by vm.settings.collectAsState()
    val unclassified by vm.unclassifiedCashFlow.collectAsState()
    val account by vm.account.collectAsState()
    var openDialog by remember { mutableStateOf(false) }
    val archived = settings?.posArchivedSessions.orEmpty()
    val active = PosSessions.active(sessions, archived)
    val visibleCount = sessions.count { it.id !in archived && (it.statusEnum == SessionStatus.OPEN || Rbac.can(role, Permission.VIEW_CLOSED_SESSIONS)) }
    val canOpen = Rbac.can(role, Permission.MANAGE_SESSIONS)

    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(SColors.elevated, RoundedCornerShape(12.dp)).border(1.dp, SColors.border, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_store), null, tint = SColors.blue, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Bán hàng", style = SType.HeadlineMd.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = SColors.text)
                    Text("${role.label} · ${account?.name ?: user.name}", style = SType.LabelMd, color = SColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(SColors.elevated).border(1.dp, SColors.border, RoundedCornerShape(12.dp))
                    .clickable(role = SemanticsRole.Button, onClick = nav.myAccount).semantics { contentDescription = "Tài khoản của tôi" },
                    contentAlignment = Alignment.Center) { Initials(account?.name ?: user.name, 32, SType.LabelMd) }
            }
        }
        if (owner && accounts.none { it.active }) item {
            Row(Modifier.fillMaxWidth().background(amberBg, RoundedCornerShape(16.dp)).clickable(onClick = nav.accounts).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_warning), null, tint = amberFg)
                Spacer(Modifier.width(12.dp))
                Text("Chưa có tài khoản nhận tiền. Bấm để thêm trước khi tạo đơn.", Modifier.weight(1f), style = SType.BodyMd, color = SColors.text)
            }
        }
        // ---- Active sessions: one big card / up to two compact cards / empty card.
        item {
            when {
                active.size == 1 -> ActiveSessionHero(active[0], stats[active[0].id]) { nav.session(active[0].id) }
                active.size > 1 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SectionLabel("Phiên đang mở (${active.size})") }
                        Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable {
                            vm.sessionFilter.value = SessionFilter(tab = SessionTab.OPEN); nav.sessions()
                        }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Xem tất cả", style = SType.LabelLg, color = SColors.text)
                            Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.blue)
                        }
                    }
                    active.take(2).forEachIndexed { i, s -> ActiveSessionCompact(s, stats[s.id], primary = i == 0) { nav.session(s.id) } }
                }
                else -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SColors.card)
                    .border(1.dp, SColors.border, RoundedCornerShape(24.dp)).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(56.dp).background(SColors.elevated, RoundedCornerShape(20.dp)).border(1.dp, SColors.border, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_store), null, tint = SColors.blue, modifier = Modifier.size(30.dp)) }
                    Text("Chưa có phiên bán hàng", style = SType.TitleLg, color = SColors.text)
                    Text(if (canOpen) "Mở phiên mới để tạo đơn, mã QR và đối soát tiền vào theo thời gian thực."
                    else "Chưa có phiên đang mở. Hãy nhờ chủ cửa hàng mở phiên.", style = SType.BodyMd, color = SColors.muted, textAlign = TextAlign.Center)
                    if (canOpen) vn.bankmoneyspeaker.ui.qr.GradientButton("Mở phiên mới", { openDialog = true }, Modifier.padding(top = 8.dp), icon = R.drawable.ic_add_circle)
                }
            }
        }
        if (owner) item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Cần xử lý")
                GroupCard(listOf(
                    { DashRow(R.drawable.ic_warning, SColors.coral, SColors.coralContainer, "Giao dịch cần xử lý", "Chờ xác nhận hoặc đối soát lại",
                        exceptions.size, badgeFg = SColors.coral, badgeBg = SColors.coralContainer, onClick = nav.exceptions) },
                    { DashRow(R.drawable.ic_category, amberFg, amberBg, "Thu chi chưa phân loại", "Cần gắn danh mục thu chi", unclassified, onClick = nav.unclassified) }
                ))
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Phiên bán hàng")
                Column(Modifier.fillMaxWidth().cardBox(RoundedCornerShape(24.dp)).padding(vertical = 4.dp)) {
                    DashRow(R.drawable.ic_inventory, SColors.blue, SColors.elevated, "Quản lý phiên",
                        if (owner) "Tra cứu, lọc & kho lưu trữ · $visibleCount phiên" else "Các phiên đang mở", onClick = {
                            vm.sessionFilter.value = SessionFilter(); nav.sessions()
                        })
                    if (canOpen) Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                        vn.bankmoneyspeaker.ui.qr.OutlineAction("Mở phiên mới", R.drawable.ic_add_circle, Modifier.fillMaxWidth()) { openDialog = true }
                    }
                }
            }
        }
        if (owner) item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Quản lý cửa hàng")
                val activeAcc = accounts.count { it.active }
                GroupCard(buildList {
                    if (Rbac.can(role, Permission.VIEW_REPORTS)) add { DashRow(R.drawable.ic_bar_chart, SColors.blue, SColors.elevated, "Báo cáo", "Dòng tiền và cơ cấu chi", onClick = nav.reports) }
                    add { DashRow(R.drawable.ic_wallet, SColors.blue, SColors.elevated, "Thu chi", "Nhập hàng, chi phí, công nợ nhà cung cấp", onClick = nav.cashFlow) }
                    add { DashRow(R.drawable.ic_bank, SColors.blue, SColors.elevated, "Tài khoản nhận", if (activeAcc > 0) "$activeAcc tài khoản đang dùng" else "Chưa có tài khoản", onClick = nav.accounts) }
                    add { DashRow(R.drawable.ic_group, SColors.blue, SColors.elevated, "Nhân viên", null, onClick = nav.users) }
                    add { DashRow(R.drawable.ic_history, SColors.blue, SColors.elevated, "Nhật ký", null, onClick = nav.audit) }
                })
            }
        }
        if (owner) item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Cài đặt bán hàng")
                GroupCard(listOf(
                    { DashRow(R.drawable.ic_qr, SColors.blue, SColors.elevated, "Cài đặt QR thanh toán",
                        settings?.let { PosUi.expiryLabel(it.posQrExpiryMinutes) + " · nội dung, tự tạo QR mới" }, onClick = nav.qrSettings) },
                    { DashRow(R.drawable.ic_archive, SColors.blue, SColors.elevated, "Quản lý lưu trữ phiên",
                        settings?.let { if (it.posAutoArchive) "Tự động lưu trữ sau ${it.posAutoArchiveDays} ngày" else "Tự động lưu trữ đang tắt" }, onClick = nav.archiveSettings) }
                ))
            }
        }
    }

    if (openDialog) OpenSessionDialog(vm, nav) { openDialog = false }
}

/** "Mở phiên bán hàng mới": the code is made from the date, nothing to type (session names were dropped on purpose). */
@Composable
internal fun OpenSessionDialog(vm: PosViewModel, nav: PosNav, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_point_of_sale), null, tint = SColors.blue) },
        title = { Text("Mở phiên bán hàng mới") },
        text = {
            Text("Mã phiên tự sinh theo ngày, ví dụ 261226S1 = phiên 1 ngày 26/12/26. " +
                "Đơn trong phiên đánh số lại từ 1: 261226S1D1, 261226S1D2, ...")
        },
        confirmButton = { TextButton(onClick = { onDismiss(); vm.runFor(nav.session) { vm.repo.openSession() } }) { Text("Mở phiên ngay") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

@Composable
private fun ActiveSessionHero(s: vn.bankmoneyspeaker.data.db.PosSessionEntity, st: vn.bankmoneyspeaker.data.db.SessionStats?, onEnter: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SColors.card).border(1.dp, SColors.border, RoundedCornerShape(24.dp))
        .clickable(onClick = onEnter).padding(20.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                OpenPill()
                Spacer(Modifier.size(10.dp))
                Text("Phiên ${s.code}", style = SType.TitleLg, color = SColors.text)
                Text(PosSessions.openedLine(s), style = SType.BodySm, color = SColors.muted)
            }
            Box(Modifier.size(44.dp).background(SColors.elevated, RoundedCornerShape(16.dp)).border(1.dp, SColors.border, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_point_of_sale), null, tint = SColors.green) }
        }
        Spacer(Modifier.size(16.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
        Spacer(Modifier.size(14.dp))
        Text("Tiền nhận trong phiên", style = SType.LabelMd, color = SColors.muted)
        Text(Format.money(st?.received ?: 0), style = androidx.compose.ui.text.TextStyle(fontSize = 32.sp, lineHeight = 38.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, letterSpacing = (-0.5).sp), color = SColors.green)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_receipt), null, tint = SColors.blue, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("${st?.transactions ?: 0} giao dịch", style = SType.BodySm, color = SColors.muted)
            Text("  •  ", style = SType.BodySm, color = SColors.border)
            Icon(painterResource(R.drawable.ic_check_circle), null, tint = SColors.green, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("${st?.paidOrders ?: 0}/${st?.orders ?: 0} đơn đã thanh toán", style = SType.BodySm, color = SColors.muted)
        }
        Spacer(Modifier.size(16.dp))
        vn.bankmoneyspeaker.ui.qr.GradientButton("Vào phiên bán hàng", onEnter, icon = R.drawable.ic_arrow_forward)
    }
}

@Composable
private fun ActiveSessionCompact(s: vn.bankmoneyspeaker.data.db.PosSessionEntity, st: vn.bankmoneyspeaker.data.db.SessionStats?, primary: Boolean, onEnter: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SColors.card).border(1.dp, SColors.border, RoundedCornerShape(24.dp))
        .clickable(onClick = onEnter).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OpenPill(); Spacer(Modifier.width(8.dp))
                    Text("Phiên ${s.code}", style = SType.TitleMd, color = SColors.text)
                }
                Text(PosSessions.openedLine(s), style = SType.BodySm, color = SColors.muted, modifier = Modifier.padding(top = 4.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Format.money(st?.received ?: 0), style = SType.TitleLg, color = SColors.green)
                Text("${st?.transactions ?: 0} giao dịch", style = SType.LabelMd, color = SColors.muted)
            }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp).height(1.dp).background(SColors.border))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            if (primary) vn.bankmoneyspeaker.ui.qr.GradientButton("Vào phiên bán hàng", onEnter, Modifier.width(230.dp), icon = R.drawable.ic_arrow_forward)
            else vn.bankmoneyspeaker.ui.qr.OutlineAction("Vào phiên bán hàng", R.drawable.ic_arrow_forward, Modifier.width(230.dp), onClick = onEnter)
        }
    }
}

// ================================================================== Giao dịch cần xử lý

@Composable
fun PosExceptionsScreen(vm: PosViewModel, nav: PosNav) {
    PosMessages(vm)
    val exceptions by vm.exceptions.collectAsState()
    val all by vm.allTransactions.collectAsState()
    var showAll by remember { mutableStateOf(false) }
    val list = if (showAll) all else exceptions
    var orderCodes by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    LaunchedEffect(list) {
        orderCodes = list.mapNotNull { it.orderId }.distinct().associateWith { id -> vm.repo.order(id)?.code ?: "" }
    }
    var reviewing by remember { mutableStateOf<Long?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            CountHeader("Giao dịch cần xử lý", if (showAll) "${all.size} giao dịch bán hàng" else "${exceptions.size} giao dịch", nav.back) {
                Text(if (showAll) "Cần xử lý" else "Tất cả", style = SType.LabelMd, color = SColors.muted,
                    modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(SColors.card)
                        .border(1.dp, SColors.border, RoundedCornerShape(16.dp)).clickable { showAll = !showAll }.padding(horizontal = 12.dp, vertical = 16.dp))
            }
        }
        if (list.isEmpty()) item {
            if (showAll) Empty("Chưa có giao dịch bán hàng", "Tiền vào khớp với đơn bán hàng sẽ xuất hiện tại đây.")
            else Empty("Không có giao dịch cần xử lý", "Các giao dịch cần xác nhận sẽ xuất hiện tại đây.")
        }
        items(list, key = { it.id }) { t -> ExceptionCard(t, t.orderId?.let { orderCodes[it] }) { reviewing = t.id } }
    }

    reviewing?.let { id ->
        val t = list.firstOrNull { it.id == id } ?: all.firstOrNull { it.id == id }
        if (t == null) reviewing = null else ReviewSheet(vm, t, nav, onDismiss = { reviewing = null })
    }
}

@Composable
private fun ExceptionCard(t: PosTransactionEntity, orderCode: String?, onClick: () -> Unit) {
    val exception = t.statusEnum.isException
    val accent = if (exception) amberFg else SColors.green
    Column(
        Modifier.fillMaxWidth().cardBox(RoundedCornerShape(24.dp)).clickable(onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(PosUi.txBadge(t), accent, if (exception) amberBg else SColors.greenContainer)
            Spacer(Modifier.width(8.dp))
            Text(orderCode?.takeIf { it.isNotEmpty() }?.let { "Đơn #$it" } ?: "Chưa gắn đơn", Modifier.weight(1f), style = SType.LabelMd, color = SColors.muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.muted)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(BankCatalog.displayName(t.bankId), Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
            Text(Format.money(t.amount), style = SType.TitleLg, color = accent)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(PosUi.txReason(t), Modifier.weight(1f), style = SType.BodySm, color = SColors.muted)
            Spacer(Modifier.width(8.dp))
            Text(PosUi.shortTime(t.receivedAt), style = SType.LabelMd, color = SColors.muted)
        }
    }
}

/** Owner actions on one transaction: confirm paid, link to another order, reject (design "Giao dịch cần xử lý"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewSheet(vm: PosViewModel, t: PosTransactionEntity, nav: PosNav, onDismiss: () -> Unit) {
    var order by remember(t.orderId, t.status) { mutableStateOf<PosOrderEntity?>(null) }
    LaunchedEffect(t.orderId, t.status) { order = t.orderId?.let { vm.repo.order(it) } }
    var confirm by remember { mutableStateOf(false) }
    var reject by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf(false) }
    val exception = t.statusEnum.isException
    val o = order

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(BankCatalog.displayName(t.bankId), Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                RoundIconButton(R.drawable.ic_close, "Đóng", onDismiss)
            }
            Column(Modifier.fillMaxWidth().background(SColors.elevated, RoundedCornerShape(20.dp)).border(1.dp, SColors.border, RoundedCornerShape(20.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(Format.money(t.amount), style = SType.DisplaySm, color = if (exception) amberFg else SColors.green)
                Text(PosUi.timeDate(t.receivedAt) + " · " + (o?.let { "Đơn #${it.code}" } ?: "Chưa gắn đơn"), style = SType.BodySm, color = SColors.muted)
                Text(PosUi.txReason(t), style = SType.BodySm, color = SColors.text)
                if (o != null && o.amount > 0 && t.amount != o.amount) Text(
                    if (t.amount < o.amount) "Thiếu ${Format.money(o.amount - t.amount)} so với đơn ${Format.money(o.amount)}"
                    else "Thừa ${Format.money(t.amount - o.amount)} so với đơn ${Format.money(o.amount)}",
                    style = SType.BodySm, color = SColors.coral)
                t.description?.takeIf { it.isNotBlank() }?.let { Text("Nội dung: $it", style = SType.BodySm, color = SColors.muted) }
                if (!exception) Text("Trạng thái: ${t.statusEnum.label}", style = SType.BodySm, color = SColors.muted)
            }
            if (exception) {
                val canConfirm = o != null && o.statusEnum != OrderStatus.PAID
                PrimaryButton("Xác nhận đã thanh toán", { confirm = true }, enabled = canConfirm)
                if (!canConfirm) Text(if (o == null) "Chưa gắn với đơn nào: liên kết với đơn trước rồi mới xác nhận." else "Đơn này đã thanh toán.",
                    style = SType.BodySm, color = SColors.muted)
                SecondaryButton("Liên kết với đơn khác", { link = true }, Modifier.fillMaxWidth())
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp)).background(SColors.coralContainer)
                        .border(1.dp, SColors.coral, RoundedCornerShape(20.dp)).clickable(role = SemanticsRole.Button) { reject = true }.padding(12.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) { Text("Từ chối xác nhận", style = SType.LabelLg, color = SColors.coral) }
            }
            Text("Xem chi tiết giao dịch", style = SType.LabelLg, color = SColors.blue, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { onDismiss(); nav.tx(t.id) }.padding(12.dp))
        }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Xác nhận đã thanh toán?") },
        text = { Text("Đơn ${o?.code ?: ""} sẽ chuyển sang Đã thanh toán và loa đọc thông báo đã nhận tiền.") },
        confirmButton = { TextButton(onClick = { confirm = false; onDismiss(); vm.confirmPaid(t.id) }) { Text("Xác nhận") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Hủy") } }
    )
    if (reject) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reject = false },
            title = { Text("Từ chối xác nhận giao dịch này?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Giao dịch sẽ không được tính cho đơn nào.")
                    OutlinedTextField(reason, { reason = it.take(200) }, label = { Text("Lý do (tuỳ chọn)") })
                }
            },
            confirmButton = { TextButton(onClick = { reject = false; onDismiss(); vm.run("Đã từ chối") { vm.repo.reject(t.id, reason) } }) { Text("Từ chối", color = SColors.coral) } },
            dismissButton = { TextButton(onClick = { reject = false }) { Text("Hủy") } }
        )
    }
    if (link) LinkDialog(vm, onDismiss = { link = false }) { target ->
        link = false; vm.run("Đã liên kết với ${target.code}") { vm.repo.link(t.id, target.id) }
    }
}

/** Toast-like messages of [PosViewModel] (same as the other POS screens). */
@Composable
private fun PosMessages(vm: PosViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { vm.messages.collect { android.widget.Toast.makeText(ctx, it, android.widget.Toast.LENGTH_SHORT).show() } }
}

// ================================================================== Thu chi chưa phân loại

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosUnclassifiedScreen(vm: PosViewModel, cashVm: CashFlowViewModel, nav: PosNav) {
    PosMessages(vm)
    val list by cashVm.unclassifiedTxs.collectAsState()
    val suggestions by cashVm.unclassifiedSuggestions.collectAsState()
    var picking by remember { mutableStateOf<TxWithClass?>(null) }
    var detailed by remember { mutableStateOf<TxWithClass?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val items = list.orEmpty()
            item { CountHeader("Thu chi chưa phân loại", "${items.size} giao dịch cần phân loại", nav.back) }
            if (list != null && items.isEmpty()) item { Empty("Đã phân loại hết", "Giao dịch tiền vào/ra chưa rõ loại sẽ xuất hiện tại đây.") }
            if (items.isNotEmpty()) item {
                GroupCard(items.map { t -> @Composable { UnclassifiedRow(t) { picking = t } } })
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }

    picking?.let { t ->
        val debit = t.tx.type == TransactionType.DEBIT
        val amount = (if (debit) "-" else "+") + Format.money(t.tx.amount)
        val suggestion = suggestions[t.tx.id]?.category
        ModalBottomSheet(onDismissRequest = { picking = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SColors.card) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Phân loại · ${BankCatalog.displayName(t.tx.bankId)} ($amount)", Modifier.weight(1f), style = SType.HeadlineMd, color = SColors.text)
                    RoundIconButton(R.drawable.ic_close, "Đóng", { picking = null })
                }
                PosUi.choices(t.tx.type).forEach { c ->
                    val suggested = c.category == suggestion
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp)).background(SColors.elevated)
                            .border(1.dp, if (suggested) SColors.blue else SColors.border, RoundedCornerShape(20.dp))
                            .clickable(role = SemanticsRole.Button) {
                                picking = null
                                vm.classify(t.tx.id, c.category) { r ->
                                    scope.launch {
                                        snackbar.currentSnackbarData?.dismiss()
                                        if (snackbar.showSnackbar("Đã xếp vào ${c.label}", actionLabel = "Hoàn tác", withDismissAction = true,
                                                duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) vm.undoClassify(r)
                                    }
                                }
                            }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(c.label, Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
                        if (suggested) Text("Gợi ý", style = SType.LabelMd, color = SColors.blue)
                    }
                }
                Text("Phân loại chi tiết (nhà cung cấp, công nợ…)", style = SType.LabelLg, color = SColors.blue, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable { detailed = t; picking = null }.padding(12.dp))
            }
        }
    }
    detailed?.let { t -> ClassifyDialog(cashVm, t, suggestions[t.tx.id], onDismiss = { detailed = null }) }
}

@Composable
private fun UnclassifiedRow(t: TxWithClass, onClick: () -> Unit) {
    val debit = t.tx.type == TransactionType.DEBIT
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(BankCatalog.displayName(t.tx.bankId), style = SType.TitleMd, color = SColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Text("Chưa phân loại", style = SType.LabelMd, color = amberFg,
                    modifier = Modifier.background(amberBg, CircleShape).padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Text(t.tx.description?.takeIf { it.isNotBlank() } ?: if (debit) "Chuyển khoản" else "Nhận tiền", style = SType.BodySm, color = SColors.muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(PosUi.dateTime(t.tx.receivedAt), style = SType.LabelMd, color = SColors.muted)
        }
        Spacer(Modifier.width(12.dp))
        Text((if (debit) "-" else "+") + Format.money(t.tx.amount), style = SType.TitleMd,
            color = if (debit) SColors.coral else SColors.green)
    }
}

// ================================================================== Cài đặt QR

@Composable
fun PosQrSettingsScreen(vm: PosViewModel, nav: PosNav) {
    val settings by vm.settings.collectAsState()
    val s = settings ?: return
    var minutes by remember(s.posQrExpiryMinutes) { mutableStateOf(s.posQrExpiryMinutes) }
    var includeAmount by remember(s.posQrIncludeAmount) { mutableStateOf(s.posQrIncludeAmount) }
    var autoNext by remember(s.posAutoNext) { mutableStateOf(s.posAutoNext) }
    var saved by remember { mutableStateOf(false) }
    val dirty = minutes != s.posQrExpiryMinutes || includeAmount != s.posQrIncludeAmount || autoNext != s.posAutoNext
    val back = rememberGuardedBack(dirty, nav.back)
    val invalid = !PosUi.expiryValid(minutes)
    LaunchedEffect(saved) { if (saved) { delay(2000); saved = false } }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SubHeader("Cài đặt QR", back)
            if (saved) Row(Modifier.fillMaxWidth().background(SColors.greenContainer, RoundedCornerShape(20.dp)).border(1.dp, SColors.green, RoundedCornerShape(20.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_check_circle), null, tint = SColors.green)
                Spacer(Modifier.width(8.dp))
                Text("Đã lưu thay đổi.", style = SType.LabelLg, color = SColors.text)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("QR hết hạn")
                Column(Modifier.fillMaxWidth().cardBox().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Thời hạn QR", Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
                        StepButton(R.drawable.ic_remove, "Giảm thời hạn") { minutes = PosUi.stepExpiry(minutes, -1) }
                        Text(if (minutes <= 0) "0 phút" else "$minutes phút", style = SType.TitleMd, color = SColors.text,
                            textAlign = TextAlign.Center, modifier = Modifier.width(76.dp))
                        StepButton(R.drawable.ic_add, "Tăng thời hạn") { minutes = PosUi.stepExpiry(minutes, 1) }
                    }
                    if (invalid && minutes != s.posQrExpiryMinutes)
                        Text("Thời hạn QR không hợp lệ: chọn từ ${PosUi.MIN_EXPIRY} đến ${PosUi.MAX_EXPIRY} phút.", style = SType.BodySm, color = SColors.coral)
                    else if (invalid) Text("Hiện QR không hết hạn. Chọn thời hạn rồi bấm Lưu.", style = SType.BodySm, color = SColors.muted)
                    Text("QR hết hạn sau thời gian này. Khoản tiền đúng đến muộn vẫn được xác nhận.", style = SType.BodySm, color = SColors.muted)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Nội dung QR")
                Box(Modifier.fillMaxWidth().cardBox()) {
                    SwitchLine("Kèm số tiền đơn hàng", "Hiển thị sẵn số tiền cần thanh toán trong mã QR.", includeAmount, { includeAmount = it })
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Sau khi thanh toán")
                Box(Modifier.fillMaxWidth().cardBox()) {
                    SwitchLine("Tự tạo QR mới", "Sau khi thanh toán, hiển thị QR mới toàn màn hình để khách tự nhập số tiền.", autoNext, { autoNext = it })
                }
            }
            Spacer(Modifier.size(8.dp))
        }
        SaveBar(dirty, onSave = { if (!invalid) vm.saveQrSettings(minutes, includeAmount, autoNext) { saved = true } })
    }
}

@Composable
private fun StepButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(16.dp)).background(SColors.elevated).border(1.dp, SColors.border, RoundedCornerShape(16.dp))
            .clickable(role = SemanticsRole.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { Icon(painterResource(icon), null, tint = SColors.text, modifier = Modifier.size(20.dp)) }
}

// ================================================================== Tài khoản của tôi

@Composable
fun PosMyAccountScreen(vm: PosViewModel, nav: PosNav) {
    val account by vm.account.collectAsState()
    val user by vm.currentUser.collectAsState()
    var confirmLogout by remember { mutableStateOf(false) }
    val name = account?.name ?: user?.name ?: ""
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SubHeader("Tài khoản của tôi", nav.back)
            Row(Modifier.fillMaxWidth().cardBox(RoundedCornerShape(24.dp)).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Initials(name, 56, SType.HeadlineMd)
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name, style = SType.TitleLg, color = SColors.text)
                    Text((user?.roleEnum ?: Role.OWNER).label, style = SType.LabelMd, color = SColors.muted,
                        modifier = Modifier.background(SColors.elevated, CircleShape).border(1.dp, SColors.border, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 4.dp))
                    account?.phone?.let { Text(PhoneNumbers.display(it), style = SType.BodySm, color = SColors.muted) }
                }
            }
            Row(Modifier.fillMaxWidth().cardBox().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(R.drawable.ic_shield, SColors.blue)
                Spacer(Modifier.width(12.dp))
                Text("Quyền trong Bán hàng lấy theo tài khoản đăng nhập. Tạm thời mọi tài khoản đăng nhập là chủ cửa hàng; " +
                    "phân quyền nhân viên sẽ có ở bản sau.", style = SType.BodySm, color = SColors.muted)
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp)).background(SColors.coralContainer)
                .border(1.dp, SColors.coral, RoundedCornerShape(20.dp)).clickable(role = SemanticsRole.Button) { confirmLogout = true }.padding(12.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.ic_logout), null, tint = SColors.coral)
            Spacer(Modifier.width(8.dp))
            Text("Đăng xuất", style = SType.LabelLg, color = SColors.coral)
        }
    }
    if (confirmLogout) AlertDialog(
        onDismissRequest = { confirmLogout = false },
        title = { Text("Đăng xuất?") },
        text = { Text("Bạn có muốn đăng xuất khỏi tài khoản này không? Loa vẫn báo tiền khi đã đăng xuất.") },
        confirmButton = { TextButton(onClick = { confirmLogout = false; vm.logoutAccount() }) { Text("Đăng xuất", color = SColors.coral) } },
        dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Hủy") } }
    )
}
