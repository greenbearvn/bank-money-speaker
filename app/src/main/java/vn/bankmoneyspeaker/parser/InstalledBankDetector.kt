package vn.bankmoneyspeaker.parser

import android.content.Context
import android.content.pm.PackageManager

/**
 * Finds which catalog bank apps are installed. Only packages declared in AndroidManifest `<queries>` are visible
 * on Android 11+, so the catalog and the manifest must stay in sync (BankCatalogTest).
 */
class InstalledBankDetector(context: Context) {
    private val pm: PackageManager = context.applicationContext.packageManager

    fun detect(banks: List<BankConfig>): Set<String> = InstalledBanks.detect(banks) { pkg -> isInstalled(pkg) }

    private fun isInstalled(pkg: String): Boolean = try {
        pm.getPackageInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}

/** Pure part of the detection (unit-tested). */
object InstalledBanks {
    fun detect(banks: List<BankConfig>, isInstalled: (String) -> Boolean): Set<String> =
        banks.filter { b -> b.packageNames.any(isInstalled) }.map { it.id }.toSet()
}
