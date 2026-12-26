package vn.bankmoneyspeaker.ui.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.auth.AuthResult
import vn.bankmoneyspeaker.auth.OtpChallenge
import vn.bankmoneyspeaker.auth.OtpPurpose
import vn.bankmoneyspeaker.auth.OtpResult
import vn.bankmoneyspeaker.auth.OtpRules
import vn.bankmoneyspeaker.auth.PhoneNumbers
import vn.bankmoneyspeaker.auth.Session

/** State of the account flows (login, register + OTP, forgot / reset password, welcome). */
class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as BankMoneySpeakerApp).container
    private val repo = container.accountRepository
    val session: StateFlow<Session> = repo.session

    /** True between "account created" and leaving the welcome screen (the gate keeps the auth screens up). */
    private val _welcome = MutableStateFlow(false)
    val welcome: StateFlow<Boolean> = _welcome.asStateFlow()

    private val _otp = MutableStateFlow<OtpChallenge?>(null)
    val otp: StateFlow<OtpChallenge?> = _otp.asStateFlow()

    private data class PendingRegister(val name: String, val phone: String, val password: String)
    private var pendingRegister: PendingRegister? = null
    /** Phone verified for "Đặt lại mật khẩu". */
    private var resetPhone: String? = null

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private fun run(block: suspend () -> Unit) = viewModelScope.launch {
        _busy.value = true
        try { block() } finally { _busy.value = false }
    }

    fun login(phone: String, password: String, remember: Boolean, onResult: (AuthResult) -> Unit) = run {
        onResult(repo.login(phone, password, remember))
    }

    fun startRegister(name: String, phone: String, password: String, confirm: String, terms: Boolean, onResult: (AuthResult) -> Unit) = run {
        val r = repo.checkRegister(name, phone, password, confirm, terms)
        if (r == AuthResult.Ok) {
            val p = PhoneNumbers.normalize(phone)!!
            pendingRegister = PendingRegister(name.trim(), p, password)
            _otp.value = OtpChallenge.create(p, OtpPurpose.REGISTER, System.currentTimeMillis())
        }
        onResult(r)
    }

    fun startForgot(phone: String, onResult: (AuthResult) -> Unit) = run {
        val p = PhoneNumbers.normalize(phone)
        val r = when {
            p == null -> AuthResult.Error(AuthResult.Field.PHONE, "Số điện thoại không hợp lệ.")
            !repo.exists(p) -> AuthResult.Error(AuthResult.Field.PHONE, "Chưa có tài khoản nào với số điện thoại này.")
            else -> AuthResult.Ok
        }
        if (r == AuthResult.Ok) _otp.value = OtpChallenge.create(p!!, OtpPurpose.RESET, System.currentTimeMillis())
        onResult(r)
    }

    fun resendOtp() {
        val c = _otp.value ?: return
        if (c.secondsUntilResend(System.currentTimeMillis()) > 0) return
        _otp.value = OtpChallenge.create(c.phone, c.purpose, System.currentTimeMillis())
    }

    /** Checks the code; on success finishes the step (register → account + welcome, reset → reset screen). */
    fun verifyOtp(code: String, onResult: (OtpResult) -> Unit) = run {
        val c = _otp.value ?: return@run
        val (r, next) = OtpRules.check(c, code, System.currentTimeMillis())
        _otp.value = next
        if (r == OtpResult.Ok) {
            when (c.purpose) {
                OtpPurpose.REGISTER -> pendingRegister?.let { p ->
                    _welcome.value = true
                    repo.createAccount(p.name, p.phone, p.password)
                    pendingRegister = null
                }
                OtpPurpose.RESET -> resetPhone = c.phone
            }
            _otp.value = null
        }
        onResult(r)
    }

    fun resetPassword(password: String, confirm: String, onResult: (AuthResult) -> Unit) = run {
        val p = resetPhone ?: return@run onResult(AuthResult.Error(AuthResult.Field.GENERAL, "Hãy xác thực số điện thoại trước."))
        val r = repo.resetPassword(p, password, confirm)
        if (r == AuthResult.Ok) resetPhone = null
        onResult(r)
    }

    fun finishWelcome() { _welcome.value = false }

    // ------------------------------------------------------------------ Thiết lập loa báo tiền

    /** "Thiết lập sau": hide the setup screen until the app is opened again (it comes back until finished). */
    private val _setupSkipped = MutableStateFlow(false)
    val setupSkipped: StateFlow<Boolean> = _setupSkipped.asStateFlow()

    private val _setup = MutableStateFlow(vn.bankmoneyspeaker.auth.SetupProgress(permission = false, banks = false, sound = false))
    val setup: StateFlow<vn.bankmoneyspeaker.auth.SetupProgress> = _setup.asStateFlow()

    /** Bank apps found on the phone (watched automatically). */
    val settings = container.settingsSnapshot

    /** On resume: the user may have just granted notification access in system settings. */
    fun refreshSetup() {
        container.refreshInstalledBanks()
        _setup.value = _setup.value.copy(permission = vn.bankmoneyspeaker.service.ListenerStatus.isPermissionGranted(getApplication()))
    }

    fun confirmBanks() { _setup.value = _setup.value.copy(banks = true) }

    fun testSound() {
        val s = container.settingsSnapshot.value ?: vn.bankmoneyspeaker.data.AppSettings()
        container.tts.setSpeechRate(s.speechRate)
        container.tts.setVolume(s.volume)
        container.tts.preview(vn.bankmoneyspeaker.speech.SpeechTextBuilder.build(
            20_000, vn.bankmoneyspeaker.core.TransactionType.CREDIT,
            s.selectedBanks.firstOrNull()?.spokenName ?: "ngân hàng", null, s.speechOptions))
        _setup.value = _setup.value.copy(sound = true)
    }

    fun skipSetup() { _setupSkipped.value = true }

    fun finishSetup() = viewModelScope.launch { repo.completeSetup() }

    fun logout() = viewModelScope.launch { repo.logout() }
}
