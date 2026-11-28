package com.example.ui.screens.welcome

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppRole
import com.example.data.model.Business
import com.example.localization.LocalAppCopy
import com.example.ui.components.LegalInfoDialog
import com.example.ui.components.OneShopLogoBadge
import com.example.ui.components.StatusPill
import com.example.viewmodel.AuthUiState

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WelcomeScreen(
    authState: AuthUiState,
    onLanguageChange: (String) -> Unit,
    onToggleDarkMode: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onUserEnrolmentClick: () -> Unit,
    onAdminRoleClick: () -> Unit,
    onPartnerRoleClick: () -> Unit,
    onSuperAdminLongPress: () -> Unit,
    onSignOut: () -> Unit
) {
    val copy = LocalAppCopy.current
    var showLangMenu by remember { mutableStateOf(false) }
    var legalDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header: Logo, App Name, Language Selector, Theme Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OneShopLogoBadge(size = 46.dp)
                        Column {
                            Text(
                                text = "ONE SHOP",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = copy.tagline,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            OutlinedButton(
                                onClick = { showLangMenu = true },
                                modifier = Modifier.testTag("language_selector_button")
                            ) {
                                Icon(Icons.Default.Language, contentDescription = "Language", modifier = Modifier.size(18.dp))
                                Text(" ${authState.languageCode.uppercase()}")
                            }
                            DropdownMenu(
                                expanded = showLangMenu,
                                onDismissRequest = { showLangMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("English (EN)") },
                                    onClick = { showLangMenu = false; onLanguageChange("en") }
                                )
                                DropdownMenuItem(
                                    text = { Text("हिन्दी (HI)") },
                                    onClick = { showLangMenu = false; onLanguageChange("hi") }
                                )
                                DropdownMenuItem(
                                    text = { Text("বাংলা (BN)") },
                                    onClick = { showLangMenu = false; onLanguageChange("bn") }
                                )
                            }
                        }
                        IconButton(onClick = onToggleDarkMode) {
                            Icon(
                                imageVector = if (authState.darkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = "Toggle theme"
                            )
                        }
                    }
                }

                // Hero Marketplace Artwork
                Card(
                    shape = RoundedCornerShape(22.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Box {
                        Image(
                            painter = painterResource(id = R.drawable.img_welcome_marketplace),
                            contentDescription = "Local marketplace",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(topEnd = 16.dp),
                            modifier = Modifier.align(Alignment.BottomStart)
                        ) {
                            Text(
                                text = copy.welcomeSubtitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                if (authState.errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = authState.errorMessage,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Auth & Enrolment Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (authState.user == null) {
                            Text("Sign in to get started", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Connect with Google Sign-In to browse nearby shops, manage your business, or join your team via mobile invite.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onGoogleSignIn,
                                enabled = !authState.isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("google_signin_button")
                            ) {
                                if (authState.isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("SIGN IN WITH GOOGLE")
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = authState.profile?.fullName?.ifBlank { authState.user.displayName ?: "Signed In" }
                                            ?: (authState.user.displayName ?: "Signed In"),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = authState.user.email.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = onSignOut) {
                                    Text("Switch Account")
                                }
                            }

                            Button(
                                onClick = onUserEnrolmentClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("user_enrolment_button")
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null)
                                Text("  ${copy.userEnrolment}")
                            }
                        }
                    }
                }

                // Multi-Role Entry Points (Customer / Admin / Partner)
                Text(
                    "Workspace Portals",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_portal_entry")
                            .clickable(onClick = onAdminRoleClick),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Storefront,
                                contentDescription = copy.adminOwner,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                copy.adminOwner,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "Register or manage branches, inventory & POS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("partner_portal_entry")
                            .clickable(onClick = onPartnerRoleClick),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Badge,
                                contentDescription = copy.partnerEmployee,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                copy.partnerEmployee,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                "Join your store via verified mobile invite",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                HorizontalDivider()

                // Legal & Support Links + Discrete Hidden Super Admin Trigger on Version Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(
                        onClick = {
                            legalDialog = copy.privacyPolicy to
                                "ONE SHOP collects your Google account email, verified mobile number, delivery addresses, and order records strictly to power storefront shopping, POS billing, and Udhaar credit ledgers. Sensitive keys remain protected and you control profile updates at any time."
                        }
                    ) { Text(copy.privacyPolicy, style = MaterialTheme.typography.labelSmall) }

                    TextButton(
                        onClick = {
                            legalDialog = copy.termsConditions to
                                "Businesses listed on ONE SHOP are reviewed by Platform Administration prior to public storefront activation. Merchants are responsible for accurate stock, tax rates, and order fulfillment."
                        }
                    ) { Text(copy.termsConditions, style = MaterialTheme.typography.labelSmall) }

                    TextButton(
                        onClick = {
                            legalDialog = copy.helpSupport to
                                "Need help with an order or store onboarding? Contact support@oneshop.local or submit an enquiry directly from any verified shop storefront."
                        }
                    ) { Text(copy.helpSupport, style = MaterialTheme.typography.labelSmall) }
                }

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ONE SHOP Enterprise • v1.0",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(
                                onClick = {},
                                onLongClick = onSuperAdminLongPress
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("version_badge_superadmin_trigger")
                    )
                }
            }
        }
    }

    legalDialog?.let { (title, body) ->
        LegalInfoDialog(title = title, body = body, onDismiss = { legalDialog = null })
    }
}

