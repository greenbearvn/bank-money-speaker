package vn.bankmoneyspeaker.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Drawable id of a bank's real logo ("bank_logo_<code>", from cdn.vietqr.io, bundled), 0 if there is none. */
object BankLogos {
    private val cache = HashMap<String, Int>()

    fun resName(code: String) = "bank_logo_" + code.lowercase().filter { it.isLetterOrDigit() }

    fun idOf(context: android.content.Context, code: String?): Int {
        if (code.isNullOrBlank()) return 0
        return cache.getOrPut(code) {
            @Suppress("DiscouragedApi")
            context.resources.getIdentifier(resName(code), "drawable", context.packageName)
        }
    }
}

/**
 * The bank's real logo on a white rounded tile (the logos are made for white), so it reads clearly on the dark theme.
 * Without a logo: the short code on a blue tile.
 */
@Composable
fun BankLogo(code: String?, modifier: Modifier = Modifier, width: Dp = 64.dp, height: Dp = 40.dp) {
    val context = LocalContext.current
    val id = remember(code) { BankLogos.idOf(context, code) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.size(width, height).clip(shape)
            .background(if (id != 0) Color.White else Color(0xFF1755D1))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        contentAlignment = Alignment.Center
    ) {
        if (id != 0) Image(painterResource(id), contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp))
        else Text((code ?: "?").take(4).uppercase(), color = Color(0xFFF4F7FC), fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}
