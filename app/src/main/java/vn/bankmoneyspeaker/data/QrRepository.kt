package vn.bankmoneyspeaker.data

import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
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

private val Context.qrAccountsStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>
    by androidx.datastore.preferences.preferencesDataStore(name = "qr_accounts")

/** Danh sách ngân hàng (assets/banks.json, offline) + lịch sử QR (Room) + sổ tài khoản nhận tiền (DataStore). */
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

    // ---------------------------------------------------------------- Sổ tài khoản (design "Sổ tài khoản")

    private val accountsKey = androidx.datastore.preferences.core.stringPreferencesKey("accounts_json")
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    private val accountsSer = kotlinx.serialization.builtins.ListSerializer(vn.bankmoneyspeaker.qr.SavedQrAccount.serializer())
    private val accountsLock = Mutex()

    /** Saved accounts. The first time (no key yet) the book is filled from the accounts already used in the QR history. */
    val accounts: Flow<List<vn.bankmoneyspeaker.qr.SavedQrAccount>> = context.qrAccountsStore.data
        .onStart { ensureSeeded() }
        .map { p -> p[accountsKey]?.let { runCatching { json.decodeFromString(accountsSer, it) }.getOrNull() }.orEmpty() }

    private suspend fun ensureSeeded() = accountsLock.withLock {
        val store = context.qrAccountsStore
        if (store.data.first()[accountsKey] != null) return@withLock
        val seeded = vn.bankmoneyspeaker.qr.QrAccounts.seedFrom(dao.observeAll().first())
        store.edit { it[accountsKey] = json.encodeToString(accountsSer, seeded) }
    }

    private suspend fun editAccounts(block: (List<vn.bankmoneyspeaker.qr.SavedQrAccount>) -> List<vn.bankmoneyspeaker.qr.SavedQrAccount>) {
        ensureSeeded()
        accountsLock.withLock {
            context.qrAccountsStore.edit { p ->
                val cur = p[accountsKey]?.let { runCatching { json.decodeFromString(accountsSer, it) }.getOrNull() }.orEmpty()
                p[accountsKey] = json.encodeToString(accountsSer, block(cur))
            }
        }
    }

    /** Add or edit (same id, or same bank + number); returns the saved account's id. */
    suspend fun saveAccount(acc: vn.bankmoneyspeaker.qr.SavedQrAccount, makeDefault: Boolean): Long {
        var id = acc.id
        editAccounts { cur ->
            val withId = if (acc.id == 0L) acc.copy(id = vn.bankmoneyspeaker.qr.QrAccounts.nextId(cur)) else acc
            vn.bankmoneyspeaker.qr.QrAccounts.upsert(cur, withId, makeDefault).also { r ->
                id = r.first { it.sameAs(acc.bankBin, acc.accountNumber) }.id
            }
        }
        return id
    }

    suspend fun setDefaultAccount(id: Long) = editAccounts { vn.bankmoneyspeaker.qr.QrAccounts.setDefault(it, id) }
    /** Removes the account from the book only: QRs made with it stay in the history. */
    suspend fun removeAccount(id: Long) = editAccounts { vn.bankmoneyspeaker.qr.QrAccounts.remove(it, id) }
}
