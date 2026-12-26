package vn.bankmoneyspeaker.qr

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.Serializable
import vn.bankmoneyspeaker.data.db.QrHistoryEntity
import vn.bankmoneyspeaker.util.VietnameseText

/**
 * A receiving account in "Sổ tài khoản" (design "Tạo QR thanh toán"). Kept apart from the QR history: deleting an
 * account keeps the QRs made with it, and clearing the history keeps the accounts. Exactly one account is the default
 * as soon as there is one.
 */
@Serializable
data class SavedQrAccount(
    val id: Long,
    val bankBin: String,
    val bankCode: String,
    val bankShortName: String,
    val accountNumber: String,
    val accountName: String? = null,
    val isDefault: Boolean = false,
    val createdAt: Long = 0
) {
    fun sameAs(bin: String, number: String) = bankBin == bin && accountNumber == number
}

/** Usage of one account in the QR history ("Đã tạo 3 mã · Dùng gần nhất hôm nay"). */
data class AccountUsage(val count: Int, val lastAt: Long?)

object QrAccounts {
    /** The default account; falls back to the first one if (by an old bug or a hand edit) none is marked. */
    fun default(list: List<SavedQrAccount>): SavedQrAccount? = list.firstOrNull { it.isDefault } ?: list.firstOrNull()

    /** Default first, then newest. */
    fun sorted(list: List<SavedQrAccount>): List<SavedQrAccount> =
        list.sortedWith(compareByDescending<SavedQrAccount> { it.isDefault }.thenByDescending { it.createdAt }.thenByDescending { it.id })

    /**
     * Adds [acc], or updates the account with the same bank + number (or the same id when editing).
     * The first account becomes the default; [makeDefault] moves the default to it.
     */
    fun upsert(list: List<SavedQrAccount>, acc: SavedQrAccount, makeDefault: Boolean): List<SavedQrAccount> {
        val existing = list.firstOrNull { it.id == acc.id } ?: list.firstOrNull { it.sameAs(acc.bankBin, acc.accountNumber) }
        // Editing an account onto the number of another one: keep a single entry.
        val others = list.filter { it.id != existing?.id && !it.sameAs(acc.bankBin, acc.accountNumber) }
        val wasDefault = existing?.isDefault == true || list.filter { it !in others }.any { it.isDefault }
        val saved = acc.copy(id = existing?.id ?: acc.id, createdAt = existing?.createdAt ?: acc.createdAt)
        val isDefault = makeDefault || wasDefault || others.none { it.isDefault }
        return others.map { if (isDefault) it.copy(isDefault = false) else it } + saved.copy(isDefault = isDefault)
    }

    fun setDefault(list: List<SavedQrAccount>, id: Long): List<SavedQrAccount> =
        if (list.none { it.id == id }) list else list.map { it.copy(isDefault = it.id == id) }

    /** Removes [id]; if it was the default, the newest remaining account becomes the default. */
    fun remove(list: List<SavedQrAccount>, id: Long): List<SavedQrAccount> {
        val left = list.filter { it.id != id }
        if (left.isEmpty() || left.any { it.isDefault }) return left
        val next = left.maxWith(compareBy<SavedQrAccount> { it.createdAt }.thenBy { it.id })
        return left.map { it.copy(isDefault = it.id == next.id) }
    }

    /** First run of the new book: the accounts already used in the QR history (favourites first, the first is default). */
    fun seedFrom(history: List<QrHistoryEntity>): List<SavedQrAccount> =
        AccountBook.build(history).mapIndexed { i, e ->
            SavedQrAccount(
                id = i + 1L, bankBin = e.bankBin, bankCode = e.latest.bankCode, bankShortName = e.latest.bankShortName,
                accountNumber = e.accountNumber, accountName = e.latest.accountName, isDefault = i == 0, createdAt = e.latest.createdAt
            )
        }

    fun nextId(list: List<SavedQrAccount>) = (list.maxOfOrNull { it.id } ?: 0L) + 1

    /** Bank name, short code, account number (spaces ignored) or holder name (no accents). */
    fun search(list: List<SavedQrAccount>, query: String): List<SavedQrAccount> {
        val q = VietnameseText.fold(query).replace(" ", "")
        if (q.isEmpty()) return list
        return list.filter { a ->
            listOfNotNull(a.bankShortName, a.bankCode, a.accountNumber, a.accountName).any { VietnameseText.fold(it).replace(" ", "").contains(q) }
        }
    }

