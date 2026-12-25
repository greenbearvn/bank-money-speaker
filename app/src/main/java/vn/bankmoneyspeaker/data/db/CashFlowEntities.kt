package vn.bankmoneyspeaker.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// Cash flow tables (docs/CASHFLOW_DESIGN.md). Everything stays on the device.

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String? = null,
    val goodsGroup: String? = null,
    /** Debt limit in VND; null = no limit. */
    val debtLimit: Long? = null,
    val note: String? = null,
    val active: Boolean = true,
    val createdAt: Long
)

@Entity(
    tableName = "supplier_accounts",
    foreignKeys = [ForeignKey(entity = SupplierEntity::class, parentColumns = ["id"], childColumns = ["supplierId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("supplierId"), Index("accountNumber")]
)
data class SupplierAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplierId: Long,
    val bankName: String,
    val accountNumber: String,
    val accountName: String? = null
)

/** One row per bank transaction. Deleted together with the transaction. */
@Entity(
    tableName = "cash_classifications",
    foreignKeys = [
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = SupplierEntity::class, parentColumns = ["id"], childColumns = ["supplierId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("supplierId"), Index("category")]
)
data class CashClassificationEntity(
    @PrimaryKey val transactionId: Long,
    val category: String,
    val supplierId: Long? = null,
    /** ClassifyMethod name; MANUAL rows are never overwritten by the classifier. */
    val method: String,
    val detail: String? = null,
    val updatedAt: Long
)

@Entity(
    tableName = "cash_rules",
    foreignKeys = [ForeignKey(entity = SupplierEntity::class, parentColumns = ["id"], childColumns = ["supplierId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index(value = ["keyword"], unique = true), Index("supplierId")]
)
data class CashRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Folded keyword (no diacritics, lower case). */
    val keyword: String,
    val category: String,
    val supplierId: Long? = null,
    val createdAt: Long
)

@Entity(
    tableName = "purchase_orders",
    foreignKeys = [ForeignKey(entity = SupplierEntity::class, parentColumns = ["id"], childColumns = ["supplierId"])],
    indices = [Index(value = ["code"], unique = true), Index("supplierId")]
)
data class PurchaseOrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** PNH000125 */
    val code: String,
    val supplierId: Long,
    val total: Long,
    val note: String? = null,
    val orderDate: Long,
    val cancelled: Boolean = false,
    val createdAt: Long
)

/** Allocation of money to a purchase order: many per order, many per bank transaction. */
@Entity(
    tableName = "purchase_payments",
    foreignKeys = [
        ForeignKey(entity = PurchaseOrderEntity::class, parentColumns = ["id"], childColumns = ["purchaseOrderId"]),
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("purchaseOrderId"), Index("transactionId")]
)
data class PurchasePaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val purchaseOrderId: Long,
    /** null = cash / other, or the bank transaction was deleted from history. */
    val transactionId: Long? = null,
    val amount: Long,
    val paidAt: Long,
    val note: String? = null,
    val createdAt: Long
)

/** Bank transaction with its classification (null columns = not classified yet). */
data class TxWithClass(
    @Embedded val tx: TransactionEntity,
    val cfCategory: String?,
    val cfSupplierId: Long?,
    val cfMethod: String?,
    val cfDetail: String?
)

data class ManualHistoryRow(val description: String?, val category: String, val supplierId: Long?)

@Dao
interface CashFlowDao {
    // ---------------------------------------------------------------- suppliers
    @Query("SELECT * FROM suppliers ORDER BY active DESC, name COLLATE NOCASE")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers")
    suspend fun suppliers(): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE id = :id")
    suspend fun supplier(id: Long): SupplierEntity?

    @Insert suspend fun insertSupplier(s: SupplierEntity): Long

    // Debug sample data (note starts with "[Giả lập]").
    @Query("DELETE FROM purchase_payments WHERE purchaseOrderId IN (SELECT id FROM purchase_orders WHERE note LIKE :prefix || '%')")
    suspend fun deleteDemoPayments(prefix: String): Int
    @Query("DELETE FROM purchase_orders WHERE note LIKE :prefix || '%'")
    suspend fun deleteDemoPurchases(prefix: String): Int
    @Query("DELETE FROM suppliers WHERE note LIKE :prefix || '%'")
    suspend fun deleteDemoSuppliers(prefix: String): Int
    @Update suspend fun updateSupplier(s: SupplierEntity)

    @Query("SELECT * FROM supplier_accounts ORDER BY id")
    fun observeSupplierAccounts(): Flow<List<SupplierAccountEntity>>

    @Query("SELECT * FROM supplier_accounts")
    suspend fun supplierAccounts(): List<SupplierAccountEntity>

    @Query("DELETE FROM supplier_accounts WHERE supplierId = :supplierId")
    suspend fun deleteSupplierAccounts(supplierId: Long)

    @Insert suspend fun insertSupplierAccounts(list: List<SupplierAccountEntity>)

    // ---------------------------------------------------------------- classifications
    @Query(
        "SELECT t.*, c.category AS cfCategory, c.supplierId AS cfSupplierId, c.method AS cfMethod, c.detail AS cfDetail " +
            "FROM transactions t LEFT JOIN cash_classifications c ON c.transactionId = t.id " +
            "WHERE t.receivedAt BETWEEN :from AND :to AND $COUNTED ORDER BY t.receivedAt DESC"
    )
    fun observeMonth(from: Long, to: Long): Flow<List<TxWithClass>>

    /** Every money-out transfer classified as Nhập hàng (Báo cáo › Nhập hàng theo nhà cung cấp). */
    @Query(
        "SELECT t.*, c.category AS cfCategory, c.supplierId AS cfSupplierId, c.method AS cfMethod, c.detail AS cfDetail " +
            "FROM transactions t JOIN cash_classifications c ON c.transactionId = t.id " +
            "WHERE c.category IN $PURCHASE_IN AND t.transactionType = 'DEBIT' AND $COUNTED ORDER BY t.receivedAt DESC LIMIT 5000"
    )
    fun observePurchaseTransfers(): Flow<List<TxWithClass>>

    @Query(
        "SELECT t.*, c.category AS cfCategory, c.supplierId AS cfSupplierId, c.method AS cfMethod, c.detail AS cfDetail " +
            "FROM transactions t LEFT JOIN cash_classifications c ON c.transactionId = t.id " +
            "WHERE t.transactionType = 'DEBIT' AND $COUNTED ORDER BY t.receivedAt DESC LIMIT :limit"
    )
    fun observeRecentDebits(limit: Int): Flow<List<TxWithClass>>

    @Query(
        "SELECT COUNT(*) FROM transactions t LEFT JOIN cash_classifications c ON c.transactionId = t.id " +
            "WHERE $COUNTED AND (c.transactionId IS NULL AND t.transactionType = 'DEBIT' OR c.category = 'UNCLASSIFIED')"
    )
    fun observeUnclassifiedCount(): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM transactions t LEFT JOIN cash_classifications c ON c.transactionId = t.id " +
            "WHERE $COUNTED AND (c.transactionId IS NULL AND t.transactionType = 'DEBIT' OR c.category = 'UNCLASSIFIED')"
    )
    suspend fun unclassifiedCountNow(): Int

    /** Báo cáo › Giao dịch chưa phân loại: every one still waiting, all time (same rule as the count). */
    @Query(
        "SELECT t.*, c.category AS cfCategory, c.supplierId AS cfSupplierId, c.method AS cfMethod, c.detail AS cfDetail " +
            "FROM transactions t LEFT JOIN cash_classifications c ON c.transactionId = t.id " +
            "WHERE $COUNTED AND (c.transactionId IS NULL AND t.transactionType = 'DEBIT' OR c.category = 'UNCLASSIFIED') " +
            "ORDER BY t.receivedAt DESC LIMIT 2000"
    )
    fun observeUnclassified(): Flow<List<TxWithClass>>

    @Query(
        "SELECT t.* FROM transactions t LEFT JOIN cash_classifications c ON c.transactionId = t.id " +
            "WHERE $COUNTED AND c.transactionId IS NULL ORDER BY t.receivedAt DESC LIMIT :limit"
    )
    suspend fun withoutClassification(limit: Int): List<TransactionEntity>

    @Query(
        "SELECT t.* FROM transactions t JOIN cash_classifications c ON c.transactionId = t.id " +
            "WHERE c.method != 'MANUAL' AND $COUNTED ORDER BY t.receivedAt DESC LIMIT :limit"
    )
    suspend fun autoClassified(limit: Int): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun transaction(id: Long): TransactionEntity?

    @Query("SELECT * FROM cash_classifications WHERE transactionId = :txId")
    suspend fun classification(txId: Long): CashClassificationEntity?

    @Upsert suspend fun upsertClassification(c: CashClassificationEntity)

    @Query("DELETE FROM cash_classifications WHERE transactionId = :txId")
    suspend fun deleteClassification(txId: Long)

    @Query(
        "SELECT t.description AS description, c.category AS category, c.supplierId AS supplierId " +
            "FROM cash_classifications c JOIN transactions t ON t.id = c.transactionId " +
            "WHERE c.method = 'MANUAL' ORDER BY c.updatedAt DESC LIMIT 500"
    )
    suspend fun manualHistory(): List<ManualHistoryRow>

    /** All choices the user made by hand: the base of the counterparty suggestions. */
    @Query(
        "SELECT t.description AS description, c.category AS category, c.supplierId AS supplierId " +
            "FROM cash_classifications c JOIN transactions t ON t.id = c.transactionId " +
            "WHERE c.method = 'MANUAL' ORDER BY c.updatedAt DESC LIMIT 3000"
    )
    fun observeManualHistory(): Flow<List<ManualHistoryRow>>

    // ---------------------------------------------------------------- rules
    @Query("SELECT * FROM cash_rules ORDER BY keyword")
    fun observeRules(): Flow<List<CashRuleEntity>>

    @Query("SELECT * FROM cash_rules")
    suspend fun rules(): List<CashRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertRule(r: CashRuleEntity): Long

    @Query("DELETE FROM cash_rules WHERE id = :id")
    suspend fun deleteRule(id: Long)

    // ---------------------------------------------------------------- purchase orders
    @Query("SELECT * FROM purchase_orders ORDER BY orderDate DESC, id DESC")
    fun observePurchases(): Flow<List<PurchaseOrderEntity>>

    @Query("SELECT * FROM purchase_orders")
    suspend fun purchases(): List<PurchaseOrderEntity>

    @Query("SELECT * FROM purchase_orders WHERE id = :id")
    suspend fun purchase(id: Long): PurchaseOrderEntity?

    @Query("SELECT code FROM purchase_orders")
    suspend fun purchaseCodes(): List<String>

    @Insert suspend fun insertPurchase(p: PurchaseOrderEntity): Long
    @Update suspend fun updatePurchase(p: PurchaseOrderEntity)

    @Query("SELECT * FROM purchase_payments ORDER BY paidAt, id")
    fun observePayments(): Flow<List<PurchasePaymentEntity>>

    @Query("SELECT * FROM purchase_payments")
    suspend fun payments(): List<PurchasePaymentEntity>

    @Query("SELECT * FROM purchase_payments WHERE id = :id")
    suspend fun payment(id: Long): PurchasePaymentEntity?

    @Query("SELECT COALESCE(SUM(amount), 0) FROM purchase_payments WHERE purchaseOrderId = :orderId")
    suspend fun paidFor(orderId: Long): Long

    @Query("SELECT COALESCE(SUM(amount), 0) FROM purchase_payments WHERE transactionId = :txId")
    suspend fun allocatedFrom(txId: Long): Long

    @Insert suspend fun insertPayment(p: PurchasePaymentEntity): Long

    @Query("DELETE FROM purchase_payments WHERE id = :id")
    suspend fun deletePayment(id: Long)

    companion object {
        /** Same rule as the daily totals in History: no duplicates, amount and direction known. */
        /** Categories of the Nhập hàng group (checked by SupplierReportTest). */
        const val PURCHASE_IN = "('SUPPLIER_PAYMENT','PURCHASE_DEPOSIT','DEBT_PAYMENT')"
        const val COUNTED = "t.duplicateStatus != 'DUPLICATE' AND t.parseStatus = 'OK' AND t.transactionType IN ('CREDIT','DEBIT') AND t.amount > 0"
    }
}
