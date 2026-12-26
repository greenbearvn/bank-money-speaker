package vn.bankmoneyspeaker.ui

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import vn.bankmoneyspeaker.ui.theme.ThemeMode
import vn.bankmoneyspeaker.ui.theme.ThemeSchedule
import vn.bankmoneyspeaker.ui.theme.rememberIsDark
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.vectorResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import vn.bankmoneyspeaker.ui.pos.PosNav
import vn.bankmoneyspeaker.data.roleEnum
import vn.bankmoneyspeaker.pos.Role
import vn.bankmoneyspeaker.ui.cashflow.CashFlowNav
import vn.bankmoneyspeaker.ui.cashflow.CashFlowScreen
import vn.bankmoneyspeaker.ui.cashflow.CashFlowViewModel
import vn.bankmoneyspeaker.ui.cashflow.OwnerOnly
import vn.bankmoneyspeaker.ui.cashflow.OverviewReportScreen
import vn.bankmoneyspeaker.ui.cashflow.ReportNav
import vn.bankmoneyspeaker.ui.cashflow.ReportsHomeScreen
import vn.bankmoneyspeaker.ui.cashflow.TimelineReportScreen
import vn.bankmoneyspeaker.ui.cashflow.UnclassifiedScreen
import vn.bankmoneyspeaker.ui.cashflow.BusinessCashFlowScreen
import vn.bankmoneyspeaker.ui.cashflow.ComparisonReportScreen
import vn.bankmoneyspeaker.ui.cashflow.ExpenseReportScreen
import vn.bankmoneyspeaker.ui.cashflow.ExpenseCategoryScreen
import vn.bankmoneyspeaker.ui.cashflow.SupplierPurchaseReportScreen
import vn.bankmoneyspeaker.ui.cashflow.SupplierPurchaseDetailScreen
import vn.bankmoneyspeaker.pos.Permission
import vn.bankmoneyspeaker.pos.Rbac
import vn.bankmoneyspeaker.ui.cashflow.PurchaseDetailScreen
import vn.bankmoneyspeaker.ui.cashflow.PurchasesScreen
import vn.bankmoneyspeaker.ui.cashflow.SuppliersScreen
import vn.bankmoneyspeaker.ui.pos.PosViewModel
import vn.bankmoneyspeaker.ui.pos.PosRootScreen
import vn.bankmoneyspeaker.ui.pos.PosSessionScreen
import vn.bankmoneyspeaker.ui.pos.PosOrderScreen
import vn.bankmoneyspeaker.ui.pos.PosOrderDisplayScreen
import vn.bankmoneyspeaker.ui.pos.PosExceptionsScreen
import vn.bankmoneyspeaker.ui.pos.PosTxScreen
import vn.bankmoneyspeaker.ui.pos.PosAccountsScreen
import vn.bankmoneyspeaker.ui.pos.PosUsersScreen
import vn.bankmoneyspeaker.ui.pos.PosAuditScreen
import vn.bankmoneyspeaker.ui.pos.PosUnclassifiedScreen
import vn.bankmoneyspeaker.ui.pos.PosQrSettingsScreen
import vn.bankmoneyspeaker.ui.pos.PosMyAccountScreen
import vn.bankmoneyspeaker.ui.qr.BankPickerScreen
import vn.bankmoneyspeaker.ui.qr.QrDetailScreen
import vn.bankmoneyspeaker.ui.qr.QrEditScreen
import vn.bankmoneyspeaker.ui.qr.QrDisplayScreen
import vn.bankmoneyspeaker.ui.qr.QrAccountBookScreen
import vn.bankmoneyspeaker.ui.qr.QrHistoryScreen
import vn.bankmoneyspeaker.ui.qr.QrCreateScreen
import vn.bankmoneyspeaker.ui.qr.QrAccountEditScreen
import vn.bankmoneyspeaker.ui.qr.QrViewModel
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable as navComposable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.compose.animation.AnimatedContentScope
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.ui.history.HistoryScreen
import vn.bankmoneyspeaker.ui.home.HomeScreen
import vn.bankmoneyspeaker.ui.home.HomeNav
import vn.bankmoneyspeaker.ui.common.AppBottomBar
import vn.bankmoneyspeaker.ui.common.BarItem
import vn.bankmoneyspeaker.ui.settings.SettingsScreen
import vn.bankmoneyspeaker.ui.test.TestScreen
import vn.bankmoneyspeaker.ui.theme.BankMoneySpeakerTheme

