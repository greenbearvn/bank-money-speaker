package vn.bankmoneyspeaker

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import vn.bankmoneyspeaker.data.db.AppDatabase

/** MIGRATION_4_5 must create exactly what Room expects for version 5 (schemas/.../5.json). */
class CashFlowMigrationTest {
    private val tables = listOf("suppliers", "supplier_accounts", "cash_classifications", "cash_rules", "purchase_orders", "purchase_payments")

    @Test fun migration_sql_matches_exported_schema() {
        val dir = listOf(File("schemas"), File("app/schemas")).first { it.exists() }
        val json = dir.walk().first { it.name == "5.json" }.readText()
        val expected = tables.flatMap { t ->
            val block = json.substring(json.indexOf("\"tableName\": \"$t\""))
            val end = block.indexOf("\"tableName\"", 20).let { if (it < 0) block.length else it }
            Regex("\"createSql\": \"((?:[^\"\\\\]|\\\\.)*)\"").findAll(block.substring(0, end))
                .map { it.groupValues[1].replace("\\\"", "\"").replace("\${TABLE_NAME}", t) }.toList()
        }
        assertEquals(expected, AppDatabase.CASHFLOW_SQL)
    }
}
