package vn.bankmoneyspeaker.cashflow

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import vn.bankmoneyspeaker.core.TransactionType

/** Báo cáo › Dòng tiền theo thời gian (docs/REPORTS_DESIGN.md §4). */
enum class PeriodKind(val label: String) {
    DAY("Ngày"), WEEK("Tuần"), MONTH("Tháng"), QUARTER("Quý"), YEAR("Năm"), CUSTOM("Tuỳ chọn")
}

/** Size of one bar. */
enum class BucketUnit { HOUR, DAY, WEEK, MONTH }

/** A reporting period: [start] .. [end] inclusive, in local dates. */
data class Period(val kind: PeriodKind, val start: LocalDate, val end: LocalDate) {
    val days: Long get() = ChronoUnit.DAYS.between(start, end) + 1

    /** Which bar size reads best for this period. */
    val bucket: BucketUnit get() = when (kind) {
        PeriodKind.DAY -> BucketUnit.HOUR
        PeriodKind.WEEK, PeriodKind.MONTH -> BucketUnit.DAY
        PeriodKind.QUARTER, PeriodKind.YEAR -> BucketUnit.MONTH
        PeriodKind.CUSTOM -> when {
            days <= 1 -> BucketUnit.HOUR
            days <= 31 -> BucketUnit.DAY
            days <= 120 -> BucketUnit.WEEK
            else -> BucketUnit.MONTH
        }
    }

    /** Epoch millis range in [zone]. */
    fun millis(zone: ZoneId): LongRange =
        start.atStartOfDay(zone).toInstant().toEpochMilli()..(end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1)

    val label: String get() = when (kind) {
        PeriodKind.DAY -> "Ngày ${d(start)}"
        PeriodKind.WEEK -> "Tuần ${d(start)} – ${d(end)}"
        PeriodKind.MONTH -> "Tháng ${start.monthValue}/${start.year}"
        PeriodKind.QUARTER -> "Quý ${start.get(IsoFields.QUARTER_OF_YEAR)}/${start.year}"
        PeriodKind.YEAR -> "Năm ${start.year}"
        PeriodKind.CUSTOM -> if (start == end) d(start) else "${d(start)} – ${d(end)}"
    }

    /** True when the period reaches today or later, so "next" makes no sense. */
    fun containsOrAfter(today: LocalDate): Boolean = !end.isBefore(today)

    companion object {
        /** The period of [kind] containing [day]. CUSTOM defaults to the last 30 days up to [day]. */
        fun of(kind: PeriodKind, day: LocalDate): Period = when (kind) {
            PeriodKind.DAY -> Period(kind, day, day)
            PeriodKind.WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { Period(kind, it, it.plusDays(6)) }
            PeriodKind.MONTH -> day.withDayOfMonth(1).let { Period(kind, it, it.plusMonths(1).minusDays(1)) }
            PeriodKind.QUARTER -> LocalDate.of(day.year, (day.get(IsoFields.QUARTER_OF_YEAR) - 1) * 3 + 1, 1)
                .let { Period(kind, it, it.plusMonths(3).minusDays(1)) }
            PeriodKind.YEAR -> Period(kind, LocalDate.of(day.year, 1, 1), LocalDate.of(day.year, 12, 31))
            PeriodKind.CUSTOM -> Period(kind, day.minusDays(29), day)
        }

        /** Custom range, swapped if given backwards, at most [MAX_CUSTOM_DAYS]. */
        fun custom(a: LocalDate, b: LocalDate): Period {
            val (s, e) = if (a <= b) a to b else b to a
            val start = if (ChronoUnit.DAYS.between(s, e) + 1 > MAX_CUSTOM_DAYS) e.minusDays(MAX_CUSTOM_DAYS - 1) else s
            return Period(PeriodKind.CUSTOM, start, e)
        }

        const val MAX_CUSTOM_DAYS = 3 * 366L

        private fun d(x: LocalDate) = "%02d/%02d/%d".format(x.dayOfMonth, x.monthValue, x.year)
    }