/** Activity chỉ dựng UI + điều hướng. Toàn bộ logic nằm ở ViewModel / Repository / Service. */
class MainActivity : ComponentActivity() {

    private val tts get() = (application as BankMoneySpeakerApp).container.tts

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by (application as BankMoneySpeakerApp).container.settingsSnapshot.collectAsState()
            val s = settings
            val dark = rememberIsDark(
                ThemeMode.fromName(s?.themeMode),
                s?.darkStart ?: ThemeSchedule.DEFAULT_DARK_START,
                s?.darkEnd ?: ThemeSchedule.DEFAULT_DARK_END
            )
            // Icon thanh trạng thái / điều hướng theo giao diện của app, không theo hệ thống.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            BankMoneySpeakerTheme(darkTheme = dark, dynamicColor = s?.dynamicColor ?: false) {
                // Account gate (docs/AUTH_DESIGN.md): the speaker keeps working in the background either way.
                val authVm: vn.bankmoneyspeaker.ui.auth.AuthViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                val session by authVm.session.collectAsState()
                val welcome by authVm.welcome.collectAsState()
                val setupSkipped by authVm.setupSkipped.collectAsState()
                when {
                    session is vn.bankmoneyspeaker.auth.Session.Loading ->
                        androidx.compose.foundation.layout.Box(
                            androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surface))
                    session !is vn.bankmoneyspeaker.auth.Session.LoggedIn || welcome -> vn.bankmoneyspeaker.ui.auth.AuthFlow(authVm, welcome)
                    // New account (or setup not finished yet): "Thiết lập loa báo tiền" first.
                    !(session as vn.bankmoneyspeaker.auth.Session.LoggedIn).account.setupDone && !setupSkipped ->
                        vn.bankmoneyspeaker.ui.auth.SetupScreen(authVm)
                    else -> AppRoot()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        tts.acquire()
    }

    override fun onStop() {
        tts.release()
        super.onStop()
    }
}

private enum class Destination(val route: String, @StringRes val label: Int, val icon: @Composable () -> ImageVector) {
    // Order of the bottom bar: the design's Trang chủ, Lịch sử, QR (raised, middle), then Bán hàng, Kiểm thử, Cài đặt.
    HOME("home", R.string.nav_home, { Icons.Filled.Home }),
    HISTORY("history", R.string.nav_history, { ImageVector.vectorResource(R.drawable.ic_history) }),
    QR("qr", R.string.nav_qr, { ImageVector.vectorResource(R.drawable.ic_qr) }),
    POS("pos", R.string.nav_pos, { ImageVector.vectorResource(R.drawable.ic_pos) }),
    TEST("test", R.string.nav_test, { Icons.Filled.Build }),
    SETTINGS("settings", R.string.nav_settings, { ImageVector.vectorResource(R.drawable.ic_settings_gear) })
}

/** Màn con của menu QR (có nút quay lại). */
private object QrRoutes {
    const val BANKS = "qr/banks"
    const val DETAIL = "qr/detail/{id}"
    const val HISTORY = "qr/history"
    const val FAVORITES = "qr/accounts"
    const val EDIT_ACCOUNT = "qr/accounts/edit"
    /** Redesigned QR screens draw their own header (design "Tạo QR thanh toán"). */
    const val EDIT = "qr/edit/{id}"
    fun edit(id: Long) = "qr/edit/$id"
    val OWN_HEADER = setOf("qr", BANKS, HISTORY, FAVORITES, EDIT_ACCOUNT, "qr/detail/{id}", EDIT)
    const val DISPLAY = "qr/display/{id}"
    fun display(id: Long) = "qr/display/$id"
    fun detail(id: Long) = "qr/detail/$id"
    fun title(route: String?): String? = when (route) {
        "qr" -> "Tạo QR chuyển khoản"
        BANKS -> "Chọn ngân hàng"
        DETAIL -> "Mã QR"
        HISTORY -> "Lịch sử QR"
        FAVORITES -> "Sổ tài khoản"
        else -> null
    }
}

