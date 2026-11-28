package com.example.ui.screens.customer

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.Branch
import com.example.data.model.Product
import com.example.localization.LocalAppCopy
import com.example.ui.components.NotificationBellButton
import com.example.ui.components.NotificationsDialog
import com.example.ui.components.OneShopLogoBadge
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.CustomerUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerShell(
    authState: AuthUiState,
    customerState: CustomerUiState,
    onRefreshLocation: () -> Unit,
    onCategoryFilter: (String) -> Unit,
    onSearchQuery: (String) -> Unit,
    onVisitBranch: (Branch) -> Unit,
    onExitStorefront: () -> Unit,
    onToggleFavourite: (String) -> Unit,
    onSelectProduct: (String?) -> Unit,
    onAddToCart: (Product, String, Int) -> Unit,
    onRemoveFromCart: (String, String, String) -> Unit,
    onApplyCoupon: (String) -> Unit,
    onClearCoupon: () -> Unit,
    onPlaceOrder: (
        branch: Branch,
        fulfillmentType: String,
        deliveryAddress: String,
        paymentMethod: String,
        paymentStatus: String,
        customerNotes: String
    ) -> Unit,
    onCancelOrder: (com.example.data.model.OrderRecord) -> Unit,
    onRequestReturn: (com.example.data.model.OrderRecord, String) -> Unit,
    onSubmitReview: (com.example.data.model.Business, Long, String) -> Unit,
    onSendEnquiry: (com.example.data.model.Business, String, String) -> Unit,
    onRequestCreditCorrection: (String, String, String) -> Unit,
    onUpdateProfile: (String, String, Boolean, String, String, List<String>) -> Unit,
    onLanguageChange: (String) -> Unit,
    onToggleDarkMode: () -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onSwitchRole: () -> Unit,
    onRegisterBusiness: () -> Unit,
    onSignOut: () -> Unit,
    onClearMessages: () -> Unit
) {
    val context = LocalContext.current
    val copy = LocalAppCopy.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showCartDialog by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var detailProduct by remember { mutableStateOf<Product?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms.values.any { it }) onRefreshLocation()
    }

    LaunchedEffect(Unit) {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted) onRefreshLocation()
    }

    LaunchedEffect(customerState.bannerMessage, customerState.errorMessage) {
        val msg = customerState.bannerMessage ?: customerState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearMessages()
        }
    }

    val activeStoreBranch = customerState.activeBranch
    if (activeStoreBranch != null) {
        BackHandler { onExitStorefront() }
        StorefrontScreen(
            branch = activeStoreBranch,
            business = customerState.activeBusiness,
            allBusinessBranches = customerState.branches.filter { it.businessId == activeStoreBranch.businessId },
            products = customerState.products.filter { it.branchId == activeStoreBranch.id },
            inventory = customerState.inventory.filter { it.branchId == activeStoreBranch.id },
            coupons = customerState.storeCoupons,
            reviews = customerState.storeReviews,
            enquiries = customerState.storeEnquiries,
            creditEntries = customerState.storeCreditEntries,
            customerLocation = customerState.customerLocation,
            isFavourite = authState.profile?.favouriteShopIds?.contains(activeStoreBranch.businessId) == true,
            cartCount = customerState.totalCartItems,
            onSwitchBranch = onVisitBranch,
            onToggleFavourite = { onToggleFavourite(activeStoreBranch.businessId) },
            onBack = onExitStorefront,
            onOpenCart = { showCartDialog = true },
            onOpenProductDetail = { prod ->
                onSelectProduct(prod.id)
                detailProduct = prod
            },
            onAddToCart = { prod, variant -> onAddToCart(prod, variant, 1) },
            onSubmitReview = { rating, comment ->
                customerState.activeBusiness?.let { biz -> onSubmitReview(biz, rating, comment) }
            },
            onSendEnquiry = { subject, message ->
                customerState.activeBusiness?.let { biz -> onSendEnquiry(biz, subject, message) }
            },
            onRequestCreditCorrection = { entryId, note ->
                onRequestCreditCorrection(activeStoreBranch.businessId, entryId, note)
            }
        )
    } else {
        val navItems = listOf(
            Triple(copy.home, Icons.Default.Home, "customer_tab_home"),
            Triple(copy.search, Icons.Default.Search, "customer_tab_search"),
            Triple(copy.orders, Icons.Default.ReceiptLong, "customer_tab_orders"),
            Triple(copy.favourites, Icons.Default.Favorite, "customer_tab_favourites"),
            Triple(copy.profile, Icons.Default.Person, "customer_tab_profile")
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
                            ) {
                                OneShopLogoBadge(size = 34.dp)
                                Column {
                                    Text("ONE SHOP", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = authState.profile?.cityArea?.ifBlank { "Local Marketplace" } ?: "Local Marketplace",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    val fineGranted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (fineGranted) {
                                        onRefreshLocation()
                                    } else {
                                        locationLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("gps_refresh_button")
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = "Detect GPS location")
                            }
                            IconButton(
                                onClick = { showCartDialog = true },
                                modifier = Modifier.testTag("open_cart_button")
                            ) {
                                Box {
                                    Icon(Icons.Default.ShoppingCart, contentDescription = "Cart")
                                    if (customerState.totalCartItems > 0) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondary,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(16.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    "${customerState.totalCartItems}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            NotificationBellButton(
                                unreadCount = authState.unreadNotificationsCount,
                                onClick = { showNotifications = true }
                            )
                            IconButton(
                                onClick = onSwitchRole,
                                modifier = Modifier.testTag("switch_workspace_button")
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Workspace")
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            navItems.forEachIndexed { index, (label, icon, tag) ->
                                NavigationBarItem(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag(tag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail {
                            navItems.forEachIndexed { index, (label, icon, tag) ->
                                NavigationRailItem(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag(tag)
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedTab) {
                            0 -> CustomerHomeContent(
                                authState = authState,
                                customerState = customerState,
                                onCategorySelected = onCategoryFilter,
                                onVisitBranch = onVisitBranch,
                                onToggleFavourite = onToggleFavourite
                            )
                            1 -> CustomerSearchContent(
                                customerState = customerState,
                                onSearchChange = onSearchQuery,
                                onVisitBranch = onVisitBranch,
                                onOpenProduct = { prod ->
                                    onSelectProduct(prod.id)
                                    detailProduct = prod
                                },
                                onAddToCart = { prod ->
                                    onAddToCart(prod, prod.variants.firstOrNull().orEmpty(), 1)
                                }
                            )
                            2 -> CustomerOrdersContent(
                                orders = customerState.orders,
                                branches = customerState.branches,
                                onCancelOrder = onCancelOrder,
                                onRequestReturn = onRequestReturn
                            )
                            3 -> CustomerFavouritesContent(
                                authState = authState,
                                customerState = customerState,
                                onVisitBranch = onVisitBranch,
                                onToggleFavourite = onToggleFavourite
                            )
                            4 -> CustomerProfileContent(
                                authState = authState,
                                onUpdateProfile = onUpdateProfile,
                                onLanguageChange = onLanguageChange,
                                onToggleDarkMode = onToggleDarkMode,
                                onSwitchRole = onSwitchRole,
                                onRegisterBusiness = onRegisterBusiness,
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }

    detailProduct?.let { prod ->
        val inv = customerState.inventory.firstOrNull {
            it.branchId == prod.branchId && it.productId == prod.id
        }
        ProductDetailDialog(
            product = prod,
            availableStock = inv?.availableStock ?: 0L,
            onAddToCart = { variant, qty ->
                repeat(qty) { onAddToCart(prod, variant, 1) }
                detailProduct = null
            },
            onDismiss = { detailProduct = null }
        )
    }

    if (showCartDialog) {
        CustomerCartAndCheckoutDialog(
            authState = authState,
            customerState = customerState,
            onUpdateQty = { prod, variant, delta -> onAddToCart(prod, variant, delta) },
            onRemoveItem = onRemoveFromCart,
            onApplyCoupon = onApplyCoupon,
            onClearCoupon = onClearCoupon,
            onPlaceOrder = onPlaceOrder,
            onDismiss = { showCartDialog = false }
        )
    }

    if (showNotifications) {
        NotificationsDialog(
            notifications = authState.notifications,
            onMarkRead = onMarkNotificationRead,
            onDismiss = { showNotifications = false }
        )
    }
}
