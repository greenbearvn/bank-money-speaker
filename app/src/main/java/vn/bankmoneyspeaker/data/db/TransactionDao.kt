package vn.bankmoneyspeaker.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class DailySummary(
    val total: Long?,
    val count: Int,
    /** Different banks that sent money (home: "2 giao dịch · 2 ngân hàng"). */
    val banks: Int = 0
)

@Dao
interface TransactionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: TransactionEntity): Long

    @Query("UPDATE transactions SET speechStatus = :status WHERE id = :id")
    suspend fun updateSpeechStatus(id: Long, status: String)

    @Query(
        "SELECT * FROM transactions WHERE bankId = :bankId AND receivedAt BETWEEN :from AND :to " +
            "ORDER BY receivedAt DESC LIMIT 200"
    )
    suspend fun findInWindow(bankId: String, from: Long, to: Long): List<TransactionEntity>

    /** Giao dịch cùng ngân hàng + cùng số tiền + cùng loại trong khoảng dài (bắt thông báo cũ bị đẩy lại). */
    @Query(
        "SELECT * FROM transactions WHERE bankId = :bankId AND amount = :amount AND transactionType = :type " +
            "AND receivedAt BETWEEN :from AND :to ORDER BY receivedAt DESC LIMIT 100"
    )
    suspend fun findSameAmount(bankId: String, amount: Long, type: String, from: Long, to: Long): List<TransactionEntity>

    /** Chỉ dùng cho bộ giả lập SMS (bản debug): xoá giao dịch giả lập. */
    @Query("DELETE FROM transactions WHERE note LIKE :prefix || '%'")
    suspend fun deleteByNotePrefix(prefix: String): Int

    @Query("SELECT * FROM transactions WHERE bankId = :bankId AND transactionId = :transactionId COLLATE NOCASE LIMIT 20")
    suspend fun findByTransactionId(bankId: String, transactionId: String): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions WHERE notificationKey = :key AND contentHash = :hash")
    suspend fun countByNotificationContent(key: String, hash: String): Int

    @Query(
        "SELECT * FROM transactions WHERE receivedAt BETWEEN :from AND :to " +
            "AND (:bankId IS NULL OR bankId = :bankId) ORDER BY receivedAt DESC LIMIT 1000"
    )
    fun observe(from: Long, to: Long, bankId: String?): Flow<List<TransactionEntity>>

    @Query(
        "SELECT SUM(amount) AS total, COUNT(*) AS count, COUNT(DISTINCT bankId) AS banks FROM transactions " +
            "WHERE transactionType = 'CREDIT' AND parseStatus = 'OK' AND duplicateStatus != 'DUPLICATE' " +
            "AND receivedAt >= :from AND receivedAt < :to"
    )
    fun observeCreditSummary(from: Long, to: Long): Flow<DailySummary>

    @Query(
        "SELECT * FROM transactions WHERE parseStatus = 'OK' AND duplicateStatus != 'DUPLICATE' " +
            "ORDER BY receivedAt DESC LIMIT 1"
    )
    fun observeLatest(): Flow<TransactionEntity?>

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    /** Cài đặt › Quản lý dữ liệu: number of saved transactions. */
    @Query("SELECT COUNT(*) FROM transactions")
    fun observeCount(): kotlinx.coroutines.flow.Flow<Long>
}
