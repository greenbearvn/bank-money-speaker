package vn.bankmoneyspeaker.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.SpeechStatus
import vn.bankmoneyspeaker.data.db.AppDatabase
import vn.bankmoneyspeaker.data.db.DailySummary
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.dedup.DedupDecision
import vn.bankmoneyspeaker.dedup.DedupRecord
import vn.bankmoneyspeaker.dedup.DuplicateDetector

sealed interface InsertOutcome {
    /** Cùng một thông báo (cùng key + cùng nội dung) đã được xử lý trước đó -> bỏ qua, không lưu. */
    data object Replay : InsertOutcome
    data class Inserted(val entity: TransactionEntity, val decision: DedupDecision) : InsertOutcome
}

class TransactionRepository(private val db: AppDatabase) {

    private val dao = db.transactionDao()

    /** Tuần tự hóa "kiểm tra trùng + ghi" trong process (Notification và SMS có thể đến cùng lúc). */
    private val writeMutex = Mutex()

    fun observe(from: Long, to: Long, bankId: String?): Flow<List<TransactionEntity>> =
        dao.observe(from, to, bankId)

    fun observeCreditSummary(from: Long, to: Long): Flow<DailySummary> = dao.observeCreditSummary(from, to)

    fun observeLatest(): Flow<TransactionEntity?> = dao.observeLatest()

    suspend fun updateSpeechStatus(id: Long, status: SpeechStatus) = dao.updateSpeechStatus(id, status.name)

    suspend fun deleteAll() = dao.deleteAll()
    fun observeCount() = dao.observeCount()

    /** Removes only the transactions created by "Giả lập giao dịch" (note starts with "[Giả lập]"). */
    suspend fun deleteSimulated(): Int = dao.deleteByNotePrefix(vn.bankmoneyspeaker.domain.TransactionProcessor.SIMULATED_LABEL)

    /** Chỉ đánh giá trùng lặp, không ghi gì (dùng cho màn hình kiểm thử). */
    suspend fun evaluateOnly(candidate: DedupRecord, windowMillis: Long): DedupDecision {
        val existing = loadExisting(candidate, windowMillis)
        return DuplicateDetector(windowMillis).evaluate(candidate, existing)
    }

    /**
     * Kiểm tra trùng và ghi trong cùng một transaction SQLite, được bảo vệ bởi Mutex.
     * UNIQUE index trên uniqueTxKey là lớp bảo vệ cuối cùng.
     */
    suspend fun insertWithDedup(
        candidate: DedupRecord,
        windowMillis: Long,
        build: (DedupDecision) -> TransactionEntity
    ): InsertOutcome = writeMutex.withLock {
        db.withTransaction {
            val key = candidate.notificationKey
            val hash = candidate.contentHash
            if (key != null && hash != null && dao.countByNotificationContent(key, hash) > 0) {
                return@withTransaction InsertOutcome.Replay
            }
            val existing = loadExisting(candidate, windowMillis)
            val decision = DuplicateDetector(windowMillis).evaluate(candidate, existing)
            var entity = build(decision)
            if (decision.status == DuplicateStatus.DUPLICATE) entity = entity.copy(uniqueTxKey = null)
            val id = try {
                dao.insert(entity)
            } catch (e: SQLiteConstraintException) {
                // Mã giao dịch đã tồn tại (ghi đồng thời từ nơi khác) -> lưu dưới dạng bản trùng.
                entity = entity.copy(
                    uniqueTxKey = null,
                    duplicateStatus = DuplicateStatus.DUPLICATE.name,
                    speechStatus = SpeechStatus.SKIPPED_DUPLICATE.name
                )
                dao.insert(entity)
            }
            val finalDecision = if (entity.duplicateStatus == DuplicateStatus.DUPLICATE.name && decision.status != DuplicateStatus.DUPLICATE) {
                DedupDecision(DuplicateStatus.DUPLICATE, null, "Trùng mã giao dịch (ràng buộc DB)")
            } else decision
            InsertOutcome.Inserted(entity.copy(id = id), finalDecision)
        }
    }

    private suspend fun loadExisting(candidate: DedupRecord, windowMillis: Long): List<DedupRecord> {
        val inWindow = dao.findInWindow(
            candidate.bankId,
            candidate.receivedAt - windowMillis,
            candidate.receivedAt + windowMillis
        )
        val byTx = candidate.transactionId?.takeIf { it.isNotBlank() }
            ?.let { dao.findByTransactionId(candidate.bankId, it) }
            .orEmpty()
        val sameAmount = dao.findSameAmount(
            candidate.bankId, candidate.amount, candidate.type.name,
            candidate.receivedAt - DuplicateDetector.LONG_WINDOW_MS,
            candidate.receivedAt + windowMillis
        )
        return (byTx + inWindow + sameAmount).distinctBy { it.id }.map { it.toDedupRecord() }
    }
}
