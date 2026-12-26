package vn.bankmoneyspeaker.auth

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import vn.bankmoneyspeaker.BuildConfig

private val Context.accountsStore: DataStore<Preferences> by preferencesDataStore(name = "accounts")

sealed interface Session {
    data object Loading : Session
    data object LoggedOut : Session
    data class LoggedIn(val account: Account) : Session
}

sealed interface AuthResult {
    data object Ok : AuthResult
    data class Error(val field: Field, val message: String) : AuthResult
    enum class Field { PHONE, PASSWORD, CONFIRM, NAME, TERMS, GENERAL }
}

/**
 * App accounts, kept on this phone (the app has no Internet permission, docs/AUTH_DESIGN.md): password hashes only,
 * the logged-in phone is remembered only when "Ghi nhớ đăng nhập" is ticked.
 */
class AccountRepository(context: Context, scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis) {
    private val store = context.accountsStore
    private val json = Json { ignoreUnknownKeys = true }
    private val listSer = ListSerializer(Account.serializer())
    private val lock = Mutex()
    private val fails = mutableMapOf<String, Pair<Int, Long>>()

    private val _session = MutableStateFlow<Session>(Session.Loading)
    val session: StateFlow<Session> = _session.asStateFlow()

    private object Keys {
        val ACCOUNTS = stringPreferencesKey("accounts_json")
        val REMEMBERED = stringPreferencesKey("remembered_phone")
    }

    init {
        scope.launch {
            seedDevAccount()
            val remembered = store.data.first()[Keys.REMEMBERED]
            _session.value = remembered?.let { p -> accounts().firstOrNull { it.phone == p } }?.let { Session.LoggedIn(it) } ?: Session.LoggedOut
        }
    }

    suspend fun accounts(): List<Account> =
        store.data.first()[Keys.ACCOUNTS]?.let { runCatching { json.decodeFromString(listSer, it) }.getOrNull() } ?: emptyList()

    private suspend fun save(list: List<Account>) = store.edit { it[Keys.ACCOUNTS] = json.encodeToString(listSer, list) }

    suspend fun exists(phoneInput: String): Boolean {
        val p = PhoneNumbers.normalize(phoneInput) ?: return false
        return accounts().any { it.phone == p }
    }

    /** Debug builds only: the temporary admin account (BuildConfig.DEV_ACCOUNT_*). */
    private suspend fun seedDevAccount() {
        val phone = PhoneNumbers.normalize(BuildConfig.DEV_ACCOUNT_PHONE) ?: return
        if (BuildConfig.DEV_ACCOUNT_PASSWORD.isEmpty()) return
        lock.withLock {
            val list = accounts()
            if (list.none { it.phone == phone }) {
                val salt = PasswordHasher.newSalt()
                save(list + Account(phone, "Quản trị viên", salt, PasswordHasher.hash(BuildConfig.DEV_ACCOUNT_PASSWORD, salt), createdAt = now(), admin = true))
            }
        }
    }

    suspend fun login(phoneInput: String, password: String, remember: Boolean): AuthResult = lock.withLock {
        val phone = PhoneNumbers.normalize(phoneInput) ?: return AuthResult.Error(AuthResult.Field.PHONE, "Số điện thoại không hợp lệ.")
        val (n, last) = fails[phone] ?: (0 to 0L)
        val locked = LoginLock.lockedFor(n, last, now())
        if (locked > 0) return AuthResult.Error(AuthResult.Field.GENERAL, "Nhập sai nhiều lần. Thử lại sau $locked giây.")
        val acc = accounts().firstOrNull { it.phone == phone }
        if (acc == null || !PasswordHasher.verify(password, acc.salt, acc.hash, acc.iterations)) {
            fails[phone] = (if (n >= LoginLock.MAX_FAILS) 1 else n + 1) to now()
            return AuthResult.Error(AuthResult.Field.PASSWORD, "Số điện thoại hoặc mật khẩu không đúng.")
        }
        fails.remove(phone)
        store.edit { if (remember) it[Keys.REMEMBERED] = phone else it.remove(Keys.REMEMBERED) }
        _session.value = Session.LoggedIn(acc)
        AuthResult.Ok
    }

    /** Checks the register form; the account is created by [createAccount] after the OTP. */
    suspend fun checkRegister(name: String, phoneInput: String, password: String, confirm: String, terms: Boolean): AuthResult {
        if (name.isBlank()) return AuthResult.Error(AuthResult.Field.NAME, "Nhập họ và tên.")
        val phone = PhoneNumbers.normalize(phoneInput) ?: return AuthResult.Error(AuthResult.Field.PHONE, "Số điện thoại không hợp lệ.")
        if (accounts().any { it.phone == phone }) return AuthResult.Error(AuthResult.Field.PHONE, "Số điện thoại này đã có tài khoản. Hãy đăng nhập.")
        if (!PasswordRules.ok(password)) return AuthResult.Error(AuthResult.Field.PASSWORD, "Mật khẩu cần ít nhất ${PasswordRules.MIN_LENGTH} ký tự.")
        if (password != confirm) return AuthResult.Error(AuthResult.Field.CONFIRM, "Mật khẩu xác nhận không khớp.")
        if (!terms) return AuthResult.Error(AuthResult.Field.TERMS, "Bạn cần đồng ý Điều khoản sử dụng và Chính sách bảo mật.")
        return AuthResult.Ok
    }

    /** After the phone is verified: creates the account and logs in (remembered). */
    suspend fun createAccount(name: String, phone: String, password: String): AuthResult = lock.withLock {
        val list = accounts()
        if (list.any { it.phone == phone }) return AuthResult.Error(AuthResult.Field.PHONE, "Số điện thoại này đã có tài khoản.")
        val salt = PasswordHasher.newSalt()
        val acc = Account(phone, name.trim(), salt, PasswordHasher.hash(password, salt), createdAt = now())
        save(list + acc)
        store.edit { it[Keys.REMEMBERED] = phone }
        _session.value = Session.LoggedIn(acc)
        AuthResult.Ok
    }

    suspend fun resetPassword(phone: String, password: String, confirm: String): AuthResult = lock.withLock {
        if (!PasswordRules.ok(password)) return AuthResult.Error(AuthResult.Field.PASSWORD, "Mật khẩu cần ít nhất ${PasswordRules.MIN_LENGTH} ký tự.")
        if (password != confirm) return AuthResult.Error(AuthResult.Field.CONFIRM, "Mật khẩu xác nhận không khớp.")
        val list = accounts()
        val acc = list.firstOrNull { it.phone == phone } ?: return AuthResult.Error(AuthResult.Field.GENERAL, "Không tìm thấy tài khoản.")
        val salt = PasswordHasher.newSalt()
        save(list.map { if (it.phone == phone) acc.copy(salt = salt, hash = PasswordHasher.hash(password, salt), iterations = PasswordHasher.DEFAULT_ITERATIONS) else it })
        fails.remove(phone)
        AuthResult.Ok
    }

    /** Marks "Thiết lập loa báo tiền" finished for the logged-in account. */
    suspend fun completeSetup() = lock.withLock {
        val cur = (_session.value as? Session.LoggedIn)?.account ?: return@withLock
        val list = accounts()
        save(list.map { if (it.phone == cur.phone) it.copy(setupDone = true) else it })
        _session.value = Session.LoggedIn(cur.copy(setupDone = true))
    }

    suspend fun logout() {
        store.edit { it.remove(Keys.REMEMBERED) }
        _session.value = Session.LoggedOut
    }
}
