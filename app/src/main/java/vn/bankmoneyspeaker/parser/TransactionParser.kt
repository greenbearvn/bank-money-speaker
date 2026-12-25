package vn.bankmoneyspeaker.parser

import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.util.VietnameseText
import java.util.Calendar
import java.util.TimeZone

/**
 * Bộ phân tích nội dung thông báo / SMS biến động số dư.
 *
 * Nguyên tắc an toàn:
 *  - Chỉ chấp nhận một con số là "số tiền giao dịch" khi có tín hiệu rõ: dấu +/-, từ khóa số tiền
 *    đứng ngay trước ("Ghi có", "So tien", "PS"...), hoặc đơn vị tiền tệ (VND/đ/đồng).
 *  - Con số đứng ngay sau "Số dư/SD" là số dư -> không bao giờ là số tiền giao dịch.
 *  - Con số đứng ngay sau "TK/Tài khoản", "Mã GD/Ref", "Phí" -> bỏ qua.
 *  - Con số nằm trong ngày/giờ (19/12/2026, 10:30) hoặc dính chữ cái (FT2435..., 0011xxx) -> bỏ qua.
 *  - Con số trong phần nội dung chuyển khoản ("ND: don hang 123") -> bỏ qua.
 *  - Nhiều số tiền mâu thuẫn hoặc không xác định được CREDIT/DEBIT -> NEEDS_REVIEW (không đọc).
 *  - Có OTP/mã xác thực -> IGNORED_OTP (không lưu, không đọc).
 *
 * Lớp này thuần Kotlin/JVM (không phụ thuộc Android) để unit test được.
 */
