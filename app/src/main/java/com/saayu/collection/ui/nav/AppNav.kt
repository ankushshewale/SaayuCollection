package com.saayu.collection.ui.nav

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.saayu.collection.AppContainer
import com.saayu.collection.SaayuApp
import com.saayu.collection.SharedContent
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.home.HomeScreen
import com.saayu.collection.ui.onboarding.WelcomeScreen
import com.saayu.collection.ui.sarees.AddSareeScreen
import com.saayu.collection.ui.sarees.PasteMessageScreen
import com.saayu.collection.ui.sarees.SareeDetailScreen
import com.saayu.collection.ui.sarees.TemplateScreen
import com.saayu.collection.ui.customers.CustomerDetailScreen
import com.saayu.collection.ui.customers.CustomerEditScreen
import com.saayu.collection.ui.customers.CustomersScreen
import com.saayu.collection.ui.orders.InvoiceScreen
import com.saayu.collection.ui.cart.AddToCartSheet
import com.saayu.collection.ui.cart.CartScreen
import com.saayu.collection.ui.cart.CheckoutScreen
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.compose.dialog
import com.saayu.collection.ui.settings.PayWholesalerScreen
import com.saayu.collection.ui.settings.BackupScreen
import com.saayu.collection.ui.settings.StorageScreen
import com.saayu.collection.ui.money.MoneyListScreen
import com.saayu.collection.ui.money.ReviewScreen
import com.saayu.collection.ui.orders.OrderDetailScreen
import com.saayu.collection.ui.orders.OrdersScreen
import com.saayu.collection.ui.orders.RecordPaymentScreen
import com.saayu.collection.ui.orders.EditPricesScreen
import com.saayu.collection.ui.orders.PayWholesalerOrderScreen
import com.saayu.collection.ui.orders.SendWholesalerScreen
import com.saayu.collection.ui.orders.ShippingScreen
import com.saayu.collection.ui.sarees.SareesScreen
import com.saayu.collection.ui.inbox.InboxDraftScreen
import com.saayu.collection.ui.inbox.InboxScreen
import com.saayu.collection.ui.inbox.ShareChooser
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.wholesalers.EditWholesalerScreen
import com.saayu.collection.ui.wholesalers.OnboardDoneScreen
import com.saayu.collection.ui.wholesalers.TermsScreen
import com.saayu.collection.ui.wholesalers.WholesalerSwitcherSheet
import com.saayu.collection.ui.wholesalers.WholesalersScreen
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

object Routes {
    const val WELCOME = "welcome"
    const val HOME = "home"
    const val SAREES = "sarees"
    const val ORDERS = "orders"
    const val CUSTOMERS = "customers"
    const val WHOLESALERS = "wholesalers"
    const val WHOLESALER_ACCOUNT = "wholesalerAccount/{id}"
    const val PASTE = "paste"
    const val ONBOARD_DONE = "onboardDone"
    const val WHOLESALER_EDIT = "wholesalerEdit/{id}/{onboarding}"
    const val TERMS = "terms/{id}/{onboarding}"
    const val INBOX = "inbox"
    const val PARCELS = "parcels?first={first}"
    const val INBOX_DRAFT = "inboxDraft/{id}"
    const val SAREE_EDIT = "sareeEdit/{id}"
    const val SAREE_COPY = "sareeCopy/{id}"
    const val SAREE_DETAIL = "sareeDetail/{id}"
    const val TEMPLATE = "template/{id}"
    const val ORDER_MESSAGES = "orderMessages"
    const val ORDER_MESSAGE = "orderMessage/{key}"
    const val CART = "cart"
    const val CHECKOUT = "checkout"
    const val ADD_TO_CART = "addToCart/{id}?color={color}"
    const val CUSTOMER_DETAIL = "customer/{id}"
    const val CUSTOMER_EDIT = "customerEdit/{id}"
    const val ADDRESS_EDIT = "address/{id}/{addressId}"
    const val PAY_WHOLESALER = "payWholesaler/{id}"
    const val STORAGE = "storage"
    const val BACKUP = "backup"
    const val RESTORE = "restore"
    const val UNUSED_PHOTOS = "unused_photos"
    const val ORDER_DETAIL = "order/{id}"
    const val ORDER_PAY = "orderPay/{id}"
    const val ORDER_SEND = "orderSend/{id}"
    const val ORDER_SHIP = "orderShip/{id}"
    const val ORDER_PRICES = "orderPrices/{id}/{confirm}"
    const val ORDER_PAY_WHOLESALER = "orderPayWholesaler/{id}"
    const val ORDER_INVOICE = "orderInvoice/{id}"
    const val MONEY_ADVANCES = "money/advances"
    const val MONEY_CREDITS = "money/credits"
    const val MONEY_REVIEW = "money/review"

