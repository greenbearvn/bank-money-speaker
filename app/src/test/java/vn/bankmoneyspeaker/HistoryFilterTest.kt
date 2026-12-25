package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.SpeechStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.ui.history.DatePreset
import vn.bankmoneyspeaker.ui.history.HistoryFilter
import vn.bankmoneyspeaker.ui.history.HistoryFilters
import vn.bankmoneyspeaker.ui.history.HistorySearch
import vn.bankmoneyspeaker.ui.history.HistoryText
import vn.bankmoneyspeaker.ui.history.QuickFilter
import vn.bankmoneyspeaker.ui.history.SpeechFilter
import vn.bankmoneyspeaker.ui.history.TypeFilter

class HistoryFilterTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val today = LocalDate.of(2026, 12, 20)
    private var id = 0L
    private fun tx(amount: Long, type: TransactionType, speech: SpeechStatus = SpeechStatus.SPOKEN, bank: String = "vietcombank",
                   desc: String? = null, ref: String? = null, dup: DuplicateStatus = DuplicateStatus.UNIQUE) = TransactionEntity(
        id = ++id, bankId = bank, transactionId = ref, accountMasked = "****6017", amount = amount, transactionType = type.name,
        description = desc, source = "NOTIFICATION", receivedAt = LocalDateTime.of(2026, 12, 20, 10, 0).atZone(zone).toInstant().toEpochMilli(),
        transactionTime = null, deduplicationKey = null, speechStatus = speech.name, duplicateStatus = dup.name
    )

    /** The sample day: +10k +10k in, -30k (quiet) -30k -20k -20k out = +20.000 / -100.000, 6 transactions. */
    private val day = listOf(
        tx(30_000, TransactionType.DEBIT, SpeechStatus.SKIPPED_QUIET, desc = "Thanh toán", ref = "FT263548920144"),
        tx(30_000, TransactionType.DEBIT), tx(10_000, TransactionType.CREDIT), tx(10_000, TransactionType.CREDIT),
        tx(20_000, TransactionType.DEBIT), tx(20_000, TransactionType.DEBIT),
        tx(500_000, TransactionType.CREDIT, bank = "momo", dup = DuplicateStatus.DUPLICATE)
    )

    @Test fun overview_like_the_sample() {
        val o = HistoryText.overview(day.dropLast(1))
        assertEquals(20_000, o.credit)
        assertEquals(100_000, o.debit)
        assertEquals(6, o.count)
        assertEquals(20_000, HistoryText.overview(day).credit) // duplicates not counted
    }

    @Test fun quick_chips() {
        val f = HistoryFilter()
        assertEquals(QuickFilter.ALL, f.quick)
        assertEquals(2, HistoryFilters.apply(day, f.withQuick(QuickFilter.IN)).count { it.bankId == "vietcombank" })
        assertEquals(4, HistoryFilters.apply(day, f.withQuick(QuickFilter.OUT)).size)
        val unread = f.withQuick(QuickFilter.UNREAD)
        assertEquals(QuickFilter.UNREAD, unread.quick)
        assertEquals(listOf(1L), HistoryFilters.apply(day, unread).filter { it.bankId == "vietcombank" }.map { it.id })
        assertNull(f.copy(type = TypeFilter.IN, speech = SpeechFilter.SPOKEN).quick)
    }

    @Test fun sheet_filters_combine() {
        val f = HistoryFilter(bankId = "momo", type = TypeFilter.IN)
        assertEquals(1, HistoryFilters.apply(day, f).size)
        assertEquals(2, f.activeCount)
        assertFalse(f.isDefault)
        assertTrue(HistoryFilter().isDefault)
        assertEquals(6, HistoryFilters.apply(day, HistoryFilter(speech = SpeechFilter.SPOKEN)).size)
    }

    @Test fun date_presets() {
        assertNull(HistoryFilter().days(today))
        assertEquals(today.minusDays(6) to today, HistoryFilter(date = DatePreset.LAST_7).days(today))
        assertEquals(today.minusDays(1) to today.minusDays(1), HistoryFilter(date = DatePreset.YESTERDAY).days(today))
        val custom = HistoryFilter(date = DatePreset.CUSTOM, customFrom = LocalDate.of(2026, 12, 18), customTo = LocalDate.of(2026, 12, 10))
        assertEquals(LocalDate.of(2026, 12, 10) to LocalDate.of(2026, 12, 18), custom.days(today))
        assertEquals("10/12 – 18/12", custom.dateLabel(today))
        val r = HistoryFilter(date = DatePreset.TODAY).range(today, zone)
        assertEquals(24 * 3600_000L - 1, r.last - r.first)
        assertEquals(0L, HistoryFilter().range(today, zone).first)
    }

    @Test fun texts() {
        assertEquals("Hôm nay", HistoryText.dayTitle(today, today))
        assertEquals("Hôm qua", HistoryText.dayTitle(today.minusDays(1), today))
        assertEquals("20/12/2026 · 6 giao dịch", HistoryText.daySubtitle(today, 6))
        assertEquals("Im lặng", HistoryText.speechShort(SpeechStatus.SKIPPED_QUIET))
        assertEquals("Đã đọc", HistoryText.speechShort(SpeechStatus.SPOKEN))
        assertEquals("Không đọc", HistoryText.speechShort(SpeechStatus.SKIPPED_DEBIT))
        assertEquals("•••• 6017", HistoryText.account("****6017"))
        assertEquals("•••• 0999", HistoryText.account("0011xxx0999"))
        assertNull(HistoryText.account(null))
        assertEquals("0 đ", HistoryText.signed(0, false))
        assertEquals("-1.377.000 đ", HistoryText.signed(1_377_000, false))
        assertEquals("+10.000 đ", HistoryText.signed(10_000, true))
        assertEquals("Nhận tiền", HistoryText.line3(day[2]))
        assertEquals("Thanh toán", HistoryText.line3(day[0]))
        val copy = HistoryText.copyText(day[0], "Vietcombank", zone)
        assertTrue(copy.startsWith("-30.000 đ · Vietcombank"))
        assertTrue(copy.contains("Mã giao dịch: FT263548920144"))
    }

    @Test fun search() {
        fun hits(q: String) = day.count { HistorySearch.matches(it, if (it.bankId == "momo") "Ví MoMo" else "Vietcombank", q) }
        assertEquals(6, hits("vietcombank"))
        assertEquals(2, hits("10.000"))
        assertEquals(2, hits("10000 đ"))
        assertEquals(1, hits("im lang"))
        assertEquals(1, hits("FT2635489201"))
        assertEquals(1, hits("thanh toan"))
        assertEquals(1, hits("momo"))
        assertEquals(0, hits("xyz"))
        assertEquals(day.size, hits(""))
        val sug = HistorySearch.suggestions(day) { if (it == "momo") "Ví MoMo" else "Vietcombank" }
        assertEquals("Vietcombank", sug.first())
        assertTrue(sug.contains("Im lặng"))
    }
}
