package vn.bankmoneyspeaker.ui.history

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.db.TransactionEntity

/** One day of transaction history (local date), newest day first. */
data class DayGroup(
    val date: LocalDate,
    val label: String,
    /** Money in / out of the day. Duplicates and unclear (needs review) items are not counted. */
    val creditTotal: Long,
    val debitTotal: Long,
    val items: List<TransactionEntity>
)

object HistoryGrouping {
    private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    /** Groups [items] by local day of [TransactionEntity.receivedAt]; keeps newest-first order inside each day. */
    fun byDay(items: List<TransactionEntity>, zone: ZoneId, today: LocalDate = LocalDate.now(zone)): List<DayGroup> =
        items.sortedByDescending { it.receivedAt }
            .groupBy { Instant.ofEpochMilli(it.receivedAt).atZone(zone).toLocalDate() }
            .map { (date, list) ->
                val counted = list.filter(::countsInTotals)
                DayGroup(
                    date = date,
                    label = label(date, today),
                    creditTotal = counted.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount },
                    debitTotal = counted.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount },
                    items = list
                )
            }

    fun countsInTotals(tx: TransactionEntity): Boolean =
        tx.duplicate != DuplicateStatus.DUPLICATE && tx.parse == ParseStatus.OK

    /** "Hôm nay · 20/12/2026", "Hôm qua · 19/12/2026", otherwise "Thứ Sáu · 18/12/2026". */
    fun label(date: LocalDate, today: LocalDate): String {
        val prefix = when (date) {
            today -> "Hôm nay"
            today.minusDays(1) -> "Hôm qua"
            else -> weekday(date.dayOfWeek)
        }
        return "$prefix · ${date.format(DATE)}"
    }

    private fun weekday(d: DayOfWeek) = when (d) {
        DayOfWeek.MONDAY -> "Thứ Hai"
        DayOfWeek.TUESDAY -> "Thứ Ba"
        DayOfWeek.WEDNESDAY -> "Thứ Tư"
        DayOfWeek.THURSDAY -> "Thứ Năm"
        DayOfWeek.FRIDAY -> "Thứ Sáu"
        DayOfWeek.SATURDAY -> "Thứ Bảy"
        DayOfWeek.SUNDAY -> "Chủ Nhật"
    }
}
