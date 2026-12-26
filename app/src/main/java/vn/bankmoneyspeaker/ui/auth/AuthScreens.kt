package vn.bankmoneyspeaker.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.delay
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.auth.AuthResult
import vn.bankmoneyspeaker.auth.OtpPurpose
import vn.bankmoneyspeaker.auth.OtpResult
import vn.bankmoneyspeaker.auth.PasswordRules
import vn.bankmoneyspeaker.auth.PhoneNumbers
import vn.bankmoneyspeaker.ui.common.SystemSettings
import vn.bankmoneyspeaker.ui.settings.RoundIconButton
import vn.bankmoneyspeaker.ui.settings.SColors
import vn.bankmoneyspeaker.ui.settings.SType

/*
 * Account screens of the design "Loa Báo Tiền — Đăng nhập / Đăng ký / Xác thực số điện thoại / Quên mật khẩu /
 * Đặt lại mật khẩu / Đăng ký thành công". docs/AUTH_DESIGN.md.
 */

private object AuthRoutes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val OTP = "otp"
    const val FORGOT = "forgot"
    const val RESET = "reset"
    const val WELCOME = "welcome"
}

private val HeroStart = Color(0xFF1755D1)
private val HeroEnd = Color(0xFF183B8C)
private val Blue = Color(0xFF397BFF)
private val Emerald = Color(0xFF29D9A0)
private val Light = Color(0xFFF4F7FC)

/** Auth screens while nobody is logged in (or right after registering, for the welcome screen). */
@Composable
fun AuthFlow(vm: AuthViewModel, welcome: Boolean) {
    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }
    // Account created while on the OTP screen: show the welcome screen.
    LaunchedEffect(welcome) { if (welcome) nav.navigate(AuthRoutes.WELCOME) { popUpTo(0) { inclusive = true } } }
    NavHost(nav, startDestination = if (welcome) AuthRoutes.WELCOME else AuthRoutes.LOGIN,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        composable(AuthRoutes.LOGIN) {
            LoginScreen(vm, onRegister = { nav.navigate(AuthRoutes.REGISTER) }, onForgot = { nav.navigate(AuthRoutes.FORGOT) })
        }
        composable(AuthRoutes.REGISTER) { RegisterScreen(vm, back, onOtp = { nav.navigate(AuthRoutes.OTP) }) }
        composable(AuthRoutes.FORGOT) { ForgotScreen(vm, back, onOtp = { nav.navigate(AuthRoutes.OTP) }) }
        composable(AuthRoutes.OTP) {
            OtpScreen(vm, back, onReset = { nav.navigate(AuthRoutes.RESET) { popUpTo(AuthRoutes.FORGOT) { inclusive = true } } })
        }
        composable(AuthRoutes.RESET) {
            ResetScreen(vm, back, onLogin = { nav.navigate(AuthRoutes.LOGIN) { popUpTo(AuthRoutes.LOGIN) { inclusive = true } } })
        }
        composable(AuthRoutes.WELCOME) { WelcomeScreen(vm) }
    }
}

// ------------------------------------------------------------------ building blocks

@Composable
private fun Page(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) { content() }
}

@Composable
private fun BackHeader(title: String?, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(R.drawable.ic_arrow_back, "Quay lại", onBack)
        Spacer(Modifier.width(12.dp))
        Text(title.orEmpty(), Modifier.weight(1f), style = SType.HeadlineLg, color = SColors.text)
        trailing?.invoke()
    }
}

