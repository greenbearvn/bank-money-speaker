package vn.bankmoneyspeaker.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.bankmoneyspeaker.ui.theme.LocalIsDark

/** One tab of the bottom bar; [raised] = the big QR button in the middle of the design. */
data class BarItem(val key: String, val label: String, val icon: ImageVector, val raised: Boolean = false)

private data class BarColors(
    val bg: Color, val border: Color, val selected: Color, val label: Color, val unselected: Color,
    val raisedBg: Color, val raisedBorder: Color
)

private val DarkBar = BarColors(
    bg = Color(0xFF151F32), border = Color(0xFF293750), selected = Color(0xFF397BFF), label = Color(0xFFF4F7FC),
    unselected = Color(0xFF9AAAC1), raisedBg = Color(0xFF1755D1), raisedBorder = Color(0xFF397BFF)
)
private val LightBar = BarColors(
    bg = Color(0xFFFFFFFF), border = Color(0xFFCBD5E1), selected = Color(0xFF0054CB), label = Color(0xFF0F172A),
    unselected = Color(0xFF475569), raisedBg = Color(0xFF246DF1), raisedBorder = Color(0xFF0054CB)
)

private val BarLabel = TextStyle(fontSize = 12.sp, lineHeight = 14.sp, letterSpacing = 0.1.sp, fontWeight = FontWeight.Medium)

/** How far the QR button sticks out above the bar. */
private val RaiseBy = 16.dp
private val TopPad = 6.dp
private val IconSlot = 24.dp
private val RaisedSize = 48.dp

/**
 * Bottom navigation of the "Bold Smart POS" design: navy surface, top border, blue selected tab, QR button sticking out.
 * Tabs keep one compact height; the QR button is drawn in a thin strip above the bar (inside this composable's bounds,
 * so the whole button is tappable).
 */
@Composable
fun AppBottomBar(items: List<BarItem>, selectedKey: String?, onSelect: (BarItem) -> Unit) {
    val c = if (LocalIsDark.current) DarkBar else LightBar
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            // Transparent strip for the part of the QR button above the bar.
            Spacer(Modifier.height(RaiseBy))
            Column(Modifier.fillMaxWidth().background(c.bg)) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp).padding(top = TopPad, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val selected = item.key == selectedKey
                        Column(
                            Modifier.weight(1f).heightIn(min = 48.dp)
                                .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(item) }),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Top)
                        ) {
                            if (item.raised) Spacer(Modifier.size(IconSlot))
                            else Icon(item.icon, null, tint = if (selected) c.selected else c.unselected, modifier = Modifier.size(IconSlot))
                            Text(
                                item.label, style = BarLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                color = if (selected || item.raised) c.label else c.unselected,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
        // The QR button, over its tab slot: bottom edge where a normal icon ends.
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            items.forEach { item ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                    if (item.raised) {
                        val selected = item.key == selectedKey
                        Box(
                            Modifier.padding(top = (RaiseBy + 1.dp + TopPad + IconSlot - RaisedSize).coerceAtLeast(0.dp))
                                .size(RaisedSize)
                                .background(c.raisedBg, RoundedCornerShape(20.dp))
                                .border(if (selected) 2.dp else 1.dp, if (selected) Color.White.copy(alpha = 0.7f) else c.raisedBorder,
                                    RoundedCornerShape(20.dp))
                                // The tab below already says "Tạo QR" to screen readers.
                                .clearAndSetSemantics { }
                                .clickable { onSelect(item) },
                            contentAlignment = Alignment.Center
                        ) { Icon(item.icon, null, tint = Color(0xFFF4F7FC), modifier = Modifier.size(24.dp)) }
                    }
                }
            }
        }
    }
}
