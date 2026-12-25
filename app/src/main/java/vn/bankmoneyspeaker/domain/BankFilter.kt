package vn.bankmoneyspeaker.domain

import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.parser.BankCatalog
import vn.bankmoneyspeaker.parser.BankConfig
import vn.bankmoneyspeaker.parser.BankParser
import vn.bankmoneyspeaker.parser.BankParserRegistry

/** Lọc nguồn: chỉ ngân hàng đang theo dõi (AppSettings.monitoredBanks) và nguồn (Notification/SMS) đang bật. Thuần Kotlin. */
object BankFilter {

    /**
     * Registry built for the last list of monitored banks. Building one creates a parser (keywords, custom regex) per bank,
     * so it is done once per change of the bank list, not once per notification.
     */
    @Volatile private var cache: Pair<List<BankConfig>, BankParserRegistry>? = null

    internal fun registryFor(banks: List<BankConfig>): BankParserRegistry {
        val c = cache
        if (c != null && (c.first === banks || c.first == banks)) return c.second
        return BankParserRegistry(banks).also { cache = banks to it }
    }

    /** Trả về parser nếu [origin] (packageName/ SMS sender) thuộc ngân hàng được chọn, ngược lại null. */
    fun findBankParser(settings: AppSettings, source: TransactionSource, origin: String): BankParser? {
        if (source == TransactionSource.NOTIFICATION && !settings.notificationSourceEnabled) return null
        if (source == TransactionSource.SMS && !settings.smsSourceEnabled) return null
        val registry = registryFor(settings.monitoredBanks)
        return when (source) {
            TransactionSource.NOTIFICATION -> registry.forPackage(origin)
            TransactionSource.SMS -> registry.forSmsSender(origin)
        }
    }

    /** Every package of the developer's bank catalog (the app's whole allow-list). */
    private val CATALOG_PACKAGES: Set<String> = BankCatalog.defaults.flatMap { it.packageNames }.map { it.lowercase() }.toSet()

    /**
     * First filter in NotificationListenerService, by package only, before any notification content is read.
     * Settings not loaded yet (app just started): only the developer's bank catalog passes, never other apps.
     */
    fun passesPackageFilter(settings: AppSettings?, packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (settings == null) return pkg in CATALOG_PACKAGES
        if (!settings.notificationSourceEnabled) return false
        return settings.monitoredBanks.any { b -> b.packageNames.any { it.equals(pkg, ignoreCase = true) } }
    }
}
