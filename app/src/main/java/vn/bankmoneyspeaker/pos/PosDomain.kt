package vn.bankmoneyspeaker.pos

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import vn.bankmoneyspeaker.util.VietnameseText

enum class Role(val label: String) { OWNER("Chủ cửa hàng"), STAFF("Nhân viên") }

enum class SessionStatus(val label: String) { OPEN("Đang mở"), CLOSED("Đã đóng") }

enum class OrderStatus(val label: String) {
    PENDING("Chờ thanh toán"),
    PAID("Đã thanh toán"),
    MANUAL_REVIEW("Cần kiểm tra"),
    /** OWNER huỷ đơn chờ thanh toán của phiên đã đóng (QR sinh thừa). Trạng thái cuối, QR bị vô hiệu. */
    CANCELLED("Đã huỷ")
}

enum class TxStatus(val label: String, val isException: Boolean) {
    AUTO_PAID("Tự động xác nhận", false),
    UNDERPAID("Thiếu tiền", true),
    MANUAL_REVIEW("Cần kiểm tra", true),
    UNMATCHED("Không tìm thấy đơn", true),
    RESOLVED_PAID("Đã xác nhận", false),
    REJECTED("Đã từ chối", false)
}

enum class TxReason(val label: String) {
    EXACT("Đúng số tiền"),
    OPEN_AMOUNT("Đơn không định số tiền"),
    UNDERPAID("Chuyển thiếu tiền"),
    OVERPAID("Chuyển thừa tiền"),
    SECOND_PAYMENT("Đơn đã có giao dịch trước đó"),
    ACCOUNT_MISMATCH("Sai tài khoản nhận tiền"),
    SESSION_MISMATCH("Mã phiên không khớp đơn"),
    NO_REFERENCE("Không có mã đơn trong nội dung"),
    ORDER_NOT_FOUND("Mã đơn không tồn tại"),
    MULTIPLE_REFERENCES("Có nhiều mã đơn khác nhau"),
    ORDER_CANCELLED("Đơn đã bị huỷ"),
    LINKED_BY_OWNER("Chủ cửa hàng đã liên kết, chờ xác nhận")
}

fun <T : Enum<T>> enumOr(values: Array<T>, name: String?, default: T): T = values.firstOrNull { it.name == name } ?: default

// =============================================================== Mã phiên / mã đơn

/**
 * Mã phiên = ngày mở (ddMMyy) + "S" + số thứ tự phiên trong ngày, ví dụ 201226S1 = phiên 1 ngày 20/12/26.
 * Mã đơn = mã phiên + "D" + số thứ tự đơn trong phiên, ví dụ 201226S1D3. Chỉ A-Z 0-9, không dấu, không khoảng trắng.
 */
object PosCodes {
    private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("ddMMyy")
    const val MAX_SESSIONS_PER_DAY = 999
    const val MAX_ORDERS_PER_SESSION = 99_999

    fun datePart(at: Long, zone: ZoneId): String = Instant.ofEpochMilli(at).atZone(zone).format(DATE)

    /** Mã phiên kế tiếp của ngày [at]; [existingCodes] là các mã phiên đã có (lấy cả bảng hay chỉ ngày đó đều được). */
    fun nextSessionCode(at: Long, zone: ZoneId, existingCodes: Collection<String>): String {
        val prefix = datePart(at, zone) + "S"
        val max = existingCodes.mapNotNull { c -> c.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.toIntOrNull() }.maxOrNull() ?: 0
        if (max >= MAX_SESSIONS_PER_DAY) throw ActionError("Đã quá $MAX_SESSIONS_PER_DAY phiên trong ngày")
        return prefix + (max + 1)
    }

    fun orderCode(sessionCode: String, seq: Int): String = "${sessionCode}D$seq"

    /** Gán mã cho các phiên có sẵn (nâng cấp DB): [sessions] = (id, openedAt). Phiên mở trước được số nhỏ hơn. */
    fun assignSessionCodes(sessions: List<Pair<Long, Long>>, zone: ZoneId): Map<Long, String> {
        val used = mutableListOf<String>()
        return sessions.sortedWith(compareBy({ it.second }, { it.first })).associate { (id, at) ->
            val code = nextSessionCode(at, zone, used)
            used += code
            id to code
        }
    }
}