class TransactionParser(
    extraCreditKeywords: List<String> = emptyList(),
    extraDebitKeywords: List<String> = emptyList(),
    customAmountRegex: String? = null,
    private val timeZone: TimeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
) {
    private val creditPhrases = DEFAULT_CREDIT_PHRASES + extraCreditKeywords.map { VietnameseText.fold(it).trim() }.filter { it.isNotEmpty() }
    private val debitPhrases = DEFAULT_DEBIT_PHRASES + extraDebitKeywords.map { VietnameseText.fold(it).trim() }.filter { it.isNotEmpty() }
    private val customRegex: Regex? = customAmountRegex
        ?.takeIf { it.isNotBlank() }
        ?.let { runCatching { Regex(it) }.getOrNull() }

    fun parse(title: String?, text: String?): ParseResult =
        parse(listOfNotNull(title?.trim(), text?.trim()).filter { it.isNotEmpty() }.joinToString("\n"))

    fun parse(raw: String?): ParseResult {
        val original = raw?.trim().orEmpty()
        if (original.isEmpty()) return ParseResult.notTransaction("Nội dung rỗng")
        val plain = VietnameseText.fold(original)
        if (OTP_REGEX.containsMatchIn(plain)) return ParseResult.otp()
        // "+1 500 000 VND" -> "+1.500.000 VND" (same length: indexes stay valid for the original text).
        val folded = joinSpaceGroupedAmounts(plain)

        val descRange = findDescriptionRange(folded)
        val description = descRange?.let { cleanDescription(original.substring(it.first, it.last + 1)) }

        // Tin khuyến mãi / hoàn tiền / tặng thưởng (ví điện tử gửi nhiều): không phải khách chuyển tiền.
        // Chỉ xét phần ngoài nội dung chuyển khoản, để "ND: hoan tien don hang" của khách vẫn được đọc.
        val outsideDescription = descRange?.let { folded.removeRange(it) } ?: folded
        if (PROMO_REGEX.containsMatchIn(outsideDescription)) return ParseResult.notTransaction("Tin khuyến mãi / hoàn tiền / tặng thưởng")

        val candidates = mutableListOf<Candidate>()
        val balances = mutableListOf<Long>()

        // 1. Regex tùy chỉnh của ngân hàng (ưu tiên cao nhất).
        customRegex?.find(folded)?.groups?.get(1)?.let { g ->
            parseSignedNumber(g.value)?.let { (sign, value) ->
                if (value > 0) candidates += Candidate(value, sign, Role.AMOUNT, tier = 0, start = g.range.first)
            }
        }

        // 2. Quét toàn bộ con số trong nội dung.
        for (m in NUMBER_TOKEN.findAll(folded)) {
            val start = m.range.first
            if (descRange != null && start in descRange) continue
            var token = m.value
            while (token.isNotEmpty() && (token.last() == '.' || token.last() == ',')) token = token.dropLast(1)
            if (token.isEmpty()) continue
            val end = start + token.length // exclusive

            val sign: Char? = token.first().takeIf { it == '+' || it == '-' }
            val numberText = if (sign != null) token.substring(1) else token
            if (numberText.isEmpty() || !numberText.first().isDigit()) continue

            val prev = folded.getOrNull(start - 1)
            if (prev != null && (prev.isLetterOrDigit() || prev == '/' || prev == ':' || prev == '_')) continue
            if (sign == null && (prev == '-' || prev == '+') && folded.getOrNull(start - 2)?.isDigit() == true) continue

            val next = folded.getOrNull(end)
            if (next == '/' || next == ':' || next == '%') continue
            if ((next == '-' || next == '.') && folded.getOrNull(end + 1)?.isDigit() == true) continue

            val suffixCurrency = hasCurrencySuffix(folded, end)
            if (next != null && next.isLetter() && !suffixCurrency) continue
            val hasCurrency = suffixCurrency || hasCurrencyPrefix(folded, start)

            val value = parseAmountNumber(numberText) ?: continue
            if (value <= 0) continue

            val role = findAdjacentRole(folded, start)
            when (role) {
                Role.BALANCE -> balances += value
                Role.ACCOUNT, Role.TXID, Role.FEE -> Unit
                Role.AMOUNT, Role.AMOUNT_CREDIT, Role.AMOUNT_DEBIT ->
                    candidates += Candidate(value, sign, role, tier = if (sign != null) 1 else 2, start = start)
                null -> when {
                    sign != null -> candidates += Candidate(value, sign, null, tier = 1, start = start)
                    hasCurrency -> candidates += Candidate(value, null, null, tier = 3, start = start)
                }
            }
        }

        val accountMasked = findAccount(folded, original)
        val transactionId = findTransactionId(folded, original, descRange)
        val transactionTime = findTransactionTime(folded)
        val balance = balances.lastOrNull()

        if (candidates.isEmpty()) {
            return ParseResult(
                status = ParseStatus.NOT_TRANSACTION,
                balance = balance,
                reason = if (balance != null) "Chỉ tìm thấy số dư, không có số tiền giao dịch"
                else "Không tìm thấy số tiền giao dịch"
            )
        }

        val bestTier = candidates.minOf { it.tier }
        val tierCandidates = candidates.filter { it.tier == bestTier }
        val distinctValues = tierCandidates.map { it.value }.distinct()
        val base = ParseResult(
            status = ParseStatus.NEEDS_REVIEW,
            balance = balance,
            description = description,
            accountMasked = accountMasked,
            transactionId = transactionId,
            transactionTime = transactionTime
        )
        if (distinctValues.size > 1) {
            return base.copy(reason = "Có nhiều số tiền khác nhau: ${distinctValues.joinToString()}")
        }
        val chosen = tierCandidates.first()

        val signType = when (chosen.sign) {
            '+' -> TransactionType.CREDIT
            '-' -> TransactionType.DEBIT
            else -> null
        }
        val roleType = when (chosen.role) {
            Role.AMOUNT_CREDIT -> TransactionType.CREDIT
            Role.AMOUNT_DEBIT -> TransactionType.DEBIT
            else -> null
        }
        val keywordType = detectTypeByKeywords(folded, descRange)

        if (signType != null && roleType != null && signType != roleType) {
            return base.copy(amount = chosen.value, reason = "Dấu +/- mâu thuẫn với từ khóa giao dịch")
        }
        val primary = signType ?: roleType
        val type: TransactionType = when {
            primary != null && keywordType != null && keywordType != TransactionType.UNKNOWN && keywordType != primary ->
                return base.copy(amount = chosen.value, reason = "Dấu/ từ khóa mâu thuẫn nhau")
            primary != null -> primary
            keywordType != null -> keywordType
            else -> TransactionType.UNKNOWN
        }
        if (type == TransactionType.UNKNOWN) {
            return base.copy(amount = chosen.value, reason = "Không xác định được nhận tiền hay chuyển tiền")
        }
        return base.copy(status = ParseStatus.OK, type = type, amount = chosen.value, reason = null)
    }

    // ---------------------------------------------------------------- helpers

    private enum class Role { BALANCE, ACCOUNT, TXID, FEE, AMOUNT, AMOUNT_CREDIT, AMOUNT_DEBIT }

    private data class Keyword(val text: String, val role: Role)

    private data class Candidate(
        val value: Long,
        val sign: Char?,
        val role: Role?,
        /** 0 = regex tùy chỉnh, 1 = có dấu +/-, 2 = có từ khóa số tiền, 3 = chỉ có đơn vị tiền tệ. */
        val tier: Int,
        val start: Int
    )

    /** Tìm từ khóa đứng NGAY TRƯỚC con số (chỉ cách nhau bởi khoảng trắng, ':', '=', ...). */
    private fun findAdjacentRole(folded: String, tokenStart: Int): Role? {
        var bestEnd = -1
        var bestLen = -1
        var bestRole: Role? = null
        for (kw in KEYWORDS) {
            val len = kw.text.length
            var idx = folded.lastIndexOf(kw.text, tokenStart - len)
            while (idx >= 0) {
                val endIdx = idx + len
                val before = folded.getOrNull(idx - 1)
                val after = folded.getOrNull(endIdx)
                val boundaryOk = (before == null || !before.isLetterOrDigit()) && (after == null || !after.isLetter())
                if (boundaryOk) break
                idx = if (idx == 0) -1 else folded.lastIndexOf(kw.text, idx - 1)
            }
            if (idx < 0) continue
            val endIdx = idx + len
            if (endIdx > tokenStart) continue
            val gap = folded.substring(endIdx, tokenStart).replace("vnd", "")
            if (gap.length > 12 || !gap.all { it in GAP_CHARS }) continue
            if (endIdx > bestEnd || (endIdx == bestEnd && len > bestLen)) {
                bestEnd = endIdx; bestLen = len; bestRole = kw.role
            }
        }
        return bestRole
    }

    private fun hasCurrencySuffix(folded: String, end: Int): Boolean {
        var i = end
        while (i < folded.length && folded[i] == ' ') i++
        for (cur in CURRENCY_SUFFIXES) {
            if (folded.startsWith(cur, i)) {
                val after = folded.getOrNull(i + cur.length)
                if (after == null || !after.isLetter()) return true
            }
        }
        return false
    }

    private fun hasCurrencyPrefix(folded: String, start: Int): Boolean {
        val window = folded.substring(maxOf(0, start - 6), start).trimEnd(' ', ':')
        return window.endsWith("vnd")
    }

    private fun detectTypeByKeywords(folded: String, descRange: IntRange?): TransactionType? {
        val scope = if (descRange == null) folded
        else folded.substring(0, descRange.first) + " " + folded.substring(minOf(folded.length, descRange.last + 1))
        val credit = creditPhrases.any { containsWord(scope, it) }
        val debit = debitPhrases.any { containsWord(scope, it) }
        return when {
            credit && debit -> TransactionType.UNKNOWN
            credit -> TransactionType.CREDIT
            debit -> TransactionType.DEBIT
            else -> null
        }
    }

    private fun containsWord(text: String, phrase: String): Boolean {
        var idx = text.indexOf(phrase)
        while (idx >= 0) {
            val before = text.getOrNull(idx - 1)
            val after = text.getOrNull(idx + phrase.length)
            if ((before == null || !before.isLetter()) && (after == null || !after.isLetter())) return true
            idx = text.indexOf(phrase, idx + 1)
        }
        return false
    }

    private fun findDescriptionRange(folded: String): IntRange? {
        val m = DESC_START.find(folded) ?: return null
        val start = m.range.last + 1
        if (start >= folded.length) return null
        var end = folded.length
        val nl = folded.indexOf('\n', start)
        if (nl >= 0) end = nl
        DESC_END.find(folded, start)?.let { if (it.range.first in start until end) end = it.range.first }
        if (end <= start) return null
        return start until end
    }

    private fun cleanDescription(raw: String): String? {
        val cleaned = raw.trim().trimEnd('.', ';', ',', '|', '-').trim()
        if (cleaned.isEmpty()) return null
        return if (cleaned.length > MAX_DESCRIPTION) cleaned.take(MAX_DESCRIPTION) else cleaned
    }

    private fun findAccount(folded: String, original: String): String? {
        val g = ACCOUNT_REGEX.find(folded)?.groups?.get(2) ?: return null
        return maskAccount(original.substring(g.range.first, g.range.last + 1))
    }

    private fun findTransactionId(folded: String, original: String, descRange: IntRange?): String? {
        for (m in TXID_REGEX.findAll(folded)) {
            if (descRange != null && m.range.first in descRange) continue
            val g = m.groups[2] ?: continue
            val id = original.substring(g.range.first, g.range.last + 1).uppercase()
            if (id.length >= 4) return id
        }
        for (m in FT_REGEX.findAll(folded)) {
            if (descRange != null && m.range.first in descRange) continue
            return original.substring(m.range.first, m.range.last + 1).uppercase()
        }
        return null
    }

    private fun findTransactionTime(folded: String): Long? {
        DATE_THEN_TIME.find(folded)?.let { m ->
            val v = m.groupValues
            return buildTime(v[1], v[2], v[3], v[4], v[5], v[6])
        }
        TIME_THEN_DATE.find(folded)?.let { m ->
            val v = m.groupValues
            return buildTime(v[4], v[5], v[6], v[1], v[2], v[3])
        }
        return null
    }

    private fun buildTime(d: String, mo: String, y: String, h: String, mi: String, s: String): Long? {
        val day = d.toIntOrNull() ?: return null
        val month = mo.toIntOrNull() ?: return null
        var year = y.toIntOrNull() ?: return null
        if (year < 100) year += 2000
        val hour = h.toIntOrNull() ?: return null
        val minute = mi.toIntOrNull() ?: return null
        val second = s.toIntOrNull() ?: 0
        if (day !in 1..31 || month !in 1..12 || hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null
        return runCatching {
            Calendar.getInstance(timeZone).apply {
                isLenient = false
                clear()
                set(year, month - 1, day, hour, minute, second)
            }.timeInMillis
        }.getOrNull()
    }

    companion object {
        private const val MAX_DESCRIPTION = 200
        private const val GAP_CHARS = " \t:=#.(),"

        private val CURRENCY_SUFFIXES = listOf("vnd", "dong", "d")

        private val NUMBER_TOKEN = Regex("[+\\-]?\\d[\\d.,]*")

        private const val OTP_WORDS =
            "otp|smart ?otp|ma xac thuc|ma xac nhan|ma kich hoat|mat khau|password|passcode|verification code|ma bao mat|ma giao dich otp"

        /** Mã 4-8 chữ số đứng riêng (không phải một phần của số tiền như 1.500.000). */
        private const val OTP_CODE = "(?<!\\d)(?<!\\d[.,])\\d{4,8}(?!\\d)(?![.,]\\d)"

        /**
         * OTP = có từ khóa OTP/ mã xác thực đi kèm một mã 4-8 chữ số (trước hoặc sau),
         * hoặc là yêu cầu xác thực giao dịch. Câu cảnh báo kiểu "Khong cung cap OTP cho bat ky ai"
         * (không có mã) trong SMS biến động số dư KHÔNG bị coi là OTP.
         */
        private val OTP_REGEX = Regex(
            "(?<![a-z])($OTP_WORDS)(?![a-z])[^0-9\\n]{0,25}$OTP_CODE" +
                "|$OTP_CODE\\s*(la|is)\\s*(ma\\s*)?($OTP_WORDS)(?![a-z])" +
                "|yeu cau xac thuc|xac thuc giao dich bang|nhap ma (otp|xac thuc)"
        )

        private val DESC_START = Regex(
            "(?<![a-z0-9])(noi dung giao dich|noi dung chuyen khoan|noi dung ck|noi dung|nd ck|ndck|nd gd|nd|dien giai|description|content|remark|loi nhan)(\\s*[:\\-]\\s*)"
        )
        private val DESC_END = Regex(
            "\\s*[.;|]?\\s*(?<![a-z0-9])(so du|sdc|sd|ma gd|ma giao dich|ref|so gd|thoi gian|luc \\d|vao luc)(?![a-z])"
        )

        private val ACCOUNT_REGEX = Regex(
            "(?<![a-z0-9])(so tai khoan|tai khoan|so tk|stk|tk|account|a/c)\\s*[:.]?\\s*(?:[a-z]{2,6}\\s+)?([0-9][0-9x*]{2,}|[x*]+[0-9]{2,}[0-9x*]*)"
        )
        private val TXID_REGEX = Regex(
            "(?<![a-z0-9])(ma giao dich|ma gd|magd|mgd|so gd|ma tham chieu|so tham chieu|ref|trace|so ct|so but toan)\\s*[:.#]?\\s*([a-z0-9](?:[a-z0-9_/\\-]|\\.(?=[a-z0-9]))*[a-z0-9])"
        )
        private val FT_REGEX = Regex("(?<![a-z0-9])ft\\d{6,}[a-z0-9]*")

        private val DATE_THEN_TIME = Regex(
            "(?<!\\d)(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.](\\d{4}|\\d{2})\\s*(?:,|luc|vao luc)?\\s*(\\d{1,2}):(\\d{2})(?::(\\d{2}))?"
        )
        private val TIME_THEN_DATE = Regex(
            "(?<!\\d)(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\s*(?:,|ngay)?\\s*(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.](\\d{4}|\\d{2})"
        )

        /** Cụm từ của tin khuyến mãi, hoàn tiền, tặng thưởng (đã bỏ dấu, chữ thường). */
        private val PROMO_REGEX = Regex(
            "(?<![a-z])(voucher|khuyen mai|uu dai|hoan tien|cashback|duoc tang|qua tang|tang ban|ma giam gia|giam ngay|" +
                "nhan ngay|diem thuong|hoan tra phi|tich diem|coupon|promo)(?![a-z])"
        )

        val DEFAULT_CREDIT_PHRASES = listOf(
            "ghi co", "nhan duoc", "da nhan", "nhan tien", "tien vao", "duoc cong", "cong tien",
            "bien dong tang", "credit", "received"
        )
        val DEFAULT_DEBIT_PHRASES = listOf(
            "ghi no", "bi tru", "tru tien", "tien ra", "debit", "rut tien", "da chuyen", "chuyen di",
            "bien dong giam", "da thanh toan"
        )

        private val KEYWORDS = listOf(
            Keyword("so du kha dung", Role.BALANCE), Keyword("so du cuoi", Role.BALANCE),
            Keyword("so du", Role.BALANCE), Keyword("sd cuoi", Role.BALANCE), Keyword("sdc", Role.BALANCE),
            Keyword("sdkd", Role.BALANCE), Keyword("sd", Role.BALANCE), Keyword("balance", Role.BALANCE),
            Keyword("bal", Role.BALANCE),

            Keyword("so tai khoan", Role.ACCOUNT), Keyword("tai khoan", Role.ACCOUNT), Keyword("so tk", Role.ACCOUNT),
            Keyword("stk", Role.ACCOUNT), Keyword("tk", Role.ACCOUNT), Keyword("account", Role.ACCOUNT),
            Keyword("acc", Role.ACCOUNT), Keyword("a/c", Role.ACCOUNT), Keyword("the", Role.ACCOUNT),

            Keyword("ma giao dich", Role.TXID), Keyword("ma gd", Role.TXID), Keyword("magd", Role.TXID),
            Keyword("mgd", Role.TXID), Keyword("so gd", Role.TXID), Keyword("ma tham chieu", Role.TXID),
            Keyword("so tham chieu", Role.TXID), Keyword("ref", Role.TXID), Keyword("trace", Role.TXID),
            Keyword("so ct", Role.TXID), Keyword("so but toan", Role.TXID),

            Keyword("phi", Role.FEE), Keyword("fee", Role.FEE), Keyword("vat", Role.FEE),

            Keyword("ghi co", Role.AMOUNT_CREDIT), Keyword("nhan duoc", Role.AMOUNT_CREDIT),
            Keyword("da nhan", Role.AMOUNT_CREDIT), Keyword("nhan", Role.AMOUNT_CREDIT),
            Keyword("tang", Role.AMOUNT_CREDIT), Keyword("credit", Role.AMOUNT_CREDIT),
            Keyword("duoc cong", Role.AMOUNT_CREDIT),

            Keyword("ghi no", Role.AMOUNT_DEBIT), Keyword("giam", Role.AMOUNT_DEBIT),
            Keyword("bi tru", Role.AMOUNT_DEBIT), Keyword("tru", Role.AMOUNT_DEBIT),
            Keyword("debit", Role.AMOUNT_DEBIT),

            Keyword("so tien giao dich", Role.AMOUNT), Keyword("so tien gd", Role.AMOUNT),
            Keyword("so tien", Role.AMOUNT), Keyword("st", Role.AMOUNT), Keyword("gd", Role.AMOUNT),
            Keyword("giao dich", Role.AMOUNT), Keyword("ps", Role.AMOUNT), Keyword("phat sinh", Role.AMOUNT),
            Keyword("amount", Role.AMOUNT), Keyword("bien dong", Role.AMOUNT),
            // "Biến động số dư +200.000": the change, not the balance (longer keyword wins over "so du").
            Keyword("bien dong so du", Role.AMOUNT), Keyword("thay doi so du", Role.AMOUNT)
        )

        private val GROUPED = Regex("\\d{1,3}(?:([.,])\\d{3})(?:\\1\\d{3})*")
        private val GROUPED_WITH_DECIMALS = Regex("(\\d{1,3}(?:([.,])\\d{3})(?:\\2\\d{3})*)[.,]\\d{1,2}")
        private val PLAIN = Regex("\\d{1,15}")

        /**
         * Chuyển chuỗi số tiền sang Long. Hỗ trợ: 500000, 500.000, 500,000, 1.500.000, 1,500,000,
         * 500,000.00. Trả về null nếu định dạng không hợp lệ (ví dụ 2.5 hoặc 1.500,000).
         */
        fun parseAmountNumber(text: String): Long? {
            val t = text.trim()
            val digits: String = when {
                PLAIN.matches(t) -> t
                GROUPED.matches(t) -> t.filter { it.isDigit() }
                else -> {
                    val m = GROUPED_WITH_DECIMALS.matchEntire(t) ?: return null
                    val sep = m.groupValues[2]
                    val decimalSep = t[m.groupValues[1].length].toString()
                    if (sep == decimalSep) return null
                    m.groupValues[1].filter { it.isDigit() }
                }
            }
            if (digits.length > 15) return null
            return digits.toLongOrNull()
        }

        private val SPACE_GROUPED = Regex("(?<![\\d.,])\\d{1,3}(?: \\d{3})+(?![\\d.,])")
        private val CURRENCY_AFTER = Regex("^\\s?(vnd|dong|d)(?![a-z])")

        /**
         * Some banks group thousands with spaces ("+1 500 000 VND"). Spaces become dots, but only when the number
         * is clearly money (sign right before or currency right after), so "OTP 123 456" or "TK 1234 567" stay as they are.
         */
        internal fun joinSpaceGroupedAmounts(folded: String): String {
            if (!folded.contains(' ')) return folded
            val sb = StringBuilder(folded)
            for (m in SPACE_GROUPED.findAll(folded)) {
                var i = m.range.first - 1
                if (folded.getOrNull(i) == ' ') i--
                val signed = folded.getOrNull(i) == '+' || folded.getOrNull(i) == '-'
                val currency = CURRENCY_AFTER.containsMatchIn(folded.substring(m.range.last + 1))
                if (!signed && !currency) continue
                for (k in m.range) if (sb[k] == ' ') sb.setCharAt(k, '.')
            }
            return sb.toString()
        }

        /** "+500.000" -> ('+', 500000). */
        fun parseSignedNumber(text: String): Pair<Char?, Long>? {
            val t = text.replace(" ", "")
            val sign = t.firstOrNull()?.takeIf { it == '+' || it == '-' }
            val num = if (sign != null) t.substring(1) else t
            val value = parseAmountNumber(num.trimEnd('.', ',')) ?: return null
            return sign to value
        }

        /** Che số tài khoản: chỉ giữ 4 ký tự cuối. */
        fun maskAccount(raw: String): String {
            val r = raw.trim()
            return if (r.length <= 4) "****$r" else "****" + r.takeLast(4)
        }
    }
}