/** Màn con của menu Bán hàng. */
private object PosRoutes {
    const val SESSION = "pos/session/{id}"
    const val ORDER = "pos/order/{id}"
    const val DISPLAY = "pos/display/{id}"
    const val EXCEPTIONS = "pos/exceptions"
    const val TX = "pos/tx/{id}"
    const val ACCOUNTS = "pos/accounts"
    const val USERS = "pos/users"
    const val AUDIT = "pos/audit"
    const val CASHFLOW = "pos/cashflow"
    const val UNCLASSIFIED = "pos/unclassified"
    const val QR_SETTINGS = "pos/qr-settings"
    const val MY_ACCOUNT = "pos/account"
    /** Redesigned POS screens draw their own header (design "Bán hàng"). */
    const val SESSIONS = "pos/sessions"
    const val ARCHIVE = "pos/archive"
    const val ARCHIVE_SETTINGS = "pos/archive-settings"
    val OWN_HEADER = setOf(EXCEPTIONS, UNCLASSIFIED, QR_SETTINGS, MY_ACCOUNT, ORDER, SESSIONS, ARCHIVE, ARCHIVE_SETTINGS)
    const val REPORTS = "pos/reports"
    const val REPORT_OVERVIEW = "pos/reports/overview"
    const val REPORT_TIMELINE = "pos/reports/timeline"
    const val REPORT_SUPPLIERS = "pos/reports/suppliers"
    const val REPORT_EXPENSES = "pos/reports/expenses"
    const val REPORT_EXPENSE = "pos/reports/expense/{category}"
    const val REPORT_PERSONAL = "pos/reports/personal"
    const val REPORT_UNCLASSIFIED = "pos/reports/unclassified"
    const val REPORT_BUSINESS = "pos/reports/business"
    const val REPORT_COMPARE = "pos/reports/compare"
    const val REPORT_PERSONAL_ITEM = "pos/reports/personal/{category}"
    const val REPORT_SUPPLIER = "pos/reports/supplier/{id}"
    const val SUPPLIERS = "pos/suppliers"
    const val PURCHASES = "pos/purchases"
    const val PURCHASE = "pos/purchase/{id}"
    fun title(route: String?): String? = when (route) {
        CASHFLOW -> "Thu chi"
        REPORTS -> "Báo cáo"
        REPORT_OVERVIEW -> "Tổng quan"
        REPORT_TIMELINE -> "Dòng tiền theo thời gian"
        REPORT_SUPPLIERS -> "Nhập hàng theo nhà cung cấp"
        REPORT_EXPENSES -> "Chi phí kinh doanh"
        REPORT_EXPENSE -> "Giao dịch chi phí"
        REPORT_PERSONAL -> "Chi tiêu cá nhân"
        REPORT_UNCLASSIFIED -> "Giao dịch chưa phân loại"
        REPORT_BUSINESS -> "Dòng tiền kinh doanh"
        REPORT_COMPARE -> "So sánh kỳ"
        REPORT_PERSONAL_ITEM -> "Giao dịch chi tiêu cá nhân"
        REPORT_SUPPLIER -> "Nhập hàng của nhà cung cấp"
        SUPPLIERS -> "Nhà cung cấp"
        PURCHASES -> "Đơn nhập hàng"
        PURCHASE -> "Đơn nhập hàng"
        "pos" -> "Bán hàng"
        SESSION -> "Phiên bán hàng"
        ORDER -> "Đơn hàng"
        EXCEPTIONS -> "Giao dịch đối soát"
        TX -> "Giao dịch"
        ACCOUNTS -> "Tài khoản nhận tiền"
        USERS -> "Người dùng"
        AUDIT -> "Nhật ký thao tác"
        else -> null
    }
}

/**
 * Every screen sits on an opaque background, so the sliding transitions (NavMotion) never show two screens through each
 * other.
 */