    fun wholesalerAccount(id: Long) = "wholesalerAccount/$id"
    fun wholesalerEdit(id: Long, onboarding: Boolean = false) = "wholesalerEdit/$id/$onboarding"
    fun terms(id: Long, onboarding: Boolean = false) = "terms/$id/$onboarding"
    fun inboxDraft(id: Long) = "inboxDraft/$id"
    fun parcels(openFirst: Boolean = false) = "parcels?first=$openFirst"
    fun sareeEdit(id: Long) = "sareeEdit/$id"
    fun sareeCopy(id: Long) = "sareeCopy/$id"
    fun sareeDetail(id: Long) = "sareeDetail/$id"
    fun template(sareeId: Long) = "template/$sareeId"
    fun addToCart(sareeId: Long, color: String = "") = "addToCart/$sareeId?color=${android.net.Uri.encode(color)}"
    fun customer(id: Long) = "customer/$id"
    fun customerEdit(id: Long) = "customerEdit/$id"
    fun addressEdit(customerId: Long, addressId: Long) = "address/$customerId/$addressId"
    fun payWholesaler(id: Long) = "payWholesaler/$id"
    fun order(id: Long) = "order/$id"
    fun orderPay(id: Long) = "orderPay/$id"
    fun orderSend(id: Long) = "orderSend/$id"
    fun orderShip(id: Long) = "orderShip/$id"
    fun orderPrices(id: Long, confirm: Boolean) = "orderPrices/$id/$confirm"
    fun orderPayWholesaler(id: Long) = "orderPayWholesaler/$id"
    fun orderInvoice(id: Long) = "orderInvoice/$id"
}