/** Gradient primary button (hero-start → hero-end). */
@Composable
private fun GradientButton(text: String, onClick: () -> Unit, enabled: Boolean = true, trailingIcon: Int? = null) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape)
            .background(if (enabled) Brush.horizontalGradient(listOf(HeroStart, HeroEnd)) else SolidColor(SColors.elevated))
            .border(1.dp, if (enabled) Blue else SColors.border, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = SType.TitleMd, color = if (enabled) Light else SColors.muted)
        trailingIcon?.let { Spacer(Modifier.width(4.dp)); Icon(painterResource(it), null, tint = Light, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
private fun CardButton(text: String, onClick: () -> Unit, leading: (@Composable () -> Unit)? = null) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(SColors.card).border(1.dp, SColors.border, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        leading?.let { it(); Spacer(Modifier.width(8.dp)) }
        Text(text, style = SType.LabelLg, color = SColors.text)
    }
}

/** Labelled input box of the design: leading icon, optional "+84", optional show / hide password. */
@Composable
private fun AuthField(
    label: String, value: String, onChange: (String) -> Unit, placeholder: String, icon: Int,
    error: String? = null, password: Boolean = false, phone: Boolean = false, hint: (@Composable () -> Unit)? = null,
    onFocus: () -> Unit = {}, last: Boolean = false
) {
    var visible by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = SType.LabelLg, color = SColors.text)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(SColors.card)
                .border(1.dp, when { error != null -> SColors.coral; focused -> Blue; else -> SColors.border }, shape).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(icon), null, tint = SColors.muted, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            if (phone) {
                Text("+84", style = SType.LabelLg, color = SColors.muted)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.width(1.dp).height(20.dp).background(SColors.border))
                Spacer(Modifier.width(8.dp))
            }
            Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                if (value.isEmpty()) Text(placeholder, style = SType.TitleMd.copy(fontWeight = null), color = SColors.muted)
                BasicTextField(
                    value, onChange, singleLine = true, textStyle = SType.TitleMd.copy(color = SColors.text, fontWeight = null),
                    cursorBrush = SolidColor(Blue),
                    visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = when { phone -> KeyboardType.Phone; password -> KeyboardType.Password; else -> KeyboardType.Text },
                        imeAction = if (last) ImeAction.Done else ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
                        .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
                )
            }
            if (password) Icon(
                painterResource(if (visible) R.drawable.ic_visibility else R.drawable.ic_visibility_off),
                if (visible) "Ẩn mật khẩu" else "Hiện mật khẩu", tint = SColors.muted,
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable { visible = !visible }.padding(9.dp)
            )
        }
        error?.let { Text(it, style = SType.BodySm, color = SColors.coral) }
        hint?.invoke()
    }
}

@Composable
private fun ErrorBanner(text: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(SColors.coralContainer).border(1.dp, SColors.coral, RoundedCornerShape(20.dp))
        .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_error), null, tint = SColors.coral, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = SType.BodySm, color = SColors.coral)
    }
}

@Composable
private fun PasswordHint(password: String, shown: Boolean) {
    if (!shown) return
    val ok = PasswordRules.ok(password)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Icon(painterResource(if (ok) R.drawable.ic_check_circle else R.drawable.ic_info), null, tint = if (ok) SColors.green else SColors.muted,
            modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Mật khẩu cần ít nhất ${PasswordRules.MIN_LENGTH} ký tự", style = SType.BodySm, color = if (ok) SColors.green else SColors.muted)
    }
}

@Composable
private fun DesignCheckbox(checked: Boolean, onChange: (Boolean) -> Unit, content: @Composable () -> Unit) {
    Row(Modifier.heightIn(min = 48.dp).clickable(role = Role.Checkbox) { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, null, colors = CheckboxDefaults.colors(checkedColor = Blue, uncheckedColor = SColors.border, checkmarkColor = Light))
        Spacer(Modifier.width(8.dp))
        content()
    }
}

@Composable
private fun Illustration(icon: Int, size: Int, box: Int, radius: Int = 24) {
    Box(Modifier.size(box.dp).clip(RoundedCornerShape(radius.dp)).background(SColors.card).border(1.dp, SColors.border, RoundedCornerShape(radius.dp)),
        contentAlignment = Alignment.Center) {
        Image(painterResource(icon), null, Modifier.size(size.dp))
    }
}

// ------------------------------------------------------------------ Đăng nhập

