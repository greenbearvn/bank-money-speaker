package vn.bankmoneyspeaker.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.bankmoneyspeaker.R

/*
 * Building blocks of the settings screens (design "Loa Báo Tiền — Cài đặt"): rounded cards with a 1dp border and
 * dividers, 40dp icon tiles, 18sp section titles, emerald switches, sticky "Lưu thay đổi" bar.
 * Colours come from the app theme (design palette, Theme.kt), so light mode works too.
 */

internal object SType {
    val HeadlineLg = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp, fontWeight = FontWeight.Bold)
    val TitleLg = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.Bold)
    val HeadlineMd = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.SemiBold)
    val TitleMd = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp, fontWeight = FontWeight.SemiBold)
    val BodyMd = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val BodySm = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val LabelLg = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val LabelMd = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.1.sp, fontWeight = FontWeight.Medium)
    val DisplaySm = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold)
}

internal object SColors {
    val card: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHighest
    val elevated: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val border: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
    val text: Color @Composable get() = MaterialTheme.colorScheme.onSurface
    val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val blue: Color @Composable get() = MaterialTheme.colorScheme.primary
    val green: Color @Composable get() = MaterialTheme.colorScheme.secondary
    val greenContainer: Color @Composable get() = MaterialTheme.colorScheme.secondaryContainer
    val coral: Color @Composable get() = MaterialTheme.colorScheme.error
    val coralContainer: Color @Composable get() = MaterialTheme.colorScheme.errorContainer
    val amber: Color @Composable get() = MaterialTheme.colorScheme.tertiary
    val heroStart = Color(0xFF1755D1)
    val heroText = Color(0xFFF4F7FC)
    val navy = Color(0xFF0B1220)
}

internal val CardShape = RoundedCornerShape(20.dp)

@Composable
internal fun Modifier.cardBox(shape: RoundedCornerShape = CardShape): Modifier =
    this.clip(shape).background(SColors.card).border(1.dp, SColors.border, shape)

/** Main header: icon tile + big title + optional round action. */
@Composable
internal fun MainHeader(title: String, @DrawableRes icon: Int, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).background(SColors.heroStart, RoundedCornerShape(12.dp))
                .border(1.dp, SColors.blue.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(painterResource(icon), null, tint = SColors.heroText, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(12.dp))
        Text(title, Modifier.weight(1f), style = SType.HeadlineLg, color = SColors.text)
        action?.invoke()
    }
}

/** Sub-screen header: round back button + big title. */
@Composable
internal fun SubHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(R.drawable.ic_arrow_back, "Quay lại", onBack)
        Spacer(Modifier.width(12.dp))
        Text(title, style = SType.HeadlineLg, color = SColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun RoundIconButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, highlighted: Boolean = false) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(SColors.card)
            .border(1.dp, if (highlighted) SColors.blue else SColors.border, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { Icon(painterResource(icon), null, tint = SColors.text, modifier = Modifier.size(22.dp)) }
}

@Composable
internal fun SectionTitle(text: String, color: Color = SColors.text) {
    Text(text, style = SType.HeadlineMd, color = color, modifier = Modifier.padding(top = 4.dp))
}

/** Card holding rows separated by 1dp dividers. */
@Composable
internal fun GroupCard(rows: List<@Composable () -> Unit>) {
    Column(Modifier.fillMaxWidth().cardBox()) {
        rows.forEachIndexed { i, row ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
            row()
        }
    }
}

@Composable
internal fun IconTile(@DrawableRes icon: Int, tint: Color, size: Int = 40) {
    Box(
        Modifier.size(size.dp).background(SColors.elevated, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) { Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(22.dp)) }
}

/** Row that opens a sub-screen: icon tile, title, one-line summary, chevron. */
@Composable
internal fun NavRow(@DrawableRes icon: Int, tint: Color, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = SType.TitleMd, color = SColors.text)
            subtitle?.let { Text(it, style = SType.BodySm, color = SColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Spacer(Modifier.width(8.dp))
        Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.muted)
    }
}

