package vn.bankmoneyspeaker.auth

import java.security.SecureRandom
import java.security.spec.KeySpec
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.serialization.Serializable

/** Pure account logic (no Android), unit tested in AuthLogicTest. docs/AUTH_DESIGN.md. */

/** Vietnamese mobile numbers: "0912 345 678", "+84912345678", "84912345678" → "+84912345678". */
object PhoneNumbers {
    /** 9 digits after the country code, first digit 3, 5, 7, 8 or 9 (mobile ranges). */
    fun normalize(input: String): String? {
        var d = input.filter { it.isDigit() }
        if (input.trim().startsWith("+")) { if (!d.startsWith("84")) return null; d = d.removePrefix("84") }
        else if (d.startsWith("84") && d.length == 11) d = d.removePrefix("84")
        else if (d.startsWith("0")) d = d.removePrefix("0")
        return if (d.length == 9 && d[0] in "35789") "+84$d" else null
    }

    fun isValid(input: String) = normalize(input) != null

    /** "+84912346789" → "****** 6789" (screens never show the whole number). */
    fun mask(normalized: String): String = "****** " + normalized.takeLast(4)

    /** "+84912345678" → "0912 345 678". */
    fun display(normalized: String): String {
        val local = "0" + normalized.removePrefix("+84")
        return if (local.length == 10) "${local.substring(0, 4)} ${local.substring(4, 7)} ${local.substring(7)}" else local
    }
}

/** Password rules of the design: at least 8 characters. */
object PasswordRules {
    const val MIN_LENGTH = 8
    fun ok(p: String) = p.length >= MIN_LENGTH
}

/** PBKDF2-HMAC-SHA256 with a random 16-byte salt; only the hash is stored. */
object PasswordHasher {
    private const val ITERATIONS = 120_000
    private const val BITS = 256

    fun newSalt(random: SecureRandom = SecureRandom()): String = ByteArray(16).also(random::nextBytes).toHex()

    fun hash(password: String, saltHex: String, iterations: Int = ITERATIONS): String {
        val spec: KeySpec = PBEKeySpec(password.toCharArray(), saltHex.fromHex(), iterations, BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.toHex()
    }

    /** Constant-time compare. */
    fun verify(password: String, saltHex: String, hashHex: String, iterations: Int = ITERATIONS): Boolean {
        val a = hash(password, saltHex, iterations)
        if (a.length != hashHex.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor hashHex[i].code)
        return diff == 0
    }

    const val DEFAULT_ITERATIONS = ITERATIONS

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
    private fun String.fromHex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

@Serializable
data class Account(
    val phone: String,
    val name: String,
    val salt: String,
    val hash: String,
    val iterations: Int = PasswordHasher.DEFAULT_ITERATIONS,
    val createdAt: Long,
    val admin: Boolean = false,
    /** "Thiết lập loa báo tiền" finished (new accounts are sent to the setup screen until then). */
    val setupDone: Boolean = false
)

/** The 3 steps of "Thiết lập loa báo tiền" (docs/AUTH_DESIGN.md). */
enum class SetupStep(val title: String) { PERMISSION("Cho phép nhận thông báo"), BANKS("Chọn ngân hàng"), SOUND("Thử âm thanh") }

data class SetupProgress(val permission: Boolean, val banks: Boolean, val sound: Boolean) {
    fun done(s: SetupStep) = when (s) { SetupStep.PERMISSION -> permission; SetupStep.BANKS -> banks; SetupStep.SOUND -> sound }

    /** First step not done yet (null = all done). */
    val current: SetupStep? get() = SetupStep.entries.firstOrNull { !done(it) }

    /** "Bước 2/3"; "Đã xong 3/3" when finished. */
    val badge: String get() = current?.let { "Bước ${it.ordinal + 1}/3" } ?: "Đã xong 3/3"

    val complete: Boolean get() = current == null
}

/** Why the OTP was asked for. */
enum class OtpPurpose { REGISTER, RESET }

/** One-time code: 6 digits, valid [TTL_MS], at most [MAX_ATTEMPTS] tries, resend after [RESEND_MS]. */
data class OtpChallenge(val phone: String, val purpose: OtpPurpose, val code: String, val sentAt: Long, val attempts: Int = 0) {
    companion object {
        const val TTL_MS = 5 * 60_000L
        const val RESEND_MS = 45_000L
        const val MAX_ATTEMPTS = 5

        fun create(phone: String, purpose: OtpPurpose, now: Long, random: SecureRandom = SecureRandom()) =
            OtpChallenge(phone, purpose, "%06d".format(random.nextInt(1_000_000)), now)
    }

    fun secondsUntilResend(now: Long): Int = ((sentAt + RESEND_MS - now + 999) / 1000).toInt().coerceAtLeast(0)
}

sealed interface OtpResult {
    data object Ok : OtpResult
    data class Wrong(val attemptsLeft: Int) : OtpResult
    data object Expired : OtpResult
    data object TooManyAttempts : OtpResult
    data object Incomplete : OtpResult
}

object OtpRules {
    fun check(c: OtpChallenge, input: String, now: Long): Pair<OtpResult, OtpChallenge> {
        if (input.length != 6 || !input.all { it.isDigit() }) return OtpResult.Incomplete to c
        if (c.attempts >= OtpChallenge.MAX_ATTEMPTS) return OtpResult.TooManyAttempts to c
        if (now - c.sentAt > OtpChallenge.TTL_MS) return OtpResult.Expired to c
        if (input == c.code) return OtpResult.Ok to c
        val next = c.copy(attempts = c.attempts + 1)
        val left = OtpChallenge.MAX_ATTEMPTS - next.attempts
        return (if (left <= 0) OtpResult.TooManyAttempts else OtpResult.Wrong(left)) to next
    }
}

/** Login lock after repeated wrong passwords (per phone). */
object LoginLock {
    const val MAX_FAILS = 5
    const val LOCK_MS = 60_000L

    /** Seconds still locked, 0 when free. */
    fun lockedFor(fails: Int, lastFailAt: Long, now: Long): Int =
        if (fails < MAX_FAILS) 0 else ((lastFailAt + LOCK_MS - now + 999) / 1000).toInt().coerceAtLeast(0)
}
