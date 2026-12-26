package vn.bankmoneyspeaker.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PosDao {
    // ---------------- Người dùng
    @Insert suspend fun insertUser(u: PosUserEntity): Long
    @Update suspend fun updateUser(u: PosUserEntity)
    @Query("SELECT * FROM pos_users ORDER BY role, name") fun observeUsers(): Flow<List<PosUserEntity>>
    @Query("SELECT * FROM pos_users WHERE active = 1 ORDER BY role, name") suspend fun activeUsers(): List<PosUserEntity>
    @Query("SELECT * FROM pos_users WHERE id = :id") suspend fun user(id: Long): PosUserEntity?
    @Query("SELECT COUNT(*) FROM pos_users") fun observeUserCount(): Flow<Int>
    @Query("SELECT COUNT(*) FROM pos_users") suspend fun userCount(): Int
    @Query("SELECT COUNT(*) FROM pos_users WHERE role = 'OWNER' AND active = 1") suspend fun activeOwnerCount(): Int
    @Query("SELECT COUNT(*) FROM pos_users WHERE name = :name COLLATE NOCASE") suspend fun countByName(name: String): Int

    // ---------------- Tài khoản ngân hàng
    @Insert suspend fun insertAccount(a: PosBankAccountEntity): Long
    @Update suspend fun updateAccount(a: PosBankAccountEntity)
    @Query("SELECT * FROM pos_bank_accounts ORDER BY active DESC, id") fun observeAccounts(): Flow<List<PosBankAccountEntity>>
    @Query("SELECT * FROM pos_bank_accounts WHERE id = :id") suspend fun account(id: Long): PosBankAccountEntity?

    // ---------------- Phiên
    @Insert suspend fun insertSession(s: PosSessionEntity): Long
    @Update suspend fun updateSession(s: PosSessionEntity)
    @Query("SELECT * FROM pos_sessions ORDER BY (status = 'OPEN') DESC, number DESC LIMIT 5000") fun observeSessions(): Flow<List<PosSessionEntity>>
    @Query("SELECT * FROM pos_sessions WHERE id = :id") suspend fun session(id: Long): PosSessionEntity?
    /** Figures of every session for "Bán hàng" / "Phiên bán hàng" (received money counts confirmed payments only). */
    @Query(
        "SELECT s.id AS sessionId, " +
            "(SELECT COUNT(*) FROM pos_orders o WHERE o.sessionId = s.id) AS orders, " +
            "(SELECT COUNT(*) FROM pos_orders o WHERE o.sessionId = s.id AND o.status = 'PAID') AS paidOrders, " +
            "(SELECT COUNT(*) FROM pos_orders o WHERE o.sessionId = s.id AND o.status IN ('PENDING','MANUAL_REVIEW')) AS pendingOrders, " +
            "(SELECT COUNT(*) FROM pos_transactions t JOIN pos_orders o ON t.orderId = o.id WHERE o.sessionId = s.id AND t.status != 'REJECTED') AS transactions, " +
            "(SELECT COALESCE(SUM(t.amount), 0) FROM pos_transactions t JOIN pos_orders o ON t.orderId = o.id WHERE o.sessionId = s.id AND t.status IN ('AUTO_PAID','RESOLVED_PAID')) AS received, " +
            "(SELECT COUNT(*) FROM pos_transactions t JOIN pos_orders o ON t.orderId = o.id WHERE o.sessionId = s.id AND t.status IN ('UNDERPAID','MANUAL_REVIEW','UNMATCHED')) AS openExceptions " +
            "FROM pos_sessions s"
    )
    fun observeSessionStats(): Flow<List<SessionStats>>
    @Query("SELECT * FROM pos_sessions WHERE id = :id") fun observeSession(id: Long): Flow<PosSessionEntity?>
    @Query("SELECT COALESCE(MAX(number), 0) FROM pos_sessions") suspend fun maxSessionNumber(): Long
    @Query("SELECT code FROM pos_sessions WHERE code LIKE :prefix || '%'") suspend fun sessionCodesStartingWith(prefix: String): List<String>

    // ---------------- Đơn
    @Insert suspend fun insertOrder(o: PosOrderEntity): Long
    @Update suspend fun updateOrder(o: PosOrderEntity)
    @Query("SELECT * FROM pos_orders WHERE sessionId = :sessionId ORDER BY number DESC") fun observeOrders(sessionId: Long): Flow<List<PosOrderEntity>>
    @Query("SELECT * FROM pos_orders WHERE id = :id") suspend fun order(id: Long): PosOrderEntity?
    @Query("SELECT * FROM pos_orders WHERE id = :id") fun observeOrder(id: Long): Flow<PosOrderEntity?>
    @Query("SELECT * FROM pos_orders WHERE number = :number") suspend fun orderByNumber(number: Long): PosOrderEntity?
    @Query("SELECT COALESCE(MAX(number), 0) FROM pos_orders") suspend fun maxOrderNumber(): Long
    @Query("SELECT * FROM pos_orders WHERE code = :code") suspend fun orderByCode(code: String): PosOrderEntity?
    @Query("SELECT COALESCE(MAX(seq), 0) FROM pos_orders WHERE sessionId = :sessionId") suspend fun maxOrderSeq(sessionId: Long): Int
    /** Open-amount order already created after order [afterNumber] in this session and still waiting. */
    @Query(
        "SELECT * FROM pos_orders WHERE sessionId = :sessionId AND number > :afterNumber AND amount = :openAmount " +
            "AND status NOT IN ('PAID','CANCELLED') ORDER BY number LIMIT 1"
    )
    suspend fun openOrderAfter(sessionId: Long, afterNumber: Long, openAmount: Long): PosOrderEntity?
    @Query("SELECT * FROM pos_orders WHERE status NOT IN ('PAID','CANCELLED') ORDER BY number DESC LIMIT 200") suspend fun unpaidOrders(): List<PosOrderEntity>

    // ---------------- QR
    @Insert suspend fun insertQr(q: PosOrderQrEntity): Long
    @Query("SELECT * FROM pos_order_qrs WHERE orderId = :orderId ORDER BY createdAt DESC, id DESC") fun observeQrs(orderId: Long): Flow<List<PosOrderQrEntity>>
    @Query("SELECT * FROM pos_order_qrs WHERE orderId = :orderId") suspend fun qrs(orderId: Long): List<PosOrderQrEntity>
    /** Đóng mọi QR còn hiệu lực của đơn (đặt hết hạn = bây giờ). */
    @Query("UPDATE pos_order_qrs SET expiresAt = :now WHERE orderId = :orderId AND (expiresAt IS NULL OR expiresAt > :now)")
    suspend fun closeQrs(orderId: Long, now: Long): Int

    // ---------------- Giao dịch đối soát
    @Insert suspend fun insertTx(t: PosTransactionEntity): Long
    @Update suspend fun updateTx(t: PosTransactionEntity)
    @Query("SELECT * FROM pos_transactions WHERE id = :id") suspend fun tx(id: Long): PosTransactionEntity?
    @Query("SELECT * FROM pos_transactions WHERE id = :id") fun observeTx(id: Long): Flow<PosTransactionEntity?>
    @Query("SELECT COUNT(*) FROM pos_transactions WHERE speakerTransactionId = :speakerId") suspend fun countBySpeakerId(speakerId: Long): Int
    @Query("SELECT * FROM pos_transactions WHERE status IN ('UNDERPAID','MANUAL_REVIEW','UNMATCHED') ORDER BY receivedAt DESC")
    fun observeExceptions(): Flow<List<PosTransactionEntity>>
    @Query("SELECT * FROM pos_transactions ORDER BY receivedAt DESC LIMIT 500") fun observeAllTx(): Flow<List<PosTransactionEntity>>
    @Query("SELECT * FROM pos_transactions WHERE orderId = :orderId ORDER BY receivedAt DESC") fun observeTxForOrder(orderId: Long): Flow<List<PosTransactionEntity>>
    @Query("SELECT COUNT(*) FROM pos_transactions WHERE orderId = :orderId AND status != 'REJECTED' AND id != :excludeId")
    suspend fun countActiveTxForOrder(orderId: Long, excludeId: Long): Int
    @Query("SELECT COUNT(*) FROM pos_transactions WHERE orderId = :orderId AND status IN ('UNDERPAID','MANUAL_REVIEW','UNMATCHED') AND id != :excludeId")
    suspend fun countOpenExceptionsForOrder(orderId: Long, excludeId: Long): Int

    // ---------------- Nhật ký
    @Insert suspend fun insertAudit(a: PosAuditEntity): Long
    @Query("SELECT * FROM pos_audit_logs ORDER BY at DESC, id DESC LIMIT 1000") fun observeAudit(): Flow<List<PosAuditEntity>>
}

/** Row of [PosDao.observeSessionStats]. */
data class SessionStats(
    val sessionId: Long,
    val orders: Int,
    val paidOrders: Int,
    val pendingOrders: Int,
    val transactions: Int,
    val received: Long,
    val openExceptions: Int
)