// =============================================================== Mã định danh trong QR

/** Mã đơn tìm thấy trong nội dung chuyển khoản. */
sealed interface OrderRef {
    /** Nội dung chuyển khoản (tag 62.08). */
    val text: String
    /** Khoá để biết hai mã có chỉ cùng một đơn không. */
    val key: String

    /** Mã hiện tại: BMS201226S1D3. */
    data class Coded(val sessionCode: String, val seq: Int) : OrderRef {
        val orderCode: String get() = PosCodes.orderCode(sessionCode, seq)
        override val text: String get() = "BMS$orderCode"
        override val key: String get() = "C$orderCode"
    }

    /** Mã cũ trước khi đổi định dạng: BMS{số phiên}D{số đơn toàn hệ thống}, vẫn nhận để QR đã in còn dùng được. */
    data class Legacy(val sessionNumber: Long, val orderNumber: Long) : OrderRef {
        override val text: String get() = "BMS${sessionNumber}D$orderNumber"
        override val key: String get() = "L$orderNumber"
    }

    companion object {
        private val CODED = Regex("(?<![A-Z0-9])BMS\\s?(\\d{6})\\s?S\\s?(\\d{1,3})\\s?D\\s?(\\d{1,5})(?!\\d)")
        private val LEGACY = Regex("(?<![A-Z0-9])BMS\\s?(\\d{1,6})\\s?D\\s?(\\d{1,9})(?!\\d)")

        /** Tìm mọi mã trong nội dung (không phân biệt hoa thường, có dấu hay không). Trả về danh sách khác nhau. */
        fun findAll(text: String?): List<OrderRef> {
            if (text.isNullOrBlank()) return emptyList()
            val upper = VietnameseText.fold(text).uppercase()
            val coded = CODED.findAll(upper).mapNotNull { m ->
                val s = m.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                val o = m.groupValues[3].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                Coded(m.groupValues[1] + "S" + s, o)
            }
            val legacy = LEGACY.findAll(upper).mapNotNull { m ->
                val s = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                val o = m.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                Legacy(s, o)
            }
            return (coded + legacy).distinct().toList()
        }
    }
}

/** BIN ngân hàng -> id ngân hàng của loa (BankCatalog) để đối chiếu tài khoản nhận tiền. */
object SpeakerBankBins {
    val BIN_TO_BANK_ID = mapOf(
        "970436" to "vietcombank", "970422" to "mbbank", "970407" to "techcombank", "970418" to "bidv",
        "970415" to "vietinbank", "970416" to "acb", "970423" to "tpbank", "970432" to "vpbank",
        "970437" to "hdbank", "970426" to "msb", "971025" to "momo",
        "970405" to "agribank",
        "970403" to "sacombank",
        "970441" to "vib",
        "970443" to "shb",
        "970440" to "seabank",
        "970448" to "ocb",
        "970449" to "lpbank",
        "970431" to "eximbank",
        "970429" to "scb",
        "970428" to "namabank",
        "970409" to "bacabank",
        "970412" to "pvcombank",
        "970427" to "vietabank",
        "970425" to "abbank",
        "970452" to "kienlongbank",
        "970438" to "baovietbank",
        "970433" to "vietbank",
        "970430" to "pgbank",
        "970400" to "saigonbank",
        "970419" to "ncb",
        "970414" to "mbv",
        "970434" to "ivb",
        "970446" to "coopbank",
        "970424" to "shinhan",
        "970457" to "woori",
        "546034" to "cake",
        "963388" to "timo",
        "971101" to "zalopay"
    )
    fun bankIdOf(bin: String): String? = BIN_TO_BANK_ID[bin]
}

// =============================================================== Đối soát

data class IncomingPayment(
    val bankId: String,
    val accountMasked: String?,
    val amount: Long,
    val receivedAt: Long,
    val text: String
)