@Composable
private fun LoginScreen(vm: AuthViewModel, onRegister: () -> Unit, onForgot: () -> Unit) {
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var remember by remember { mutableStateOf(true) }
    var phoneErr by remember { mutableStateOf<String?>(null) }
    var passErr by remember { mutableStateOf<String?>(null) }
    var banner by remember { mutableStateOf<String?>(null) }
    var google by remember { mutableStateOf(false) }
    val busy by vm.busy.collectAsState()

    fun submit() = vm.login(phone, password, remember) { r ->
        phoneErr = null; passErr = null; banner = null
        if (r is AuthResult.Error) when (r.field) {
            AuthResult.Field.PHONE -> phoneErr = r.message
            AuthResult.Field.GENERAL -> banner = r.message
            else -> passErr = r.message
        }
    }

    Page {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(HeroStart, HeroEnd)))
                        .border(1.dp, Blue, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.ic_brand_logo), null, Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Loa Báo Tiền", style = SType.TitleLg, color = SColors.text)
                }
                Text("Nhận tiền nhanh, kinh doanh an tâm", style = SType.BodySm, color = SColors.muted)
            }
            Illustration(R.drawable.ic_hero_speaker, 72, 96)
        }
        banner?.let { ErrorBanner(it) }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Đăng nhập", style = SType.DisplaySm, color = SColors.text)
            Text("Chào mừng bạn quay trở lại", style = SType.BodyMd, color = SColors.muted)
        }
        AuthField("Số điện thoại", phone, { phone = it.filter { c -> c.isDigit() || c == ' ' }; phoneErr = null; banner = null },
            "Nhập số điện thoại", R.drawable.ic_smartphone, phoneErr, phone = true)
        AuthField("Mật khẩu", password, { password = it; passErr = null; banner = null }, "Nhập mật khẩu", R.drawable.ic_lock, passErr,
            password = true, last = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                DesignCheckbox(remember, { remember = it }) { Text("Ghi nhớ đăng nhập", style = SType.BodyMd, color = SColors.muted) }
            }
            TextButton(onClick = onForgot) { Text("Quên mật khẩu?", style = SType.LabelLg, color = SColors.text) }
        }
        GradientButton(if (busy) "Đang đăng nhập..." else "Đăng nhập", ::submit, enabled = !busy, trailingIcon = R.drawable.ic_arrow_forward)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(SColors.border))
            Text("Hoặc", style = SType.BodySm, color = SColors.muted, modifier = Modifier.padding(horizontal = 12.dp))
            Box(Modifier.weight(1f).height(1.dp).background(SColors.border))
        }
        CardButton("Tiếp tục với Google", { google = true }) { GoogleMark() }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("Chưa có tài khoản?", style = SType.BodyMd, color = SColors.muted)
            TextButton(onClick = onRegister) { Text("Đăng ký ngay", style = SType.LabelLg, color = SColors.text) }
        }
    }
    if (google) AlertDialog(
        onDismissRequest = { google = false },
        title = { Text("Chưa hỗ trợ đăng nhập Google") },
        text = { Text("Đăng nhập Google cần kết nối Internet và máy chủ của ứng dụng. Bản hiện tại chạy hoàn toàn trên máy nên chưa dùng được. Hãy đăng nhập bằng số điện thoại.") },
        confirmButton = { TextButton(onClick = { google = false }) { Text("Đã hiểu") } }
    )
}

