package vn.bankmoneyspeaker.ui.history

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import vn.bankmoneyspeaker.core.SpeechStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.util.VietnameseText

/** Pure logic of the history screens (design "Lịch sử giao dịch"), unit tested in HistoryFilterTest. */

enum class DatePreset(val label: String) {
    ALL("Tất cả ngày"), TODAY("Hôm nay"), YESTERDAY("Hôm qua"), LAST_7("7 ngày qua"), LAST_30("30 ngày qua"), CUSTOM("Tùy chọn")
}

enum class TypeFilter(val label: String) { ALL("Tất cả"), IN("Tiền vào"), OUT("Tiền ra") }

enum class SpeechFilter(val label: String) { ALL("Tất cả"), SPOKEN("Đã đọc"), NOT_SPOKEN("Không đọc") }

/** Quick chips under the overview. */
enum class QuickFilter(val label: String) { ALL("Tất cả"), IN("Tiền vào"), OUT("Tiền ra"), UNREAD("Chưa đọc") }

data class HistoryFilter(
    val date: DatePreset = DatePreset.ALL,
    val customFrom: LocalDate? = null,
    val customTo: LocalDate? = null,
    val bankId: String? = null,
    val type: TypeFilter = TypeFilter.ALL,
    val speech: SpeechFilter = SpeechFilter.ALL
) {
    val isDefault: Boolean get() = this == HistoryFilter()

    /** Which quick chip is lit (ALL when the type / speech filters are not a single chip). */
    val quick: QuickFilter? get() = when {
        speech == SpeechFilter.NOT_SPOKEN && type == TypeFilter.ALL -> QuickFilter.UNREAD
        speech != SpeechFilter.ALL -> null
        type == TypeFilter.IN -> QuickFilter.IN
        type == TypeFilter.OUT -> QuickFilter.OUT
        else -> QuickFilter.ALL
    }

    fun withQuick(q: QuickFilter): HistoryFilter = when (q) {
        QuickFilter.ALL -> copy(type = TypeFilter.ALL, speech = SpeechFilter.ALL)
        QuickFilter.IN -> copy(type = TypeFilter.IN, speech = SpeechFilter.ALL)
        QuickFilter.OUT -> copy(type = TypeFilter.OUT, speech = SpeechFilter.ALL)
        QuickFilter.UNREAD -> copy(type = TypeFilter.ALL, speech = SpeechFilter.NOT_SPOKEN)
    }

    /** Local days [from, to] covered by [date] (null = no limit). */
    fun days(today: LocalDate): Pair<LocalDate, LocalDate>? = when (date) {
        DatePreset.ALL -> null
        DatePreset.TODAY -> today to today
        DatePreset.YESTERDAY -> today.minusDays(1) to today.minusDays(1)
        DatePreset.LAST_7 -> today.minusDays(6) to today
        DatePreset.LAST_30 -> today.minusDays(29) to today
        DatePreset.CUSTOM -> {
            val a = customFrom ?: today; val b = customTo ?: a
            if (a <= b) a to b else b to a
        }
    }

    /** Epoch range to load (inclusive). */
    fun range(today: LocalDate, zone: ZoneId): LongRange {
        val d = days(today) ?: return 0L..Long.MAX_VALUE
        return d.first.atStartOfDay(zone).toInstant().toEpochMilli()..(d.second.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1)
    }

    fun dateLabel(today: LocalDate): String = when (date) {
        DatePreset.CUSTOM -> days(today)!!.let { (a, b) -> if (a == b) HistoryText.date(a) else "${HistoryText.short(a)} – ${HistoryText.short(b)}" }
        else -> date.label
    }

    /** Filters the sheet changes (for the dot on the filter button). */
    val activeCount: Int get() = listOf(date != DatePreset.ALL, bankId != null, type != TypeFilter.ALL, speech != SpeechFilter.ALL).count { it }
}

object HistoryFilters {
    fun spoken(s: SpeechStatus): Boolean = s == SpeechStatus.SPOKEN

    /** Type / speech / bank part of [f] (the date part is applied by the query). */
    fun apply(items: List<TransactionEntity>, f: HistoryFilter): List<TransactionEntity> = items.filter { t ->
        (f.bankId == null || t.bankId == f.bankId) &&
            when (f.type) { TypeFilter.ALL -> true; TypeFilter.IN -> t.type == TransactionType.CREDIT; TypeFilter.OUT -> t.type == TransactionType.DEBIT } &&
            when (f.speech) { SpeechFilter.ALL -> true; SpeechFilter.SPOKEN -> spoken(t.speech); SpeechFilter.NOT_SPOKEN -> !spoken(t.speech) }
    }
}

data class Overview(val credit: Long, val debit: Long, val count: Int)

object HistoryText {
    private val D = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val S = DateTimeFormatter.ofPattern("dd/MM")