/** Ảnh chụp dữ liệu một đơn để đối soát (không phụ thuộc Room). */
data class OrderSnapshot(
    val orderId: Long,
    /** Mã đơn, ví dụ 201226S1D3. */
    val orderCode: String,
    val sessionCode: String,
    /** Số đơn / số phiên nội bộ (toàn hệ thống), chỉ dùng để nhận mã cũ BMS{phiên}D{đơn}. */
    val orderNumber: Long,
    val sessionNumber: Long,
    val amount: Long,
    val status: OrderStatus,
    val accountBankBin: String,
    val accountNumber: String,
    /** Thời điểm hết hạn của từng QR đã sinh (null = không hết hạn). */
    val qrExpiries: List<Long?>,
    /** Số giao dịch khác đã gắn vào đơn (trừ REJECTED). */
    val otherActiveTransactions: Int
)

data class ReconcileDecision(
    val status: TxStatus,
    val reason: TxReason,
    val orderId: Long?,
    val reference: String?,
    /** Trạng thái mới của đơn (null = giữ nguyên). */
    val newOrderStatus: OrderStatus?,
    val late: Boolean = false
)

object Reconciler {

    /** [findOrder]: mã mới tìm theo mã đơn, mã cũ tìm theo số đơn nội bộ. */
    fun reconcile(p: IncomingPayment, findOrder: (OrderRef) -> OrderSnapshot?): ReconcileDecision {
        val refs = OrderRef.findAll(p.text)
        if (refs.isEmpty()) return unmatched(TxReason.NO_REFERENCE, null)
        if (refs.map { it.key }.distinct().size > 1) {
            return unmatched(TxReason.MULTIPLE_REFERENCES, refs.joinToString(",") { it.text })
        }
        val ref = refs.first()
        val o = findOrder(ref) ?: return unmatched(TxReason.ORDER_NOT_FOUND, ref.text)

        fun review(reason: TxReason) = ReconcileDecision(
            TxStatus.MANUAL_REVIEW, reason, o.orderId, ref.text,
            newOrderStatus = if (o.status == OrderStatus.PENDING) OrderStatus.MANUAL_REVIEW else null
        )

        // Đơn đã huỷ: tiền vẫn về -> OWNER xử lý, đơn giữ nguyên trạng thái huỷ.
        if (o.status == OrderStatus.CANCELLED) {
            return ReconcileDecision(TxStatus.MANUAL_REVIEW, TxReason.ORDER_CANCELLED, o.orderId, ref.text, newOrderStatus = null)
        }
        val sessionMatches = when (ref) {
            is OrderRef.Coded -> ref.sessionCode == o.sessionCode && ref.orderCode == o.orderCode
            is OrderRef.Legacy -> ref.sessionNumber == o.sessionNumber
        }
        if (!sessionMatches) return review(TxReason.SESSION_MISMATCH)
        if (!accountMatches(p, o)) return review(TxReason.ACCOUNT_MISMATCH)
        // Đơn đã thanh toán / đã có giao dịch khác: không tự động, không cộng dồn.
        if (o.status == OrderStatus.PAID || o.otherActiveTransactions > 0) {
            return ReconcileDecision(TxStatus.MANUAL_REVIEW, TxReason.SECOND_PAYMENT, o.orderId, ref.text,
                newOrderStatus = if (o.status == OrderStatus.PENDING) OrderStatus.MANUAL_REVIEW else null)
        }
        // Đơn không định số tiền (amount = 0): khách tự nhập, nhận đúng một giao dịch bất kỳ số tiền.
        if (o.amount == 0L) return ReconcileDecision(TxStatus.AUTO_PAID, TxReason.OPEN_AMOUNT, o.orderId, ref.text, OrderStatus.PAID,
            late = isLate(o.qrExpiries, p.receivedAt))
        if (p.amount < o.amount) return ReconcileDecision(TxStatus.UNDERPAID, TxReason.UNDERPAID, o.orderId, ref.text, null)
        if (p.amount > o.amount) return review(TxReason.OVERPAID)
        return ReconcileDecision(TxStatus.AUTO_PAID, TxReason.EXACT, o.orderId, ref.text, OrderStatus.PAID,
            late = isLate(o.qrExpiries, p.receivedAt))
    }

    /** Phương án B: đến muộn khi đơn có QR và MỌI QR đều đã hết hạn lúc nhận tiền -> vẫn PAID, chỉ gắn cờ. */
    fun isLate(expiries: List<Long?>, receivedAt: Long): Boolean =
        expiries.isNotEmpty() && expiries.all { it != null && it < receivedAt }

