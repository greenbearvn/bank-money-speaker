package vn.bankmoneyspeaker

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.data.db.AppDatabase
import vn.bankmoneyspeaker.domain.TransactionProcessor
import vn.bankmoneyspeaker.ui.common.ClockSteps

/** Room, concurrency and battery audit (docs/QUALITY_AUDIT.md). */
class RobustnessAuditTest {
    private fun schema(v: Int): String {
        val dir = listOf(File("schemas"), File("app/schemas")).first { it.exists() }
        return dir.walk().first { it.name == "$v.json" }.readText()
    }

    @Test fun every_schema_version_is_exported() {
        (1..6).forEach { v -> assertTrue("schema $v", schema(v).contains("\"version\": $v")) }
    }

    @Test fun migration_5_6_creates_exactly_the_exported_index() {
        val json = schema(6)
        val sql = Regex("\"createSql\": \"(CREATE INDEX IF NOT EXISTS `index_transactions_receivedAt`[^\"]*)\"").find(json)
            ?.groupValues?.get(1)?.replace("\${TABLE_NAME}", "transactions")
        assertEquals(AppDatabase.INDEX_RECEIVED_AT_SQL, sql)
        // Version 6 only adds an index: same tables as version 5, so no data is touched.
        val tables = { s: String -> Regex("\"tableName\": \"(\\w+)\"").findAll(s).map { it.groupValues[1] }.toSet() }
        assertEquals(tables(schema(5)), tables(json))
    }

    @Test fun no_destructive_migration_in_the_builder() {
        val src = listOf(File("src"), File("app/src")).first { it.exists() }
            .walk().first { it.name == "AppDatabase.kt" }.readText()
        assertTrue(!src.contains("fallbackToDestructiveMigration(") && !src.contains("allowMainThreadQueries("))
        (1..5).forEach { v -> assertTrue("migration $v->${v + 1}", src.contains("MIGRATION_${v}_${v + 1}")) }
    }

    @Test fun clock_waits_until_deadline_without_busy_loop() {
        assertEquals(15_000L, ClockSteps.next(0, 60_000, 15_000))
        assertEquals(4_000L, ClockSteps.next(56_000, 60_000, 15_000))
        assertEquals(1_000L, ClockSteps.next(59_900, 60_000, 15_000)) // never spins faster than once a second
    }

    @Test fun processor_inbox_is_bounded() {
        assertTrue(TransactionProcessor.INBOX_CAPACITY in 1..10_000)
    }
}
