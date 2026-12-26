package vn.bankmoneyspeaker

import java.security.SecureRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.auth.LoginLock
import vn.bankmoneyspeaker.auth.OtpChallenge
import vn.bankmoneyspeaker.auth.OtpPurpose
import vn.bankmoneyspeaker.auth.OtpResult
import vn.bankmoneyspeaker.auth.OtpRules
import vn.bankmoneyspeaker.auth.PasswordHasher
import vn.bankmoneyspeaker.auth.PasswordRules
import vn.bankmoneyspeaker.auth.PhoneNumbers

class AuthLogicTest {
    @Test fun phone_numbers() {
        assertEquals("+84912345678", PhoneNumbers.normalize("0912 345 678"))
        assertEquals("+84912345678", PhoneNumbers.normalize("+84 912 345 678"))
        assertEquals("+84912345678", PhoneNumbers.normalize("84912345678"))
        assertEquals("+84912345678", PhoneNumbers.normalize("912345678"))
        assertEquals("+84387654321", PhoneNumbers.normalize("0387.654.321"))
        assertNull(PhoneNumbers.normalize("0212345678"))   // landline prefix
        assertNull(PhoneNumbers.normalize("09123"))
        assertNull(PhoneNumbers.normalize("+1 912345678"))
        assertNull(PhoneNumbers.normalize(""))
        assertEquals("****** 5678", PhoneNumbers.mask("+84912345678"))
        assertEquals("0912 345 678", PhoneNumbers.display("+84912345678"))
    }

    @Test fun password_hashing() {
        assertTrue(PasswordRules.ok("12345678")); assertFalse(PasswordRules.ok("1234567"))
        val salt = PasswordHasher.newSalt()
        val h = PasswordHasher.hash("mat-khau-1", salt, 1000)
        assertEquals(64, h.length)
        assertTrue(PasswordHasher.verify("mat-khau-1", salt, h, 1000))
        assertFalse(PasswordHasher.verify("mat-khau-2", salt, h, 1000))
        assertNotEquals(h, PasswordHasher.hash("mat-khau-1", PasswordHasher.newSalt(), 1000)) // salted
        assertFalse(h.contains("mat-khau"))
    }

    @Test fun otp_rules() {
        val c = OtpChallenge.create("+84912345678", OtpPurpose.REGISTER, 1_000, SecureRandom())
        assertEquals(6, c.code.length)
        assertEquals(OtpResult.Ok, OtpRules.check(c, c.code, 2_000).first)
        assertEquals(OtpResult.Incomplete, OtpRules.check(c, "12", 2_000).first)
        val wrong = if (c.code == "000000") "111111" else "000000"
        val (r1, c1) = OtpRules.check(c, wrong, 2_000)
        assertEquals(OtpResult.Wrong(4), r1)
        var cur = c1
        repeat(3) { cur = OtpRules.check(cur, wrong, 2_000).second }
        assertEquals(OtpResult.TooManyAttempts, OtpRules.check(cur, wrong, 2_000).first)
        assertEquals(OtpResult.TooManyAttempts, OtpRules.check(cur.copy(attempts = 5), c.code, 2_000).first)
        assertEquals(OtpResult.Expired, OtpRules.check(c, c.code, 1_000 + OtpChallenge.TTL_MS + 1).first)
        assertEquals(45, c.secondsUntilResend(1_000))
        assertEquals(0, c.secondsUntilResend(1_000 + 45_000))
    }

    @Test fun login_lock() {
        assertEquals(0, LoginLock.lockedFor(4, 0, 1_000))
        assertEquals(60, LoginLock.lockedFor(5, 1_000, 1_000))
        assertEquals(0, LoginLock.lockedFor(5, 1_000, 61_000))
    }

    @Test fun setup_progress() {
        val p = vn.bankmoneyspeaker.auth.SetupProgress(permission = false, banks = false, sound = false)
        assertEquals(vn.bankmoneyspeaker.auth.SetupStep.PERMISSION, p.current)
        assertEquals("Bước 1/3", p.badge)
        val p2 = p.copy(permission = true)
        assertEquals("Bước 2/3", p2.badge)
        // A step done out of order does not skip an earlier one.
        assertEquals(vn.bankmoneyspeaker.auth.SetupStep.PERMISSION, p.copy(sound = true).current)
        val all = vn.bankmoneyspeaker.auth.SetupProgress(true, true, true)
        assertTrue(all.complete)
        assertEquals("Đã xong 3/3", all.badge)
        assertFalse(vn.bankmoneyspeaker.auth.Account("+84900000001", "A", "s", "h", createdAt = 0).setupDone)
    }
}
