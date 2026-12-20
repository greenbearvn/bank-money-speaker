package vn.bankmoneyspeaker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import java.time.LocalTime

private val Green = Color(0xFF0B8F5A)
private val GreenDark = Color(0xFF5FD9A0)

private val LightColors = lightColorScheme(primary = Green, secondary = Color(0xFF4E6357))
private val DarkColors = darkColorScheme(primary = GreenDark, secondary = Color(0xFFB4CCBC))

/** Giao diện hiện tại có đang tối không (để chọn màu tiền vào / ra đủ tương phản). */
val LocalIsDark = staticCompositionLocalOf { false }

val CreditColor: Color @Composable get() = if (LocalIsDark.current) Color(0xFF66D99B) else Color(0xFF0B8F5A)
val DebitColor: Color @Composable get() = if (LocalIsDark.current) Color(0xFFFF8A80) else Color(0xFFC62828)

/**
 * Tính giao diện tối/sáng theo chế độ. AUTO_TIME tự đổi đúng lúc đến giờ (hẹn giờ tới mốc chuyển kế tiếp),
 * không cần mở lại app.
 */
@Composable
fun rememberIsDark(mode: ThemeMode, darkStart: Int, darkEnd: Int): Boolean {
    val systemDark = isSystemInDarkTheme()
    var minute by remember { mutableIntStateOf(LocalTime.now().let { it.hour * 60 + it.minute }) }
    if (mode == ThemeMode.AUTO_TIME) {
        LaunchedEffect(darkStart, darkEnd) {
            while (true) {
                val now = LocalTime.now()
                minute = now.hour * 60 + now.minute
                val wait = ThemeSchedule.millisUntilNextSwitch(minute, now.second, darkStart, darkEnd)
                // Kiểm tra lại tối đa mỗi 15 phút (phòng khi người dùng đổi giờ hệ thống).
                delay(wait.coerceIn(1_000L, 15 * 60_000L))
            }
        }
    }
    return ThemeSchedule.isDark(mode, systemDark, minute, darkStart, darkEnd)
}

@Composable
fun BankMoneySpeakerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(LocalIsDark provides darkTheme) {
        MaterialTheme(colorScheme = colorScheme, content = content)
    }
}