    fun usage(acc: SavedQrAccount, history: List<QrHistoryEntity>): AccountUsage {
        val mine = history.filter { acc.sameAs(it.bankBin, it.accountNumber) }
        return AccountUsage(mine.size, mine.maxOfOrNull { it.createdAt })
    }

    /** "Nguyễn Minh An · Đã tạo 3 mã · Dùng gần nhất hôm nay". */
    fun usageLine(acc: SavedQrAccount, u: AccountUsage, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
        val parts = mutableListOf<String>()
        acc.accountName?.takeIf { it.isNotBlank() }?.let(parts::add)
        parts += if (u.count == 0) "Chưa tạo mã nào" else "Đã tạo ${u.count} mã"
        u.lastAt?.let { at ->
            val d = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
            parts += "Dùng gần nhất " + when (d) {
                today -> "hôm nay"
                today.minusDays(1) -> "hôm qua"
                else -> "%02d/%02d/%d".format(d.dayOfMonth, d.monthValue, d.year)
            }
        }
        return parts.joinToString(" · ")
    }

    /** "1045 196 017" (10 digits: 4-3-3), "0399 118 821"; 9/12 digits in threes, others in fours. */
    fun groupNumber(n: String): String = when {
        n.length == 10 -> listOf(n.take(4)) + n.drop(4).chunked(3)
        n.length % 3 == 0 -> n.chunked(3)
        else -> n.chunked(4)
    }.joinToString(" ")

    /** "•••• 6017". */
    fun masked(number: String) = "•••• " + number.takeLast(4)
}

/** Text helpers of the "Tạo QR" screens. */
object QrText {
    /** Live input of "Nội dung chuyển khoản": no accents, only A–Z, 0–9 and single spaces, at most 25 characters. */
    fun cleanDescriptionInput(raw: String): String {
        val noAccent = VietnameseText.removeDiacritics(raw)
        val kept = noAccent.map { if (it.isLetterOrDigit() && it.code < 128) it else ' ' }.joinToString("")
            .replace(Regex("\\s+"), " ").trimStart()
        return kept.take(VietQr.MAX_DESCRIPTION_LENGTH)
    }

    val DESCRIPTION_SUGGESTIONS = listOf("Thanh toan don hang", "Tien hang", "Dat coc")
    val QUICK_AMOUNTS = listOf(10_000L, 20_000L, 50_000L, 100_000L, 200_000L, 500_000L)

    /** "150.000" while typing (digits only, max 13). */
    fun formatAmountInput(digits: String): String =
        digits.filter(Char::isDigit).take(13).trimStart('0').let { d -> if (d.isEmpty()) "" else d.reversed().chunked(3).joinToString(".").reversed() }

    /** Day header of "Lịch sử QR": "Hôm nay 20/12/2026", "Hôm qua 19/12/2026", "Thứ 2 15/12/2026". */
    fun dayHeader(day: LocalDate, today: LocalDate): String {
        val date = "%02d/%02d/%d".format(day.dayOfMonth, day.monthValue, day.year)
        return when (day) {
            today -> "Hôm nay $date"
            today.minusDays(1) -> "Hôm qua $date"
            else -> (if (day.dayOfWeek.value == 7) "Chủ nhật" else "Thứ ${day.dayOfWeek.value + 1}") + " " + date
        }
    }

    /** History grouped by local day, newest first; [query] matches bank, account, amount digits or content. */
    fun groupHistory(items: List<QrHistoryEntity>, query: String, zone: ZoneId = ZoneId.systemDefault()): List<Pair<LocalDate, List<QrHistoryEntity>>> {
        val q = VietnameseText.fold(query.trim())
        val qDigits = query.filter(Char::isDigit)
        val shown = if (q.isEmpty()) items else items.filter { h ->
            val text = VietnameseText.fold(listOfNotNull(h.bankShortName, h.bankCode, h.accountNumber, h.accountName, h.description).joinToString(" "))
            q.split(' ').filter { it.isNotEmpty() }.all { text.contains(it) } ||
                (qDigits.isNotEmpty() && qDigits == query.trim().replace(".", "").replace(",", "") && h.amount?.toString()?.contains(qDigits) == true)
        }
        return shown.sortedWith(compareByDescending<QrHistoryEntity> { it.createdAt }.thenByDescending { it.id })
            .groupBy { Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate() }
            .toList()
    }
}