class AppViewModel(c: AppContainer) : ViewModel() {
    /** null while loading, then true when at least one wholesaler exists. */
    val hasWholesaler: StateFlow<Boolean?> = c.wholesalers.observeCount()
        .map<Int, Boolean?> { it > 0 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

private val idArg = navArgument("id") { type = NavType.LongType }
private val onboardingArg = navArgument("onboarding") { type = NavType.BoolType }

@Composable
fun AppNav(
    openOrderId: Long = 0L,
    onOrderOpened: () -> Unit = {},
    shared: SharedContent? = null,
    onSharedHandled: () -> Unit = {},
) {
    val appVm = appViewModel { AppViewModel(it) }
    val has by appVm.hasWholesaler.collectAsStateWithLifecycle()
    val known = has
    if (known == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }
    val start = remember { if (known) Routes.HOME else Routes.WELCOME }

    val nav = rememberNavController()
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val container = (appContext as SaayuApp).container
    // Each time Home is shown, the Catalogue will next start on the wholesaler chosen there.
    androidx.compose.runtime.DisposableEffect(nav) {
        val listener = androidx.navigation.NavController.OnDestinationChangedListener { _, destination, _ ->
            if (destination.route == Routes.HOME) container.catalogueHandoff.onHomeShown()
        }
        nav.addOnDestinationChangedListener(listener)
        onDispose { nav.removeOnDestinationChangedListener(listener) }
    }
    // A delayed-order notification was tapped: open that order on top of the current screen.
    androidx.compose.runtime.LaunchedEffect(openOrderId) {
        if (openOrderId != 0L) {
            nav.navigate(Routes.order(openOrderId))
            onOrderOpened()
        }
    }
    // Something was shared from WhatsApp: save it first, then ask where it goes. Nothing on screen is closed.
    androidx.compose.runtime.LaunchedEffect(shared) {
        val s = shared ?: return@LaunchedEffect
        onSharedHandled()
        container.shareIntake.accept(s.text, s.photos, s.videos)
    }
    if (known) {
        ShareChooser(
            onOpenDraft = { id ->
                val entry = nav.currentBackStackEntry
                val there = entry?.destination?.route == Routes.INBOX_DRAFT && entry.arguments?.getLong("id") == id
                if (!there) nav.navigate(Routes.inboxDraft(id))
            },
            onAddSareeNow = {
                container.addSareeWholesaler = 0
                nav.navigate(Routes.sareeEdit(0))
            },
            onOpenParcels = { nav.navigate(Routes.parcels(openFirst = true)) },
        )
    }
    // A restore asked for from the laptop needs this phone: it opens its screen wherever the app is.
    val restoreState by (appContext as SaayuApp).container.restore.state.collectAsStateWithLifecycle()
    val waiting = (restoreState as? com.saayu.collection.data.RestoreState.Preview)?.awaitingPhone == true
    androidx.compose.runtime.LaunchedEffect(waiting) {
        if (waiting && nav.currentDestination?.route != Routes.RESTORE) nav.navigate(Routes.RESTORE) { launchSingleTop = true }
    }

    NavHost(
        navController = nav,
        startDestination = start,
        // The library's default fade takes 0.7 s on every tab and page; going back uses these two too.
        enterTransition = { fadeIn(tween(SCREEN_FADE_MS)) },
        exitTransition = { fadeOut(tween(SCREEN_FADE_MS)) },
    ) {
        composable(Routes.WELCOME) {
            WelcomeScreen(onStart = { nav.navigate(Routes.wholesalerEdit(0, true)) })
        }
        composable(Routes.WHOLESALER_EDIT, arguments = listOf(idArg, onboardingArg)) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            val onboarding = entry.arguments?.getBoolean("onboarding") ?: false
            EditWholesalerScreen(
                id = id,
                onboarding = onboarding,
                onBack = { nav.popBackStack() },
                onSaved = { savedId ->
                    if (onboarding) nav.navigate(Routes.terms(savedId, true)) else nav.popBackStack()
                },
                onArchived = { nav.popBackStack() },
                onEditTerms = { nav.navigate(Routes.terms(it, false)) },
            )
        }
        composable(Routes.TERMS, arguments = listOf(idArg, onboardingArg)) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            val onboarding = entry.arguments?.getBoolean("onboarding") ?: false
            TermsScreen(
                id = id,
                onboarding = onboarding,
                onBack = { nav.popBackStack() },
                onDone = {
                    if (onboarding) nav.navigate(Routes.ONBOARD_DONE) else nav.popBackStack()
                },
            )
        }
        composable(Routes.ONBOARD_DONE) {
            OnboardDoneScreen(onStart = {
                nav.navigate(Routes.HOME) { popUpTo(0) { inclusive = true } }
            })
        }
        composable(Routes.HOME) {
            TabScaffold(nav, Routes.HOME) { switcher ->
                HomeScreen(
                    onSwitchWholesaler = switcher,
                    onOpenAdvances = { nav.navigate(Routes.MONEY_ADVANCES) },
                    onOpenCredits = { nav.navigate(Routes.MONEY_CREDITS) },
                    onReviewOld = { nav.navigate(Routes.MONEY_REVIEW) },
                    onAddSaree = {
                        (appContext as SaayuApp).container.addSareeWholesaler = 0
                        nav.navigate(Routes.PASTE)
                    },
                    onNewOrder = { nav.navigate(Routes.CART) },
                    onOpenCart = { nav.navigate(Routes.CART) },
                    onOpenBackup = { nav.navigate(Routes.BACKUP) },
                    onOpenOrders = { filter ->
                        (appContext as SaayuApp).container.pendingOrderFilter = filter
                        navigateTab(nav, Routes.ORDERS)
                    },
                    onOpenSettings = { nav.navigate(Routes.STORAGE) },
                    onOpenParcels = { nav.navigate(Routes.parcels()) },
                )
            }
        }
        composable(Routes.SAREES) {
            TabScaffold(nav, Routes.SAREES) { switcher ->
                SareesScreen(
                    onAddSaree = { nav.navigate(Routes.PASTE) },
                    onOpenSaree = { nav.navigate(Routes.sareeDetail(it)) },
                    onOpenCart = { nav.navigate(Routes.CART) },
                    onOpenInbox = { nav.navigate(Routes.INBOX) },
                )
            }
        }
        composable(Routes.INBOX) {
            InboxScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Routes.inboxDraft(it)) })
        }
        composable(Routes.PARCELS, arguments = listOf(navArgument("first") { type = NavType.BoolType; defaultValue = false })) { entry ->
            com.saayu.collection.ui.shipping.ShippingInboxScreen(
                openFirst = entry.arguments?.getBoolean("first") ?: false,
                onBack = { nav.popBackStack() },
                onOpenOrder = { nav.navigate(Routes.order(it)) },
                // The share chooser is shown again for a share that was put off.
                onSort = { container.shareIntake.askAgain(it) },
            )
        }
        composable(Routes.INBOX_DRAFT, arguments = listOf(idArg)) { entry ->
            InboxDraftScreen(
                draftId = entry.arguments?.getLong("id") ?: 0L,
                onBack = { nav.popBackStack() },
                onOpenSaree = { nav.navigate(Routes.sareeDetail(it)) },
            )
        }
        composable(Routes.ORDERS) {
            TabScaffold(nav, Routes.ORDERS) { _ ->
                OrdersScreen(
                    onNewOrder = { nav.navigate(Routes.CART) }, onOpen = { nav.navigate(Routes.order(it)) }, onOpenCart = { nav.navigate(Routes.CART) },
                    onOpenParcels = { nav.navigate(Routes.parcels()) },
                )
            }
        }
        composable(Routes.CUSTOMERS) {
            TabScaffold(nav, Routes.CUSTOMERS) { _ ->
                CustomersScreen(onAdd = { nav.navigate(Routes.customerEdit(0)) }, onOpen = { nav.navigate(Routes.customer(it)) }, onOpenCart = { nav.navigate(Routes.CART) })
            }
        }
        composable(Routes.WHOLESALERS) {
            WholesalersScreen(
                onBack = { nav.popBackStack() },
                onAdd = { nav.navigate(Routes.wholesalerEdit(0)) },
                onOpen = { nav.navigate(Routes.wholesalerAccount(it)) },
            )
        }
        composable(Routes.WHOLESALER_ACCOUNT, arguments = listOf(idArg)) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            com.saayu.collection.ui.wholesalers.WholesalerAccountScreen(
                id = id,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate(Routes.wholesalerEdit(id)) },
                onOpenOrder = { nav.navigate(Routes.order(it)) },
                onPay = { nav.navigate(Routes.payWholesaler(id)) },
                onReview = { nav.navigate(Routes.MONEY_REVIEW) },
            )
        }
        composable(Routes.PASTE) {
            PasteMessageScreen(
                onBack = { nav.popBackStack() },
                onContinue = { nav.navigate(Routes.sareeEdit(0)) },
            )
        }
        composable(Routes.SAREE_EDIT, arguments = listOf(idArg)) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            AddSareeScreen(
                sareeId = id,
                onBack = { nav.popBackStack() },
                onCopy = { nav.navigate(Routes.sareeCopy(id)) },
                onSaved = { savedId ->
                    if (id == 0L) {
                        // Came from the paste screen, or straight from a WhatsApp share (no paste screen).
                        val fromPaste = nav.previousBackStackEntry?.destination?.route == Routes.PASTE
                        nav.navigate(Routes.sareeDetail(savedId)) {
                            popUpTo(if (fromPaste) Routes.PASTE else Routes.SAREE_EDIT) { inclusive = true }
                        }
                    } else {
                        nav.popBackStack()
                    }
                },
            )
        }
        composable(Routes.SAREE_DETAIL, arguments = listOf(idArg)) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            SareeDetailScreen(
                sareeId = id,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate(Routes.sareeEdit(it)) },
                onCopy = { nav.navigate(Routes.sareeCopy(it)) },
                onEditTemplate = { nav.navigate(Routes.template(it)) },
                onNewOrder = { nav.navigate(Routes.addToCart(it)) },
                onAddColor = { id, color -> nav.navigate(Routes.addToCart(id, color)) },
                onOpenCart = { nav.navigate(Routes.CART) },
            )
        }
        composable(Routes.SAREE_COPY, arguments = listOf(idArg)) { entry ->
            com.saayu.collection.ui.sarees.CopySareeScreen(entry.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() },
                onCopied = { newId -> nav.navigate(Routes.sareeDetail(newId)) { popUpTo(Routes.SAREE_COPY) { inclusive = true } } })
        }
        composable(Routes.CART) {
            CartScreen(
                onBack = { nav.popBackStack() },
                onBrowse = { leaveToTab(nav, Routes.SAREES) },
                onCheckout = { nav.navigate(Routes.CHECKOUT) },
                onOpenSaree = { nav.navigate(Routes.sareeDetail(it)) },
            )
        }
        composable(Routes.CHECKOUT) {
            CheckoutScreen(
                onBack = { nav.popBackStack() },
                onAddAddress = { nav.navigate(Routes.addressEdit(it, 0L)) },
                onPlaced = { orderId, paidInFull ->
                    // Several orders (one per address) are shown in the Orders list.
                    if (orderId == 0L) leaveToTab(nav, Routes.ORDERS)
                    else nav.navigate(if (paidInFull) Routes.orderSend(orderId) else Routes.order(orderId)) {
                        popUpTo(Routes.CART) { inclusive = true }
                    }
                },
            )
        }
        dialog(Routes.ADD_TO_CART, arguments = listOf(idArg, navArgument("color") { defaultValue = "" }), dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) { entry ->
            AddToCartSheet(
                sareeId = entry.arguments?.getLong("id") ?: 0L,
                startColor = entry.arguments?.getString("color").orEmpty(),
                onDismiss = { nav.popBackStack() },
                onViewCart = { nav.navigate(Routes.CART) { popUpTo(Routes.ADD_TO_CART) { inclusive = true } } },
            )
        }
        composable(Routes.ORDER_DETAIL, arguments = listOf(idArg)) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            OrderDetailScreen(
                orderId = id,
                onOpenOrder = { nav.navigate("order/$it") },
                onReview = { nav.navigate(Routes.MONEY_REVIEW) },
                onBack = { nav.popBackStack() },
                onRecordPayment = { nav.navigate(Routes.orderPay(it)) },
                onSend = { nav.navigate(Routes.orderSend(it)) },
                onShip = { nav.navigate(Routes.orderShip(it)) },
                onInvoice = { nav.navigate(Routes.orderInvoice(it)) },
                onEditPrices = { oid, confirm -> nav.navigate(Routes.orderPrices(oid, confirm)) },
                onPayWholesaler = { nav.navigate(Routes.orderPayWholesaler(it)) },
                onOpenSaree = { nav.navigate(Routes.sareeDetail(it)) },
            )
        }
        composable(Routes.ORDER_INVOICE, arguments = listOf(idArg)) { entry ->
            InvoiceScreen(entry.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() })
        }
        composable(Routes.ORDER_PAY, arguments = listOf(idArg)) { entry ->
            RecordPaymentScreen(entry.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() })
        }
        composable(Routes.ORDER_SEND, arguments = listOf(idArg)) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            SendWholesalerScreen(id, onBack = { nav.popBackStack() }, onTracking = { nav.popBackStack() }, onEditPrices = { nav.navigate(Routes.orderPrices(id, false)) })
        }
        composable(Routes.ORDER_PRICES, arguments = listOf(idArg, navArgument("confirm") { type = NavType.BoolType })) { entry ->
            EditPricesScreen(entry.arguments?.getLong("id") ?: 0L, entry.arguments?.getBoolean("confirm") ?: false, onBack = { nav.popBackStack() })
        }
        composable(Routes.ORDER_PAY_WHOLESALER, arguments = listOf(idArg)) { entry ->
            PayWholesalerOrderScreen(entry.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() })
        }
        composable(Routes.ORDER_SHIP, arguments = listOf(idArg)) { entry ->
            ShippingScreen(
                entry.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() }, onDone = { nav.popBackStack() },
                onOpenSaree = { nav.navigate(Routes.sareeDetail(it)) },
            )
        }
        composable(Routes.CUSTOMER_DETAIL, arguments = listOf(idArg)) { entry ->
            CustomerDetailScreen(
                customerId = entry.arguments?.getLong("id") ?: 0L,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate(Routes.customerEdit(it)) },
                onEditAddress = { cid, aid -> nav.navigate(Routes.addressEdit(cid, aid)) },
                onOpenOrder = { nav.navigate(Routes.order(it)) },
                onNewOrder = {
                    (appContext as SaayuApp).container.cartCustomerId = it
                    nav.navigate(Routes.CART)
                },
            )
        }
        dialog(Routes.ADDRESS_EDIT, arguments = listOf(idArg, navArgument("addressId") { type = NavType.LongType }), dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) { entry ->
            com.saayu.collection.ui.customers.AddressEditScreen(entry.arguments?.getLong("id") ?: 0L, entry.arguments?.getLong("addressId") ?: 0L, onBack = { nav.popBackStack() })
        }
        dialog(Routes.CUSTOMER_EDIT, arguments = listOf(idArg), dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            CustomerEditScreen(id, onBack = { nav.popBackStack() }, onSaved = { saved ->
                if (id == 0L) nav.navigate(Routes.customer(saved)) { popUpTo(Routes.CUSTOMER_EDIT) { inclusive = true } }
                else nav.popBackStack()
            })
        }
        composable(Routes.PAY_WHOLESALER, arguments = listOf(idArg)) { entry ->
            PayWholesalerScreen(entry.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() })
        }
        composable(Routes.MONEY_ADVANCES) { MoneyListScreen(credits = false, onBack = { nav.popBackStack() }, onOpenOrder = { nav.navigate("order/$it") }) }
        composable(Routes.MONEY_CREDITS) { MoneyListScreen(credits = true, onBack = { nav.popBackStack() }, onOpenOrder = { nav.navigate("order/$it") }) }
        composable(Routes.MONEY_REVIEW) { ReviewScreen(onBack = { nav.popBackStack() }, onOpenOrder = { nav.navigate("order/$it") }) }
        composable(Routes.STORAGE) {
            StorageScreen(
                onBack = { nav.popBackStack() },
                onPay = { nav.navigate(Routes.payWholesaler(it)) },
                onOpenWholesaler = { nav.navigate(Routes.wholesalerAccount(it)) },
                onTerms = { nav.navigate(Routes.terms(it, false)) },
                onTemplate = { nav.navigate(Routes.template(0L)) },
                onOrderMessages = { nav.navigate(Routes.ORDER_MESSAGES) },
                onBackup = { nav.navigate(Routes.BACKUP) },
                onUnusedPhotos = { nav.navigate(Routes.UNUSED_PHOTOS) },
                onAddWholesaler = { nav.navigate(Routes.wholesalerEdit(0)) },
                onManage = { nav.navigate(Routes.WHOLESALERS) },
            )
        }
        composable(Routes.BACKUP) { BackupScreen(onBack = { nav.popBackStack() }, onRestore = { nav.navigate(Routes.RESTORE) { launchSingleTop = true } }) }
        composable(Routes.RESTORE) { com.saayu.collection.ui.settings.RestoreScreen(onClose = { nav.popBackStack(Routes.RESTORE, inclusive = true) }) }
        composable(Routes.UNUSED_PHOTOS) { com.saayu.collection.ui.settings.UnusedPhotosScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.ORDER_MESSAGES) {
            com.saayu.collection.ui.settings.OrderMessagesScreen(
                onBack = { nav.popBackStack() }, onOpen = { nav.navigate("orderMessage/${it.compose.key}") },
                onPriceMessage = { nav.navigate(Routes.template(0L)) }, onTerms = { nav.navigate(Routes.terms(0L, false)) },
            )
        }
        composable(Routes.ORDER_MESSAGE) { entry ->
            com.saayu.collection.ui.settings.OrderMessageScreen(entry.arguments?.getString("key").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable(Routes.TEMPLATE, arguments = listOf(idArg)) { entry ->
            TemplateScreen(
                sareeId = entry.arguments?.getLong("id") ?: 0L,
                onBack = { nav.popBackStack() },
                onEditTerms = { nav.navigate(Routes.terms(it, false)) },
            )
        }
    }
}

