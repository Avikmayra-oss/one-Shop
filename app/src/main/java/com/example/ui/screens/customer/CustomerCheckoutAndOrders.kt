package com.example.ui.screens.customer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.InvoiceDocumentData
import com.example.core.InvoiceLine
import com.example.core.InvoicePdfHelper
import com.example.core.UpiPaymentHelper
import com.example.data.model.Branch
import com.example.data.model.OrderRecord
import com.example.data.model.Product
import com.example.localization.LocalAppCopy
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.CustomerUiState

@Composable
fun CustomerCartAndCheckoutDialog(
    authState: AuthUiState,
    customerState: CustomerUiState,
    onUpdateQty: (Product, String, Int) -> Unit,
    onRemoveItem: (String, String, String) -> Unit,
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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val copy = LocalAppCopy.current
    val branchEntries = customerState.cartByBranch.entries.toList()
    var selectedBranchId by remember(branchEntries) {
        mutableStateOf(branchEntries.firstOrNull()?.key.orEmpty())
    }
    val activeBranch = customerState.branches.firstOrNull { it.id == selectedBranchId }
    val activeItems = customerState.cartByBranch[selectedBranchId].orEmpty()

    var fulfillment by remember(activeBranch) {
        mutableStateOf(if (activeBranch?.deliveryEnabled == true) "Delivery" else "Pickup")
    }
    var deliveryAddress by remember(authState.profile) {
        mutableStateOf(authState.profile?.savedAddresses?.firstOrNull().orEmpty())
    }
    var paymentMethod by remember { mutableStateOf("Cash at Store") }
    var couponCode by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var pendingUpiBranch by remember { mutableStateOf<Branch?>(null) }

    val upiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val (status, _) = UpiPaymentHelper.parseUpiResponse(result.data)
        val br = pendingUpiBranch ?: return@rememberLauncherForActivityResult
        val payStatus = if (status == "SUCCESS" || status == "SUBMITTED") "Successful" else "Pending"
        onPlaceOrder(br, fulfillment, deliveryAddress, "UPI", payStatus, notes)
        pendingUpiBranch = null
        onDismiss()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cart & Checkout", style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onDismiss) { Text("Close") }
                }

                if (branchEntries.isEmpty()) {
                    EmptyStateCard(
                        title = "Your cart is empty",
                        subtitle = "Browse nearby verified shops and tap Add to Cart.",
                        showIllustration = false
                    )
                } else {
                    if (branchEntries.size > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            branchEntries.forEach { (brId, _) ->
                                val br = customerState.branches.firstOrNull { it.id == brId }
                                FilterChip(
                                    selected = selectedBranchId == brId,
                                    onClick = { selectedBranchId = brId },
                                    label = { Text(br?.businessName ?: brId) }
                                )
                            }
                        }
                    }

                    customerState.priceChangedMessage?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }

                    activeItems.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.product.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${formatInr(item.product.effectivePrice)} × ${item.quantity}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { onUpdateQty(item.product, item.selectedVariant, -1) }) { Text("-") }
                                Text("${item.quantity}")
                                TextButton(onClick = { onUpdateQty(item.product, item.selectedVariant, 1) }) { Text("+") }
                                TextButton(onClick = { onRemoveItem(selectedBranchId, item.product.id, item.selectedVariant) }) {
                                    Text("×")
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = couponCode,
                            onValueChange = { couponCode = it },
                            label = { Text("Coupon Code") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { onApplyCoupon(couponCode) }, enabled = couponCode.isNotBlank()) {
                            Text("Apply")
                        }
                    }
                    customerState.appliedCoupon?.let {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(label = "Applied: ${it.code}")
                            TextButton(onClick = onClearCoupon) { Text("Remove") }
                        }
                    }

                    Text("Fulfillment", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = fulfillment == "Pickup",
                            onClick = {
                                fulfillment = "Pickup"
                                if (paymentMethod == "Cash on Delivery") paymentMethod = "Cash at Store"
                            },
                            label = { Text("Store Pickup") }
                        )
                        if (activeBranch?.deliveryEnabled == true) {
                            FilterChip(
                                selected = fulfillment == "Delivery",
                                onClick = {
                                    fulfillment = "Delivery"
                                    if (paymentMethod == "Cash at Store") paymentMethod = "Cash on Delivery"
                                },
                                label = { Text("Home Delivery") }
                            )
                        }
                    }

                    if (fulfillment == "Delivery") {
                        OutlinedTextField(
                            value = deliveryAddress,
                            onValueChange = { deliveryAddress = it },
                            label = { Text("Delivery Address *") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Text("Payment Method", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val cashLabel = if (fulfillment == "Delivery") "Cash on Delivery" else "Cash at Store"
                        listOf(cashLabel, "UPI", "Credit / Udhaar").forEach { method ->
                            FilterChip(
                                selected = paymentMethod == method,
                                onClick = { paymentMethod = method },
                                label = { Text(method) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Order Notes (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    val subtotal = activeItems.sumOf { it.product.effectivePrice * it.quantity }
                    val tax = activeItems.sumOf { (it.product.effectivePrice * it.quantity) * (it.product.taxPercent / 100.0) }
                    val fee = if (fulfillment == "Delivery") activeBranch?.deliveryFee ?: 0.0 else 0.0
                    val discount = customerState.appliedCoupon?.let { c ->
                        if (subtotal >= c.minPurchase) {
                            if (c.discountType == "Percent") subtotal * (c.discountValue / 100.0) else c.discountValue
                        } else 0.0
                    } ?: 0.0
                    val total = (subtotal - discount + tax + fee).coerceAtLeast(0.0)

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Subtotal: ${formatInr(subtotal)}", style = MaterialTheme.typography.bodySmall)
                        if (discount > 0.0) Text("Discount: -${formatInr(discount)}", style = MaterialTheme.typography.bodySmall)
                        Text("Tax: ${formatInr(tax)}", style = MaterialTheme.typography.bodySmall)
                        if (fee > 0.0) Text("Delivery Fee: ${formatInr(fee)}", style = MaterialTheme.typography.bodySmall)
                        Text("Total Payable: ${formatInr(total)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }

                    Button(
                        onClick = {
                            val br = activeBranch ?: return@Button
                            if (paymentMethod == "UPI" && UpiPaymentHelper.hasUpiApp(context)) {
                                pendingUpiBranch = br
                                val upiIntent = UpiPaymentHelper.buildUpiIntent(
                                    payeeName = br.businessName,
                                    transactionRef = "OS${System.currentTimeMillis()}",
                                    note = "Order from ${br.businessName}",
                                    amount = total
                                )
                                upiLauncher.launch(upiIntent)
                            } else {
                                onPlaceOrder(
                                    br,
                                    fulfillment,
                                    deliveryAddress,
                                    paymentMethod,
                                    if (paymentMethod == "UPI") "Processing" else "Pending",
                                    notes
                                )
                                onDismiss()
                            }
                        },
                        enabled = !customerState.isBusy && (fulfillment != "Delivery" || deliveryAddress.isNotBlank()),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("place_order_button")
                    ) {
                        Text(copy.placeOrder)
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerOrdersContent(
    orders: List<OrderRecord>,
    branches: List<Branch>,
    onCancelOrder: (OrderRecord) -> Unit,
    onRequestReturn: (OrderRecord, String) -> Unit
) {
    val context = LocalContext.current
    var returnOrder by remember { mutableStateOf<OrderRecord?>(null) }
    var returnReason by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("My Orders (${orders.size})", style = MaterialTheme.typography.titleLarge) }
        if (orders.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No orders placed yet",
                    subtitle = "Your pickup and home delivery orders with PDF invoices will appear here."
                )
            }
        } else {
            items(orders, key = { it.id }) { order ->
                val br = branches.firstOrNull { it.id == order.branchId }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(order.businessName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${order.invoiceNumber} • ${formatTimestamp(order.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(label = order.orderStatus)
                        }
                        Text(
                            "${order.items.size} items • ${order.fulfillmentType} • ${order.paymentMethod} (${order.paymentStatus})",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Total: ${formatInr(order.totalAmount)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (order.statusHistory.isNotEmpty()) {
                            Text(
                                order.statusHistory.joinToString(" → "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (order.returnStatus.isNotBlank()) {
                            StatusPill(
                                label = "Return: ${order.returnStatus}",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val pdf = InvoicePdfHelper.generateInvoicePdf(
                                        context,
                                        InvoiceDocumentData(
                                            invoiceNumber = order.invoiceNumber,
                                            businessName = order.businessName,
                                            branchName = order.branchName,
                                            branchAddress = br?.address.orEmpty(),
                                            dateMillis = (order.createdAt?.seconds ?: (System.currentTimeMillis() / 1000)) * 1000,
                                            customerName = order.customerName,
                                            customerMobile = order.customerMobile,
                                            lines = order.items.map {
                                                InvoiceLine(it.productName, it.quantity.toInt(), it.unitPrice, it.lineTotal * (it.taxPercent / 100.0), it.lineTotal)
                                            },
                                            subtotal = order.subtotal,
                                            discount = order.discountAmount,
                                            tax = order.taxAmount,
                                            deliveryFee = order.deliveryFee,
                                            grandTotal = order.totalAmount,
                                            paymentMethod = order.paymentMethod,
                                            paymentStatus = order.paymentStatus
                                        )
                                    )
                                    InvoicePdfHelper.printPdfFile(context, pdf, "Invoice_${order.invoiceNumber}")
                                }
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Print")
                            }
                            OutlinedButton(
                                onClick = {
                                    val pdf = InvoicePdfHelper.generateInvoicePdf(
                                        context,
                                        InvoiceDocumentData(
                                            invoiceNumber = order.invoiceNumber,
                                            businessName = order.businessName,
                                            branchName = order.branchName,
                                            branchAddress = br?.address.orEmpty(),
                                            dateMillis = (order.createdAt?.seconds ?: (System.currentTimeMillis() / 1000)) * 1000,
                                            customerName = order.customerName,
                                            customerMobile = order.customerMobile,
                                            lines = order.items.map {
                                                InvoiceLine(it.productName, it.quantity.toInt(), it.unitPrice, it.lineTotal * (it.taxPercent / 100.0), it.lineTotal)
                                            },
                                            subtotal = order.subtotal,
                                            discount = order.discountAmount,
                                            tax = order.taxAmount,
                                            deliveryFee = order.deliveryFee,
                                            grandTotal = order.totalAmount,
                                            paymentMethod = order.paymentMethod,
                                            paymentStatus = order.paymentStatus
                                        )
                                    )
                                    InvoicePdfHelper.shareFile(context, pdf, "application/pdf", "Share Invoice")
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Share")
                            }
                            if (order.orderStatus in listOf("Placed", "Accepted")) {
                                TextButton(onClick = { onCancelOrder(order) }) { Text("Cancel") }
                            }
                            if (order.orderStatus == "Completed" && order.returnStatus.isBlank()) {
                                TextButton(onClick = { returnOrder = order }) { Text("Return") }
                            }
                        }
                    }
                }
            }
        }
    }

    returnOrder?.let { ord ->
        AlertDialog(
            onDismissRequest = { returnOrder = null },
            title = { Text("Request Return • ${ord.invoiceNumber}") },
            text = {
                OutlinedTextField(
                    value = returnReason,
                    onValueChange = { returnReason = it },
                    label = { Text("Reason for return") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestReturn(ord, returnReason.ifBlank { "Item return requested" })
                        returnOrder = null
                        returnReason = ""
                    }
                ) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { returnOrder = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun CustomerFavouritesContent(
    authState: AuthUiState,
    customerState: CustomerUiState,
    onVisitBranch: (Branch) -> Unit,
    onToggleFavourite: (String) -> Unit
) {
    val favIds = authState.profile?.favouriteShopIds.orEmpty()
    val recentIds = authState.profile?.recentShopIds.orEmpty()
    val favBranches = customerState.branches.filter { it.businessId in favIds }
    val recentBranches = customerState.branches.filter { it.businessId in recentIds && it.businessId !in favIds }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Favourite Shops (${favBranches.size})", style = MaterialTheme.typography.titleLarge) }
        if (favBranches.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No favourite shops yet",
                    subtitle = "Tap the heart icon on any shop card or storefront to save it here.",
                    showIllustration = false
                )
            }
        } else {
            items(favBranches, key = { "fav_${it.id}" }) { br ->
                ShopBranchCard(
                    branch = br,
                    business = customerState.businesses.firstOrNull { it.id == br.businessId },
                    customerLocation = customerState.customerLocation,
                    isFavourite = true,
                    onToggleFavourite = { onToggleFavourite(br.businessId) },
                    onVisit = { onVisitBranch(br) }
                )
            }
        }

        if (recentBranches.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("Recently Visited", style = MaterialTheme.typography.titleMedium)
            }
            items(recentBranches, key = { "rec_${it.id}" }) { br ->
                ShopBranchCard(
                    branch = br,
                    business = customerState.businesses.firstOrNull { it.id == br.businessId },
                    customerLocation = customerState.customerLocation,
                    isFavourite = false,
                    onToggleFavourite = { onToggleFavourite(br.businessId) },
                    onVisit = { onVisitBranch(br) }
                )
            }
        }
    }
}

@Composable
fun CustomerProfileContent(
    authState: AuthUiState,
    onUpdateProfile: (String, String, Boolean, String, String, List<String>) -> Unit,
    onLanguageChange: (String) -> Unit,
    onToggleDarkMode: () -> Unit,
    onSwitchRole: () -> Unit,
    onRegisterBusiness: () -> Unit,
    onSignOut: () -> Unit
) {
    val profile = authState.profile
    var fullName by remember(profile) { mutableStateOf(profile?.fullName ?: authState.user?.displayName.orEmpty()) }
    var mobile by remember(profile) { mutableStateOf(profile?.mobileNumber.orEmpty()) }
    var cityArea by remember(profile) { mutableStateOf(profile?.cityArea.orEmpty()) }
    var address by remember(profile) { mutableStateOf(profile?.savedAddresses?.firstOrNull().orEmpty()) }
    var photoUri by remember(profile) { mutableStateOf(profile?.photoUri.orEmpty()) }
    var showLangMenu by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? -> if (uri != null) photoUri = uri.toString() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("My Profile", style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (photoUri.isNotBlank()) {
                AsyncImage(
                    model = photoUri,
                    contentDescription = "Avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(CircleShape)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(authState.user?.email.orEmpty(), style = MaterialTheme.typography.bodySmall)
                Text("Loyalty Points: ${profile?.loyaltyPoints ?: 0}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            OutlinedButton(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            ) { Text("Photo") }
        }

        OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile Number") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = cityArea, onValueChange = { cityArea = it }, label = { Text("City / Area") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Saved Delivery Address") }, modifier = Modifier.fillMaxWidth())

        Button(
            onClick = {
                onUpdateProfile(
                    fullName,
                    mobile,
                    profile?.mobileVerified ?: true,
                    cityArea,
                    photoUri,
                    listOf(address.trim()).filter { it.isNotBlank() }
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save Profile") }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Language, contentDescription = null)
                Text("Language (${authState.languageCode.uppercase()})")
            }
            TextButton(onClick = { showLangMenu = true }) { Text("Change") }
            DropdownMenu(expanded = showLangMenu, onDismissRequest = { showLangMenu = false }) {
                DropdownMenuItem(text = { Text("English") }, onClick = { showLangMenu = false; onLanguageChange("en") })
                DropdownMenuItem(text = { Text("हिन्दी") }, onClick = { showLangMenu = false; onLanguageChange("hi") })
                DropdownMenuItem(text = { Text("বাংলা") }, onClick = { showLangMenu = false; onLanguageChange("bn") })
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.DarkMode, contentDescription = null)
                Text("Dark Theme")
            }
            Switch(checked = authState.darkMode, onCheckedChange = { onToggleDarkMode() })
        }

        OutlinedButton(onClick = onSwitchRole, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.SwapHoriz, contentDescription = null)
            Text(" Switch Role / Workspace")
        }
        OutlinedButton(onClick = onRegisterBusiness, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.AddBusiness, contentDescription = null)
            Text(" Register a Business on ONE SHOP")
        }
        TextButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
            Text("Sign Out", color = MaterialTheme.colorScheme.error)
        }
    }
}