    /** Previous (-1) or next (+1) period of the same kind; a custom range moves by its own length. */
    fun shift(n: Int): Period = when (kind) {
        PeriodKind.DAY -> of(kind, start.plusDays(n.toLong()))
        PeriodKind.WEEK -> of(kind, start.plusWeeks(n.toLong()))
        PeriodKind.MONTH -> of(kind, start.plusMonths(n.toLong()))
        PeriodKind.QUARTER -> of(kind, start.plusMonths(3L * n))
        PeriodKind.YEAR -> of(kind, start.plusYears(n.toLong()))
        PeriodKind.CUSTOM -> Period(kind, start.plusDays(days * n), end.plusDays(days * n))
    }
}

/** One bar pair of the chart. */
data class TimeBar(val label: String, val longLabel: String, val credit: Long, val debit: Long, val count: Int) {
    val net: Long get() = credit - debit
}

/** "Đơn vị: triệu đồng": divide amounts by [divisor] for the axis. */
data class ChartScale(val divisor: Long, val unit: String, val ticks: List<Long>) {
    val max: Long get() = ticks.last()
}

data class Timeline(
    val period: Period,
    val bars: List<TimeBar>,
    val totalIn: Long,
    val totalOut: Long,
    /** Bar with the most money in / out (null when none). */
    val topIn: TimeBar?,
    val topOut: TimeBar?,
    /** Bars where more went out than came in. */
    val negative: List<TimeBar>,
    val scale: ChartScale
) {
    val net: Long get() = totalIn - totalOut
}

object CashFlowTimeline {

    private val WEEKDAY = mapOf(
        DayOfWeek.MONDAY to "T2", DayOfWeek.TUESDAY to "T3", DayOfWeek.WEDNESDAY to "T4", DayOfWeek.THURSDAY to "T5",
        DayOfWeek.FRIDAY to "T6", DayOfWeek.SATURDAY to "T7", DayOfWeek.SUNDAY to "CN"
    )

