package vn.bankmoneyspeaker.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Thiết kế: docs/POS_DESIGN.md. */

@Entity(tableName = "pos_users", indices = [Index(value = ["name"], unique = true)])
data class PosUserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val role: String,
    val pinHash: String,
    val pinSalt: String,
    val active: Boolean = true,
    val createdAt: Long
)

@Entity(tableName = "pos_bank_accounts")
data class PosBankAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bankBin: String,
    val bankCode: String,
    val bankShortName: String,
    val accountNumber: String,
    val accountName: String?,
    val active: Boolean = true,
    val createdAt: Long
)

@Entity(tableName = "pos_sessions", indices = [Index(value = ["number"], unique = true), Index(value = ["code"], unique = true)])
data class PosSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Số nội bộ toàn hệ thống (chỉ để nhận mã QR cũ). Người dùng thấy [code]. */
    val number: Long,
    /** Mã phiên, ví dụ 201226S1 (PosCodes). */
    @ColumnInfo(defaultValue = "") val code: String,
    /** Không còn nhập tên phiên; giữ cột cho dữ liệu cũ, phiên mới ghi bằng [code]. */
    val name: String,
    val status: String,
    val openedAt: Long,
    val openedBy: Long,
    val closedAt: Long? = null,
    val closedBy: Long? = null
)

@Entity(
    tableName = "pos_orders",
    indices = [Index(value = ["number"], unique = true), Index(value = ["code"], unique = true), Index("sessionId"), Index("bankAccountId")],
    foreignKeys = [
        ForeignKey(entity = PosSessionEntity::class, parentColumns = ["id"], childColumns = ["sessionId"]),
        ForeignKey(entity = PosBankAccountEntity::class, parentColumns = ["id"], childColumns = ["bankAccountId"])
    ]
)
data class PosOrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Số nội bộ toàn hệ thống (chỉ để nhận mã QR cũ). Người dùng thấy [code]. */
    val number: Long,
    /** Số thứ tự đơn trong phiên, bắt đầu từ 1. */
    @ColumnInfo(defaultValue = "0") val seq: Int,
    /** Mã đơn = mã phiên + "D" + [seq], ví dụ 201226S1D3. */
    @ColumnInfo(defaultValue = "") val code: String,
    val sessionId: Long,
    val amount: Long,
    val bankAccountId: Long,
    val status: String,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val createdBy: Long,
    val paidTransactionId: Long? = null
)

@Entity(
    tableName = "pos_order_qrs",
    indices = [Index("orderId")],
    foreignKeys = [ForeignKey(entity = PosOrderEntity::class, parentColumns = ["id"], childColumns = ["orderId"])]
)
data class PosOrderQrEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val bankAccountId: Long,
    val includeAmount: Boolean,
    val amount: Long?,
    val reference: String,
    val createdAt: Long,
    val expiresAt: Long?,
    val createdBy: Long
)

@Entity(
    tableName = "pos_transactions",
    indices = [Index(value = ["speakerTransactionId"], unique = true), Index("orderId"), Index("status")]
)
data class PosTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val speakerTransactionId: Long?,
    val bankId: String,
    val accountMasked: String?,
    val amount: Long,
    val description: String?,
    val reference: String?,
    val receivedAt: Long,
    val orderId: Long?,
    val status: String,
    val reason: String,
    val late: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "pos_audit_logs", indices = [Index("at"), Index("orderId"), Index("transactionId")])
data class PosAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val actorId: Long?,
    val actorName: String,
    val actorRole: String,
    val action: String,
    val sessionId: Long? = null,
    val orderId: Long? = null,
    val transactionId: Long? = null,
    val detail: String? = null
)
