package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.data.model.AppRole
import com.example.localization.AppCopyRegistry
import com.example.localization.LocalAppCopy
import com.example.ui.screens.admin.AdminShell
import com.example.ui.screens.admin.BusinessRegistrationWizardScreen
import com.example.ui.screens.customer.CustomerShell
import com.example.ui.screens.partner.PartnerShell
import com.example.ui.screens.superadmin.SuperAdminScreen
import com.example.ui.screens.welcome.RoleSelectorScreen
import com.example.ui.screens.welcome.UserEnrolmentScreen
import com.example.ui.screens.welcome.WelcomeScreen
import com.example.ui.theme.OneShopTheme
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.AuthViewModel
import com.example.viewmodel.CustomerViewModel
import com.example.viewmodel.SuperAdminViewModel
import com.example.viewmodel.UserRoleViewModel

private enum class RootRoute {
    WELCOME,
    ENROLMENT,
    ROLE_SELECTOR,
    REGISTER_BUSINESS,
    CUSTOMER,
    ADMIN,
    PARTNER,
    SUPER_ADMIN
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App Check MUST run before any Firebase AI Logic / Firestore calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            OneShopRootApp()
        }
    }
}

@Composable
private fun OneShopRootApp() {
    val activityContext = LocalContext.current
    val authVm: AuthViewModel = viewModel()
    val authState by authVm.state.collectAsStateWithLifecycle()

    var pendingIntentAfterAuth by rememberSaveable { mutableStateOf<RootRoute?>(null) }
    var superAdminDeniedEmail by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        authVm.attemptAutoSignIn(activityContext)
    }

    LaunchedEffect(authState.isBusy, authState.user?.uid, authState.errorMessage) {
        if (!authState.isBusy && authState.user == null && authState.errorMessage != null) {
            pendingIntentAfterAuth = null
        }
    }

    val copy = AppCopyRegistry.forLanguage(authState.languageCode)

    OneShopTheme(darkTheme = authState.darkMode) {
        CompositionLocalProvider(LocalAppCopy provides copy) {
            if (!authState.authChecked) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@CompositionLocalProvider
            }

            val uid = authState.user?.uid ?: "signed_out"
            key(uid) {
                OneShopAuthenticatedTree(
                    uid = uid,
                    authVm = authVm,
                    authState = authState,
                    activityContext = activityContext,
                    pendingIntentAfterAuth = pendingIntentAfterAuth,
                    onSetPendingIntent = { pendingIntentAfterAuth = it },
                    superAdminDeniedEmail = superAdminDeniedEmail,
                    onSetSuperAdminDeniedEmail = { superAdminDeniedEmail = it }
                )
            }
        }
    }
}

