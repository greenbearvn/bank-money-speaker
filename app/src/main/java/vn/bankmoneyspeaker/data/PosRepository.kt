package vn.bankmoneyspeaker.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.bankmoneyspeaker.data.db.AppDatabase
import vn.bankmoneyspeaker.data.db.PosAuditEntity
import vn.bankmoneyspeaker.data.db.PosBankAccountEntity
import vn.bankmoneyspeaker.data.db.PosOrderEntity
import vn.bankmoneyspeaker.data.db.PosOrderQrEntity
import vn.bankmoneyspeaker.data.db.PosSessionEntity
import vn.bankmoneyspeaker.data.db.PosTransactionEntity
import vn.bankmoneyspeaker.data.db.PosUserEntity
import vn.bankmoneyspeaker.pos.ActionError
import vn.bankmoneyspeaker.pos.IncomingPayment
import vn.bankmoneyspeaker.pos.OrderQr
import vn.bankmoneyspeaker.pos.OrderRef
import vn.bankmoneyspeaker.pos.OrderSnapshot
import vn.bankmoneyspeaker.pos.OrderState
import vn.bankmoneyspeaker.pos.OrderStatus
import vn.bankmoneyspeaker.pos.OwnerActions
import vn.bankmoneyspeaker.pos.Permission
import vn.bankmoneyspeaker.pos.PinHasher
import vn.bankmoneyspeaker.pos.PosCodes
import vn.bankmoneyspeaker.pos.PinLockout
import vn.bankmoneyspeaker.pos.Rbac
import vn.bankmoneyspeaker.pos.Reconciler
import vn.bankmoneyspeaker.pos.Role
import vn.bankmoneyspeaker.pos.SessionStatus
import vn.bankmoneyspeaker.pos.TxState
import vn.bankmoneyspeaker.pos.TxStatus
import vn.bankmoneyspeaker.pos.enumOr
import vn.bankmoneyspeaker.qr.TransferInfo
import vn.bankmoneyspeaker.qr.VietQr

val PosUserEntity.roleEnum get() = enumOr(Role.entries.toTypedArray(), role, Role.STAFF)
val PosSessionEntity.statusEnum get() = enumOr(SessionStatus.entries.toTypedArray(), status, SessionStatus.OPEN)
val PosOrderEntity.statusEnum get() = enumOr(OrderStatus.entries.toTypedArray(), status, OrderStatus.PENDING)
val PosTransactionEntity.statusEnum get() = enumOr(TxStatus.entries.toTypedArray(), status, TxStatus.UNMATCHED)

/** Đơn đã thanh toán tự động (để loa đọc). */
data class PaidAnnouncement(val orderCode: String, val orderSeq: Int, val amount: Long, val late: Boolean)

/**
 * Nghiệp vụ bán hàng chạy trên máy (docs/POS_DESIGN.md). Mọi thao tác ghi đều:
 * kiểm tra quyền -> chạy trong một transaction Room -> ghi audit log.
 */
