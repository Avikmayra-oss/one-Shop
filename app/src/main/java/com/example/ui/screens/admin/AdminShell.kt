package com.example.ui.screens.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.EmployeePermission
import com.example.localization.LocalAppCopy
import com.example.ui.components.NotificationBellButton
import com.example.ui.components.NotificationsDialog
import com.example.ui.components.OfflineStatusBanner
import com.example.viewmodel.AdminUiState
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.UserRoleUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminShell(
    authState: AuthUiState,
    adminState: AdminUiState,
    adminVm: AdminViewModel,
    userRoleState: UserRoleUiState = UserRoleUiState(),
    onRefreshVerificationStatus: () -> Unit = {},
    onMarkNotificationRead: (String) -> Unit,
    onSwitchRole: () -> Unit,
    onRegisterNewBusiness: () -> Unit,
    onSwitchAccount: () -> Unit = {}
) {
    val copy = LocalAppCopy.current
    val business = adminState.business
    val uid = authState.user?.uid.orEmpty()

    var showResubmitWizard by remember { mutableStateOf(false) }
    if (business != null && business.status != "Approved") {
        if (showResubmitWizard) {
            BackHandler { showResubmitWizard = false }
            BusinessRegistrationWizardScreen(
                authState = authState,
                existingBusiness = business,
                isBusy = adminState.isBusy,
                errorMessage = adminState.errorMessage,
                onSaveOrSubmit = { _, _, _ -> },
                onResubmit = { updated ->
                    adminVm.resubmitBusiness(updated)
                    showResubmitWizard = false
                },
                onCancel = { showResubmitWizard = false }
            )
            return
        }
        BusinessApprovalStatusScreen(
            business = business,
            userRoleState = userRoleState,
            isSuperAdmin = userRoleState.canOpenSuperAdminPortal || authState.isSuperAdmin,
            signedInEmail = authState.user?.email ?: userRoleState.email,
            onEditAndResubmit = { showResubmitWizard = true },
            onRefreshStatus = onRefreshVerificationStatus,
            onSwitchRole = onSwitchRole,
            onSwitchAccount = onSwitchAccount
        )
        return
    }

    var activeModule by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showBranchMenu by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(adminState.bannerMessage, adminState.errorMessage) {
        val msg = adminState.bannerMessage ?: adminState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            adminVm.clearMessages()
        }
    }

    if (business != null && !business.setupCompleted && activeModule == null) {
        FirstTimeSetupChecklistScreen(
            business = business,
            hasProducts = adminState.products.isNotEmpty(),
            hasInventory = adminState.inventory.isNotEmpty(),
            hasBranches = adminState.branches.isNotEmpty(),
            hasStaff = adminState.employees.isNotEmpty(),
            onGoToModule = { mod ->
                when (mod) {
                    "products" -> {
                        adminVm.completeFirstTimeSetup()
                        selectedTab = 1
                    }
                    else -> activeModule = mod
                }
            },
            onFinishSetup = { adminVm.completeFirstTimeSetup() }
        )
        return
    }

    if (activeModule != null) {
        BackHandler { activeModule = null }
    }

    val navItems = listOf(
        Triple(copy.dashboard, Icons.Default.Dashboard, "admin_tab_dashboard"),
        Triple(copy.products, Icons.Default.Inventory2, "admin_tab_products"),
        Triple(copy.pos, Icons.Default.PointOfSale, "admin_tab_pos"),
        Triple(copy.orders, Icons.Default.ReceiptLong, "admin_tab_orders"),
        Triple(copy.more, Icons.Default.MoreHoriz, "admin_tab_more")
    )

    val allPerms = remember { EmployeePermission.entries.toSet() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        if (activeModule != null) {
                            IconButton(onClick = { activeModule = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = activeModule?.replaceFirstChar { it.uppercase() }
                                    ?: (business?.businessName ?: "Admin"),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (adminState.selectedBranchId == "ALL") {
                                    "All Branches"
                                } else {
                                    adminState.activeBranch?.branchName ?: "Branch"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    actions = {
                        Box {
                            TextButton(onClick = { showBranchMenu = true }) {
                                Text("Branch")
                            }
                            DropdownMenu(expanded = showBranchMenu, onDismissRequest = { showBranchMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("All Branches") },
                                    onClick = { showBranchMenu = false; adminVm.selectBranchFilter("ALL") }
                                )
                                adminState.branches.forEach { br ->
                                    DropdownMenuItem(
                                        text = { Text(br.branchName) },
                                        onClick = { showBranchMenu = false; adminVm.selectBranchFilter(br.id) }
                                    )
                                }
                            }
                        }
                        NotificationBellButton(
                            unreadCount = authState.unreadNotificationsCount,
                            onClick = { showNotifications = true }
                        )
                        IconButton(onClick = onSwitchRole, modifier = Modifier.testTag("admin_switch_role")) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Role")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail && activeModule == null) {
                    NavigationBar {
                        navItems.forEachIndexed { idx, (label, icon, tag) ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag(tag)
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
                    if (useRail && activeModule == null) {
                        NavigationRail {
                            navItems.forEachIndexed { idx, (label, icon, tag) ->
                                NavigationRailItem(
                                    selected = selectedTab == idx,
                                    onClick = { selectedTab = idx },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag(tag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        if (activeModule != null) {
                            AdminModuleRouter(
                                module = activeModule!!,
                                authState = authState,
                                adminState = adminState,
                                adminVm = adminVm,
                                onRegisterNewBusiness = onRegisterNewBusiness
                            )
                        } else {
                            when (selectedTab) {
                                0 -> AdminDashboardScreen(
                                    state = adminState,
                                    onNavigateTab = { selectedTab = it },
                                    onNavigateModule = { activeModule = it }
                                )
                                1 -> AdminProductsScreen(
                                    state = adminState,
                                    permissions = allPerms,
                                    performedByUid = uid,
                                    adminVm = adminVm,
                                    onOpenInventory = { activeModule = "inventory" }
                                )
                                2 -> AdminPosAndShiftScreen(
                                    authState = authState,
                                    state = adminState,
                                    permissions = allPerms,
                                    adminVm = adminVm
                                )
                                3 -> AdminOrdersScreen(
                                    state = adminState,
                                    permissions = allPerms,
                                    performedByUid = uid,
                                    adminVm = adminVm
                                )
                                4 -> AdminMoreHubScreen(
                                    onOpenModule = { activeModule = it },
                                    onSwitchRole = onSwitchRole,
                                    onRegisterNewBusiness = onRegisterNewBusiness
                                )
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
