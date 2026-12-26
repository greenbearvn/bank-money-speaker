package vn.bankmoneyspeaker.ui.pos

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.data.db.PosAuditEntity
import vn.bankmoneyspeaker.data.db.PosBankAccountEntity
import vn.bankmoneyspeaker.data.db.PosSessionEntity
import vn.bankmoneyspeaker.data.db.PosTransactionEntity
import vn.bankmoneyspeaker.data.db.PosUserEntity
import vn.bankmoneyspeaker.data.roleEnum
import vn.bankmoneyspeaker.pos.ActionError
import vn.bankmoneyspeaker.pos.Permission
import vn.bankmoneyspeaker.pos.PosSpeech
import vn.bankmoneyspeaker.pos.Rbac
import vn.bankmoneyspeaker.pos.Role
import vn.bankmoneyspeaker.pos.SpeakerBankBins
import vn.bankmoneyspeaker.qr.VietQrBank

class PosViewModel(application: Application) : AndroidViewModel(application) {
    private val c = (application as BankMoneySpeakerApp).container
    val repo = c.posRepository

    // Eagerly: these are small DB flows, and "Bán hàng" must not flash empty lists / zero counts when it is reopened.
    private fun <T> Flow0<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    val userCount: StateFlow<Int?> = repo.userCount.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val currentUser: StateFlow<PosUserEntity?> = repo.currentUser
    val users: StateFlow<List<PosUserEntity>> = repo.users.state(emptyList())
    val accounts: StateFlow<List<PosBankAccountEntity>> = repo.accounts.state(emptyList())
    val sessions: StateFlow<List<PosSessionEntity>> = repo.sessions.state(emptyList())
    val exceptions: StateFlow<List<PosTransactionEntity>> = repo.exceptions.state(emptyList())
    val allTransactions: StateFlow<List<PosTransactionEntity>> = repo.allTransactions.state(emptyList())
    val audit: StateFlow<List<PosAuditEntity>> = repo.auditLog.state(emptyList())
    val unclassifiedCashFlow: StateFlow<Int> = c.cashFlowRepository.unclassifiedCount.state(0)
    val settings: StateFlow<AppSettings?> = c.settingsSnapshot

    /** Ngân hàng loa đã hỗ trợ đối soát (có parser thông báo / SMS). */
    var supportedBanks: List<VietQrBank> = emptyList(); private set

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    /** Figures of each session (received money, transactions, paid / pending orders, open exceptions). */
    val sessionStats: StateFlow<Map<Long, vn.bankmoneyspeaker.data.db.SessionStats>> =
        repo.sessionStats.map { l -> l.associateBy { it.sessionId } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Filter of "Phiên bán hàng" (kept while moving between the list and a session). */
    val sessionFilter = kotlinx.coroutines.flow.MutableStateFlow(SessionFilter())

    /** "Lưu trữ ngay" / auto archive: moves sessions to "Kho lưu trữ" (nothing is deleted). */
    fun archive(ids: List<Long>, auto: Boolean = false, onDone: () -> Unit = {}) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        c.settingsRepository.archiveSessions(ids)
        runCatching { repo.recordAudit(if (auto) "AUTO_ARCHIVE_SESSION" else "ARCHIVE_SESSION", "${ids.size} phiên vào kho lưu trữ", null) }
        if (!auto) _messages.tryEmit("Đã lưu trữ ${ids.size} phiên")
        onDone()
    }

    fun restore(id: Long, code: String) = viewModelScope.launch {
        c.settingsRepository.restoreSession(id)
        runCatching { repo.recordAudit("RESTORE_SESSION", "Khôi phục phiên $code khỏi kho lưu trữ", null) }
        _messages.tryEmit("Đã khôi phục phiên $code")
    }

    fun saveArchiveSettings(enabled: Boolean, days: Int, onDone: () -> Unit) = viewModelScope.launch {
        c.settingsRepository.setPosAutoArchive(enabled, days)
        runCatching { repo.recordAudit("ARCHIVE_SETTINGS", if (enabled) "Tự động lưu trữ sau $days ngày" else "Tắt tự động lưu trữ", null) }
        onDone()
    }

    /** Logged-in app account ("Tài khoản của tôi"). */
    val account: StateFlow<vn.bankmoneyspeaker.auth.Account?> = c.accountRepository.session
        .map { (it as? vn.bankmoneyspeaker.auth.Session.LoggedIn)?.account }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Undo of the last one-tap classification ("Thu chi chưa phân loại"). */
    fun undoClassify(r: vn.bankmoneyspeaker.data.CashFlowRepository.QuickResult) = run("Đã hoàn tác") { c.cashFlowRepository.undoQuick(r) }

    /** One-tap classification from "Thu chi chưa phân loại"; [onDone] gets the result for the undo snackbar. */
    fun classify(txId: Long, category: vn.bankmoneyspeaker.cashflow.CashCategory, onDone: (vn.bankmoneyspeaker.data.CashFlowRepository.QuickResult) -> Unit) =
        runFor(onDone) { c.cashFlowRepository.quickClassify(listOf(txId), category.label) { t -> category.takeIf { it.allows(t) } } }