private fun NavGraphBuilder.composable(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit
) = navComposable(route, arguments = arguments) { entry ->
    val scope = this
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)
    ) { scope.content(entry) }
}

/** Bottom-bar tab (index) a route belongs to, for the screen transitions (NavMotion). */
private fun tabOf(route: String?): Int? {
    if (route == null) return null
    Destination.entries.indexOfFirst { it.route == route }.takeIf { it >= 0 }?.let { return it }
    val d = when {
        route.startsWith("qr/") -> Destination.QR
        route.startsWith("pos/") -> Destination.POS
        route.startsWith("settings/") -> Destination.SETTINGS
        route.startsWith("history/") -> Destination.HISTORY
        else -> null
    }
    return d?.let { Destination.entries.indexOf(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppRoot() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val current = Destination.entries.firstOrNull { it.route == currentRoute }
        ?: when {
            currentRoute?.startsWith("qr/") == true -> Destination.QR
            currentRoute?.startsWith("pos/") == true -> Destination.POS
            currentRoute?.startsWith("settings/") == true -> Destination.SETTINGS
            currentRoute?.startsWith("history/") == true -> Destination.HISTORY
            else -> Destination.HOME
        }
    val isQrSub = currentRoute?.startsWith("qr/") == true || currentRoute?.startsWith("pos/") == true
    // Màn hiển thị cho khách: toàn màn hình, không thanh trên / dưới.
    val fullscreen = currentRoute == QrRoutes.DISPLAY || currentRoute == PosRoutes.DISPLAY
    val posVm: PosViewModel = viewModel()
    fun go(route: String) = navController.navigate(route)
    val posNav = PosNav(
        session = { go("pos/session/$it") }, order = { go("pos/order/$it") }, display = { go("pos/display/$it") },
        exceptions = { go(PosRoutes.EXCEPTIONS) }, tx = { go("pos/tx/$it") }, accounts = { go(PosRoutes.ACCOUNTS) },
        users = { go(PosRoutes.USERS) }, audit = { go(PosRoutes.AUDIT) }, back = { navController.popBackStack() },
        cashFlow = { go(PosRoutes.CASHFLOW) }, reports = { go(PosRoutes.REPORTS) },
        unclassified = { go(PosRoutes.UNCLASSIFIED) }, qrSettings = { go(PosRoutes.QR_SETTINGS) }, myAccount = { go(PosRoutes.MY_ACCOUNT) },
        sessions = { go(PosRoutes.SESSIONS) }, archive = { go(PosRoutes.ARCHIVE) }, archiveSettings = { go(PosRoutes.ARCHIVE_SETTINGS) }
    )
    val cashVm: CashFlowViewModel = viewModel()
    val cashNav = CashFlowNav(suppliers = { go(PosRoutes.SUPPLIERS) }, purchases = { go(PosRoutes.PURCHASES) },
        purchase = { go("pos/purchase/$it") })
    val posUser by posVm.currentUser.collectAsState()
    val isOwner = posUser?.roleEnum == Role.OWNER
    val canReports = posUser?.roleEnum?.let { Rbac.can(it, Permission.VIEW_REPORTS) } == true
    val reportNav = ReportNav(business = { go(PosRoutes.REPORT_BUSINESS) }, compare = { go(PosRoutes.REPORT_COMPARE) }, overview = { go(PosRoutes.REPORT_OVERVIEW) }, timeline = { go(PosRoutes.REPORT_TIMELINE) },
        suppliers = { go(PosRoutes.REPORT_SUPPLIERS) }, supplier = { go("pos/reports/supplier/$it") },
        expenses = { go(PosRoutes.REPORT_EXPENSES) }, expenseCategory = { go("pos/reports/expense/$it") },
        personal = { go(PosRoutes.REPORT_PERSONAL) }, personalCategory = { go("pos/reports/personal/$it") }, unclassified = { go(PosRoutes.REPORT_UNCLASSIFIED) },
        cashFlow = { go(PosRoutes.CASHFLOW) }, purchases = { go(PosRoutes.PURCHASES) })
    // Một ViewModel cho cả menu QR (form giữ nguyên khi sang màn chọn ngân hàng / lịch sử).
    val qrVm: QrViewModel = viewModel()

    Scaffold(
        topBar = {
            // Home draws its own header (design "Bold Smart POS"), so no app bar there.
            // Home and the settings screens draw their own headers (design), so no app bar there.
            if (!fullscreen && currentRoute != Destination.HOME.route && currentRoute?.startsWith("settings") != true &&
                currentRoute?.startsWith("history") != true && currentRoute != Destination.POS.route &&
                currentRoute !in PosRoutes.OWN_HEADER && currentRoute !in QrRoutes.OWN_HEADER) CenterAlignedTopAppBar(
                title = {
                    Text(
                        QrRoutes.title(currentRoute) ?: PosRoutes.title(currentRoute)
                            ?: if (current == Destination.HOME) stringResource(R.string.app_name) else stringResource(current.label)
                    )
                },
                navigationIcon = {
                    if (isQrSub) IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                }
            )
        },
        bottomBar = {
            if (!fullscreen) {
                val items = Destination.entries.map { d ->
                    BarItem(d.route, if (d == Destination.QR) stringResource(R.string.nav_qr_tab) else stringResource(d.label), d.icon(),
                        raised = d == Destination.QR)
                }
                AppBottomBar(items, current.route) { item ->
                    navController.navigate(item.key) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destination.HOME.route,
            modifier = if (fullscreen) Modifier else Modifier.padding(padding),
            enterTransition = vn.bankmoneyspeaker.ui.common.NavMotion.enter(::tabOf),
            exitTransition = vn.bankmoneyspeaker.ui.common.NavMotion.exit(::tabOf),
            popEnterTransition = vn.bankmoneyspeaker.ui.common.NavMotion.popEnter(::tabOf),
            popExitTransition = vn.bankmoneyspeaker.ui.common.NavMotion.popExit(::tabOf)
        ) {
            composable(Destination.HOME.route) {
                fun tab(route: String) = navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                HomeScreen(HomeNav(
                    history = { tab(Destination.HISTORY.route) },
                    qr = { tab(Destination.QR.route) },
                    // Reports are owner-only: not logged in as owner -> the Bán hàng tab, which asks for the PIN.
                    reports = { tab(Destination.POS.route); if (canReports) navController.navigate(PosRoutes.REPORTS) },
                    settings = { tab(Destination.SETTINGS.route) }
                ))
            }
            composable(Destination.HISTORY.route) {
                HistoryScreen(onSearch = { navController.navigate(vn.bankmoneyspeaker.ui.history.HistoryRoutes.SEARCH) })
            }
            composable(vn.bankmoneyspeaker.ui.history.HistoryRoutes.SEARCH) {
                vn.bankmoneyspeaker.ui.history.HistorySearchScreen(onBack = { navController.popBackStack() })
            }
            composable(Destination.TEST.route) { TestScreen() }
            run {
                val settingsNav = vn.bankmoneyspeaker.ui.settings.SettingsNav(
                    open = { navController.navigate(it) },
                    back = { navController.popBackStack() },
                    history = {
                        navController.navigate(Destination.HISTORY.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    }
                )
                composable(Destination.SETTINGS.route) { SettingsScreen(settingsNav) }
                composable(vn.bankmoneyspeaker.ui.settings.SettingsRoutes.SOURCE) { vn.bankmoneyspeaker.ui.settings.SourceScreen(settingsNav) }
                composable(vn.bankmoneyspeaker.ui.settings.SettingsRoutes.VOICE) { vn.bankmoneyspeaker.ui.settings.VoiceScreen(settingsNav) }
                composable(vn.bankmoneyspeaker.ui.settings.SettingsRoutes.TEMPLATES) { vn.bankmoneyspeaker.ui.settings.TemplatesScreen(settingsNav) }
                composable(vn.bankmoneyspeaker.ui.settings.SettingsRoutes.BLUETOOTH) { vn.bankmoneyspeaker.ui.settings.BluetoothScreen(settingsNav) }
                composable(vn.bankmoneyspeaker.ui.settings.SettingsRoutes.QUIET) { vn.bankmoneyspeaker.ui.settings.QuietScreen(settingsNav) }
                composable(vn.bankmoneyspeaker.ui.settings.SettingsRoutes.THEME) { vn.bankmoneyspeaker.ui.settings.ThemeScreen(settingsNav) }
                composable(vn.bankmoneyspeaker.ui.settings.SettingsRoutes.DATA) { vn.bankmoneyspeaker.ui.settings.DataScreen(settingsNav) }
            }

            composable(Destination.QR.route) {
                QrCreateScreen(
                    vm = qrVm,
                    onHistory = { navController.navigate(QrRoutes.HISTORY) },
                    onCreated = { id -> navController.navigate(QrRoutes.detail(id)) },
                    onAddAccount = { qrVm.startAddAccount(); navController.navigate(QrRoutes.EDIT_ACCOUNT) },
                    onManageAccounts = { navController.navigate(QrRoutes.FAVORITES) }
                )
            }
            composable(QrRoutes.BANKS) { BankPickerScreen(qrVm, onBack = { navController.popBackStack() }) }
            composable(QrRoutes.EDIT_ACCOUNT) {
                QrAccountEditScreen(qrVm, onBack = { navController.popBackStack() }, onPickBank = { navController.navigate(QrRoutes.BANKS) })
            }
            composable(QrRoutes.DETAIL, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                QrDetailScreen(qrVm, id,
                    onBack = { navController.popBackStack() },
                    onDisplay = { navController.navigate(QrRoutes.display(id)) },
                    onEdit = { navController.navigate(QrRoutes.edit(id)) },
                    onNewQr = { navController.popBackStack(Destination.QR.route, inclusive = false) },
                    onBook = { navController.navigate(QrRoutes.FAVORITES) })
            }
            composable(QrRoutes.EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                QrEditScreen(qrVm, entry.arguments?.getLong("id") ?: 0L, onBack = { navController.popBackStack() })
            }
            composable(QrRoutes.DISPLAY, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                QrDisplayScreen(qrVm, entry.arguments?.getLong("id") ?: 0L, onClose = { navController.popBackStack() })
            }
            composable(QrRoutes.HISTORY) {
                QrHistoryScreen(qrVm, onBack = { navController.popBackStack() },
                    onOpen = { id -> navController.navigate(QrRoutes.detail(id)) },
                    onReuse = { navController.popBackStack(Destination.QR.route, inclusive = false) })
            }
            composable(Destination.POS.route) { PosRootScreen(posVm, posNav) }
            val idArg = listOf(navArgument("id") { type = NavType.LongType })
            composable(PosRoutes.SESSION, arguments = idArg) { e -> PosSessionScreen(posVm, e.arguments?.getLong("id") ?: 0L, posNav) }
            composable(PosRoutes.ORDER, arguments = idArg) { e -> PosOrderScreen(posVm, e.arguments?.getLong("id") ?: 0L, posNav) }
            composable(PosRoutes.DISPLAY, arguments = idArg) { e ->
                PosOrderDisplayScreen(posVm, e.arguments?.getLong("id") ?: 0L, onClose = { navController.popBackStack() },
                    onNext = { next -> navController.navigate("pos/display/$next") { popUpTo(PosRoutes.DISPLAY) { inclusive = true } } })
            }
            composable(PosRoutes.EXCEPTIONS) { PosExceptionsScreen(posVm, posNav) }
            composable(PosRoutes.UNCLASSIFIED) { OwnerOnly(isOwner) { PosUnclassifiedScreen(posVm, cashVm, posNav) } }
            composable(PosRoutes.QR_SETTINGS) { PosQrSettingsScreen(posVm, posNav) }
            composable(PosRoutes.MY_ACCOUNT) { PosMyAccountScreen(posVm, posNav) }
            composable(PosRoutes.SESSIONS) { vn.bankmoneyspeaker.ui.pos.PosSessionsScreen(posVm, posNav) }
            composable(PosRoutes.ARCHIVE) { OwnerOnly(isOwner) { vn.bankmoneyspeaker.ui.pos.PosArchiveScreen(posVm, posNav) } }
            composable(PosRoutes.ARCHIVE_SETTINGS) { OwnerOnly(isOwner) { vn.bankmoneyspeaker.ui.pos.PosArchiveSettingsScreen(posVm, posNav) } }
            composable(PosRoutes.TX, arguments = idArg) { e -> PosTxScreen(posVm, e.arguments?.getLong("id") ?: 0L, posNav) }
            composable(PosRoutes.ACCOUNTS) { PosAccountsScreen(posVm) }
            composable(PosRoutes.USERS) { PosUsersScreen(posVm) }
            composable(PosRoutes.AUDIT) { PosAuditScreen(posVm) }
            composable(PosRoutes.CASHFLOW) { OwnerOnly(isOwner) { CashFlowScreen(cashVm, cashNav) } }
            composable(PosRoutes.REPORTS) {
                val pending by posVm.unclassifiedCashFlow.collectAsState()
                OwnerOnly(canReports) { ReportsHomeScreen(reportNav, pending) }
            }
            composable(PosRoutes.REPORT_COMPARE) { OwnerOnly(canReports) { ComparisonReportScreen(cashVm) } }
            composable(PosRoutes.REPORT_BUSINESS) { OwnerOnly(canReports) { BusinessCashFlowScreen(cashVm, reportNav) } }
            composable(PosRoutes.REPORT_UNCLASSIFIED) { OwnerOnly(canReports) { UnclassifiedScreen(cashVm) } }
            composable(PosRoutes.REPORT_OVERVIEW) { OwnerOnly(canReports) { OverviewReportScreen(cashVm, reportNav) } }
            composable(PosRoutes.REPORT_TIMELINE) { OwnerOnly(canReports) { TimelineReportScreen(cashVm) } }
            composable(PosRoutes.REPORT_EXPENSES) { OwnerOnly(canReports) { ExpenseReportScreen(cashVm, reportNav) } }
            composable(PosRoutes.REPORT_EXPENSE, arguments = listOf(navArgument("category") { type = NavType.StringType })) { e ->
                OwnerOnly(canReports) { ExpenseCategoryScreen(cashVm, e.arguments?.getString("category").orEmpty()) }
            }
            composable(PosRoutes.REPORT_PERSONAL) { OwnerOnly(canReports) { ExpenseReportScreen(cashVm, reportNav, personalReport = true) } }
            composable(PosRoutes.REPORT_PERSONAL_ITEM, arguments = listOf(navArgument("category") { type = NavType.StringType })) { e ->
                OwnerOnly(canReports) { ExpenseCategoryScreen(cashVm, e.arguments?.getString("category").orEmpty(), personalReport = true) }
            }
            composable(PosRoutes.REPORT_SUPPLIERS) { OwnerOnly(canReports) { SupplierPurchaseReportScreen(cashVm, reportNav) } }
            composable(PosRoutes.REPORT_SUPPLIER, arguments = idArg) { e ->
                OwnerOnly(canReports) { SupplierPurchaseDetailScreen(cashVm, e.arguments?.getLong("id") ?: 0L) }
            }
            composable(PosRoutes.SUPPLIERS) { OwnerOnly(isOwner) { SuppliersScreen(cashVm) } }
            composable(PosRoutes.PURCHASES) { OwnerOnly(isOwner) { PurchasesScreen(cashVm, cashNav) } }
            composable(PosRoutes.PURCHASE, arguments = idArg) { e ->
                OwnerOnly(isOwner) { PurchaseDetailScreen(cashVm, e.arguments?.getLong("id") ?: 0L) }
            }
            composable(QrRoutes.FAVORITES) {
                QrAccountBookScreen(qrVm, onBack = { navController.popBackStack() },
                    onAdd = { qrVm.startAddAccount(); navController.navigate(QrRoutes.EDIT_ACCOUNT) },
                    onEdit = { a -> qrVm.startEditAccount(a); navController.navigate(QrRoutes.EDIT_ACCOUNT) },
                    onUse = { navController.popBackStack(Destination.QR.route, inclusive = false) })
            }
        }
    }
}