@Composable
private fun GoogleMark() {
    // Four-colour "G" drawn simply (the brand mark itself is not bundled).
    Box(Modifier.size(20.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
        Text("G", style = SType.LabelLg, color = Color(0xFF4285F4))
    }
}

// ------------------------------------------------------------------ Đăng ký

@Composable
private fun RegisterScreen(vm: AuthViewModel, onBack: () -> Unit, onOtp: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var terms by remember { mutableStateOf(true) }
    var passFocused by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<AuthResult.Error?>(null) }
    var doc by remember { mutableStateOf<String?>(null) }
    val busy by vm.busy.collectAsState()
    fun e(f: AuthResult.Field) = err?.takeIf { it.field == f }?.message

    Page {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(R.drawable.ic_arrow_back, "Quay lại", onBack)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(HeroStart, HeroEnd)))
                .border(1.dp, Blue, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_brand_logo), null, Modifier.size(22.dp))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Đăng ký tài khoản", style = SType.HeadlineLg, color = SColors.text)
            Text("Tạo tài khoản để bắt đầu sử dụng Loa Báo Tiền", style = SType.BodyMd, color = SColors.muted)
        }
        AuthField("Họ và tên", name, { name = it; err = null }, "Nhập họ và tên", R.drawable.ic_person, e(AuthResult.Field.NAME))
        AuthField("Số điện thoại", phone, { phone = it.filter { c -> c.isDigit() || c == ' ' }; err = null }, "Nhập số điện thoại",
            R.drawable.ic_smartphone, e(AuthResult.Field.PHONE), phone = true)
        AuthField("Mật khẩu", pass, { pass = it; err = null }, "Tạo mật khẩu", R.drawable.ic_lock, e(AuthResult.Field.PASSWORD), password = true,
            hint = { PasswordHint(pass, passFocused || pass.isNotEmpty()) }, onFocus = { passFocused = true })
        AuthField("Xác nhận mật khẩu", confirm, { confirm = it; err = null }, "Nhập lại mật khẩu", R.drawable.ic_lock_reset,
            e(AuthResult.Field.CONFIRM), password = true, last = true)
        DesignCheckbox(terms, { terms = it; err = null }) {
            Row {
                Text("Tôi đồng ý với ", style = SType.BodySm, color = SColors.muted)
                Text("Điều khoản sử dụng", style = SType.BodySm.copy(textDecoration = TextDecoration.Underline), color = SColors.text,
                    modifier = Modifier.clickable { doc = "terms" })
            }
        }
        Row(Modifier.offset(y = (-12).dp).padding(start = 56.dp)) {
            Text("và ", style = SType.BodySm, color = SColors.muted)
            Text("Chính sách bảo mật", style = SType.BodySm.copy(textDecoration = TextDecoration.Underline), color = SColors.text,
                modifier = Modifier.clickable { doc = "privacy" })
            Text(".", style = SType.BodySm, color = SColors.muted)
        }
        e(AuthResult.Field.TERMS)?.let { Text(it, style = SType.BodySm, color = SColors.coral) }
        GradientButton(if (busy) "Đang đăng ký..." else "Đăng ký", {
            vm.startRegister(name, phone, pass, confirm, terms) { r -> if (r is AuthResult.Error) err = r else onOtp() }
        }, enabled = !busy)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("Đã có tài khoản?", style = SType.BodyMd, color = SColors.muted)
            TextButton(onClick = onBack) { Text("Đăng nhập", style = SType.LabelLg, color = SColors.text) }
        }
    }
    doc?.let { d ->
        AlertDialog(
            onDismissRequest = { doc = null },
            title = { Text(if (d == "terms") "Điều khoản sử dụng" else "Chính sách bảo mật") },
            text = {
                Text(if (d == "terms") "Loa Báo Tiền đọc to thông báo biến động số dư từ ứng dụng ngân hàng trên điện thoại của bạn. " +
                    "Ứng dụng không chuyển tiền, không thay thế sao kê của ngân hàng; số liệu chỉ để tham khảo."
                else "Tài khoản, mật khẩu (đã mã hoá một chiều) và lịch sử giao dịch chỉ lưu trên điện thoại này. " +
                    "Ứng dụng không có quyền truy cập Internet nên không gửi dữ liệu đi đâu.")
            },
            confirmButton = { TextButton(onClick = { doc = null }) { Text("Đóng") } }
        )
    }
}

// ------------------------------------------------------------------ Xác thực số điện thoại

