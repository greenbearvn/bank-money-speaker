package vn.bankmoneyspeaker.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import vn.bankmoneyspeaker.qr.TransferInfo

/** Lịch sử QR: lưu dữ liệu đầu vào (không lưu Bitmap) để tái tạo QR khi xem lại. */
@Entity(tableName = "qr_history", indices = [Index("createdAt")])
data class QrHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bankBin: String,
    val bankCode: String,
    val bankShortName: String,
    val accountNumber: String,
    val accountName: String?,
    val amount: Long?,
    val description: String?,
    val createdAt: Long,
    val favorite: Boolean = false
) {
    fun toTransferInfo() = TransferInfo(bankBin, accountNumber, accountName, amount, description)
}
