package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.domain.BankFilter
import vn.bankmoneyspeaker.parser.BankCatalog
import vn.bankmoneyspeaker.parser.BankParserRegistry

/** Chỉ xử lý thông báo / SMS của ngân hàng được người dùng chọn. */
class BankFilterTest {

    /** Developer build, manual selection. */
    private val settings = AppSettings(bankAuto = false, selectedBankIds = setOf("mbbank"), smsSourceEnabled = true)

    @Test
    fun `non bank app notification is ignored`() {
        assertNull(BankFilter.findBankParser(settings, TransactionSource.NOTIFICATION, "com.facebook.orca"))
        assertNull(BankFilter.findBankParser(settings, TransactionSource.NOTIFICATION, "com.zing.zalo"))
    }

    @Test
    fun `bank that is not selected is ignored`() {
        assertNull(BankFilter.findBankParser(settings, TransactionSource.NOTIFICATION, "com.VCB"))
    }

    @Test
    fun `selected bank is processed`() {
        val p = BankFilter.findBankParser(settings, TransactionSource.NOTIFICATION, "com.mbmobile")
        assertNotNull(p)
        assertEquals("mbbank", p!!.bank.id)
    }

    @Test
    fun `notification source disabled ignores everything`() {
        val off = settings.copy(notificationSourceEnabled = false)
        assertNull(BankFilter.findBankParser(off, TransactionSource.NOTIFICATION, "com.mbmobile"))
    }

    @Test
    fun `sms sender filter`() {
        assertNotNull(BankFilter.findBankParser(settings, TransactionSource.SMS, "MBBank"))
        assertNotNull(BankFilter.findBankParser(settings, TransactionSource.SMS, " mb bank "))
        assertNull(BankFilter.findBankParser(settings, TransactionSource.SMS, "+84901234567"))
        assertNull(BankFilter.findBankParser(settings.copy(smsSourceEnabled = false), TransactionSource.SMS, "MBBANK"))
    }

    @Test
    fun `no bank selected means nothing is processed`() {
        val none = AppSettings(bankAuto = false)
        BankCatalog.defaults.flatMap { it.packageNames }.forEach { pkg ->
            assertNull(BankFilter.findBankParser(none, TransactionSource.NOTIFICATION, pkg))
        }
    }

    @Test
    fun `registry lookup`() {
        val reg = BankParserRegistry(BankCatalog.defaults)
        assertEquals("vietcombank", reg.forPackage("com.VCB")?.bank?.id)
        assertNull(reg.forPackage("com.example.game"))
        assertEquals("acb", reg.forBankId("acb")?.bank?.id)
    }

    // ------------------------------------------------ Auto mode (default, customer build)

    @Test
    fun `auto mode follows every catalog bank without manual selection`() {
        val auto = AppSettings(smsSourceEnabled = true)
        BankCatalog.defaults.flatMap { it.packageNames }.forEach { pkg ->
            assertNotNull(pkg, BankFilter.findBankParser(auto, TransactionSource.NOTIFICATION, pkg))
        }
        assertNotNull(BankFilter.findBankParser(auto, TransactionSource.SMS, "Vietcombank"))
        assertNull(BankFilter.findBankParser(auto, TransactionSource.NOTIFICATION, "com.facebook.orca"))
        assertNull(BankFilter.findBankParser(auto, TransactionSource.SMS, "+84901234567"))
    }

    @Test
    fun `auto mode shows only installed banks`() {
        val auto = AppSettings(installedBankIds = setOf("vietcombank", "mbbank"))
        assertEquals(setOf("vietcombank", "mbbank"), auto.selectedBanks.map { it.id }.toSet())
        assertEquals(BankCatalog.defaults.size, auto.monitoredBanks.size)
    }

    @Test
    fun `manual mode ignores installed list`() {
        val manual = AppSettings(bankAuto = false, selectedBankIds = setOf("acb"), installedBankIds = setOf("vietcombank"))
        assertEquals(listOf("acb"), manual.selectedBanks.map { it.id })
        assertEquals(listOf("acb"), manual.monitoredBanks.map { it.id })
    }
}
