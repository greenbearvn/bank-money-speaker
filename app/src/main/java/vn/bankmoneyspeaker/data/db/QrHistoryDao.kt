package vn.bankmoneyspeaker.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface QrHistoryDao {
    @Insert
    suspend fun insert(item: QrHistoryEntity): Long

    @Update
    suspend fun update(item: QrHistoryEntity)

    @Query("SELECT * FROM qr_history ORDER BY createdAt DESC, id DESC LIMIT 500")
    fun observeAll(): Flow<List<QrHistoryEntity>>

    /** Tài khoản yêu thích: mỗi (BIN, số TK) chỉ hiện bản mới nhất. */
    @Query(
        "SELECT * FROM qr_history WHERE favorite = 1 AND id IN " +
            "(SELECT MAX(id) FROM qr_history WHERE favorite = 1 GROUP BY bankBin, accountNumber) " +
            "ORDER BY createdAt DESC"
    )
    fun observeFavorites(): Flow<List<QrHistoryEntity>>

    @Query("SELECT * FROM qr_history WHERE id = :id")
    suspend fun get(id: Long): QrHistoryEntity?

    @Query("SELECT * FROM qr_history WHERE id = :id")
    fun observe(id: Long): Flow<QrHistoryEntity?>

    @Query("UPDATE qr_history SET favorite = :favorite WHERE bankBin = :bin AND accountNumber = :account")
    suspend fun setFavorite(bin: String, account: String, favorite: Boolean)

    @Query("SELECT COUNT(*) > 0 FROM qr_history WHERE favorite = 1 AND bankBin = :bin AND accountNumber = :account")
    suspend fun isFavorite(bin: String, account: String): Boolean

    @Query("DELETE FROM qr_history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM qr_history WHERE bankBin = :bin AND accountNumber = :account")
    suspend fun deleteAccount(bin: String, account: String)

    @Query("DELETE FROM qr_history")
    suspend fun deleteAll()
}
