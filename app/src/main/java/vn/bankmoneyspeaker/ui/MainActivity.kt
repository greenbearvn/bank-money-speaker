package vn.bankmoneyspeaker.ui

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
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
import vn.bankmoneyspeaker.ui.qr.BankPickerScreen
import vn.bankmoneyspeaker.ui.qr.QrDetailScreen
import vn.bankmoneyspeaker.ui.qr.QrDisplayScreen
import vn.bankmoneyspeaker.ui.qr.QrAccountBookScreen
import vn.bankmoneyspeaker.ui.qr.QrHistoryScreen
import vn.bankmoneyspeaker.ui.qr.QrHomeScreen
import vn.bankmoneyspeaker.ui.qr.QrViewModel
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.ui.history.HistoryScreen
import vn.bankmoneyspeaker.ui.home.HomeScreen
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
            BankMoneySpeakerTheme(darkTheme = dark, dynamicColor = s?.dynamicColor ?: true) { AppRoot() }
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
    HOME("home", R.string.nav_home, { Icons.Filled.Home }),
    HISTORY("history", R.string.nav_history, { Icons.Filled.DateRange }),
    POS("pos", R.string.nav_pos, { ImageVector.vectorResource(R.drawable.ic_pos) }),
    QR("qr", R.string.nav_qr, { ImageVector.vectorResource(R.drawable.ic_qr) }),
    TEST("test", R.string.nav_test, { Icons.Filled.Build }),
    SETTINGS("settings", R.string.nav_settings, { Icons.Filled.Settings })
}

/** Màn con của menu QR (có nút quay lại). */
private object QrRoutes {
    const val BANKS = "qr/banks"
    const val DETAIL = "qr/detail/{id}"
    const val HISTORY = "qr/history"
    const val FAVORITES = "qr/accounts"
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
    const val SUPPLIERS = "pos/suppliers"
    const val PURCHASES = "pos/purchases"
    const val PURCHASE = "pos/purchase/{id}"
    fun title(route: String?): String? = when (route) {
        CASHFLOW -> "Thu chi"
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
        cashFlow = { go(PosRoutes.CASHFLOW) }
    )
    val cashVm: CashFlowViewModel = viewModel()
    val cashNav = CashFlowNav(suppliers = { go(PosRoutes.SUPPLIERS) }, purchases = { go(PosRoutes.PURCHASES) },
        purchase = { go("pos/purchase/$it") })
    val posUser by posVm.currentUser.collectAsState()
    val isOwner = posUser?.roleEnum == Role.OWNER
    // Một ViewModel cho cả menu QR (form giữ nguyên khi sang màn chọn ngân hàng / lịch sử).
    val qrVm: QrViewModel = viewModel()

    Scaffold(
        topBar = {
            if (!fullscreen) CenterAlignedTopAppBar(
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
            if (!fullscreen) NavigationBar {
                Destination.entries.forEach { dest ->
                    NavigationBarItem(
                        selected = dest == current,
                        onClick = {
                            navController.navigate(dest.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(dest.icon(), contentDescription = null) },
                        label = { Text(stringResource(dest.label), maxLines = 1) },
                        alwaysShowLabel = false
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destination.HOME.route,
            modifier = if (fullscreen) Modifier else Modifier.padding(padding)
        ) {
            composable(Destination.HOME.route) { HomeScreen() }
            composable(Destination.HISTORY.route) { HistoryScreen() }
            composable(Destination.TEST.route) { TestScreen() }
            composable(Destination.SETTINGS.route) { SettingsScreen() }

            composable(Destination.QR.route) {
                QrHomeScreen(
                    vm = qrVm,
                    onPickBank = { navController.navigate(QrRoutes.BANKS) },
                    onCreated = { id -> navController.navigate(QrRoutes.detail(id)) },
                    onHistory = { navController.navigate(QrRoutes.HISTORY) },
                    onFavorites = { navController.navigate(QrRoutes.FAVORITES) }
                )
            }
            composable(QrRoutes.BANKS) { BankPickerScreen(qrVm, onPicked = { navController.popBackStack() }) }
            composable(QrRoutes.DETAIL, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                QrDetailScreen(qrVm, id,
                    onNewQr = { navController.popBackStack(Destination.QR.route, inclusive = false) },
                    onDisplay = { navController.navigate(QrRoutes.display(id)) },
                    onEdit = { navController.popBackStack(Destination.QR.route, inclusive = false) })
            }
            composable(QrRoutes.DISPLAY, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                QrDisplayScreen(qrVm, entry.arguments?.getLong("id") ?: 0L, onClose = { navController.popBackStack() })
            }
            composable(QrRoutes.HISTORY) {
                QrHistoryScreen(qrVm,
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
            composable(PosRoutes.TX, arguments = idArg) { e -> PosTxScreen(posVm, e.arguments?.getLong("id") ?: 0L, posNav) }
            composable(PosRoutes.ACCOUNTS) { PosAccountsScreen(posVm) }
            composable(PosRoutes.USERS) { PosUsersScreen(posVm) }
            composable(PosRoutes.AUDIT) { PosAuditScreen(posVm) }
            composable(PosRoutes.CASHFLOW) { OwnerOnly(isOwner) { CashFlowScreen(cashVm, cashNav) } }
            composable(PosRoutes.SUPPLIERS) { OwnerOnly(isOwner) { SuppliersScreen(cashVm) } }
            composable(PosRoutes.PURCHASES) { OwnerOnly(isOwner) { PurchasesScreen(cashVm, cashNav) } }
            composable(PosRoutes.PURCHASE, arguments = idArg) { e ->
                OwnerOnly(isOwner) { PurchaseDetailScreen(cashVm, e.arguments?.getLong("id") ?: 0L) }
            }
            composable(QrRoutes.FAVORITES) {
                QrAccountBookScreen(qrVm, onUse = { navController.popBackStack(Destination.QR.route, inclusive = false) })
            }
        }
    }
}
