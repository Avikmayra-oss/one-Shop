package com.example.ui.screens.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.BarcodeScannerDialog
import com.example.core.InvoiceDocumentData
import com.example.core.InvoiceLine
import com.example.core.InvoicePdfHelper
import com.example.data.model.EmployeePermission
import com.example.data.model.PosTransaction
import com.example.ui.components.StatusPill
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.viewmodel.AdminUiState
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.AuthUiState

@Composable
fun AdminPosAndShiftScreen(
    authState: AuthUiState,
    state: AdminUiState,
    permissions: Set<EmployeePermission>,
    adminVm: AdminViewModel
) {
    val context = LocalContext.current
    val uid = authState.user?.uid.orEmpty()
    val userName = authState.profile?.fullName ?: authState.user?.displayName ?: "Cashier"
    val canApplyDiscounts = EmployeePermission.APPLY_DISCOUNTS in permissions
    val canCreateBills = EmployeePermission.CREATE_BILLS in permissions

    var search by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("Walk-in Customer") }
    var customerMobile by remember { mutableStateOf("") }
    var discountText by remember { mutableStateOf("0") }
    var paymentMethod by remember { mutableStateOf("Cash") }
    var showScanner by remember { mutableStateOf(false) }
    var showOpenShiftDialog by remember { mutableStateOf(false) }
    var showCloseShiftDialog by remember { mutableStateOf(false) }
    var receiptTx by remember { mutableStateOf<PosTransaction?>(null) }

    val activeBranch = state.activeBranch
    val branchProducts = remember(state.products, activeBranch, search) {
        state.products.filter { p ->
            p.active &&
                (activeBranch == null || p.branchId == activeBranch.id) &&
                (search.isBlank() || p.name.contains(search, true) || p.sku.contains(search, true) || p.barcode.contains(search, true))
        }
    }

    val subtotal = state.posCart.sumOf { it.product.effectivePrice * it.quantity }
    val tax = state.posCart.sumOf { (it.product.effectivePrice * it.quantity) * (it.product.taxPercent / 100.0) }
    val discount = if (canApplyDiscounts) (discountText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) else 0.0
    val total = (subtotal - discount + tax).coerceAtLeast(0.0)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Cash Shift Header
        item {
            val openShift = state.openCashShift
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (openShift != null) "Shift Open • ${openShift.employeeName}" else "No Open Cash Shift",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            if (openShift != null) {
                                "Opening: ${formatInr(openShift.openingCash)} | Expected: ${formatInr(openShift.expectedCash)}"
                            } else {
                                "Open a cash shift before starting counter cash sales"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (openShift == null) {
                        Button(onClick = { showOpenShiftDialog = true }, modifier = Modifier.testTag("open_shift_button")) {
                            Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Open")
                        }
                    } else {
                        OutlinedButton(onClick = { showCloseShiftDialog = true }, modifier = Modifier.testTag("close_shift_button")) {
                            Text("Close Shift")
                        }
                    }
                }
            }
        }

        // Barcode Scan + Product Search
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search product / SKU / barcode") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("pos_search_input")
                )
                Button(onClick = { showScanner = true }, modifier = Modifier.testTag("pos_scan_button")) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan")
                    Text(" Scan")
                }
            }
        }

        // Quick Tap Product Strip
        items(branchProducts.take(12), key = { "pos_p_${it.id}" }) { prod ->
            val inv = state.inventory.firstOrNull { it.branchId == prod.branchId && it.productId == prod.id }
            val avail = inv?.availableStock ?: 0L
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = avail > 0L && canCreateBills) { adminVm.addProductToPosCart(prod) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(prod.name, style = MaterialTheme.typography.titleSmall)
                        Text("${prod.sku} • Stock: $avail", style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        onClick = { adminVm.addProductToPosCart(prod) },
                        enabled = avail > 0L && canCreateBills
                    ) { Text("${formatInr(prod.effectivePrice)} +") }
                }
            }
        }

        // Current POS Cart & Payment Checkout
        if (state.posCart.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Current Bill (${state.posCart.sumOf { it.quantity }} items)", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { adminVm.clearPosCart() }) { Text("Clear") }
                        }
                        state.posCart.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${item.product.name} (${formatInr(item.product.effectivePrice)})", modifier = Modifier.weight(1f))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { adminVm.addProductToPosCart(item.product, item.selectedVariant, -1) }) { Text("-") }
                                    Text("${item.quantity}")
                                    TextButton(onClick = { adminVm.addProductToPosCart(item.product, item.selectedVariant, 1) }) { Text("+") }
                                }
                            }
                        }
                        HorizontalDivider()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = customerName, onValueChange = { customerName = it }, label = { Text("Customer Name") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(
                                value = customerMobile,
                                onValueChange = { customerMobile = it },
                                label = { Text("Mobile") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (canApplyDiscounts) {
                            OutlinedTextField(
                                value = discountText,
                                onValueChange = { discountText = it },
                                label = { Text("Bill Discount (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Cash", "UPI", "Card", "Credit / Udhaar").forEach { mode ->
                                FilterChip(
                                    selected = paymentMethod == mode,
                                    onClick = { paymentMethod = mode },
                                    label = { Text(mode) }
                                )
                            }
                        }
                        Text(
                            "Subtotal: ${formatInr(subtotal)} • Tax: ${formatInr(tax)} • Total: ${formatInr(total)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Button(
                            onClick = {
                                adminVm.checkoutPosSale(
                                    cashierUid = uid,
                                    customerName = customerName,
                                    customerMobile = customerMobile,
                                    discountAmount = discount,
                                    paymentMethod = paymentMethod
                                ) { tx ->
                                    receiptTx = tx
                                    discountText = "0"
                                }
                            },
                            enabled = !state.isBusy && canCreateBills,
                            modifier = Modifier.fillMaxWidth().testTag("pos_generate_bill_button")
                        ) {
                            Icon(Icons.Default.PointOfSale, contentDescription = null)
                            Text(" GENERATE BILL • ${formatInr(total)}")
                        }
                    }
                }
            }
        }

        // Recent POS Transactions
        if (state.posTransactions.isNotEmpty()) {
            item { Text("Recent POS Bills (${state.posTransactions.size})", style = MaterialTheme.typography.titleMedium) }
            items(state.posTransactions.take(10), key = { it.id }) { tx ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${tx.invoiceNumber} • ${tx.customerName}", style = MaterialTheme.typography.titleSmall)
                            Text("${tx.paymentMethod} • ${formatTimestamp(tx.createdAt)}", style = MaterialTheme.typography.bodySmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(formatInr(tx.totalAmount), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            TextButton(onClick = { receiptTx = tx }) { Text("Invoice") }
                        }
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            title = "Scan Item for POS Bill",
            onCodeScanned = { code -> adminVm.addScannedCodeToPosCart(code) },
            onDismiss = { showScanner = false }
        )
    }

    if (showOpenShiftDialog) {
        var openingText by remember { mutableStateOf("1000") }
        AlertDialog(
            onDismissRequest = { showOpenShiftDialog = false },
            title = { Text("Open Cash Register Shift") },
            text = {
                OutlinedTextField(
                    value = openingText,
                    onValueChange = { openingText = it },
                    label = { Text("Opening Cash Drawer Balance (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminVm.openCashShift(uid, userName, openingText.toDoubleOrNull() ?: 0.0)
                        showOpenShiftDialog = false
                    }
                ) { Text("Start Shift") }
            },
            dismissButton = { TextButton(onClick = { showOpenShiftDialog = false }) { Text("Cancel") } }
        )
    }

    if (showCloseShiftDialog) {
        val openShift = state.openCashShift
        var actualText by remember(openShift) { mutableStateOf((openShift?.expectedCash ?: 0.0).toString()) }
        AlertDialog(
            onDismissRequest = { showCloseShiftDialog = false },
            title = { Text("Close & Reconcile Shift") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Expected Cash in Drawer: ${formatInr(openShift?.expectedCash ?: 0.0)}")
                    OutlinedTextField(
                        value = actualText,
                        onValueChange = { actualText = it },
                        label = { Text("Actual Counted Cash (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (openShift != null) {
                            adminVm.closeCashShift(openShift, actualText.toDoubleOrNull() ?: 0.0)
                        }
                        showCloseShiftDialog = false
                    }
                ) { Text("Close Shift") }
            },
            dismissButton = { TextButton(onClick = { showCloseShiftDialog = false }) { Text("Cancel") } }
        )
    }

    receiptTx?.let { tx ->
        val br = state.branches.firstOrNull { it.id == tx.branchId }
        val docData = InvoiceDocumentData(
            invoiceNumber = tx.invoiceNumber,
            businessName = state.business?.businessName ?: "ONE SHOP",
            branchName = tx.branchName,
            branchAddress = br?.address.orEmpty(),
            dateMillis = (tx.createdAt?.seconds ?: (System.currentTimeMillis() / 1000)) * 1000,
            customerName = tx.customerName,
            customerMobile = tx.customerMobile,
            lines = tx.items.map {
                InvoiceLine(it.productName, it.quantity.toInt(), it.unitPrice, it.lineTotal * (it.taxPercent / 100.0), it.lineTotal)
            },
            subtotal = tx.subtotal,
            discount = tx.discountAmount,
            tax = tx.taxAmount,
            deliveryFee = 0.0,
            grandTotal = tx.totalAmount,
            paymentMethod = tx.paymentMethod,
            paymentStatus = tx.status
        )
        AlertDialog(
            onDismissRequest = { receiptTx = null },
            title = { Text("POS Invoice • ${tx.invoiceNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Customer: ${tx.customerName}")
                    Text("Total: ${formatInr(tx.totalAmount)} (${tx.paymentMethod})")
                    StatusPill(label = tx.status)
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val pdf = InvoicePdfHelper.generateInvoicePdf(context, docData)
                            InvoicePdfHelper.printPdfFile(context, pdf, "POS_${tx.invoiceNumber}")
                        }
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Print")
                    }
                    Button(
                        onClick = {
                            val pdf = InvoicePdfHelper.generateInvoicePdf(context, docData)
                            InvoicePdfHelper.shareFile(context, pdf, "application/pdf", "Share POS Bill")
                        }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Share")
                    }
                }
            },
            dismissButton = { TextButton(onClick = { receiptTx = null }) { Text("Close") } }
        )
    }
}
