package vn.bankmoneyspeaker.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.bankmoneyspeaker.data.db.AppDatabase
import vn.bankmoneyspeaker.data.db.QrHistoryEntity
import vn.bankmoneyspeaker.qr.TransferInfo
import vn.bankmoneyspeaker.qr.VietQrBank
import vn.bankmoneyspeaker.qr.VietQrBanks

/** Danh sách ngân hàng (assets/banks.json, offline) + lịch sử QR (Room). */
class QrRepository(private val context: Context, db: AppDatabase) {
    private val dao = db.qrHistoryDao()
    private val lock = Mutex()
    private var banksCache: List<VietQrBank>? = null

    suspend fun banks(): List<VietQrBank> = lock.withLock {
        banksCache ?: withContext(Dispatchers.IO) {
            VietQrBanks.parse(context.assets.open("banks.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
        }.also { banksCache = it }
    }

    suspend fun bankByBin(bin: String): VietQrBank? = banks().firstOrNull { it.bin == bin }

    val history: Flow<List<QrHistoryEntity>> = dao.observeAll()
    val favorites: Flow<List<QrHistoryEntity>> = dao.observeFavorites()
    fun observe(id: Long): Flow<QrHistoryEntity?> = dao.observe(id)

    suspend fun save(info: TransferInfo, bank: VietQrBank, now: Long = System.currentTimeMillis()): Long {
        val fav = dao.isFavorite(info.bankBin, info.accountNumber)
        return dao.insert(
            QrHistoryEntity(
                bankBin = info.bankBin, bankCode = bank.code, bankShortName = bank.shortName,
                accountNumber = info.accountNumber, accountName = info.accountName,
                amount = info.amount, description = info.description, createdAt = now, favorite = fav
            )
        )
    }

    /** Sửa QR đã tạo (giữ id và thời gian tạo). Trả về false nếu bản ghi không còn. */
    suspend fun update(id: Long, info: TransferInfo, bank: VietQrBank): Boolean {
        val old = dao.get(id) ?: return false
        val sameAccount = old.bankBin == info.bankBin && old.accountNumber == info.accountNumber
        dao.update(
            old.copy(
                bankBin = info.bankBin, bankCode = bank.code, bankShortName = bank.shortName,
                accountNumber = info.accountNumber, accountName = info.accountName,
                amount = info.amount, description = info.description,
                favorite = if (sameAccount) old.favorite else dao.isFavorite(info.bankBin, info.accountNumber)
            )
        )
        return true
    }

    suspend fun setFavorite(item: QrHistoryEntity, favorite: Boolean) = dao.setFavorite(item.bankBin, item.accountNumber, favorite)
    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun deleteAll() = dao.deleteAll()
    suspend fun deleteAccount(bin: String, account: String) = dao.deleteAccount(bin, account)
}