@Composable
private fun OneShopAuthenticatedTree(
    uid: String,
    authVm: AuthViewModel,
    authState: com.example.viewmodel.AuthUiState,
    activityContext: android.content.Context,
    pendingIntentAfterAuth: RootRoute?,
    onSetPendingIntent: (RootRoute?) -> Unit,
    superAdminDeniedEmail: String?,
    onSetSuperAdminDeniedEmail: (String?) -> Unit
) {
    val customerVm: CustomerViewModel = viewModel(key = "cust_$uid")
    val adminVm: AdminViewModel = viewModel(key = "adm_$uid")
    val superAdminVm: SuperAdminViewModel = viewModel(key = "sa_$uid")
    val userRoleVm: UserRoleViewModel = viewModel(key = "role_$uid")

    val customerState by customerVm.state.collectAsStateWithLifecycle()
    val adminState by adminVm.state.collectAsStateWithLifecycle()
    val superAdminState by superAdminVm.state.collectAsStateWithLifecycle()
    val userRoleState by userRoleVm.state.collectAsStateWithLifecycle()

    var route by rememberSaveable { mutableStateOf(RootRoute.WELCOME) }
    val globalSnackbar = remember { SnackbarHostState() }

    LaunchedEffect(
        authState.user?.uid,
        authState.isSuperAdmin,
        authState.superAdminChecked,
        authState.activeRole,
        authState.activeBusinessId,
        adminState.business
    ) {
        userRoleVm.syncUserAndRole(authState, adminState.business)
    }

    val effectiveIsSuperAdmin = authState.isSuperAdmin || userRoleState.canOpenSuperAdminPortal
    val effectiveSuperAdminChecked = authState.superAdminChecked || userRoleState.superAdminChecked

    LaunchedEffect(
        authState.user?.uid,
        effectiveSuperAdminChecked,
        effectiveIsSuperAdmin,
        pendingIntentAfterAuth
    ) {
        val currentUser = authState.user
        if (currentUser == null) {
            route = RootRoute.WELCOME
        } else {
            customerVm.startListening(currentUser.uid)
            when (pendingIntentAfterAuth) {
                RootRoute.SUPER_ADMIN -> {
                    if (effectiveSuperAdminChecked) {
                        onSetPendingIntent(null)
                        if (effectiveIsSuperAdmin) {
                            authVm.selectRole(AppRole.SUPER_ADMIN, null)
                            route = RootRoute.SUPER_ADMIN
                        } else {
                            onSetSuperAdminDeniedEmail(currentUser.email ?: "your current Google account")
                        }
                    }
                }
                RootRoute.ENROLMENT -> {
                    onSetPendingIntent(null)
                    route = RootRoute.ENROLMENT
                }
                RootRoute.REGISTER_BUSINESS -> {
                    onSetPendingIntent(null)
                    route = if (authState.ownedBusinesses.isEmpty()) {
                        RootRoute.REGISTER_BUSINESS
                    } else {
                        RootRoute.ROLE_SELECTOR
                    }
                }
                RootRoute.PARTNER -> {
                    onSetPendingIntent(null)
                    route = if (authState.staffBusinesses.isNotEmpty() || authState.pendingInvite != null) {
                        RootRoute.ROLE_SELECTOR
                    } else {
                        RootRoute.ENROLMENT
                    }
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(authState.activeBusiness?.id, authState.activeRole, authState.user?.uid) {
        val role = authState.activeRole
        if (role == AppRole.BUSINESS_ADMIN || role == AppRole.PARTNER_EMPLOYEE) {
            adminVm.bindBusiness(
                business = authState.activeBusiness,
                viewerUid = authState.user?.uid,
                isOwner = role == AppRole.BUSINESS_ADMIN
            )
        } else {
            adminVm.bindBusiness(null, null, false)
        }
    }

    LaunchedEffect(authState.bannerMessage) {
        authState.bannerMessage?.let {
            globalSnackbar.showSnackbar(it)
            authVm.clearMessages()
        }
    }

    fun navigateByRole(role: AppRole, businessId: String? = null) {
        authVm.selectRole(role, businessId)
        route = when (role) {
            AppRole.CUSTOMER -> RootRoute.CUSTOMER
            AppRole.BUSINESS_ADMIN -> RootRoute.ADMIN
            AppRole.PARTNER_EMPLOYEE -> RootRoute.PARTNER
            AppRole.SUPER_ADMIN -> RootRoute.SUPER_ADMIN
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (route) {
            RootRoute.WELCOME -> {
                WelcomeScreen(
                    authState = authState,
                    onLanguageChange = { authVm.setLanguage(it) },
                    onToggleDarkMode = { authVm.toggleDarkMode() },
                    onGoogleSignIn = {
                        authVm.signInWithGoogle(activityContext)
                    },
                    onUserEnrolmentClick = {
                        if (authState.user == null) {
                            onSetPendingIntent(RootRoute.ENROLMENT)
                            authVm.signInWithGoogle(activityContext)
                        } else if (authState.profile == null) {
                            route = RootRoute.ENROLMENT
                        } else {
                            route = RootRoute.ROLE_SELECTOR
                        }
                    },
                    onAdminRoleClick = {
                        if (authState.user == null) {
                            onSetPendingIntent(RootRoute.REGISTER_BUSINESS)
                            authVm.signInWithGoogle(activityContext)
                        } else if (authState.ownedBusinesses.isEmpty()) {
                            route = RootRoute.REGISTER_BUSINESS
                        } else {
                            navigateByRole(AppRole.BUSINESS_ADMIN, authState.ownedBusinesses.first().id)
                        }
                    },
                    onPartnerRoleClick = {
                        if (authState.user == null) {
                            onSetPendingIntent(RootRoute.PARTNER)
                            authVm.signInWithGoogle(activityContext)
                        } else if (authState.staffBusinesses.isNotEmpty() || authState.pendingInvite != null) {
                            route = RootRoute.ROLE_SELECTOR
                        } else {
                            route = RootRoute.ENROLMENT
                        }
                    },
                    onSuperAdminLongPress = {
                        if (effectiveIsSuperAdmin) {
                            navigateByRole(AppRole.SUPER_ADMIN)
                        } else if (authState.user == null) {
                            onSetPendingIntent(RootRoute.SUPER_ADMIN)
                            authVm.signInWithGoogle(activityContext)
                        } else {
                            onSetSuperAdminDeniedEmail(authState.user.email ?: "your current Google account")
                        }
                    },
                    onSignOut = { authVm.signOut() }
                )
            }

            RootRoute.ENROLMENT -> {
                BackHandler { route = RootRoute.WELCOME }
                UserEnrolmentScreen(
                    authState = authState,
                    onSaveProfile = { name, mobile, verified, city, photo, addresses ->
                        authVm.saveUserProfile(name, mobile, verified, city, photo, addresses) {
                            route = RootRoute.ROLE_SELECTOR
                        }
                    },
                    onContinueToCustomer = { navigateByRole(AppRole.CUSTOMER) },
                    onBack = { route = RootRoute.WELCOME }
                )
            }

            RootRoute.ROLE_SELECTOR -> {
                BackHandler { route = RootRoute.WELCOME }
                RoleSelectorScreen(
                    authState = authState,
                    onAcceptInvite = {
                        authState.pendingInvite?.let { inv ->
                            authVm.acceptInvite(inv) {
                                route = RootRoute.PARTNER
                            }
                        }
                    },
                    onSelectRole = { role, bizId -> navigateByRole(role, bizId) },
                    onRegisterNewBusiness = { route = RootRoute.REGISTER_BUSINESS },
                    onSignOut = { authVm.signOut() }
                )
            }

            RootRoute.REGISTER_BUSINESS -> {
                BackHandler {
                    route = if (authState.user != null) RootRoute.ROLE_SELECTOR else RootRoute.WELCOME
                }
                BusinessRegistrationWizardScreen(
                    authState = authState,
                    existingBusiness = null,
                    isBusy = adminState.isBusy,
                    errorMessage = adminState.errorMessage,
                    onSaveOrSubmit = { biz, branch, isDraft ->
                        adminVm.registerBusiness(biz, branch, isDraft) { bizId ->
                            navigateByRole(AppRole.BUSINESS_ADMIN, bizId)
                        }
                    },
                    onResubmit = {},
                    onCancel = {
                        route = if (authState.user != null) RootRoute.ROLE_SELECTOR else RootRoute.WELCOME
                    }
                )
            }

            RootRoute.CUSTOMER -> {
                BackHandler { route = RootRoute.ROLE_SELECTOR }
                CustomerShell(
                    authState = authState,
                    customerState = customerState,
                    onRefreshLocation = { customerVm.refreshLocation() },
                    onCategoryFilter = { customerVm.setCategoryFilter(it) },
                    onSearchQuery = { customerVm.setSearchQuery(it) },
                    onVisitBranch = { branch ->
                        authVm.recordRecentShop(branch.businessId)
                        customerVm.openStorefront(branch, authState.user?.uid)
                    },
                    onExitStorefront = { customerVm.exitStorefront() },
                    onToggleFavourite = { authVm.toggleFavouriteShop(it) },
                    onSelectProduct = { id -> if (id != null) customerVm.selectProduct(id) },
                    onAddToCart = { prod, variant, delta -> customerVm.addToCart(prod, variant, delta) },
                    onRemoveFromCart = { brId, prodId, variant -> customerVm.removeFromCart(brId, prodId, variant) },
                    onApplyCoupon = { customerVm.applyCoupon(it) },
                    onClearCoupon = { customerVm.clearCoupon() },
                    onPlaceOrder = { br, fulfill, addr, method, payStatus, notes ->
                        val biz = customerState.businesses.firstOrNull { it.id == br.businessId }
                            ?: com.example.data.model.Business(
                                id = br.businessId,
                                businessName = br.businessName,
                                ownerUid = br.ownerUid,
                                staffUids = br.staffUids
                            )
                        customerVm.placeOrder(
                            branch = br,
                            business = biz,
                            customerUid = authState.user?.uid.orEmpty(),
                            customerName = authState.profile?.fullName ?: authState.user?.displayName ?: "Customer",
                            customerMobile = authState.profile?.mobileNumber.orEmpty(),
                            fulfillmentType = fulfill,
                            deliveryAddress = addr,
                            paymentMethod = method,
                            paymentStatus = payStatus,
                            customerNotes = notes
                        ) {}
                    },
                    onCancelOrder = { customerVm.cancelOrder(it) },
                    onRequestReturn = { ord, reason -> customerVm.requestReturn(ord, reason) },
                    onSubmitReview = { biz, rating, comment ->
                        customerVm.submitReview(
                            biz,
                            authState.user?.uid.orEmpty(),
                            authState.profile?.fullName ?: authState.user?.displayName ?: "Customer",
                            rating,
                            comment
                        )
                    },
                    onSendEnquiry = { biz, subject, message ->
                        customerVm.sendEnquiry(
                            biz,
                            authState.user?.uid.orEmpty(),
                            authState.profile?.fullName ?: authState.user?.displayName ?: "Customer",
                            subject,
                            message
                        )
                    },
                    onRequestCreditCorrection = { bizId, entryId, note ->
                        customerVm.requestCreditCorrection(bizId, entryId, note)
                    },
                    onUpdateProfile = { name, mobile, verified, city, photo, addresses ->
                        authVm.saveUserProfile(name, mobile, verified, city, photo, addresses)
                    },
                    onLanguageChange = { authVm.setLanguage(it) },
                    onToggleDarkMode = { authVm.toggleDarkMode() },
                    onMarkNotificationRead = { authVm.markNotificationRead(it) },
                    onSwitchRole = { route = RootRoute.ROLE_SELECTOR },
                    onRegisterBusiness = { route = RootRoute.REGISTER_BUSINESS },
                    onSignOut = { authVm.signOut() },
                    onClearMessages = { customerVm.clearMessages() }
                )
            }

            RootRoute.ADMIN -> {
                BackHandler { route = RootRoute.ROLE_SELECTOR }
                AdminShell(
                    authState = authState,
                    adminState = adminState,
                    adminVm = adminVm,
                    userRoleState = userRoleState,
                    onRefreshVerificationStatus = { userRoleVm.refreshVerificationStatus() },
                    onMarkNotificationRead = { authVm.markNotificationRead(it) },
                    onSwitchRole = { route = RootRoute.ROLE_SELECTOR },
                    onRegisterNewBusiness = { route = RootRoute.REGISTER_BUSINESS },
                    onSwitchAccount = { authVm.switchGoogleAccount(activityContext) }
                )
            }

            RootRoute.PARTNER -> {
                BackHandler { route = RootRoute.ROLE_SELECTOR }
                PartnerShell(
                    authState = authState,
                    adminState = adminState,
                    adminVm = adminVm,
                    onMarkNotificationRead = { authVm.markNotificationRead(it) },
                    onSwitchRole = { route = RootRoute.ROLE_SELECTOR }
                )
            }

            RootRoute.SUPER_ADMIN -> {
                BackHandler { route = RootRoute.ROLE_SELECTOR }
                SuperAdminScreen(
                    authState = authState,
                    state = superAdminState,
                    vm = superAdminVm,
                    onSwitchRole = { route = RootRoute.ROLE_SELECTOR }
                )
            }
        }

        superAdminDeniedEmail?.let { deniedEmail ->
            AlertDialog(
                onDismissRequest = { onSetSuperAdminDeniedEmail(null) },
                icon = {
                    Icon(
                        Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("Super Admin Access Restricted") },
                text = {
                    Text(
                        "Signed in as $deniedEmail. This Google account does not have Super Admin permissions. Switch to an authorized Super Admin Google account to open the platform verification portal."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onSetSuperAdminDeniedEmail(null)
                            onSetPendingIntent(RootRoute.SUPER_ADMIN)
                            authVm.switchGoogleAccount(activityContext)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("superadmin_switch_account_button")
                    ) {
                        Text("Switch Google Account")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { onSetSuperAdminDeniedEmail(null) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("superadmin_restricted_dismiss_button")
                    ) {
                        Text("Cancel")
                    }
                },
                modifier = Modifier.testTag("superadmin_restricted_dialog")
            )
        }

        SnackbarHost(
            hostState = globalSnackbar,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
