package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.qr.VietQrBanks
import java.io.File

/** Kiểm tra assets/banks.json đóng gói trong app. */
class VietQrBanksTest {
    private val banks = VietQrBanks.parse(
        listOf("src/main/assets/banks.json", "app/src/main/assets/banks.json").map(::File).first { it.exists() }.readText()
    )

    @Test fun `all bins are 6 digits and unique`() {
        assertTrue(banks.size >= 40)
        banks.forEach { assertTrue("BIN sai: ${it.bin}", Regex("\\d{6}").matches(it.bin)) }
        assertEquals(banks.size, banks.map { it.bin }.toSet().size)
        assertEquals(banks.size, banks.map { it.code.lowercase() }.toSet().size)
        banks.forEach { assertTrue(it.name.isNotBlank() && it.shortName.isNotBlank() && it.code.isNotBlank()) }
    }

    @Test fun `required banks have officially verified bins`() {
        // Đối chiếu https://api.vietqr.io/v2/banks (19/12/2026).
        val expected = mapOf(
            "VCB" to "970436", "BIDV" to "970418", "ICB" to "970415", "VBA" to "970405", "MB" to "970422",
            "TCB" to "970407", "ACB" to "970416", "VPB" to "970432", "TPB" to "970423", "STB" to "970403",
            "HDB" to "970437", "VIB" to "970441", "SHB" to "970443", "MSB" to "970426", "OCB" to "970448",
            "SEAB" to "970440"
        )
        expected.forEach { (code, bin) -> assertEquals(code, bin, banks.first { it.code == code }.bin) }
    }

    @Test fun `search by short name, full name, code and bin`() {
        assertEquals("970436", VietQrBanks.search(banks, "vietcom").first().bin)
        assertEquals("970436", VietQrBanks.search(banks, "VCB").first().bin)
        assertEquals("970436", VietQrBanks.search(banks, "970436").single().bin)
        assertEquals("970405", VietQrBanks.search(banks, "nông nghiệp").first().bin)
        assertEquals("970405", VietQrBanks.search(banks, "nong nghiep").first().bin)
        assertEquals("970422", VietQrBanks.search(banks, "mb bank").first().bin)
        assertEquals(banks.size, VietQrBanks.search(banks, "  ").size)
        assertTrue(VietQrBanks.search(banks, "khong co ngan hang nay").isEmpty())
    }

    @Test fun `prefix matches rank first`() {
        // "acb" khớp đầu mã ACB, nên ACB đứng đầu.
        assertEquals("ACB", VietQrBanks.search(banks, "acb").first().code)
    }
}
