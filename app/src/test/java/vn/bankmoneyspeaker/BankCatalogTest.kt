package vn.bankmoneyspeaker

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.parser.BankCatalog
import vn.bankmoneyspeaker.parser.BankConfig
import vn.bankmoneyspeaker.parser.InstalledBanks
import vn.bankmoneyspeaker.pos.SpeakerBankBins

/** The developer-controlled bank catalog must stay consistent with the manifest and the POS BIN map. */
class BankCatalogTest {

    private fun manifest(): String {
        val f = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.exists() }
        return f.readText()
    }

    @Test fun every_catalog_package_is_declared_in_manifest_queries() {
        val declared = Regex("<package\\s+android:name=\"([^\"]+)\"").findAll(manifest()).map { it.groupValues[1] }.toSet()
        val catalog = BankCatalog.defaults.flatMap { it.packageNames }.toSet()
        assertEquals("manifest <queries> and BankCatalog must list the same packages", catalog, declared)
    }

    @Test fun catalog_ids_and_packages_are_unique() {
        val ids = BankCatalog.defaults.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        val pkgs = BankCatalog.defaults.flatMap { it.packageNames }
        assertEquals(pkgs.size, pkgs.toSet().size)
    }

    @Test fun every_catalog_bank_can_be_used_for_pos_reconciliation() {
        val mapped = SpeakerBankBins.BIN_TO_BANK_ID.values.toSet()
        BankCatalog.defaults.filterNot { it.id in BankCatalog.WITHOUT_VIETQR_BIN }
            .forEach { assertTrue("${it.id} has no BIN", it.id in mapped) }
        BankCatalog.WITHOUT_VIETQR_BIN.forEach { id -> assertTrue("$id not in catalog", BankCatalog.defaults.any { it.id == id }) }
    }

    @Test fun pos_bins_come_from_official_vietqr_list() {
        val official = Regex("\"bin\":\\s*\"(\\d+)\"").findAll(
            listOf(File("src/main/assets/banks.json"), File("app/src/main/assets/banks.json")).first { it.exists() }.readText()
        ).map { it.groupValues[1] }.toSet()
        SpeakerBankBins.BIN_TO_BANK_ID.keys.forEach { assertTrue("BIN $it not in banks.json", it in official) }
    }

    @Test fun sms_senders_are_not_shared_between_banks() {
        val all = BankCatalog.defaults.flatMap { b -> b.smsSenders.map { vn.bankmoneyspeaker.parser.BankParser.normalizeSender(it) to b.id } }
        val clashes = all.groupBy({ it.first }, { it.second }).filterValues { it.toSet().size > 1 }
        assertTrue("same SMS sender for different banks: $clashes", clashes.isEmpty())
    }

    @Test fun banks_found_on_the_owner_phone_are_in_catalog() {
        // Packages read with `adb shell pm list packages` on the project owner's phone, 20/12/2026.
        val phone = setOf(
            "com.VCB", "com.mbmobile", "vn.com.techcombank.bb.app", "com.vnpay.bidv", "com.vietinbank.ipay",
            "mobile.acb.com.vn", "com.tpb.mb.gprsandroid", "com.vnpay.vpbankonline", "com.vnpay.hdbank",
            "com.msb.digibank.retail", "com.mservice.momotransfer", "com.facebook.katana", "com.shopee.vn"
        )
        val found = InstalledBanks.detect(BankCatalog.defaults) { it in phone }
        assertEquals(BankCatalog.defaults.filter { it.verified }.map { it.id }.toSet(), found)
    }

    @Test fun detection_matches_any_package_of_a_bank() {
        val banks = listOf(BankConfig("x", "X", packageNames = listOf("a.old", "a.new")), BankConfig("y", "Y", packageNames = listOf("b")))
        assertEquals(setOf("x"), InstalledBanks.detect(banks) { it == "a.new" })
        assertTrue(InstalledBanks.detect(banks) { false }.isEmpty())
    }
}