@Composable
private fun OtpScreen(vm: AuthViewModel, onBack: () -> Unit, onReset: () -> Unit) {
    val challenge by vm.otp.collectAsState()
    val c = challenge
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(c?.sentAt) { while (true) { now = System.currentTimeMillis(); delay(500) } }
    if (c == null) return

    fun verify() = vm.verifyOtp(code) { r ->
        when (r) {
            OtpResult.Ok -> if (c.purpose == OtpPurpose.RESET) onReset()
            is OtpResult.Wrong -> { error = "Mã xác thực không đúng. Vui lòng thử lại (còn ${r.attemptsLeft} lần)."; code = "" }
            OtpResult.Expired -> error = "Mã đã hết hạn. Bấm Gửi lại mã."
            OtpResult.TooManyAttempts -> error = "Nhập sai quá nhiều lần. Bấm Gửi lại mã để nhận mã mới."
            OtpResult.Incomplete -> error = "Nhập đủ 6 chữ số."
        }
    }

    Page {
        BackHeader("Xác thực số điện thoại", onBack)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Illustration(R.drawable.ic_otp_phone, 56, 96)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Mã xác thực đã được gửi đến", style = SType.BodyMd, color = SColors.muted)
                Text(PhoneNumbers.mask(c.phone), style = SType.TitleLg, color = SColors.text)
                TextButton(onClick = onBack) {
                    Text("Thay đổi số điện thoại", style = SType.LabelLg.copy(textDecoration = TextDecoration.Underline), color = SColors.text)
                }
            }
            // No SMS server yet (the app is offline): the code is shown here so the flow can be used and tested.
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SColors.elevated).border(1.dp, SColors.amber, RoundedCornerShape(16.dp))
                .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_info), null, tint = SColors.amber, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Chưa có máy chủ gửi SMS. Mã tạm thời: ${c.code}", style = SType.BodySm, color = SColors.text)
            }
            Box {
                BasicTextField(code, { v -> code = v.filter { it.isDigit() }.take(6); error = null; if (code.length == 6) verify() },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.size(1.dp).focusRequester(focus).semantics { contentDescription = "Nhập mã OTP gồm 6 chữ số" })
                Row(Modifier.fillMaxWidth().clickable { runCatching { focus.requestFocus() } }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(6) { i ->
                        val ch = code.getOrNull(i)
                        val active = i == code.length
                        Box(
                            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(20.dp)).background(SColors.card)
                                .border(if (ch != null) 2.dp else 1.dp, when { error != null -> SColors.coral; ch != null || active -> Blue; else -> SColors.border },
                                    RoundedCornerShape(20.dp)),
                            contentAlignment = Alignment.Center
                        ) { Text(ch?.toString() ?: "•", style = SType.HeadlineLg, color = if (ch != null) SColors.text else SColors.muted) }
                    }
                }
            }
            error?.let { ErrorBanner(it) }
            val wait = c.secondsUntilResend(now)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Chưa nhận được mã?", style = SType.BodySm, color = SColors.muted)
                TextButton(onClick = { vm.resendOtp(); code = ""; error = null }, enabled = wait == 0) {
                    if (wait > 0) Text("Gửi lại mã sau 00:%02d".format(wait), style = SType.LabelLg, color = SColors.muted)
                    else Text("Gửi lại mã", style = SType.LabelLg.copy(textDecoration = TextDecoration.Underline), color = SColors.text)
                }
            }
            GradientButton("Xác nhận", ::verify)
        }
    }
}

// ------------------------------------------------------------------ Quên mật khẩu

@Composable
private fun ForgotScreen(vm: AuthViewModel, onBack: () -> Unit, onOtp: () -> Unit) {
    var phone by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    Page {
        BackHeader("Quên mật khẩu", onBack)
        Box(Modifier.size(80.dp).clip(RoundedCornerShape(24.dp)).background(SColors.card).border(1.dp, SColors.border, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_shield), null, tint = Blue, modifier = Modifier.size(40.dp))
        }
        Text("Nhập số điện thoại đã đăng ký để nhận mã xác thực.", style = SType.BodyMd, color = SColors.muted)
        AuthField("Số điện thoại", phone, { phone = it.filter { c -> c.isDigit() || c == ' ' }; err = null }, "Nhập số điện thoại",
            R.drawable.ic_smartphone, err, phone = true, last = true)
        GradientButton("Gửi mã xác thực", { vm.startForgot(phone) { r -> if (r is AuthResult.Error) err = r.message else onOtp() } })
        Spacer(Modifier.height(24.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(onClick = onBack) { Text("Quay lại đăng nhập", style = SType.LabelLg, color = SColors.text) }
        }
    }
}