    fun accountMatches(p: IncomingPayment, o: OrderSnapshot): Boolean {
        val orderBankId = SpeakerBankBins.bankIdOf(o.accountBankBin) ?: return false
        if (orderBankId != p.bankId) return false
        val last4 = p.accountMasked?.filter { it.isDigit() }?.takeLast(4)?.takeIf { it.length == 4 } ?: return true
        return o.accountNumber.takeLast(4) == last4
    }

    private fun unmatched(reason: TxReason, ref: String?) = ReconcileDecision(TxStatus.UNMATCHED, reason, null, ref, null)
}

// =============================================================== Thao tác OWNER với ngoại lệ

data class TxState(val id: Long, val status: TxStatus, val orderId: Long?)
data class OrderState(val id: Long, val status: OrderStatus)

/** Kết quả một thao tác: trạng thái mới của giao dịch và các đơn bị ảnh hưởng. */
data class ActionResult(
    val tx: TxState,
    val orders: List<OrderState>,
    val paidTransactionForOrder: Pair<Long, Long>? = null
)

class ActionError(message: String) : Exception(message)

object OwnerActions {

    /**
     * Confirm PAID. [order] là đơn GD đang gắn; [otherOpenOnOrder] = số GD ngoại lệ khác còn chờ trên đơn đó.
     */
    fun confirmPaid(tx: TxState, order: OrderState?): ActionResult {
        if (!tx.status.isException) throw ActionError("Giao dịch này không ở trạng thái chờ xử lý")
        if (order == null || tx.orderId != order.id) throw ActionError("Giao dịch chưa gắn với đơn hàng, hãy Liên kết trước")
        if (order.status == OrderStatus.PAID) throw ActionError("Đơn đã thanh toán, mỗi đơn chỉ được thanh toán một lần")
        return ActionResult(
            tx.copy(status = TxStatus.RESOLVED_PAID),
            listOf(order.copy(status = OrderStatus.PAID)),
            paidTransactionForOrder = order.id to tx.id
        )
    }

    fun reject(tx: TxState, order: OrderState?, otherOpenOnOrder: Int): ActionResult {
        if (!tx.status.isException) throw ActionError("Giao dịch này không ở trạng thái chờ xử lý")
        val orders = listOfNotNull(order?.let { releaseIfIdle(it, otherOpenOnOrder) })
        return ActionResult(tx.copy(status = TxStatus.REJECTED), orders)
    }

    /** Gắn GD sang [target]; đơn cũ (nếu có) được trả về PENDING khi không còn GD chờ. */
    fun link(tx: TxState, oldOrder: OrderState?, otherOpenOnOldOrder: Int, target: OrderState): ActionResult {
        if (!tx.status.isException) throw ActionError("Giao dịch này không ở trạng thái chờ xử lý")
        if (target.status == OrderStatus.PAID) throw ActionError("Đơn đích đã thanh toán")
        if (target.status == OrderStatus.CANCELLED) throw ActionError("Đơn đích đã bị huỷ")
        if (tx.orderId == target.id) throw ActionError("Giao dịch đã gắn với đơn này")
        val orders = mutableListOf<OrderState>()
        if (oldOrder != null && oldOrder.id != target.id) releaseIfIdle(oldOrder, otherOpenOnOldOrder)?.let(orders::add)
        orders += if (target.status == OrderStatus.PENDING) target.copy(status = OrderStatus.MANUAL_REVIEW) else target
        return ActionResult(tx.copy(status = TxStatus.MANUAL_REVIEW, orderId = target.id), orders)
    }

    // ------------------------------------------- Đơn còn chờ thanh toán khi phiên đã đóng

    /**
     * Đơn của phiên ĐÃ ĐÓNG, còn PENDING và không có giao dịch nào gắn vào (trừ đã từ chối):
     * OWNER được tự xác nhận "đã chuyển khoản" hoặc huỷ vì QR sinh thừa.
     * Đơn đã có giao dịch thì phải xử lý ở mục Giao dịch cần xử lý (Confirm / Reject / Link).
     */
    fun canResolveLeftover(session: SessionStatus, order: OrderStatus, activeTransactions: Int): Boolean =
        session == SessionStatus.CLOSED && order == OrderStatus.PENDING && activeTransactions == 0