    fun date(d: LocalDate): String = d.format(D)
    fun short(d: LocalDate): String = d.format(S)

    fun overview(items: List<TransactionEntity>): Overview {
        val counted = items.filter(HistoryGrouping::countsInTotals)
        return Overview(
            counted.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount },
            counted.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount },
            items.size
        )
    }

    /** Day header: "Hôm nay" + "20/12/2026 · 6 giao dịch". */
    fun dayTitle(date: LocalDate, today: LocalDate): String = HistoryGrouping.label(date, today).substringBefore(" · ")
    fun daySubtitle(date: LocalDate, count: Int): String = "${date(date)} · $count giao dịch"

    /** Short speech chip: "Đã đọc", "Im lặng" (quiet hours), "Không đọc"... */
    fun speechShort(s: SpeechStatus): String = when (s) {
        SpeechStatus.SPOKEN -> "Đã đọc"
        SpeechStatus.SKIPPED_QUIET -> "Im lặng"
        SpeechStatus.PENDING -> "Đang chờ"
        SpeechStatus.FAILED -> "Đọc lỗi"
        SpeechStatus.SKIPPED_DUPLICATE, SpeechStatus.SKIPPED_SUSPECTED -> "Trùng"
        SpeechStatus.SKIPPED_NEEDS_REVIEW -> "Cần kiểm tra"
        else -> "Không đọc"
    }

    /** Third line of a row: the transfer content, or what kind of move it was. */
    fun line3(t: TransactionEntity): String = t.description?.takeIf { it.isNotBlank() } ?: when (t.type) {
        TransactionType.CREDIT -> "Nhận tiền"
        TransactionType.DEBIT -> "Chuyển khoản"
        else -> "Chưa rõ loại giao dịch"
    }

    /** "•••• 6017" from a masked account ("****6017", "0011xxx999"). */
    fun account(masked: String?): String? = masked?.filter { it.isDigit() }?.takeLast(4)?.takeIf { it.isNotEmpty() }?.let { "•••• $it" }

    fun copyText(t: TransactionEntity, bank: String, zone: ZoneId): String = buildString {
        val time = Instant.ofEpochMilli(t.receivedAt).atZone(zone)
        appendLine("${if (t.type == TransactionType.DEBIT) "-" else "+"}${vnd(t.amount)} · $bank")
        account(t.accountMasked)?.let { appendLine("Tài khoản: $it") }
        appendLine("Thời gian: ${time.toLocalTime().withNano(0)} ${date(time.toLocalDate())}")
        t.transactionId?.let { appendLine("Mã giao dịch: $it") }
        t.description?.takeIf { it.isNotBlank() }?.let { appendLine("Nội dung: $it") }
    }.trimEnd()

    fun vnd(n: Long): String = "%,d".format(java.util.Locale.US, n).replace(',', '.') + " đ"

    /** "+10.000 đ" / "-1.377.000 đ", and "0 đ" (no sign) when nothing. */
    fun signed(n: Long, moneyIn: Boolean): String = if (n == 0L) vnd(0) else (if (moneyIn) "+" else "-") + vnd(n)
}

/** Search box: amount ("10.000", "10000"), bank, content, transaction id, speech status; diacritics ignored. */
object HistorySearch {
    fun matches(t: TransactionEntity, bankName: String, query: String): Boolean {
        val q = VietnameseText.fold(query.trim())
        if (q.isEmpty()) return true
        val digits = q.filter { it.isDigit() }
        // Mostly digits (with . , đ): an amount, compared on digits.
        if (digits.isNotEmpty() && q.all { it.isDigit() || it in ".,đd " }) {
            if (t.amount.toString().contains(digits)) return true
        }
        val hay = listOf(
            bankName, t.bankId, t.description.orEmpty(), t.transactionId.orEmpty(), t.accountMasked.orEmpty(),
            HistoryText.speechShort(t.speech), HistoryText.line3(t),
            if (t.type == TransactionType.CREDIT) "tiền vào nhận tiền" else if (t.type == TransactionType.DEBIT) "tiền ra chuyển khoản" else ""
        ).joinToString(" | ") { VietnameseText.fold(it) }
        return q.split(' ').filter { it.isNotBlank() }.all { hay.contains(it) }
    }

    /** Suggestions: most used banks, a frequent amount, plus fixed words. */
    fun suggestions(items: List<TransactionEntity>, bankName: (String) -> String): List<String> {
        val banks = items.groupingBy { it.bankId }.eachCount().entries.sortedByDescending { it.value }.take(2).map { bankName(it.key) }
        val amount = items.groupingBy { it.amount }.eachCount().entries.filter { it.key > 0 }.maxByOrNull { it.value }?.key
        return (banks + listOfNotNull(amount?.let { HistoryText.vnd(it) }) + listOf("Chuyển khoản", "Im lặng")).distinct()
    }
}