// ------------------------------------------------------------------ Đặt lại mật khẩu

@Composable
private fun ResetScreen(vm: AuthViewModel, onBack: () -> Unit, onLogin: () -> Unit) {
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<AuthResult.Error?>(null) }
    var done by remember { mutableStateOf(false) }
    BackHandler(enabled = done) { onLogin() }
    if (done) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(SColors.greenContainer).border(2.dp, Emerald, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_check_circle), null, tint = Emerald, modifier = Modifier.size(44.dp))
            }
            Text("Đổi mật khẩu thành công", style = SType.HeadlineLg, color = SColors.text, textAlign = TextAlign.Center)
            Text("Bạn có thể đăng nhập bằng mật khẩu mới.", style = SType.BodyMd, color = SColors.muted, textAlign = TextAlign.Center)
            GradientButton("Đăng nhập", onLogin)
        }
        return
    }
    Page {
        BackHeader("Đặt lại mật khẩu", onBack)
        Text("Tạo mật khẩu mới cho tài khoản của bạn.", style = SType.BodyMd, color = SColors.muted)
        AuthField("Mật khẩu mới", pass, { pass = it; err = null }, "Nhập mật khẩu mới", R.drawable.ic_lock,
            err?.takeIf { it.field == AuthResult.Field.PASSWORD }?.message, password = true, hint = { PasswordHint(pass, true) })
        AuthField("Xác nhận mật khẩu mới", confirm, { confirm = it; err = null }, "Nhập lại mật khẩu mới", R.drawable.ic_lock_reset,
            err?.takeIf { it.field == AuthResult.Field.CONFIRM }?.message, password = true, last = true)
        err?.takeIf { it.field == AuthResult.Field.GENERAL }?.let { ErrorBanner(it.message) }
        GradientButton("Lưu mật khẩu mới", { vm.resetPassword(pass, confirm) { r -> if (r is AuthResult.Error) err = r else done = true } })
    }
}

// ------------------------------------------------------------------ Đăng ký thành công

@Composable
private fun WelcomeScreen(vm: AuthViewModel) {
    BackHandler { vm.finishWelcome() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
            Box {
                Illustration(R.drawable.ic_welcome_speaker, 84, 128, 32)
                Box(Modifier.align(Alignment.BottomEnd).offset(8.dp, 8.dp).size(40.dp).clip(CircleShape).background(Color(0xFF103D34))
                    .border(2.dp, Emerald, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_check), null, tint = Emerald, modifier = Modifier.size(22.dp))
                }
            }
            Text("Chào mừng đến với Loa Báo Tiền", style = SType.HeadlineLg, color = SColors.text, textAlign = TextAlign.Center)
            Text("Tài khoản của bạn đã được tạo thành công.", style = SType.BodyMd, color = SColors.muted, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SColors.card).border(1.dp, SColors.border, RoundedCornerShape(24.dp))
                .padding(20.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(20.dp)).background(HeroStart).border(1.dp, Blue, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_volume_up), null, tint = Light, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Thiết lập loa báo tiền", style = SType.TitleMd, color = SColors.text)
                    Text("Cho phép ứng dụng nhận thông báo giao dịch để bắt đầu báo tiền.", style = SType.BodySm, color = SColors.muted)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // New account → "Thiết lập loa báo tiền" (the gate shows it once the welcome screen is gone).
            GradientButton("Bắt đầu thiết lập", vm::finishWelcome, trailingIcon = R.drawable.ic_arrow_forward)
            CardButton("Vào trang chủ", { vm.skipSetup(); vm.finishWelcome() })
        }
    }
}