    private fun requireLeftover(session: SessionStatus, order: OrderState, activeTransactions: Int) {
        if (session != SessionStatus.CLOSED) throw ActionError("Chỉ xử lý được khi phiên đã đóng")
        if (order.status != OrderStatus.PENDING) throw ActionError("Đơn không còn ở trạng thái chờ thanh toán")
        if (activeTransactions > 0) throw ActionError("Đơn đã có giao dịch, hãy xử lý ở mục Giao dịch cần xử lý")
    }

    /**
     * OWNER xác nhận khách đã chuyển khoản (đã tự kiểm tra trong app ngân hàng) cho đơn còn chờ của phiên đã đóng.
     * [enteredAmount] bắt buộc với đơn không định số tiền; đơn có số tiền thì dùng số tiền của đơn.
     * Trả về đơn đã PAID và số tiền ghi nhận.
     */
    fun confirmLeftoverPaid(session: SessionStatus, order: OrderState, orderAmount: Long, activeTransactions: Int, enteredAmount: Long?): Pair<OrderState, Long> {
        requireLeftover(session, order, activeTransactions)
        val amount = if (orderAmount > 0) orderAmount else enteredAmount ?: 0
        if (amount <= 0) throw ActionError("Nhập số tiền khách đã chuyển")
        return order.copy(status = OrderStatus.PAID) to amount
    }

    /** OWNER huỷ đơn còn chờ của phiên đã đóng vì QR sinh thừa (không có ai chuyển khoản). */
    fun cancelLeftover(session: SessionStatus, order: OrderState, activeTransactions: Int): OrderState {
        requireLeftover(session, order, activeTransactions)
        return order.copy(status = OrderStatus.CANCELLED)
    }

    private fun releaseIfIdle(o: OrderState, otherOpen: Int): OrderState? =
        if (o.status == OrderStatus.MANUAL_REVIEW && otherOpen == 0) o.copy(status = OrderStatus.PENDING) else null
}

// =============================================================== Phân quyền

enum class Permission {
    MANAGE_SESSIONS, VIEW_CLOSED_SESSIONS, CREATE_ORDER, GENERATE_QR, VIEW_OPEN_SESSION_ORDERS,
    VIEW_TRANSACTIONS, HANDLE_EXCEPTIONS, MANAGE_BANK_ACCOUNTS, MANAGE_USERS, VIEW_AUDIT, POS_SETTINGS,
    /** Báo cáo (docs/REPORTS_DESIGN.md): chủ cửa hàng. */
    VIEW_REPORTS
}

object Rbac {
    private val STAFF = setOf(Permission.CREATE_ORDER, Permission.GENERATE_QR, Permission.VIEW_OPEN_SESSION_ORDERS)

    fun can(role: Role, p: Permission): Boolean = role == Role.OWNER || p in STAFF

    fun require(role: Role, p: Permission) {
        if (!can(role, p)) throw ActionError("Bạn không có quyền thực hiện thao tác này")
    }
}

// =============================================================== QR theo đơn

object OrderQr {
    /** Đơn có amount = 0 là đơn không định số tiền: QR không kèm tiền, khách tự nhập. */
    const val OPEN_AMOUNT = 0L

    /** expiryMinutes <= 0: không hết hạn. */
    fun expiresAt(createdAt: Long, expiryMinutes: Int): Long? =
        if (expiryMinutes <= 0) null else createdAt + expiryMinutes * 60_000L

    fun isExpired(expiresAt: Long?, now: Long) = expiresAt != null && now >= expiresAt
}

// =============================================================== Câu đọc khi đơn được thanh toán

object PosSpeech {
    /** [orderSeq]: số thứ tự đơn trong phiên (D3 -> "số 3"). */
    fun paidText(orderSeq: Int, amount: Long): String =
        "Đơn hàng số $orderSeq đã thanh toán ${vn.bankmoneyspeaker.speech.MoneyToVietnameseWords.convert(amount)} đồng"
}