@Composable
fun UserEnrolmentScreen(
    authState: AuthUiState,
    onSaveProfile: (fullName: String, mobile: String, verified: Boolean, cityArea: String, photoUri: String, addresses: List<String>) -> Unit,
    onContinueToCustomer: () -> Unit,
    onBack: () -> Unit
) {
    val user = authState.user
    val profile = authState.profile
    var fullName by remember(profile, user) {
        mutableStateOf(profile?.fullName?.ifBlank { user?.displayName.orEmpty() } ?: user?.displayName.orEmpty())
    }
    var mobile by remember(profile) { mutableStateOf(profile?.mobileNumber.orEmpty()) }
    var mobileVerified by remember(profile) { mutableStateOf(profile?.mobileVerified ?: false) }
    var verificationCode by remember { mutableStateOf("") }
    var verificationPromptSent by remember { mutableStateOf(false) }
    var cityArea by remember(profile) { mutableStateOf(profile?.cityArea.orEmpty()) }
    var address by remember(profile) { mutableStateOf(profile?.savedAddresses?.firstOrNull().orEmpty()) }
    var photoUri by remember(profile) { mutableStateOf(profile?.photoUri.orEmpty()) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) photoUri = uri.toString()
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Complete Your Profile", style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = onBack) { Text("Back") }
            }

            Text(
                "Verify your mobile number once to unlock seamless customer shopping and automatic Partner / Employee store invites.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (photoUri.isNotBlank()) {
                    AsyncImage(
                        model = photoUri,
                        contentDescription = "Profile photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(34.dp))
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Text("Choose Photo")
                }
            }

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Full Name *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("enrolment_fullname_input")
            )

            OutlinedTextField(
                value = mobile,
                onValueChange = {
                    mobile = it
                    mobileVerified = false
                },
                label = { Text("Mobile Number (e.g. 9876543210) *") },
                leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("enrolment_mobile_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (mobileVerified) {
                    StatusPill(label = "Mobile Confirmed")
                } else {
                    OutlinedButton(
                        onClick = {
                            if (mobile.filter { it.isDigit() }.length >= 10) {
                                verificationPromptSent = true
                                mobileVerified = true
                            }
                        },
                        enabled = mobile.filter { it.isDigit() }.length >= 10
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Verify Mobile Link")
                    }
                }
            }

            if (verificationPromptSent && !mobileVerified) {
                OutlinedTextField(
                    value = verificationCode,
                    onValueChange = { verificationCode = it },
                    label = { Text("Confirmation Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = cityArea,
                onValueChange = { cityArea = it },
                label = { Text("City / Neighbourhood Area *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("enrolment_city_input")
            )

            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Default Delivery Address (optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            authState.errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    val addrs = listOf(address.trim()).filter { it.isNotBlank() }
                    onSaveProfile(fullName, mobile, mobileVerified, cityArea, photoUri, addrs)
                },
                enabled = !authState.isBusy && fullName.isNotBlank() && mobile.filter { it.isDigit() }.length >= 10,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("create_account_submit_button")
            ) {
                Text("CREATE ACCOUNT & CONTINUE")
            }

            if (profile != null) {
                OutlinedButton(
                    onClick = onContinueToCustomer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Skip & Browse Shops")
                }
            }
        }
    }
}

@Composable
fun RoleSelectorScreen(
    authState: AuthUiState,
    onAcceptInvite: () -> Unit,
    onSelectRole: (AppRole, String?) -> Unit,
    onRegisterNewBusiness: () -> Unit,
    onSignOut: () -> Unit
) {
    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Select Workspace", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        authState.profile?.fullName ?: authState.user?.email.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onSignOut) { Text("Sign Out") }
            }

            // Pending Partner Invite banner
            authState.pendingInvite?.let { invite ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Store Staff Invitation Found", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${invite.businessName} (${invite.branchName}) invited you as ${invite.designation}.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = onAcceptInvite,
                            enabled = !authState.isBusy,
                            modifier = Modifier.testTag("accept_partner_invite_button")
                        ) {
                            Text("Accept & Open Partner Workspace")
                        }
                    }
                }
            }

            RoleOptionCard(
                title = "Customer Shopping",
                subtitle = "Discover nearby shops, place orders, track deliveries & Udhaar",
                icon = Icons.Default.Person,
                badge = "Marketplace",
                onClick = { onSelectRole(AppRole.CUSTOMER, null) },
                testTag = "select_role_customer"
            )

            authState.ownedBusinesses.forEach { biz: Business ->
                RoleOptionCard(
                    title = biz.businessName,
                    subtitle = "Business Owner • ${biz.city} (${biz.status})",
                    icon = Icons.Default.Storefront,
                    badge = biz.subscriptionTier,
                    onClick = { onSelectRole(AppRole.BUSINESS_ADMIN, biz.id) },
                    testTag = "select_role_admin_${biz.id}"
                )
            }

            authState.staffBusinesses.forEach { biz: Business ->
                RoleOptionCard(
                    title = biz.businessName,
                    subtitle = "Partner / Employee Workspace",
                    icon = Icons.Default.Badge,
                    badge = "Staff",
                    onClick = { onSelectRole(AppRole.PARTNER_EMPLOYEE, biz.id) },
                    testTag = "select_role_partner_${biz.id}"
                )
            }

            if (authState.isSuperAdmin) {
                RoleOptionCard(
                    title = "ONE SHOP Super Admin",
                    subtitle = "Platform verification queue, subscriptions & moderation",
                    icon = Icons.Default.AdminPanelSettings,
                    badge = "Operator",
                    onClick = { onSelectRole(AppRole.SUPER_ADMIN, null) },
                    testTag = "select_role_superadmin"
                )
            }

            OutlinedButton(
                onClick = onRegisterNewBusiness,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("register_new_business_button")
            ) {
                Icon(Icons.Default.Shield, contentDescription = null)
                Text("  REGISTER YOUR BUSINESS")
            }
        }
    }
}

@Composable
private fun RoleOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    badge: String,
    onClick: () -> Unit,
    testTag: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusPill(label = badge)
        }
    }
}