// ------------------------------------------------------------------ Thiết lập loa báo tiền

/** "Thiết lập loa báo tiền": shown after login / register until the 3 steps are done (or "Thiết lập sau"). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(vm: AuthViewModel) {
    val context = LocalContext.current
    val p by vm.setup.collectAsState()
    val settings by vm.settings.collectAsState()
    var permDialog by remember { mutableStateOf(false) }
    var bankSheet by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { vm.refreshSetup(); onPauseOrDispose { } }
    val banks = settings?.selectedBanks.orEmpty()

    fun act(step: vn.bankmoneyspeaker.auth.SetupStep) = when (step) {
        vn.bankmoneyspeaker.auth.SetupStep.PERMISSION -> permDialog = true
        vn.bankmoneyspeaker.auth.SetupStep.BANKS -> bankSheet = true
        vn.bankmoneyspeaker.auth.SetupStep.SOUND -> vm.testSound()
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest).statusBarsPadding().navigationBarsPadding()
        .padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Thiết lập loa báo tiền", style = SType.HeadlineLg, color = SColors.text)
                    Text("Hoàn tất 3 bước nhanh để bắt đầu nhận thông báo", style = SType.BodySm, color = SColors.muted)
                }
                Spacer(Modifier.width(8.dp))
                Text(p.badge, style = SType.LabelMd, color = Light,
                    modifier = Modifier.clip(CircleShape).background(if (p.complete) Color(0xFF103D34) else HeroStart)
                        .border(1.dp, if (p.complete) Emerald else Blue, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp))
            }
            vn.bankmoneyspeaker.auth.SetupStep.entries.forEach { step ->
                val done = p.done(step)
                StepCard(
                    number = step.ordinal + 1, title = step.title,
                    body = when (step) {
                        vn.bankmoneyspeaker.auth.SetupStep.PERMISSION -> "Giúp ứng dụng nhận biết khi tài khoản có giao dịch mới."
                        vn.bankmoneyspeaker.auth.SetupStep.BANKS -> if (done && banks.isNotEmpty()) "Đang theo dõi: " + banks.joinToString(", ") { it.displayName }
                            else "Chọn ứng dụng ngân hàng bạn đang sử dụng."
                        vn.bankmoneyspeaker.auth.SetupStep.SOUND -> "Kiểm tra giọng đọc và âm lượng thông báo."
                    },
                    action = when (step) {
                        vn.bankmoneyspeaker.auth.SetupStep.PERMISSION -> "Cấp quyền"
                        vn.bankmoneyspeaker.auth.SetupStep.BANKS -> "Chọn ngân hàng"
                        vn.bankmoneyspeaker.auth.SetupStep.SOUND -> if (done) "Nghe lại" else "Nghe thử"
                    },
                    icon = when (step) {
                        vn.bankmoneyspeaker.auth.SetupStep.PERMISSION -> R.drawable.ic_notifications
                        vn.bankmoneyspeaker.auth.SetupStep.BANKS -> R.drawable.ic_bank
                        vn.bankmoneyspeaker.auth.SetupStep.SOUND -> R.drawable.ic_volume_up
                    },
                    done = done, active = p.current == step,
                    // A finished sound step can be replayed; the others are done.
                    onClick = { if (!done || step == vn.bankmoneyspeaker.auth.SetupStep.SOUND) act(step) }
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            GradientButton(if (p.complete) "Tiếp tục" else "Tiếp tục: ${p.current!!.title}", {
                if (p.complete) vm.finishSetup() else act(p.current!!)
            })
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { vm.skipSetup() },
                contentAlignment = Alignment.Center) { Text("Thiết lập sau", style = SType.LabelLg, color = SColors.muted) }
        }
    }

    if (permDialog) Box(Modifier.fillMaxSize().background(Color(0xCC070D18)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SColors.card).border(1.dp, SColors.border, RoundedCornerShape(24.dp))
            .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(20.dp)).background(HeroStart).border(1.dp, Blue, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_notifications), null, tint = Light, modifier = Modifier.size(22.dp)) }
            Text("Quyền đọc thông báo ngân hàng", style = SType.HeadlineMd, color = SColors.text)
            Text("Loa Báo Tiền chỉ đọc thông báo biến động số dư từ ngân hàng để phát âm thanh, không thu thập tin nhắn cá nhân. " +
                "Bấm Đồng ý, tìm \"Bank Money Speaker\" trong danh sách và bật lên, rồi quay lại app.", style = SType.BodyMd, color = SColors.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp)).background(SColors.elevated).border(1.dp, SColors.border, RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button) { permDialog = false }, contentAlignment = Alignment.Center) { Text("Để sau", style = SType.LabelLg, color = SColors.text) }
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp)).background(HeroStart)
                    .clickable(role = Role.Button) { permDialog = false; SystemSettings.openNotificationAccess(context) },
                    contentAlignment = Alignment.Center) { Text("Đồng ý", style = SType.LabelLg, color = Light) }
            }
        }
    }

    if (bankSheet) androidx.compose.material3.ModalBottomSheet(onDismissRequest = { bankSheet = false }, containerColor = SColors.card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Ngân hàng trên máy của bạn", style = SType.HeadlineMd, color = SColors.text)
            Text("App tự nhận các ứng dụng ngân hàng, ví đã cài và đọc thông báo của chúng. Cài thêm app ngân hàng sau này cũng được theo dõi ngay.",
                style = SType.BodySm, color = SColors.muted)
            if (banks.isEmpty()) Text("Chưa thấy ứng dụng ngân hàng nào được hỗ trợ trên máy. Cài app ngân hàng của bạn rồi quay lại, hoặc bấm Xác nhận để làm sau.",
                style = SType.BodySm, color = SColors.coral)
            banks.forEach { b ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(SColors.greenContainer), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_bank_badge), null, tint = SColors.green, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(b.displayName, Modifier.weight(1f), style = SType.TitleMd, color = SColors.text)
                    Icon(painterResource(R.drawable.ic_check_circle), null, tint = SColors.green)
                }
            }
            GradientButton(if (banks.isEmpty()) "Xác nhận, làm sau" else "Xác nhận ${banks.size} ngân hàng", { vm.confirmBanks(); bankSheet = false })
        }
    }
}

@Composable
private fun StepCard(number: Int, title: String, body: String, action: String, icon: Int, done: Boolean, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(SColors.card)
            .border(if (active) 2.dp else 1.dp, when { done -> Emerald; active -> Blue; else -> SColors.border }, shape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(36.dp).clip(CircleShape)
                .background(when { done -> Color(0xFF103D34); active -> HeroStart; else -> SColors.elevated })
                .border(1.dp, when { done -> Emerald; active -> Blue; else -> SColors.border }, CircleShape),
                contentAlignment = Alignment.Center) {
                if (done) Icon(painterResource(R.drawable.ic_check), null, tint = Emerald, modifier = Modifier.size(18.dp))
                else Text("$number", style = SType.LabelLg, color = if (active) Light else SColors.muted)
            }
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = SType.TitleMd, color = SColors.text)
                Text(body, style = SType.BodySm, color = SColors.muted)
            }
        }
        val btnShape = RoundedCornerShape(20.dp)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(btnShape)
                .background(when { done -> Color(0xFF103D34); active -> HeroStart; else -> SColors.elevated })
                .border(1.dp, when { done -> Emerald; active -> HeroStart; else -> SColors.border }, btnShape)
                .clickable(role = Role.Button, onClick = onClick).padding(12.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(if (done && number != 3) R.drawable.ic_check_circle else icon), null,
                tint = when { done -> Emerald; active -> Light; else -> Blue }, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (done && number != 3) "Đã hoàn tất" else if (done) "Đã hoàn tất · $action" else action, style = SType.LabelLg,
                color = when { done -> Emerald; active -> Light; else -> SColors.text })
        }
    }
}
