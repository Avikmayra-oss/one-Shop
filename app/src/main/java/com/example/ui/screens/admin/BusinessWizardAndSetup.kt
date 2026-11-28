package com.example.ui.screens.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.MapLocationPickerDialog
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.BusinessCategories
import com.example.ui.components.StatusPill
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.BusinessVerificationState
import com.example.viewmodel.UserRoleUiState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BusinessRegistrationWizardScreen(
    authState: AuthUiState,
    existingBusiness: Business? = null,
    isBusy: Boolean,
    errorMessage: String?,
    onSaveOrSubmit: (Business, Branch, Boolean) -> Unit,
    onResubmit: (Business) -> Unit,
    onCancel: () -> Unit
) {
    var step by remember { mutableIntStateOf(1) }
    var ownerName by remember(existingBusiness) {
        mutableStateOf(existingBusiness?.ownerName ?: authState.profile?.fullName ?: authState.user?.displayName.orEmpty())
    }
    var ownerMobile by remember(existingBusiness) {
        mutableStateOf(existingBusiness?.ownerMobile ?: authState.profile?.mobileNumber.orEmpty())
    }
    var ownerEmail by remember(existingBusiness) {
        mutableStateOf(existingBusiness?.ownerEmail ?: authState.user?.email.orEmpty())
    }
    var businessName by remember(existingBusiness) { mutableStateOf(existingBusiness?.businessName.orEmpty()) }
    var selectedCategories by remember(existingBusiness) {
        mutableStateOf(existingBusiness?.categories?.ifEmpty { listOf("Grocery") } ?: listOf("Grocery"))
    }
    var description by remember(existingBusiness) { mutableStateOf(existingBusiness?.description.orEmpty()) }
    var logoUri by remember(existingBusiness) { mutableStateOf(existingBusiness?.logoUri.orEmpty()) }
    var contactNumber by remember(existingBusiness) { mutableStateOf(existingBusiness?.contactNumber ?: ownerMobile) }
    var address by remember(existingBusiness) { mutableStateOf(existingBusiness?.address.orEmpty()) }
    var area by remember(existingBusiness) { mutableStateOf(existingBusiness?.area.orEmpty()) }
    var city by remember(existingBusiness) { mutableStateOf(existingBusiness?.city.orEmpty()) }
    var stateName by remember(existingBusiness) { mutableStateOf(existingBusiness?.state.orEmpty()) }
    var pinCode by remember(existingBusiness) { mutableStateOf(existingBusiness?.pinCode.orEmpty()) }
    var lat by remember(existingBusiness) { mutableStateOf(existingBusiness?.latitude ?: 0.0) }
    var lng by remember(existingBusiness) { mutableStateOf(existingBusiness?.longitude ?: 0.0) }
    var branchName by remember { mutableStateOf("Main Branch") }
    var operatingHours by remember(existingBusiness) {
        mutableStateOf(existingBusiness?.operatingHours ?: "9:00 AM - 9:00 PM")
    }
    var closingDays by remember(existingBusiness) { mutableStateOf(existingBusiness?.closingDays ?: "None") }
    var deliveryEnabled by remember(existingBusiness) { mutableStateOf(existingBusiness?.deliveryEnabled ?: true) }
    var pickupEnabled by remember(existingBusiness) { mutableStateOf(existingBusiness?.pickupEnabled ?: true) }
    var deliveryFee by remember { mutableStateOf("25") }
    var minOrder by remember { mutableStateOf("100") }
    var gstin by remember(existingBusiness) { mutableStateOf(existingBusiness?.gstin.orEmpty()) }
    var documentNote by remember(existingBusiness) {
        mutableStateOf(existingBusiness?.documentNames?.joinToString(", ").orEmpty())
    }
    var showMapPicker by remember { mutableStateOf(false) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? -> if (uri != null) logoUri = uri.toString() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Register Business (Step $step / 6)") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LinearProgressIndicator(progress = { step / 6f }, modifier = Modifier.fillMaxWidth())

            errorMessage?.let {
                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.small) {
                    Text(it, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.padding(10.dp))
                }
            }

            when (step) {
                1 -> {
                    Text("1. Owner Information", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Owner Full Name *") }, modifier = Modifier.fillMaxWidth().testTag("wiz_owner_name"))
                    OutlinedTextField(
                        value = ownerMobile,
                        onValueChange = { ownerMobile = it },
                        label = { Text("Owner Mobile *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth().testTag("wiz_owner_mobile")
                    )
                    OutlinedTextField(value = ownerEmail, onValueChange = { ownerEmail = it }, label = { Text("Owner Email") }, modifier = Modifier.fillMaxWidth())
                }
                2 -> {
                    Text("2. Business Details", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(value = businessName, onValueChange = { businessName = it }, label = { Text("Shop / Business Name *") }, modifier = Modifier.fillMaxWidth().testTag("wiz_business_name"))
                    Text("Select Business Categories", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BusinessCategories.all.forEach { cat ->
                            val selected = cat in selectedCategories
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedCategories = if (selected && selectedCategories.size > 1) {
                                        selectedCategories - cat
                                    } else if (!selected) {
                                        selectedCategories + cat
                                    } else selectedCategories
                                },
                                label = { Text(cat) }
                            )
                        }
                    }
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Short Description") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Text(if (logoUri.isBlank()) "Pick Shop Logo" else "Logo Selected ✓")
                        }
                    }
                }
                3 -> {
                    Text("3. Address & GPS Map Pin", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(value = branchName, onValueChange = { branchName = it }, label = { Text("Main Branch Name") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = contactNumber, onValueChange = { contactNumber = it }, label = { Text("Store Contact Number") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Street Address *") }, modifier = Modifier.fillMaxWidth().testTag("wiz_address"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = area, onValueChange = { area = it }, label = { Text("Area / Locality") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City *") }, modifier = Modifier.weight(1f).testTag("wiz_city"))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = stateName, onValueChange = { stateName = it }, label = { Text("State") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = pinCode, onValueChange = { pinCode = it }, label = { Text("PIN Code") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedButton(onClick = { showMapPicker = true }, modifier = Modifier.fillMaxWidth().testTag("wiz_map_picker_button")) {
                        Icon(Icons.Default.LocationOn, contentDescription = null)
                        Text(if (lat != 0.0) " Pin Placed (%.4f, %.4f)".format(lat, lng) else " Pick Exact Location on Google Map")
                    }
                }
                4 -> {
                    Text("4. Operating Hours & Fulfillment", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(value = operatingHours, onValueChange = { operatingHours = it }, label = { Text("Operating Hours") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = closingDays, onValueChange = { closingDays = it }, label = { Text("Weekly Closing Day(s)") }, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Home Delivery Enabled")
                        Switch(checked = deliveryEnabled, onCheckedChange = { deliveryEnabled = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Store Pickup Enabled")
                        Switch(checked = pickupEnabled, onCheckedChange = { pickupEnabled = it })
                    }
                    if (deliveryEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = deliveryFee, onValueChange = { deliveryFee = it }, label = { Text("Delivery Fee (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                            OutlinedTextField(value = minOrder, onValueChange = { minOrder = it }, label = { Text("Min Order (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                        }
                    }
                }
                5 -> {
                    Text("5. Tax & Verification (Optional)", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(value = gstin, onValueChange = { gstin = it }, label = { Text("GSTIN / Registration ID (Optional)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = documentNote, onValueChange = { documentNote = it }, label = { Text("Trade License / Verification Reference") }, modifier = Modifier.fillMaxWidth())
                    Text(
                        "You start on the BASIC plan automatically. Paid tier upgrades (GROWTH / PREMIUM) are managed by Super Admin after verification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                6 -> {
                    Text("6. Review & Submit", style = MaterialTheme.typography.titleLarge)
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Business: $businessName", style = MaterialTheme.typography.titleMedium)
                            Text("Owner: $ownerName ($ownerMobile)")
                            Text("Categories: ${selectedCategories.joinToString()}")
                            Text("Address: $address, $area, $city $pinCode")
                            Text("Hours: $operatingHours • Delivery: $deliveryEnabled • Pickup: $pickupEnabled")
                            Text("Plan: BASIC (Trial)")
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step > 1) {
                    OutlinedButton(onClick = { step-- }, modifier = Modifier.weight(1f)) {
                        Text("Previous")
                    }
                }
                if (step < 6) {
                    val canProceed = when (step) {
                        1 -> ownerName.isNotBlank() && ownerMobile.filter { it.isDigit() }.length >= 10
                        2 -> businessName.isNotBlank()
                        3 -> address.isNotBlank() && city.isNotBlank()
                        else -> true
                    }
                    Button(
                        onClick = { step++ },
                        enabled = canProceed,
                        modifier = Modifier.weight(1f).testTag("wiz_next_button")
                    ) {
                        Text("Next")
                    }
                } else {
                    val bizModel = Business(
                        id = existingBusiness?.id.orEmpty(),
                        ownerUid = authState.user?.uid.orEmpty(),
                        ownerName = ownerName,
                        ownerMobile = ownerMobile,
                        ownerEmail = ownerEmail,
                        businessName = businessName,
                        categories = selectedCategories,
                        description = description,
                        logoUri = logoUri,
                        contactNumber = contactNumber.ifBlank { ownerMobile },
                        address = address,
                        area = area,
                        city = city,
                        state = stateName,
                        pinCode = pinCode,
                        latitude = lat,
                        longitude = lng,
                        operatingHours = operatingHours,
                        closingDays = closingDays,
                        deliveryEnabled = deliveryEnabled,
                        pickupEnabled = pickupEnabled,
                        gstin = gstin,
                        documentNames = documentNote.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    )
                    val branchModel = Branch(
                        businessName = businessName,
                        ownerUid = authState.user?.uid.orEmpty(),
                        branchName = branchName,
                        categories = selectedCategories,
                        address = address,
                        area = area,
                        city = city,
                        pinCode = pinCode,
                        contactNumber = contactNumber.ifBlank { ownerMobile },
                        latitude = lat,
                        longitude = lng,
                        openingHours = operatingHours,
                        deliveryEnabled = deliveryEnabled,
                        deliveryFee = deliveryFee.toDoubleOrNull() ?: 25.0,
                        minOrderAmount = minOrder.toDoubleOrNull() ?: 100.0
                    )
                    if (existingBusiness == null) {
                        OutlinedButton(
                            onClick = { onSaveOrSubmit(bizModel, branchModel, true) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) { Text("Save Draft") }
                        Button(
                            onClick = { onSaveOrSubmit(bizModel, branchModel, false) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("wiz_submit_button")
                        ) { Text("Submit") }
                    } else {
                        Button(
                            onClick = { onResubmit(bizModel) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("wiz_resubmit_button")
                        ) { Text("Resubmit") }
                    }
                }
            }
        }
    }

    if (showMapPicker) {
        MapLocationPickerDialog(
            initialLat = lat,
            initialLng = lng,
            initialQuery = "$address $city".trim(),
            onLocationConfirmed = { pickedLat, pickedLng, formatted ->
                lat = pickedLat
                lng = pickedLng
                if (address.isBlank()) address = formatted
                showMapPicker = false
            },
            onDismiss = { showMapPicker = false }
        )
    }
}

@Composable
fun BusinessApprovalStatusScreen(
    business: Business,
    userRoleState: UserRoleUiState = UserRoleUiState(),
    isSuperAdmin: Boolean = userRoleState.canOpenSuperAdminPortal,
    signedInEmail: String? = userRoleState.email,
    onEditAndResubmit: () -> Unit,
    onRefreshStatus: () -> Unit = {},
    onSwitchRole: () -> Unit,
    onSwitchAccount: () -> Unit = {}
) {
    val verificationState = userRoleState.verificationState.takeUnless {
        it is BusinessVerificationState.NotRegistered
    } ?: com.example.viewmodel.UserRoleViewModel.resolveVerificationState(business)
    val canEdit = verificationState is BusinessVerificationState.Draft ||
        verificationState is BusinessVerificationState.Rejected
    val effectiveSuperAdmin = isSuperAdmin || userRoleState.canOpenSuperAdminPortal
    val headline = userRoleState.statusHeadline.ifBlank { "Application Status: ${business.status}" }
    val bodyMessage = userRoleState.statusMessage.ifBlank {
        when (verificationState) {
            is BusinessVerificationState.Rejected -> "Your application requires updates: ${verificationState.reason}"
            is BusinessVerificationState.Suspended -> "Your storefront is currently suspended by platform administration."
            is BusinessVerificationState.Draft -> "Your business registration is saved as a draft. Submit it for Super Admin verification to go live."
            else -> "Your store application is under Super Admin verification. Once approved, your Admin Dashboard and public Storefront activate immediately."
        }
    }
    val guidanceText = userRoleState.statusGuidance.ifBlank {
        if (effectiveSuperAdmin) {
            "Super Admin account authorized. Tap Switch Workspace and select ONE SHOP Super Admin to review and approve this store."
        } else {
            "Only an authorized Super Admin Google account can approve pending applications. Switch accounts or switch workspaces below."
        }
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Default.PendingActions,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            Text(business.businessName, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            StatusPill(label = headline)
            if (!signedInEmail.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Signed in as $signedInEmail",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = bodyMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (effectiveSuperAdmin) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = guidanceText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (effectiveSuperAdmin) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(12.dp)
                )
            }
            userRoleState.bannerMessage?.let { banner ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = banner,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            userRoleState.errorMessage?.let { err ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(20.dp))
            if (canEdit) {
                Button(
                    onClick = onEditAndResubmit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("pending_edit_resubmit_button")
                ) {
                    Text("Edit & Resubmit Application")
                }
                Spacer(Modifier.height(8.dp))
            }
            Button(
                onClick = onRefreshStatus,
                enabled = !userRoleState.isCheckingStatus,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("pending_refresh_status_button")
            ) {
                if (userRoleState.isCheckingStatus) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Check Verification Status")
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onSwitchRole,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("pending_switch_workspace_button")
            ) {
                Text("Switch Workspace")
            }
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onSwitchAccount,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("pending_switch_account_button")
            ) {
                Text("Switch Google Account")
            }
        }
    }
}

@Composable
fun FirstTimeSetupChecklistScreen(
    business: Business,
    hasProducts: Boolean,
    hasInventory: Boolean,
    hasBranches: Boolean,
    hasStaff: Boolean,
    onGoToModule: (String) -> Unit,
    onFinishSetup: () -> Unit
) {
    val steps = listOf(
        Triple("Add your first product", hasProducts, "products"),
        Triple("Verify opening stock & thresholds", hasInventory, "inventory"),
        Triple("Review store branches & map pin", hasBranches, "branches"),
        Triple("Review Cash, UPI & Udhaar settings", true, "settings"),
        Triple("Invite staff / partners (optional)", hasStaff, "employees")
    )

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Welcome, ${business.businessName}!", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Your store is approved! Complete these quick setup checks or skip directly to your dashboard.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            steps.forEach { (title, done, route) ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                            Text(title, style = MaterialTheme.typography.titleSmall)
                        }
                        TextButton(onClick = { onGoToModule(route) }) { Text("Open") }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onFinishSetup,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("complete_setup_button")
            ) {
                Text("Enter Admin Dashboard")
            }
        }
    }
}