private const val SCREEN_FADE_MS = 150

private fun navigateTab(nav: NavHostController, route: String) {
    nav.navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Goes to a tab from a screen opened on top of one, such as the cart. That screen is closed first: tabs remember
 * their open screens, so it would otherwise be saved with its tab and come straight back.
 */
private fun leaveToTab(nav: NavHostController, route: String) {
    while (tabs.none { it.route == nav.currentDestination?.route } && nav.previousBackStackEntry != null) {
        if (!nav.popBackStack()) break
    }
    if (nav.currentDestination?.route != route) navigateTab(nav, route)
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Filled.Home),
    Tab(Routes.SAREES, "Catalogue", Icons.Filled.Checkroom),
    Tab(Routes.ORDERS, "Orders", Icons.Filled.ReceiptLong),
    Tab(Routes.CUSTOMERS, "Customers", Icons.Filled.People),
)

/** Bottom navigation plus the wholesaler switcher sheet, shared by the four tabs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TabScaffold(
    nav: NavHostController,
    current: String,
    content: @Composable (openSwitcher: () -> Unit) -> Unit,
) {
    var showSwitcher by remember { mutableStateOf(false) }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: current

    Scaffold(
        bottomBar = {
            // While typing the tabs step aside: above the keyboard they can push the field being typed in off the screen.
            if (!WindowInsets.isImeVisible) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = { navigateTab(nav, tab.route) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            content { showSwitcher = true }
        }
    }

    if (showSwitcher) {
        WholesalerSwitcherSheet(
            onDismiss = { showSwitcher = false },
            onAdd = {
                showSwitcher = false
                nav.navigate(Routes.wholesalerEdit(0))
            },
            onManage = {
                showSwitcher = false
                nav.navigate(Routes.WHOLESALERS)
            },
        )
    }
}

@Composable
private fun ComingSoon(title: String, message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(message, color = Muted)
        }
    }
}
