package vn.bankmoneyspeaker.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.SpeechStatus
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.dedup.DedupRecord

/**
 * Bảng transactions. Chỉ lưu thông tin đã phân tích (KHÔNG lưu nguyên văn thông báo/SMS).
 *
 * [uniqueTxKey] = "tx:{bank}:{mã GD}" có UNIQUE index: chặn ở mức DB việc ghi 2 lần cùng một mã
 * giao dịch kể cả khi có nhiều sự kiện đến đồng thời.
 */
@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["uniqueTxKey"], unique = true),
        Index(value = ["bankId", "receivedAt"]),
        Index(value = ["receivedAt"]),
        Index(value = ["deduplicationKey"]),
        Index(value = ["notificationKey"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bankId: String,
    val transactionId: String?,
    val accountMasked: String?,
    val amount: Long,
    val transactionType: String,
    val description: String?,
    val source: String,
    val receivedAt: Long,
    val transactionTime: Long?,
    val deduplicationKey: String?,
    val speechStatus: String,
    val duplicateStatus: String,
    // ---- Các cột bổ sung ----
    val parseStatus: String = ParseStatus.OK.name,
    val balanceAfter: Long? = null,
    val notificationKey: String? = null,
    /** SHA-256 rút gọn của nội dung thô (không thể khôi phục nội dung). */
    val contentHash: String? = null,
    val uniqueTxKey: String? = null,
    val duplicateOfId: Long? = null,
    val note: String? = null
) {
    val type: TransactionType get() = enumValueOrDefault(transactionType, TransactionType.UNKNOWN)
    val sourceEnum: TransactionSource get() = enumValueOrDefault(source, TransactionSource.NOTIFICATION)
    val speech: SpeechStatus get() = enumValueOrDefault(speechStatus, SpeechStatus.PENDING)
    val duplicate: DuplicateStatus get() = enumValueOrDefault(duplicateStatus, DuplicateStatus.UNIQUE)
    val parse: ParseStatus get() = enumValueOrDefault(parseStatus, ParseStatus.OK)

    fun toDedupRecord() = DedupRecord(
        id = id,
        bankId = bankId,
        source = sourceEnum,
        transactionId = transactionId,
        accountMasked = accountMasked,
        amount = amount,
        type = type,
        description = description,
        balance = balanceAfter,
        receivedAt = receivedAt,
        transactionTime = transactionTime,
        notificationKey = notificationKey,
        contentHash = contentHash
    )
}

inline fun <reified T : Enum<T>> enumValueOrDefault(name: String?, default: T): T =
    runCatching { enumValueOf<T>(name ?: "") }.getOrDefault(default)
