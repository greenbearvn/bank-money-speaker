package vn.bankmoneyspeaker.pos

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PIN lưu dạng PBKDF2-HmacSHA256 + salt riêng; không bao giờ lưu PIN gốc. */
object PinHasher {
    private const val ITERATIONS = 60_000
    private const val KEY_BITS = 256
    val PIN_REGEX = Regex("\\d{4,8}")

    fun isValidPin(pin: String) = PIN_REGEX.matches(pin)

    /** Random 8-digit PIN nobody knows: members are stored with it while PIN login is off. */
    fun randomUnusedPin(random: SecureRandom = SecureRandom()): String = (1..8).joinToString("") { random.nextInt(10).toString() }

    fun newSalt(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()

    fun hash(pin: String, salt: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt.hexToBytes(), ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.toHex()
        } finally {
            spec.clearPassword()
        }
    }

    /** So sánh thời gian hằng (không lộ thông tin qua thời gian so sánh). */
    fun verify(pin: String, salt: String, expectedHash: String): Boolean =
        MessageDigest.isEqual(hash(pin, salt).toByteArray(), expectedHash.toByteArray())

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
    private fun String.hexToBytes() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

/** Khoá tạm sau nhiều lần nhập sai PIN (trong bộ nhớ). */
class PinLockout(private val maxAttempts: Int = 5, private val lockMillis: Long = 30_000) {
    private var failures = 0
    private var lockedUntil = 0L

    fun remainingLockMillis(now: Long): Long = (lockedUntil - now).coerceAtLeast(0)

    /** Ghi nhận kết quả; trả về true nếu vừa bị khoá. */
    fun record(success: Boolean, now: Long): Boolean {
        if (success) { failures = 0; return false }
        failures++
        if (failures >= maxAttempts) { failures = 0; lockedUntil = now + lockMillis; return true }
        return false
    }
}
