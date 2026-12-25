package vn.bankmoneyspeaker.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TransactionEntity::class, QrHistoryEntity::class,
        PosUserEntity::class, PosBankAccountEntity::class, PosSessionEntity::class, PosOrderEntity::class,
        PosOrderQrEntity::class, PosTransactionEntity::class, PosAuditEntity::class,
        SupplierEntity::class, SupplierAccountEntity::class, CashClassificationEntity::class, CashRuleEntity::class,
        PurchaseOrderEntity::class, PurchasePaymentEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun transactionDao(): TransactionDao
    abstract fun qrHistoryDao(): QrHistoryDao
    abstract fun posDao(): PosDao
    abstract fun cashFlowDao(): CashFlowDao

    companion object {
        private const val NAME = "bank_money_speaker.db"

        /** v1 -> v2: thêm bảng lịch sử QR (giữ nguyên lịch sử giao dịch). SQL lấy đúng từ schemas/2.json. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CREATE_QR_TABLE)
                db.execSQL(CREATE_QR_INDEX)
            }
        }

        const val CREATE_QR_TABLE = "CREATE TABLE IF NOT EXISTS `qr_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bankBin` TEXT NOT NULL, `bankCode` TEXT NOT NULL, `bankShortName` TEXT NOT NULL, `accountNumber` TEXT NOT NULL, `accountName` TEXT, `amount` INTEGER, `description` TEXT, `createdAt` INTEGER NOT NULL, `favorite` INTEGER NOT NULL)"
        const val CREATE_QR_INDEX = "CREATE INDEX IF NOT EXISTS `index_qr_history_createdAt` ON `qr_history` (`createdAt`)"

        /** v2 -> v3: thêm các bảng bán hàng (docs/POS_DESIGN.md). SQL lấy đúng từ schemas/3.json. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                POS_SQL.forEach(db::execSQL)
            }
        }

        val POS_SQL: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `pos_users` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `role` TEXT NOT NULL, `pinHash` TEXT NOT NULL, `pinSalt` TEXT NOT NULL, `active` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_pos_users_name` ON `pos_users` (`name`)",
            "CREATE TABLE IF NOT EXISTS `pos_bank_accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bankBin` TEXT NOT NULL, `bankCode` TEXT NOT NULL, `bankShortName` TEXT NOT NULL, `accountNumber` TEXT NOT NULL, `accountName` TEXT, `active` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `pos_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `number` INTEGER NOT NULL, `name` TEXT NOT NULL, `status` TEXT NOT NULL, `openedAt` INTEGER NOT NULL, `openedBy` INTEGER NOT NULL, `closedAt` INTEGER, `closedBy` INTEGER)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_pos_sessions_number` ON `pos_sessions` (`number`)",
            "CREATE TABLE IF NOT EXISTS `pos_orders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `number` INTEGER NOT NULL, `sessionId` INTEGER NOT NULL, `amount` INTEGER NOT NULL, `bankAccountId` INTEGER NOT NULL, `status` TEXT NOT NULL, `note` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `createdBy` INTEGER NOT NULL, `paidTransactionId` INTEGER, FOREIGN KEY(`sessionId`) REFERENCES `pos_sessions`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , FOREIGN KEY(`bankAccountId`) REFERENCES `pos_bank_accounts`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_pos_orders_number` ON `pos_orders` (`number`)",
            "CREATE INDEX IF NOT EXISTS `index_pos_orders_sessionId` ON `pos_orders` (`sessionId`)",
            "CREATE INDEX IF NOT EXISTS `index_pos_orders_bankAccountId` ON `pos_orders` (`bankAccountId`)",
            "CREATE TABLE IF NOT EXISTS `pos_order_qrs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `orderId` INTEGER NOT NULL, `bankAccountId` INTEGER NOT NULL, `includeAmount` INTEGER NOT NULL, `amount` INTEGER, `reference` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `expiresAt` INTEGER, `createdBy` INTEGER NOT NULL, FOREIGN KEY(`orderId`) REFERENCES `pos_orders`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
            "CREATE INDEX IF NOT EXISTS `index_pos_order_qrs_orderId` ON `pos_order_qrs` (`orderId`)",
            "CREATE TABLE IF NOT EXISTS `pos_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `speakerTransactionId` INTEGER, `bankId` TEXT NOT NULL, `accountMasked` TEXT, `amount` INTEGER NOT NULL, `description` TEXT, `reference` TEXT, `receivedAt` INTEGER NOT NULL, `orderId` INTEGER, `status` TEXT NOT NULL, `reason` TEXT NOT NULL, `late` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_pos_transactions_speakerTransactionId` ON `pos_transactions` (`speakerTransactionId`)",
            "CREATE INDEX IF NOT EXISTS `index_pos_transactions_orderId` ON `pos_transactions` (`orderId`)",
            "CREATE INDEX IF NOT EXISTS `index_pos_transactions_status` ON `pos_transactions` (`status`)",
            "CREATE TABLE IF NOT EXISTS `pos_audit_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `at` INTEGER NOT NULL, `actorId` INTEGER, `actorName` TEXT NOT NULL, `actorRole` TEXT NOT NULL, `action` TEXT NOT NULL, `sessionId` INTEGER, `orderId` INTEGER, `transactionId` INTEGER, `detail` TEXT)",
            "CREATE INDEX IF NOT EXISTS `index_pos_audit_logs_at` ON `pos_audit_logs` (`at`)",
            "CREATE INDEX IF NOT EXISTS `index_pos_audit_logs_orderId` ON `pos_audit_logs` (`orderId`)",
            "CREATE INDEX IF NOT EXISTS `index_pos_audit_logs_transactionId` ON `pos_audit_logs` (`transactionId`)"
        )

        /**
         * v3 -> v4: mã phiên theo ngày (201226S1) và mã đơn theo phiên (201226S1D3), xem PosCodes.
         * Gán mã cho mọi phiên/đơn có sẵn; giữ cột number để QR cũ (BMS{phiên}D{đơn}) vẫn đối soát được.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `pos_sessions` ADD COLUMN `code` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `pos_orders` ADD COLUMN `seq` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `pos_orders` ADD COLUMN `code` TEXT NOT NULL DEFAULT ''")
                val sessions = db.query("SELECT id, openedAt FROM pos_sessions").use { c ->
                    buildList { while (c.moveToNext()) add(c.getLong(0) to c.getLong(1)) }
                }
                val codes = vn.bankmoneyspeaker.pos.PosCodes.assignSessionCodes(sessions, java.time.ZoneId.systemDefault())
                for ((sessionId, code) in codes) {
                    db.execSQL("UPDATE pos_sessions SET code = ? WHERE id = ?", arrayOf<Any>(code, sessionId))
                    val orders = db.query("SELECT id FROM pos_orders WHERE sessionId = ? ORDER BY number", arrayOf<Any>(sessionId)).use { c ->
                        buildList { while (c.moveToNext()) add(c.getLong(0)) }
                    }
                    orders.forEachIndexed { i, orderId ->
                        db.execSQL("UPDATE pos_orders SET seq = ?, code = ? WHERE id = ?",
                            arrayOf<Any>(i + 1, vn.bankmoneyspeaker.pos.PosCodes.orderCode(code, i + 1), orderId))
                    }
                }
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pos_sessions_code` ON `pos_sessions` (`code`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pos_orders_code` ON `pos_orders` (`code`)")
            }
        }

        /** v4 -> v5: thu chi, nhà cung cấp, đơn nhập hàng (docs/CASHFLOW_DESIGN.md). SQL lấy đúng từ schemas/5.json. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                CASHFLOW_SQL.forEach(db::execSQL)
            }
        }

        /**
         * v5 -> v6: index on transactions.receivedAt. History, Thu chi and every report filter by time only
         * (without bankId), which the (bankId, receivedAt) index cannot serve. No data change. SQL from schemas/6.json.
         */
        const val INDEX_RECEIVED_AT_SQL = "CREATE INDEX IF NOT EXISTS `index_transactions_receivedAt` ON `transactions` (`receivedAt`)"

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(INDEX_RECEIVED_AT_SQL)
            }
        }

        val CASHFLOW_SQL: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `suppliers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT, `goodsGroup` TEXT, `debtLimit` INTEGER, `note` TEXT, `active` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `supplier_accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `supplierId` INTEGER NOT NULL, `bankName` TEXT NOT NULL, `accountNumber` TEXT NOT NULL, `accountName` TEXT, FOREIGN KEY(`supplierId`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_supplier_accounts_supplierId` ON `supplier_accounts` (`supplierId`)",
            "CREATE INDEX IF NOT EXISTS `index_supplier_accounts_accountNumber` ON `supplier_accounts` (`accountNumber`)",
            "CREATE TABLE IF NOT EXISTS `cash_classifications` (`transactionId` INTEGER NOT NULL, `category` TEXT NOT NULL, `supplierId` INTEGER, `method` TEXT NOT NULL, `detail` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`transactionId`), FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`supplierId`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_cash_classifications_supplierId` ON `cash_classifications` (`supplierId`)",
            "CREATE INDEX IF NOT EXISTS `index_cash_classifications_category` ON `cash_classifications` (`category`)",
            "CREATE TABLE IF NOT EXISTS `cash_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `keyword` TEXT NOT NULL, `category` TEXT NOT NULL, `supplierId` INTEGER, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`supplierId`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_cash_rules_keyword` ON `cash_rules` (`keyword`)",
            "CREATE INDEX IF NOT EXISTS `index_cash_rules_supplierId` ON `cash_rules` (`supplierId`)",
            "CREATE TABLE IF NOT EXISTS `purchase_orders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `code` TEXT NOT NULL, `supplierId` INTEGER NOT NULL, `total` INTEGER NOT NULL, `note` TEXT, `orderDate` INTEGER NOT NULL, `cancelled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`supplierId`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_purchase_orders_code` ON `purchase_orders` (`code`)",
            "CREATE INDEX IF NOT EXISTS `index_purchase_orders_supplierId` ON `purchase_orders` (`supplierId`)",
            "CREATE TABLE IF NOT EXISTS `purchase_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `purchaseOrderId` INTEGER NOT NULL, `transactionId` INTEGER, `amount` INTEGER NOT NULL, `paidAt` INTEGER NOT NULL, `note` TEXT, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`purchaseOrderId`) REFERENCES `purchase_orders`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_purchase_payments_purchaseOrderId` ON `purchase_payments` (`purchaseOrderId`)",
            "CREATE INDEX IF NOT EXISTS `index_purchase_payments_transactionId` ON `purchase_payments` (`transactionId`)"
        )

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                // Every schema change has a migration; no fallbackToDestructiveMigration: a missing one must fail loudly,
                // never wipe the user's transactions.
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()
    }
}