/** Row with a value and chevron on the right ("Khoảng thời gian kiểm tra   3 phút ›"). */
@Composable
internal fun ValueRow(title: String, value: String, onClick: () -> Unit, subtitle: String? = null, @DrawableRes icon: Int? = null,
                      iconTint: Color = SColors.blue, valueStyle: TextStyle = SType.BodyMd) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let { Icon(painterResource(it), null, tint = iconTint, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = SType.TitleMd, color = SColors.text)
            subtitle?.let { Text(it, style = SType.BodySm, color = SColors.muted) }
        }
        Text(value, style = valueStyle, color = if (valueStyle == SType.BodyMd) SColors.muted else SColors.text)
        Icon(painterResource(R.drawable.ic_chevron_right), null, tint = SColors.muted)
    }
}

/** Title (+ subtitle) on the left, switch on the right. */
@Composable
internal fun SwitchLine(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true,
                        @DrawableRes icon: Int? = null, iconTint: Color = SColors.blue, titleColor: Color = SColors.text,
                        subtitleColor: Color = SColors.muted) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let { IconTile(it, iconTint); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = SType.TitleMd, color = titleColor)
            subtitle?.let { Text(it, style = SType.BodySm, color = subtitleColor) }
        }
        Spacer(Modifier.width(12.dp))
        DesignSwitch(checked, onChange, enabled, title)
    }
}

@Composable
internal fun DesignSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true, description: String? = null) {
    Switch(
        checked = checked, onCheckedChange = onChange, enabled = enabled,
        modifier = if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
        colors = SwitchDefaults.colors(
            checkedTrackColor = Color(0xFF29D9A0), checkedThumbColor = SColors.navy, checkedBorderColor = Color(0xFF29D9A0),
            uncheckedTrackColor = SColors.elevated, uncheckedThumbColor = SColors.muted, uncheckedBorderColor = SColors.border,
            // "Luôn bật" rows (switch locked on) must still look on.
            disabledCheckedTrackColor = Color(0xFF29D9A0).copy(alpha = 0.5f), disabledCheckedThumbColor = SColors.navy,
            disabledCheckedBorderColor = Color(0xFF29D9A0).copy(alpha = 0.5f)
        )
    )
}

/** Pill: dot + label. */
@Composable
internal fun StatusPill(text: String, fg: Color, bg: Color) {
    Row(Modifier.background(bg, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(fg, CircleShape))
        Spacer(Modifier.width(4.dp))
        Text(text, style = SType.LabelMd, color = fg)
    }
}

/** Gradient hero card (blue → navy) used at the top of a few screens. */
@Composable
internal fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF1755D1), Color(0xFF0B1220))))
            .border(1.dp, Color(0x66397BFF), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content
    )
}

/** Big primary button of the sticky bottom bar. */
@Composable
internal fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                           @DrawableRes icon: Int? = null, container: Color = SColors.heroStart, content: Color = SColors.heroText) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
            .background(if (enabled) container else SColors.elevated)
            .border(1.dp, if (enabled && container == SColors.heroStart) SColors.blue else SColors.border, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let { Icon(painterResource(it), null, tint = if (enabled) content else SColors.muted, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = SType.LabelLg, color = if (enabled) content else SColors.muted)
    }
}

/** Secondary button (card colour). */
@Composable
internal fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null) {
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(SColors.elevated)
            .border(1.dp, SColors.border, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let { Icon(painterResource(it), null, tint = SColors.blue, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = SType.LabelLg, color = SColors.text)
    }
}

/** Sticky bar at the bottom of a screen with unsaved changes. */
@Composable
internal fun SaveBar(dirty: Boolean, onSave: () -> Unit, label: String = "Lưu thay đổi") {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(SColors.border))
        Box(Modifier.padding(16.dp)) {
            PrimaryButton(if (dirty) label else "Đã lưu", onSave, enabled = dirty, icon = R.drawable.ic_check)
        }
    }
}

/**
 * Back with unsaved changes asks first ("Bỏ thay đổi?"). Returns the back action to give to [SubHeader].
 */
@Composable
internal fun rememberGuardedBack(dirty: Boolean, onBack: () -> Unit, onDiscard: () -> Unit = {}): () -> Unit {
    var asking by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = dirty) { asking = true }
    if (asking) androidx.compose.material3.AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Bỏ thay đổi?") },
        text = { Text("Bạn chưa bấm Lưu thay đổi. Thoát ra thì các thay đổi trên màn này sẽ mất.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { asking = false; onDiscard(); onBack() }) { Text("Bỏ thay đổi", color = SColors.coral) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { asking = false }) { Text("Ở lại") } }
    )
    return { if (dirty) asking = true else { onDiscard(); onBack() } }
}
