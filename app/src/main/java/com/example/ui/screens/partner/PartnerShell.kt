package com.example.ui.screens.partner

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Store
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.EmployeePermission
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NotificationBellButton
import com.example.ui.components.NotificationsDialog
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.screens.admin.AdminCreditLedgerScreen
import com.example.ui.screens.admin.AdminEnquiriesReviewsScreen
import com.example.ui.screens.admin.AdminInventoryScreen
import com.example.ui.screens.admin.AdminOrdersScreen
import com.example.ui.screens.admin.AdminPosAndShiftScreen
import com.example.ui.screens.admin.AdminProductsScreen
import com.example.ui.screens.admin.AdminReportsScreen
import com.example.ui.screens.admin.AdminSuppliersAndPurchasesScreen
import com.example.viewmodel.AdminUiState
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.AuthUiState

private data class PartnerModuleTab(
    val key: String,
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartnerShell(
    authState: AuthUiState,
    adminState: AdminUiState,
    adminVm: AdminViewModel,
    onMarkNotificationRead: (String) -> Unit,
    onSwitchRole: () -> Unit
) {
    val perms = authState.activePermissions
    val uid = authState.user?.uid.orEmpty()
    val emp = authState.activeEmployee

    val visibleTabs = remember(perms) {
        buildList {
            if (EmployeePermission.CREATE_BILLS in perms) {
                add(PartnerModuleTab("pos", "POS", Icons.Default.PointOfSale))
            }
            if (EmployeePermission.PROCESS_ORDERS in perms || EmployeePermission.MANAGE_DELIVERIES in perms) {
                add(PartnerModuleTab("orders", "Orders", Icons.Default.ReceiptLong))
            }
            if (EmployeePermission.VIEW_PRODUCTS in perms || EmployeePermission.ADD_PRODUCTS in perms || EmployeePermission.EDIT_PRODUCTS in perms) {
                add(PartnerModuleTab("products", "Products", Icons.Default.Inventory2))
            }
            if (EmployeePermission.VIEW_STOCK in perms || EmployeePermission.ADJUST_STOCK in perms || EmployeePermission.STOCK_TRANSFER in perms) {
                add(PartnerModuleTab("inventory", "Stock", Icons.Default.Inventory))
            }
            if (EmployeePermission.MANAGE_SUPPLIERS in perms || EmployeePermission.ENTER_PURCHASES in perms) {
                add(PartnerModuleTab("suppliers", "Suppliers", Icons.Default.Store))
            }
            if (EmployeePermission.MANAGE_CREDIT in perms) {
                add(PartnerModuleTab("credit", "Udhaar", Icons.Default.Badge))
            }
            if (EmployeePermission.MANAGE_ENQUIRIES in perms) {
                add(PartnerModuleTab("enquiries", "Enquiries", Icons.Default.ChatBubble))
            }
            if (EmployeePermission.VIEW_REPORTS in perms) {
                add(PartnerModuleTab("reports", "Reports", Icons.Default.Assessment))
            }
        }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showNotifications by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(adminState.bannerMessage, adminState.errorMessage) {
        val msg = adminState.bannerMessage ?: adminState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            adminVm.clearMessages()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(adminState.business?.businessName ?: "Partner Workspace", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = emp?.let { "${it.designation} • ${it.branchName}" } ?: "Staff Portal",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    actions = {
                        NotificationBellButton(
                            unreadCount = authState.unreadNotificationsCount,
                            onClick = { showNotifications = true }
                        )
                        IconButton(onClick = onSwitchRole, modifier = Modifier.testTag("partner_switch_role")) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Workspace")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail && visibleTabs.size > 1) {
                    NavigationBar {
                        visibleTabs.take(5).forEachIndexed { idx, tab ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("partner_tab_${tab.key}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                OfflineStatusBanner(
                    isOnline = adminState.isOnline,
                    pendingCount = adminState.pendingOfflineSales.count { it.syncStatus == "PENDING_SYNC" },
                    onSyncClick = { adminVm.syncOfflineSales() }
                )

                Row(modifier = Modifier.weight(1f)) {
                    if (useRail && visibleTabs.size > 1) {
                        NavigationRail {
                            visibleTabs.forEachIndexed { idx, tab ->
                                NavigationRailItem(
                                    selected = selectedTab == idx,
                                    onClick = { selectedTab = idx },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("partner_tab_${tab.key}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).padding(4.dp)) {
                        if (visibleTabs.isEmpty()) {
                            EmptyStateCard(
                                title = "No permissions assigned yet",
                                subtitle = "Ask your Business Admin to grant POS, Inventory, or Order permissions to your profile.",
                                actionLabel = "Switch Workspace",
                                onAction = onSwitchRole,
                                showIllustration = false
                            )
                        } else {
                            val current = visibleTabs[selectedTab.coerceIn(0, visibleTabs.lastIndex)]
                            when (current.key) {
                                "pos" -> AdminPosAndShiftScreen(authState, adminState, perms, adminVm)
                                "orders" -> AdminOrdersScreen(adminState, perms, uid, adminVm)
                                "products" -> AdminProductsScreen(adminState, perms, uid, adminVm) {}
                                "inventory" -> AdminInventoryScreen(adminState, perms, uid, adminVm)
                                "suppliers" -> AdminSuppliersAndPurchasesScreen(adminState, perms, uid, adminVm)
                                "credit" -> AdminCreditLedgerScreen(adminState, perms, adminVm)
                                "enquiries" -> AdminEnquiriesReviewsScreen(adminState, perms, adminVm)
                                "reports" -> AdminReportsScreen(adminState)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNotifications) {
        NotificationsDialog(
            notifications = authState.notifications,
            onMarkRead = onMarkNotificationRead,
            onDismiss = { showNotifications = false }
        )
    }
}
