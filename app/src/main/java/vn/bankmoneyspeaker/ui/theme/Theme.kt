package vn.bankmoneyspeaker.ui.theme

import androidx.lifecycle.repeatOnLifecycle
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

/*
 * Colours of the "Bold Smart POS" design (stitch_loa_b_o_ti_n_dashboard, Tailwind tokens light-* / dark-*):
 * blue primary, emerald secondary (money in), coral error (money out), amber tertiary (warnings), navy surfaces.
 * Card colour (surfaceContainerHighest) is the design's card surface so Material cards look like its cards.
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF0054CB), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF246DF1), onPrimaryContainer = Color(0xFFFEFCFF),
    secondary = Color(0xFF006C4D), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD1FAE5), onSecondaryContainer = Color(0xFF005139),
    tertiary = Color(0xFFB45309), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7), onTertiaryContainer = Color(0xFF78350F),
    error = Color(0xFFC81E32), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE4E6), onErrorContainer = Color(0xFF891B2A),
    background = Color(0xFFF4F7FC), onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF4F7FC), onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE4EBF7), onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFF94A3B8), outlineVariant = Color(0xFFCBD5E1),
    inverseSurface = Color(0xFF1D2A40), inverseOnSurface = Color(0xFFF4F7FC), inversePrimary = Color(0xFF397BFF),
    surfaceTint = Color(0xFF0054CB),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFEDF2FA),
    surfaceContainer = Color(0xFFE4EBF7), surfaceContainerHigh = Color(0xFFDCE4F2),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    surfaceBright = Color(0xFFFFFFFF), surfaceDim = Color(0xFFDCE4F2)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF397BFF), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1755D1), onPrimaryContainer = Color(0xFFF4F7FC),
    secondary = Color(0xFF29D9A0), onSecondary = Color(0xFF062E22),
    secondaryContainer = Color(0xFF103D34), onSecondaryContainer = Color(0xFF29D9A0),
    tertiary = Color(0xFFFBBF24), onTertiary = Color(0xFF3B2200),
    tertiaryContainer = Color(0xFF3B2B12), onTertiaryContainer = Color(0xFFFDE68A),
    error = Color(0xFFFF747C), onError = Color(0xFF3B060B),
    errorContainer = Color(0xFF3B1A24), onErrorContainer = Color(0xFFFF9CA2),
    background = Color(0xFF0B1220), onBackground = Color(0xFFF4F7FC),
    surface = Color(0xFF0B1220), onSurface = Color(0xFFF4F7FC),
    surfaceVariant = Color(0xFF1D2A40), onSurfaceVariant = Color(0xFF9AAAC1),
    outline = Color(0xFF5E708A), outlineVariant = Color(0xFF293750),
    inverseSurface = Color(0xFFF4F7FC), inverseOnSurface = Color(0xFF0F172A), inversePrimary = Color(0xFF0054CB),
    surfaceTint = Color(0xFF397BFF),
    surfaceContainerLowest = Color(0xFF070D18), surfaceContainerLow = Color(0xFF111A2B),
    surfaceContainer = Color(0xFF151F32), surfaceContainerHigh = Color(0xFF1D2A40),
    surfaceContainerHighest = Color(0xFF151F32),
    surfaceBright = Color(0xFF25344E), surfaceDim = Color(0xFF0B1220)
)

/** Giao diện hiện tại có đang tối không (để chọn màu tiền vào / ra đủ tương phản). */
val LocalIsDark = staticCompositionLocalOf { false }

val CreditColor: Color @Composable get() = if (LocalIsDark.current) Color(0xFF29D9A0) else Color(0xFF006C4D)
val DebitColor: Color @Composable get() = if (LocalIsDark.current) Color(0xFFFF747C) else Color(0xFFC81E32)

/**
 * Tính giao diện tối/sáng theo chế độ. AUTO_TIME tự đổi đúng lúc đến giờ (hẹn giờ tới mốc chuyển kế tiếp),
 * không cần mở lại app.
 */
@Composable
fun rememberIsDark(mode: ThemeMode, darkStart: Int, darkEnd: Int): Boolean {
    val systemDark = isSystemInDarkTheme()
    var minute by remember { mutableIntStateOf(LocalTime.now().let { it.hour * 60 + it.minute }) }
    if (mode == ThemeMode.AUTO_TIME) {
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(darkStart, darkEnd, lifecycle) {
            // Only while the app is on screen: in the background nothing is drawn, so there is nothing to switch.
            // Coming back re-reads the clock at once.
            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                while (true) {
                    val now = LocalTime.now()
                    minute = now.hour * 60 + now.minute
                    val wait = ThemeSchedule.millisUntilNextSwitch(minute, now.second, darkStart, darkEnd)
                    // Kiểm tra lại tối đa mỗi 15 phút (phòng khi người dùng đổi giờ hệ thống).
                    delay(wait.coerceIn(1_000L, 15 * 60_000L))
                }
            }
        }
    }
    return ThemeSchedule.isDark(mode, systemDark, minute, darkStart, darkEnd)
}

@Composable
fun BankMoneySpeakerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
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