    /** Every transfer of [items] inside [period] goes in exactly one bar; empty bars are kept so gaps show. */
    fun build(items: List<ClassifiedTx>, period: Period, zone: ZoneId): Timeline {
        val unit = period.bucket
        val starts = bucketStarts(period, unit)
        val range = period.millis(zone)
        val inside = items.filter { it.at in range && (it.type == TransactionType.CREDIT || it.type == TransactionType.DEBIT) }
        val byBucket = inside.groupBy { t -> bucketIndex(LocalDateTime.ofInstant(Instant.ofEpochMilli(t.at), zone), starts, unit) }
        val crossesYear = period.start.year != period.end.year
        val bars = starts.mapIndexed { i, s ->
            val xs = byBucket[i].orEmpty()
            TimeBar(
                label = shortLabel(s, unit, period.kind, crossesYear),
                longLabel = longLabel(s, unit, period),
                credit = xs.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount },
                debit = xs.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount },
                count = xs.size
            )
        }
        return Timeline(
            period = period,
            bars = bars,
            totalIn = bars.sumOf { it.credit },
            totalOut = bars.sumOf { it.debit },
            topIn = bars.filter { it.credit > 0 }.maxByOrNull { it.credit },
            topOut = bars.filter { it.debit > 0 }.maxByOrNull { it.debit },
            negative = bars.filter { it.net < 0 },
            scale = scale(bars.maxOfOrNull { maxOf(it.credit, it.debit) } ?: 0)
        )
    }

    /** First instant of every bar (hour buckets use LocalDateTime at that hour). */
    internal fun bucketStarts(period: Period, unit: BucketUnit): List<LocalDateTime> = when (unit) {
        BucketUnit.HOUR -> generateSequence(period.start.atStartOfDay()) { it.plusHours(1) }
            .takeWhile { it.toLocalDate() <= period.end }.toList()
        BucketUnit.DAY -> generateSequence(period.start) { it.plusDays(1) }.takeWhile { it <= period.end }.map { it.atStartOfDay() }.toList()
        BucketUnit.WEEK -> generateSequence(period.start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) { it.plusWeeks(1) }
            .takeWhile { it <= period.end }.map { it.atStartOfDay() }.toList()
        BucketUnit.MONTH -> generateSequence(period.start.withDayOfMonth(1)) { it.plusMonths(1) }
            .takeWhile { it <= period.end }.map { it.atStartOfDay() }.toList()
    }

    private fun bucketIndex(t: LocalDateTime, starts: List<LocalDateTime>, unit: BucketUnit): Int {
        val first = starts.first()
        return when (unit) {
            BucketUnit.HOUR -> ChronoUnit.HOURS.between(first, t.truncatedTo(ChronoUnit.HOURS)).toInt()
            BucketUnit.DAY -> ChronoUnit.DAYS.between(first.toLocalDate(), t.toLocalDate()).toInt()
            BucketUnit.WEEK -> ChronoUnit.WEEKS.between(first.toLocalDate(), t.toLocalDate()).toInt()
            BucketUnit.MONTH -> ChronoUnit.MONTHS.between(first.toLocalDate(), t.toLocalDate().withDayOfMonth(1)).toInt()
        }.coerceIn(0, starts.lastIndex)
    }

    private fun shortLabel(s: LocalDateTime, unit: BucketUnit, kind: PeriodKind, crossesYear: Boolean): String = when (unit) {
        BucketUnit.HOUR -> "${s.hour}h"
        BucketUnit.DAY -> if (kind == PeriodKind.WEEK) WEEKDAY.getValue(s.dayOfWeek) else if (kind == PeriodKind.MONTH) "${s.dayOfMonth}"
            else "%02d/%02d".format(s.dayOfMonth, s.monthValue)
        BucketUnit.WEEK -> "%02d/%02d".format(s.dayOfMonth, s.monthValue)
        BucketUnit.MONTH -> if (crossesYear) "T${s.monthValue}/${s.year % 100}" else "T${s.monthValue}"
    }

    private fun longLabel(s: LocalDateTime, unit: BucketUnit, p: Period): String {
        fun d(x: LocalDate) = "%02d/%02d/%d".format(x.dayOfMonth, x.monthValue, x.year)
        return when (unit) {
            BucketUnit.HOUR -> "%02d:00–%02d:59 ngày %s".format(s.hour, s.hour, d(s.toLocalDate()))
            BucketUnit.DAY -> "${WEEKDAY.getValue(s.dayOfWeek).let { if (it == "CN") "Chủ nhật" else "Thứ ${it.drop(1)}" }}, ${d(s.toLocalDate())}"
            BucketUnit.WEEK -> {
                val a = maxOf(s.toLocalDate(), p.start)
                val b = minOf(s.toLocalDate().plusDays(6), p.end)
                "Tuần ${d(a)} – ${d(b)}"
            }
            BucketUnit.MONTH -> "Tháng ${s.monthValue}/${s.year}"
        }
    }

    /** Axis in triệu / nghìn đồng with 3 "nice" steps above 0, e.g. 0, 15, 30, 45 triệu. */
    fun scale(max: Long): ChartScale {
        val (div, unit) = if (max >= 1_000_000) 1_000_000L to "triệu đồng" else 1_000L to "nghìn đồng"
        val top = maxOf(1.0, max.toDouble() / div)
        val rawStep = top / 3
        val mag = Math.pow(10.0, Math.floor(Math.log10(rawStep)))
        val step = listOf(1.0, 1.5, 2.0, 2.5, 3.0, 5.0, 10.0).map { it * mag }.first { it >= rawStep - 1e-9 }
        val stepMoney = Math.round(step * div)
        return ChartScale(div, unit, (0..3).map { it * stepMoney })
    }

    /** Axis number: 15_000_000 with divisor 1_000_000 -> "15"; 2_500_000 -> "2,5". */
    fun axisLabel(value: Long, divisor: Long): String {
        val v = value.toDouble() / divisor
        return if (v == Math.floor(v)) v.toLong().toString() else "%.1f".format(java.util.Locale.US, v).replace('.', ',')
    }
}