    /** Saves the three QR settings at once ("Cài đặt QR"). */
    fun saveQrSettings(minutes: Int, includeAmount: Boolean, autoNext: Boolean, onDone: () -> Unit) = viewModelScope.launch {
        c.settingsRepository.setPosQrExpiryMinutes(minutes)
        c.settingsRepository.setPosQrIncludeAmount(includeAmount)
        c.settingsRepository.setPosAutoNext(autoNext)
        onDone()
    }

    /** "Đăng xuất" in "Tài khoản của tôi": leaves POS and the app account (the speaker keeps working). */
    fun logoutAccount() = viewModelScope.launch {
        repo.logout()
        c.accountRepository.logout()
    }

    init {
        // "Tự động lưu trữ": whenever sessions, their figures or the setting change (only the owner's app does it).
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(repo.sessions, repo.sessionStats, c.settingsSnapshot) { ss, st, set -> Triple(ss, st, set) }
                .collect { (ss, st, set) ->
                    if (set == null || !set.posAutoArchive || ss.isEmpty()) return@collect
                    val due = PosSessions.autoArchive(ss, st.associateBy { it.sessionId }, set.posArchivedSessions, set.posAutoArchiveDays, System.currentTimeMillis())
                    if (due.isNotEmpty()) archive(due.map { it.id }, auto = true)
                }
        }
        // PIN login is off (docs/POS_DESIGN.md): the logged-in app account is the shop owner.
        viewModelScope.launch {
            c.accountRepository.session.collect { s ->
                if (s is vn.bankmoneyspeaker.auth.Session.LoggedIn) runCatching { repo.signInAsOwner(s.account.name) }
                else if (s is vn.bankmoneyspeaker.auth.Session.LoggedOut) runCatching { repo.logout() }
            }
        }
        viewModelScope.launch {
            supportedBanks = c.qrRepository.banks().filter { SpeakerBankBins.bankIdOf(it.bin) != null }
        }
    }

    fun can(p: Permission): Boolean = currentUser.value?.let { Rbac.can(it.roleEnum, p) } ?: false
    val isOwner: Boolean get() = currentUser.value?.roleEnum == Role.OWNER

    /** Chạy thao tác; lỗi nghiệp vụ hiện thành thông báo; thành công gọi [onOk]. */
    fun run(success: String? = null, onOk: (suspend () -> Unit)? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                success?.let { _messages.tryEmit(it) }
                onOk?.invoke()
            } catch (e: ActionError) {
                _messages.tryEmit(e.message ?: "Lỗi")
            } catch (e: Exception) {
                _messages.tryEmit("Lỗi: ${e.message}")
            }
        }
    }

    fun <T> runFor(onOk: (T) -> Unit, block: suspend () -> T) {
        viewModelScope.launch {
            try { onOk(block()) } catch (e: ActionError) { _messages.tryEmit(e.message ?: "Lỗi") }
            catch (e: Exception) { _messages.tryEmit("Lỗi: ${e.message}") }
        }
    }

    fun login(userId: Long, pin: String, onDone: (String?) -> Unit) {
        viewModelScope.launch { onDone(repo.login(userId, pin)) }
    }

    fun activeUsers(onDone: (List<PosUserEntity>) -> Unit) { viewModelScope.launch { onDone(repo.activeUsers()) } }

    fun confirmPaid(txId: Long) = runFor({ a ->
        _messages.tryEmit("Đã xác nhận đơn ${a.orderCode}")
        c.tts.speak(PosSpeech.paidText(a.orderSeq, a.amount))
    }) { repo.confirmPaid(txId) }

    fun setExpiry(minutes: Int) = viewModelScope.launch { c.settingsRepository.setPosQrExpiryMinutes(minutes) }
    fun setIncludeAmount(v: Boolean) = viewModelScope.launch { c.settingsRepository.setPosQrIncludeAmount(v) }
    fun setAutoNext(v: Boolean) = viewModelScope.launch { c.settingsRepository.setPosAutoNext(v) }

    /** Đơn đã thanh toán -> đơn kế tiếp đã tạo (chống tạo trùng khi nhiều màn cùng theo dõi). */
    private val nextFor = HashMap<Long, Long>()
    private val nextPending = HashSet<Long>()

    /** Tạo (một lần) đơn mới không định số tiền sau khi [paidOrderId] thanh toán; gọi [onNext] với id đơn mới. */
    fun nextAfterPaid(paidOrderId: Long, onNext: (Long) -> Unit) {
        nextFor[paidOrderId]?.let { onNext(it); return }
        if (!nextPending.add(paidOrderId)) return
        viewModelScope.launch {
            try {
                val id = repo.createNextOpenOrder(paidOrderId, settings.value?.posQrExpiryMinutes ?: 0)
                if (id != null) { nextFor[paidOrderId] = id; onNext(id) }
            } catch (e: ActionError) {
                _messages.tryEmit(e.message ?: "Lỗi")
            } finally {
                nextPending.remove(paidOrderId)
            }
        }
    }
}

private typealias Flow0<T> = kotlinx.coroutines.flow.Flow<T>