class PosRepository(
    private val db: AppDatabase,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: () -> java.time.ZoneId = java.time.ZoneId::systemDefault
) {
    private val dao = db.posDao()
    private val reconcileLock = Mutex()

    // ============================================================ Đăng nhập (trong bộ nhớ, thoát app là đăng xuất)

    private val _currentUser = MutableStateFlow<PosUserEntity?>(null)
    val currentUser: StateFlow<PosUserEntity?> = _currentUser.asStateFlow()
    private val lockouts = HashMap<Long, PinLockout>()

    val userCount: Flow<Int> = dao.observeUserCount()
    val users: Flow<List<PosUserEntity>> = dao.observeUsers()
    suspend fun activeUsers() = dao.activeUsers()

    private fun actor(): PosUserEntity = _currentUser.value ?: throw ActionError("Chưa đăng nhập")

    /** Thu chi (docs/CASHFLOW_DESIGN.md) chỉ dành cho chủ cửa hàng. */
    fun requireOwner(): PosUserEntity = actor().also { if (it.roleEnum != Role.OWNER) throw ActionError("Chỉ chủ cửa hàng được xem và sửa thu chi") }

    /** Ghi nhật ký cho thao tác của module khác (thu chi). */
    suspend fun recordAudit(action: String, detail: String?, txId: Long? = null) = audit(action, detail, txId = txId)
    private fun require(p: Permission): PosUserEntity = actor().also { Rbac.require(it.roleEnum, p) }

    private suspend fun audit(
        action: String, detail: String? = null, sessionId: Long? = null, orderId: Long? = null, txId: Long? = null,
        by: PosUserEntity? = _currentUser.value
    ) {
        dao.insertAudit(
            PosAuditEntity(
                at = now(), actorId = by?.id, actorName = by?.name ?: "Hệ thống", actorRole = by?.role ?: "SYSTEM",
                action = action, sessionId = sessionId, orderId = orderId, transactionId = txId, detail = detail
            )
        )
    }

    /** Lần đầu: tạo chủ cửa hàng. Chỉ được khi chưa có người dùng nào. */
    suspend fun setupOwner(name: String, pin: String) = db.withTransaction {
        if (dao.userCount() > 0) throw ActionError("Đã thiết lập chủ cửa hàng")
        val user = newUser(name, pin, Role.OWNER)
        val id = dao.insertUser(user)
        val saved = user.copy(id = id)
        _currentUser.value = saved
        audit("SETUP_OWNER", "Thiết lập chủ cửa hàng: ${saved.name}", by = saved)
    }

    /** Trả về null nếu đúng; ngược lại là thông báo lỗi. */
    suspend fun login(userId: Long, pin: String): String? {
        val u = dao.user(userId)?.takeIf { it.active } ?: return "Người dùng không tồn tại hoặc đã bị khoá"
        val lock = lockouts.getOrPut(userId) { PinLockout() }
        val t = now()
        lock.remainingLockMillis(t).takeIf { it > 0 }?.let { return "Nhập sai quá nhiều lần, thử lại sau ${(it + 999) / 1000} giây" }
        val ok = PinHasher.verify(pin, u.pinSalt, u.pinHash)
        val locked = lock.record(ok, t)
        if (!ok) {
            db.withTransaction { audit("LOGIN_FAILED", "Sai PIN", by = u) }
            return if (locked) "Nhập sai quá nhiều lần, tạm khoá 30 giây" else "Sai mã PIN"
        }
        _currentUser.value = u
        db.withTransaction { audit("LOGIN", by = u) }
        return null
    }

    /**
     * The app login replaces the POS PIN (docs/POS_DESIGN.md, "Đăng nhập"): until per-account roles exist, the logged-in
     * app account acts as the shop owner. Uses the existing owner, or creates one named after the account the first time.
     */
    suspend fun signInAsOwner(accountName: String): PosUserEntity = db.withTransaction {
        _currentUser.value?.takeIf { it.active && it.roleEnum == Role.OWNER }?.let { return@withTransaction it }
        val existing = dao.activeUsers().firstOrNull { it.roleEnum == Role.OWNER }
        val u = existing ?: run {
            val base = accountName.trim().replace(Regex("\\s+"), " ").take(40).ifEmpty { "Chủ cửa hàng" }
            val name = if (dao.countByName(base) == 0) base else "$base (chủ)".take(40)
            val user = newUser(name, PinHasher.randomUnusedPin(), Role.OWNER)
            user.copy(id = dao.insertUser(user)).also { audit("SETUP_OWNER", "Chủ cửa hàng theo tài khoản đăng nhập: ${it.name}", by = it) }
        }
        _currentUser.value = u
        audit("LOGIN", "Đăng nhập bằng tài khoản app", by = u)
        u
    }

    suspend fun logout() {
        val u = _currentUser.value ?: return
        db.withTransaction { audit("LOGOUT", by = u) }
        _currentUser.value = null
    }

    private suspend fun newUser(name: String, pin: String, role: Role): PosUserEntity {
        val n = name.trim().replace(Regex("\\s+"), " ")
        if (n.isEmpty() || n.length > 40) throw ActionError("Tên phải có 1–40 ký tự")
        if (dao.countByName(n) > 0) throw ActionError("Tên này đã có")
        if (!PinHasher.isValidPin(pin)) throw ActionError("PIN phải gồm 4–8 chữ số")
        val salt = PinHasher.newSalt()
        return PosUserEntity(name = n, role = role.name, pinHash = PinHasher.hash(pin, salt), pinSalt = salt, createdAt = now())
    }

    /** Add a member without a PIN (PIN login is off until per-account roles exist). */
    suspend fun addMember(name: String, role: Role = Role.STAFF) = addStaff(name, PinHasher.randomUnusedPin(), role)

    suspend fun addStaff(name: String, pin: String, role: Role = Role.STAFF) = db.withTransaction {
        require(Permission.MANAGE_USERS)
        val u = newUser(name, pin, role)
        val id = dao.insertUser(u)
        audit("ADD_USER", "${role.label}: ${u.name} (#$id)")
    }

    suspend fun setUserActive(userId: Long, active: Boolean) = db.withTransaction {
        val me = require(Permission.MANAGE_USERS)
        val u = dao.user(userId) ?: throw ActionError("Không tìm thấy người dùng")
        if (!active && u.id == me.id) throw ActionError("Không thể tự khoá chính mình")
        if (!active && u.roleEnum == Role.OWNER && dao.activeOwnerCount() <= 1) throw ActionError("Phải còn ít nhất một chủ cửa hàng")
        dao.updateUser(u.copy(active = active))
        audit(if (active) "ENABLE_USER" else "DISABLE_USER", "${u.name} (#${u.id})")
    }

    suspend fun resetPin(userId: Long, newPin: String) = db.withTransaction {
        val me = actor()
        if (me.id != userId) Rbac.require(me.roleEnum, Permission.MANAGE_USERS)
        if (!PinHasher.isValidPin(newPin)) throw ActionError("PIN phải gồm 4–8 chữ số")
        val u = dao.user(userId) ?: throw ActionError("Không tìm thấy người dùng")
        val salt = PinHasher.newSalt()
        dao.updateUser(u.copy(pinSalt = salt, pinHash = PinHasher.hash(newPin, salt)))
        audit("CHANGE_PIN", "Đổi PIN của ${u.name} (#${u.id})")
    }

    // ============================================================ Tài khoản ngân hàng

    val accounts: Flow<List<PosBankAccountEntity>> = dao.observeAccounts()

    suspend fun saveAccount(
        id: Long?, bankBin: String, bankCode: String, bankShortName: String, accountNumberRaw: String, accountName: String?
    ) = db.withTransaction {
        require(Permission.MANAGE_BANK_ACCOUNTS)
        val v = VietQr.validate(bankBin, accountNumberRaw, accountName, null, null)
        if (v is vn.bankmoneyspeaker.qr.QrValidation.Error) throw ActionError(v.errors.values.first())
        val info = (v as vn.bankmoneyspeaker.qr.QrValidation.Ok).info
        if (id == null) {
            val newId = dao.insertAccount(
                PosBankAccountEntity(bankBin = bankBin, bankCode = bankCode, bankShortName = bankShortName,
                    accountNumber = info.accountNumber, accountName = info.accountName, createdAt = now())
            )
            audit("ADD_BANK_ACCOUNT", "$bankShortName ${info.accountNumber} (#$newId)")
        } else {
            val old = dao.account(id) ?: throw ActionError("Không tìm thấy tài khoản")
            dao.updateAccount(old.copy(bankBin = bankBin, bankCode = bankCode, bankShortName = bankShortName,
                accountNumber = info.accountNumber, accountName = info.accountName))
            audit("EDIT_BANK_ACCOUNT", "#$id: ${old.bankShortName} ${old.accountNumber} -> $bankShortName ${info.accountNumber}")
        }
    }

    suspend fun setAccountActive(id: Long, active: Boolean) = db.withTransaction {
        require(Permission.MANAGE_BANK_ACCOUNTS)
        val a = dao.account(id) ?: throw ActionError("Không tìm thấy tài khoản")
        dao.updateAccount(a.copy(active = active))
        audit(if (active) "ENABLE_BANK_ACCOUNT" else "DISABLE_BANK_ACCOUNT", "${a.bankShortName} ${a.accountNumber}")
    }

    // ============================================================ Phiên

    val sessions: Flow<List<PosSessionEntity>> = dao.observeSessions()
    fun observeSession(id: Long) = dao.observeSession(id)

    /** Mở phiên mới; mã phiên tự sinh theo ngày (201226S1, 201226S2, ...). */
    suspend fun openSession(): Long = db.withTransaction {
        val me = require(Permission.MANAGE_SESSIONS)
        val t = now()
        val number = dao.maxSessionNumber() + 1
        val code = PosCodes.nextSessionCode(t, zone(), dao.sessionCodesStartingWith(PosCodes.datePart(t, zone()) + "S"))
        val id = dao.insertSession(PosSessionEntity(number = number, code = code, name = code, status = SessionStatus.OPEN.name, openedAt = t, openedBy = me.id))
        audit("OPEN_SESSION", "Phiên $code", sessionId = id)
        id
    }

    /** Đóng phiên: KHÔNG huỷ đơn chưa thanh toán (BRD 4.2). */
    suspend fun closeSession(id: Long) = db.withTransaction {
        val me = require(Permission.MANAGE_SESSIONS)
        val s = dao.session(id) ?: throw ActionError("Không tìm thấy phiên")
        if (s.statusEnum == SessionStatus.CLOSED) throw ActionError("Phiên đã đóng")
        dao.updateSession(s.copy(status = SessionStatus.CLOSED.name, closedAt = now(), closedBy = me.id))
        audit("CLOSE_SESSION", "Phiên ${s.code}", sessionId = id)
    }

    // ============================================================ Đơn hàng + QR

    fun observeOrders(sessionId: Long) = dao.observeOrders(sessionId)
    fun observeOrder(id: Long) = dao.observeOrder(id)
    fun observeQrs(orderId: Long) = dao.observeQrs(orderId)
    fun observeTxForOrder(orderId: Long) = dao.observeTxForOrder(orderId)
    suspend fun account(id: Long) = dao.account(id)
    suspend fun order(id: Long) = dao.order(id)
    suspend fun session(id: Long) = dao.session(id)
    suspend fun unpaidOrders() = dao.unpaidOrders()

    suspend fun createOrder(sessionId: Long, amount: Long, bankAccountId: Long, note: String?): Long = db.withTransaction {
        val me = require(Permission.CREATE_ORDER)
        val s = dao.session(sessionId) ?: throw ActionError("Không tìm thấy phiên")
        if (s.statusEnum != SessionStatus.OPEN) throw ActionError("Phiên đã đóng, không tạo được đơn mới")
        // amount = 0: đơn không định số tiền (khách tự nhập).
        if (amount < 0 || amount > VietQr.MAX_AMOUNT) throw ActionError("Số tiền không hợp lệ")
        val acc = dao.account(bankAccountId)?.takeIf { it.active } ?: throw ActionError("Tài khoản nhận tiền không hợp lệ")
        val number = dao.maxOrderNumber() + 1
        val seq = dao.maxOrderSeq(s.id) + 1
        if (seq > PosCodes.MAX_ORDERS_PER_SESSION) throw ActionError("Phiên đã quá ${PosCodes.MAX_ORDERS_PER_SESSION} đơn, hãy mở phiên mới")
        val code = PosCodes.orderCode(s.code, seq)
        val t = now()
        val id = dao.insertOrder(
            PosOrderEntity(number = number, seq = seq, code = code, sessionId = s.id, amount = amount, bankAccountId = acc.id,
                status = OrderStatus.PENDING.name, note = note?.trim()?.take(100)?.ifEmpty { null },
                createdAt = t, updatedAt = t, createdBy = me.id)
        )
        audit("CREATE_ORDER", "$code – ${if (amount == 0L) "không định số tiền" else "$amount đ"} – ${acc.bankShortName} ${acc.accountNumber}", sessionId = s.id, orderId = id)
        id
    }

    /** Sinh thêm QR cho đơn; QR cũ vẫn hiệu lực tới khi hết hạn (BRD 2.2). */
    suspend fun generateQr(orderId: Long, includeAmount: Boolean, expiryMinutes: Int): Long = db.withTransaction {
        val me = require(Permission.GENERATE_QR)
        val o = dao.order(orderId) ?: throw ActionError("Không tìm thấy đơn")
        val s = dao.session(o.sessionId) ?: throw ActionError("Không tìm thấy phiên")
        if (o.statusEnum == OrderStatus.PAID) throw ActionError("Đơn đã thanh toán")
        if (o.statusEnum == OrderStatus.CANCELLED) throw ActionError("Đơn đã bị huỷ")
        if (me.roleEnum == Role.STAFF && s.statusEnum != SessionStatus.OPEN) throw ActionError("Phiên đã đóng")
        val acc = dao.account(o.bankAccountId) ?: throw ActionError("Không tìm thấy tài khoản nhận tiền")
        val t = now()
        val ref = OrderRef.Coded(s.code, o.seq).text
        val withAmount = includeAmount && o.amount > 0
        val id = dao.insertQr(
            PosOrderQrEntity(orderId = o.id, bankAccountId = acc.id, includeAmount = withAmount,
                amount = if (withAmount) o.amount else null, reference = ref, createdAt = t,
                expiresAt = OrderQr.expiresAt(t, expiryMinutes), createdBy = me.id)
        )
        audit("GENERATE_QR", "${o.code} – ${if (withAmount) "kèm số tiền" else "khách tự nhập tiền"}" +
            (if (expiryMinutes > 0) " – hạn $expiryMinutes phút" else " – không hết hạn"), sessionId = s.id, orderId = o.id)
        id
    }

    // ============================================================ Đơn còn chờ khi phiên đã đóng (OWNER)

    /** Số giao dịch (trừ đã từ chối) gắn với đơn. */
    suspend fun activeTxCount(orderId: Long) = dao.countActiveTxForOrder(orderId, excludeId = -1)

    /** OWNER xác nhận khách đã chuyển khoản cho đơn còn chờ của phiên đã đóng (không có giao dịch loa đi kèm). */
    suspend fun confirmLeftoverPaid(orderId: Long, enteredAmount: Long?): Long = db.withTransaction {
        require(Permission.HANDLE_EXCEPTIONS)
        val o = dao.order(orderId) ?: throw ActionError("Không tìm thấy đơn")
        val s = dao.session(o.sessionId) ?: throw ActionError("Không tìm thấy phiên")
        val (state, amount) = OwnerActions.confirmLeftoverPaid(s.statusEnum, o.state(), o.amount, activeTxCount(o.id), enteredAmount)
        val t = now()
        dao.updateOrder(o.copy(status = state.status.name, amount = amount, updatedAt = t))
        dao.closeQrs(o.id, t)
        audit("CONFIRM_LEFTOVER_PAID", "${o.code} – chủ cửa hàng xác nhận đã chuyển khoản $amount đ (không có giao dịch đi kèm)",
            sessionId = s.id, orderId = o.id)
        amount
    }

    /** OWNER huỷ đơn còn chờ của phiên đã đóng vì QR sinh thừa; mọi QR của đơn bị vô hiệu. */
    suspend fun cancelLeftover(orderId: Long) = db.withTransaction {
        require(Permission.HANDLE_EXCEPTIONS)
        val o = dao.order(orderId) ?: throw ActionError("Không tìm thấy đơn")
        val s = dao.session(o.sessionId) ?: throw ActionError("Không tìm thấy phiên")
        val state = OwnerActions.cancelLeftover(s.statusEnum, o.state(), activeTxCount(o.id))
        val t = now()
        dao.updateOrder(o.copy(status = state.status.name, updatedAt = t))
        dao.closeQrs(o.id, t)
        audit("CANCEL_LEFTOVER_ORDER", "${o.code} – huỷ đơn chờ thanh toán (QR sinh thừa)", sessionId = s.id, orderId = o.id)
    }

    fun payload(qr: PosOrderQrEntity, acc: PosBankAccountEntity): String =
        VietQr.buildPayload(TransferInfo(acc.bankBin, acc.accountNumber, acc.accountName, qr.amount, qr.reference))

    /**
     * Sau khi đơn [paidOrderId] đã thanh toán: tạo đơn mới KHÔNG định số tiền cùng phiên + cùng tài khoản và sinh QR
     * (khách tự nhập tiền). Trả về id đơn mới, hoặc null nếu phiên đã đóng / đơn chưa thanh toán / không có quyền.
     */
    suspend fun createNextOpenOrder(paidOrderId: Long, expiryMinutes: Int): Long? {
        val me = _currentUser.value ?: return null
        if (!Rbac.can(me.roleEnum, Permission.CREATE_ORDER)) return null
        // One transaction: order + QR together or nothing. Idempotent: a second call (two screens, a recreated
        // ViewModel, a double tap) returns the open order already made after this payment instead of a new one.
        return db.withTransaction {
            val o = dao.order(paidOrderId)?.takeIf { it.statusEnum == OrderStatus.PAID } ?: return@withTransaction null
            val s = dao.session(o.sessionId)?.takeIf { it.statusEnum == SessionStatus.OPEN } ?: return@withTransaction null
            val acc = dao.account(o.bankAccountId)?.takeIf { it.active } ?: return@withTransaction null
            dao.openOrderAfter(s.id, o.number, OrderQr.OPEN_AMOUNT)?.let { return@withTransaction it.id }
            val id = createOrder(s.id, OrderQr.OPEN_AMOUNT, acc.id, null)
            generateQr(id, includeAmount = false, expiryMinutes = expiryMinutes)
            id
        }
    }

    // ============================================================ Đối soát tự động

    /** Đã thiết lập bán hàng (có người dùng) thì mới đối soát. */
    suspend fun isEnabled() = dao.userCount() > 0

    /**
     * Ghi nhận giao dịch tiền vào (đã chống trùng ở loa) và đối soát với đơn. Trả về thông tin để loa đọc nếu đơn PAID.
     * Lưu cả khi không tìm thấy đơn (BRD 6.2). Mỗi giao dịch loa chỉ đối soát một lần.
     */
    suspend fun onIncomingCredit(
        speakerTransactionId: Long, bankId: String, accountMasked: String?, amount: Long,
        description: String?, receivedAt: Long, fullText: String
    ): PaidAnnouncement? = reconcileLock.withLock {
        if (!isEnabled()) return null
        db.withTransaction {
            if (dao.countBySpeakerId(speakerTransactionId) > 0) return@withTransaction null
            val payment = IncomingPayment(bankId, accountMasked, amount, receivedAt, fullText)
            // Nạp trước đơn (nếu nội dung chỉ có đúng một mã đơn) rồi đối soát thuần.
            val refs = OrderRef.findAll(fullText)
            val single = refs.takeIf { r -> r.map { it.key }.distinct().size == 1 }?.first()
            val snap = single?.let { snapshot(it) }
            val decision = Reconciler.reconcile(payment) { ref -> snap?.takeIf { ref == single } }
            val t = now()
            val txId = dao.insertTx(
                PosTransactionEntity(speakerTransactionId = speakerTransactionId, bankId = bankId, accountMasked = accountMasked,
                    amount = amount, description = description, reference = decision.reference, receivedAt = receivedAt,
                    orderId = decision.orderId, status = decision.status.name, reason = decision.reason.name,
                    late = decision.late, createdAt = t, updatedAt = t)
            )
            var announce: PaidAnnouncement? = null
            decision.orderId?.let { dao.order(it) }?.let { o ->
                decision.newOrderStatus?.let { ns ->
                    val paid = ns == OrderStatus.PAID
                    dao.updateOrder(o.copy(status = ns.name, updatedAt = t,
                        // Đơn không định tiền: ghi lại số tiền thực nhận.
                        amount = if (paid && o.amount == 0L) amount else o.amount,
                        paidTransactionId = if (paid) txId else o.paidTransactionId))
                    if (paid) {
                        dao.closeQrs(o.id, t)
                        announce = PaidAnnouncement(o.code, o.seq, amount, decision.late)
                    }
                }
            }
            audit("AUTO_RECONCILE",
                "${decision.status.label} – ${decision.reason.label}${if (decision.late) " – đến muộn (QR hết hạn)" else ""} – $amount đ" +
                    (decision.reference?.let { " – mã $it" } ?: ""),
                orderId = decision.orderId, txId = txId, by = null)
            announce
        }
    }

    private suspend fun snapshot(ref: OrderRef): OrderSnapshot? {
        val o = when (ref) {
            is OrderRef.Coded -> dao.orderByCode(ref.orderCode)
            is OrderRef.Legacy -> dao.orderByNumber(ref.orderNumber)
        } ?: return null
        val s = dao.session(o.sessionId) ?: return null
        val acc = dao.account(o.bankAccountId) ?: return null
        return OrderSnapshot(
            orderId = o.id, orderCode = o.code, sessionCode = s.code, orderNumber = o.number, sessionNumber = s.number, amount = o.amount, status = o.statusEnum,
            accountBankBin = acc.bankBin, accountNumber = acc.accountNumber,
            qrExpiries = dao.qrs(o.id).map { it.expiresAt },
            otherActiveTransactions = dao.countActiveTxForOrder(o.id, excludeId = -1)
        )
    }

    // ============================================================ Ngoại lệ (OWNER)

    val sessionStats: Flow<List<vn.bankmoneyspeaker.data.db.SessionStats>> = dao.observeSessionStats()
    val exceptions: Flow<List<PosTransactionEntity>> = dao.observeExceptions()
    val allTransactions: Flow<List<PosTransactionEntity>> = dao.observeAllTx()
    val auditLog: Flow<List<PosAuditEntity>> = dao.observeAudit()
    fun observeTx(id: Long) = dao.observeTx(id)

    private fun PosTransactionEntity.state() = TxState(id, statusEnum, orderId)
    private fun PosOrderEntity.state() = OrderState(id, statusEnum)

    private suspend fun applyResult(result: vn.bankmoneyspeaker.pos.ActionResult, original: PosTransactionEntity) {
        val t = now()
        dao.updateTx(original.copy(status = result.tx.status.name, orderId = result.tx.orderId, updatedAt = t,
            reason = if (result.tx.orderId != original.orderId) vn.bankmoneyspeaker.pos.TxReason.LINKED_BY_OWNER.name else original.reason))
        for (os in result.orders) {
            val o = dao.order(os.id) ?: continue
            val paidTx = result.paidTransactionForOrder?.takeIf { it.first == o.id }?.second
            dao.updateOrder(o.copy(status = os.status.name, updatedAt = t, paidTransactionId = paidTx ?: o.paidTransactionId))
        }
    }

    /** Confirm PAID. Trả về thông tin để loa đọc. */
    suspend fun confirmPaid(txId: Long): PaidAnnouncement = db.withTransaction {
        require(Permission.HANDLE_EXCEPTIONS)
        val tx = dao.tx(txId) ?: throw ActionError("Không tìm thấy giao dịch")
        val order = tx.orderId?.let { dao.order(it) }
        val r = OwnerActions.confirmPaid(tx.state(), order?.state())
        applyResult(r, tx)
        if (order!!.amount == 0L) dao.order(order.id)?.let { dao.updateOrder(it.copy(amount = tx.amount)) }
        dao.closeQrs(order.id, now())
        audit("CONFIRM_PAID", "${order.code} – ${tx.amount} đ (đơn ${order.amount} đ)", sessionId = order.sessionId, orderId = order.id, txId = tx.id)
        PaidAnnouncement(order.code, order.seq, tx.amount, tx.late)
    }

    suspend fun reject(txId: Long, reason: String?) = db.withTransaction {
        require(Permission.HANDLE_EXCEPTIONS)
        val tx = dao.tx(txId) ?: throw ActionError("Không tìm thấy giao dịch")
        val order = tx.orderId?.let { dao.order(it) }
        val others = order?.let { dao.countOpenExceptionsForOrder(it.id, tx.id) } ?: 0
        val r = OwnerActions.reject(tx.state(), order?.state(), others)
        applyResult(r, tx)
        audit("REJECT", listOfNotNull(order?.let { it.code }, "${tx.amount} đ", reason?.takeIf { it.isNotBlank() }).joinToString(" – "),
            orderId = order?.id, txId = tx.id)
    }

    suspend fun link(txId: Long, targetOrderId: Long) = db.withTransaction {
        require(Permission.HANDLE_EXCEPTIONS)
        val tx = dao.tx(txId) ?: throw ActionError("Không tìm thấy giao dịch")
        val target = dao.order(targetOrderId) ?: throw ActionError("Không tìm thấy đơn")
        val old = tx.orderId?.let { dao.order(it) }
        val others = old?.let { dao.countOpenExceptionsForOrder(it.id, tx.id) } ?: 0
        val r = OwnerActions.link(tx.state(), old?.state(), others, target.state())
        applyResult(r, tx)
        audit("LINK_TRANSACTION", "${tx.amount} đ: ${old?.code ?: "(chưa có đơn)"} -> ${target.code}",
            sessionId = target.sessionId, orderId = target.id, txId = tx.id)
    }
}
