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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.InvoiceDocumentData
import com.example.core.InvoiceLine
import com.example.core.InvoicePdfHelper
import com.example.core.MapLocationPickerDialog
import com.example.data.model.Branch
import com.example.data.model.Employee
import com.example.data.model.EmployeePermission
import com.example.data.model.ExpenseCategories
import com.example.data.model.OrderRecord
import com.example.data.model.Supplier
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.viewmodel.AdminUiState
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.AuthUiState

@Composable
fun AdminOrdersScreen(
    state: AdminUiState,
    permissions: Set<EmployeePermission>,
    performedByUid: String,
    adminVm: AdminViewModel
) {
    val context = LocalContext.current
    var statusFilter by remember { mutableStateOf("All") }
    var assignDeliveryOrder by remember { mutableStateOf<OrderRecord?>(null) }

    val canProcess = EmployeePermission.PROCESS_ORDERS in permissions || EmployeePermission.MANAGE_DELIVERIES in permissions
    val filtered = remember(state.orders, state.selectedBranchId, statusFilter) {
        state.orders.filter { o ->
            (state.selectedBranchId == "ALL" || o.branchId == state.selectedBranchId) &&
                (statusFilter == "All" || o.orderStatus == statusFilter)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All", "Placed", "Accepted", "Processing", "ReadyForPickup", "OutForDelivery", "Completed", "Cancelled").forEach { st ->
                    FilterChip(selected = statusFilter == st, onClick = { statusFilter = st }, label = { Text(st) })
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No matching orders",
                    subtitle = "Customer online orders for your branch appear here in real time.",
                    showIllustration = false
                )
            }
        } else {
            items(filtered, key = { it.id }) { order ->
                val br = state.branches.firstOrNull { it.id == order.branchId }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${order.invoiceNumber} • ${order.customerName}", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${order.fulfillmentType} • ${order.paymentMethod} (${order.paymentStatus}) • ${formatTimestamp(order.createdAt)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (order.deliveryAddress.isNotBlank()) {
                                    Text("Addr: ${order.deliveryAddress}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (order.assignedDeliveryName.isNotBlank()) {
                                    Text("Delivery: ${order.assignedDeliveryName}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            StatusPill(label = order.orderStatus)
                        }

                        Text("Total: ${formatInr(order.totalAmount)} (${order.items.size} items)", style = MaterialTheme.typography.titleSmall)

                        if (order.returnStatus == "Requested") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Return reason: ${order.returnReason}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Button(onClick = { adminVm.processReturn(order, true) }) { Text("Approve") }
                                OutlinedButton(onClick = { adminVm.processReturn(order, false) }) { Text("Decline") }
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (canProcess && order.orderStatus !in listOf("Completed", "Cancelled", "Refunded")) {
                                val nextStep = when (order.orderStatus) {
                                    "Placed" -> "Accepted"
                                    "Accepted" -> "Processing"
                                    "Processing" -> if (order.fulfillmentType == "Pickup") "ReadyForPickup" else "OutForDelivery"
                                    else -> "Completed"
                                }
                                Button(
                                    onClick = {
                                        val payStatus = if (nextStep == "Completed" && order.paymentStatus == "Pending") "Successful" else order.paymentStatus
                                        adminVm.advanceOrderStatus(order, nextStep, payStatus, performedByUid = performedByUid)
                                    }
                                ) { Text("Mark $nextStep") }

                                if (order.fulfillmentType == "Delivery") {
                                    OutlinedButton(onClick = { assignDeliveryOrder = order }) {
                                        Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(" Assign")
                                    }
                                }
                                TextButton(
                                    onClick = { adminVm.advanceOrderStatus(order, "Cancelled", "Failed", performedByUid = performedByUid) }
                                ) { Text("Cancel") }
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
                                            lines = order.items.map { InvoiceLine(it.productName, it.quantity.toInt(), it.unitPrice, it.lineTotal * (it.taxPercent / 100.0), it.lineTotal) },
                                            subtotal = order.subtotal,
                                            discount = order.discountAmount,
                                            tax = order.taxAmount,
                                            deliveryFee = order.deliveryFee,
                                            grandTotal = order.totalAmount,
                                            paymentMethod = order.paymentMethod,
                                            paymentStatus = order.paymentStatus
                                        )
                                    )
                                    InvoicePdfHelper.printPdfFile(context, pdf, "Order_${order.invoiceNumber}")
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
                                            lines = order.items.map { InvoiceLine(it.productName, it.quantity.toInt(), it.unitPrice, it.lineTotal * (it.taxPercent / 100.0), it.lineTotal) },
                                            subtotal = order.subtotal,
                                            discount = order.discountAmount,
                                            tax = order.taxAmount,
                                            deliveryFee = order.deliveryFee,
                                            grandTotal = order.totalAmount,
                                            paymentMethod = order.paymentMethod,
                                            paymentStatus = order.paymentStatus
                                        )
                                    )
                                    InvoicePdfHelper.shareFile(context, pdf, "application/pdf", "Share Order Invoice")
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Share")
                            }
                        }
                    }
                }
            }
        }
    }

    assignDeliveryOrder?.let { ord ->
        var customStaffName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { assignDeliveryOrder = null },
            title = { Text("Assign Delivery Partner") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.employees.filter { it.status == "Active" }.forEach { emp ->
                        OutlinedButton(
                            onClick = {
                                adminVm.advanceOrderStatus(ord, "OutForDelivery", deliveryUid = emp.employeeUid, deliveryName = emp.name, performedByUid = performedByUid)
                                assignDeliveryOrder = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("${emp.name} (${emp.designation})") }
                    }
                    OutlinedTextField(value = customStaffName, onValueChange = { customStaffName = it }, label = { Text("Or enter rider name") })
                }
            },
            confirmButton = {
                if (customStaffName.isNotBlank()) {
                    Button(
                        onClick = {
                            adminVm.advanceOrderStatus(ord, "OutForDelivery", deliveryUid = performedByUid, deliveryName = customStaffName, performedByUid = performedByUid)
                            assignDeliveryOrder = null
                        }
                    ) { Text("Assign Rider") }
                }
            },
            dismissButton = { TextButton(onClick = { assignDeliveryOrder = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AdminMoreHubScreen(
    onOpenModule: (String) -> Unit,
    onSwitchRole: () -> Unit,
    onRegisterNewBusiness: () -> Unit
) {
    val modules = listOf(
        Triple("inventory", "Inventory, Movements & Transfers", Icons.Default.Inventory),
        Triple("suppliers", "Suppliers & Purchases", Icons.Default.Store),
        Triple("expenses", "Business Expenses", Icons.Default.MoneyOff),
        Triple("credit", "Customer Udhaar / Credit Ledger", Icons.Default.AccountBalance),
        Triple("branches", "Multi-Branch Store Locations", Icons.Default.LocationOn),
        Triple("employees", "Employees & Permissions", Icons.Default.Badge),
        Triple("coupons", "Loyalty & Discount Coupons", Icons.Default.LocalOffer),
        Triple("enquiries", "Customer Enquiries & Reviews", Icons.Default.ChatBubble),
        Triple("reports", "Financial Reports, P&L & Export", Icons.Default.Assessment),
        Triple("ai", "AI Store Advisor (Gemini)", Icons.Default.AutoAwesome),
        Triple("settings", "Business Settings & Plan", Icons.Default.Settings)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(modules, key = { it.first }) { (key, title, icon) ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("more_module_$key")
                    .clickable { onOpenModule(key) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        item {
            OutlinedButton(onClick = onRegisterNewBusiness, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.AddBusiness, contentDescription = null)
                Text(" Register Another Business")
            }
        }
        item {
            TextButton(onClick = onSwitchRole, modifier = Modifier.fillMaxWidth()) {
                Text("Switch Role / Workspace")
            }
        }
    }
}

@Composable
fun AdminModuleRouter(
    module: String,
    authState: AuthUiState,
    adminState: AdminUiState,
    adminVm: AdminViewModel,
    onRegisterNewBusiness: () -> Unit
) {
    val uid = authState.user?.uid.orEmpty()
    val allPerms = remember { EmployeePermission.entries.toSet() }
    when (module) {
        "inventory" -> AdminInventoryScreen(adminState, allPerms, uid, adminVm)
        "suppliers" -> AdminSuppliersAndPurchasesScreen(adminState, allPerms, uid, adminVm)
        "expenses" -> AdminExpensesScreen(adminState, uid, adminVm)
        "credit" -> AdminCreditLedgerScreen(adminState, allPerms, adminVm)
        "branches" -> AdminBranchesScreen(adminState, adminVm)
        "employees" -> AdminEmployeesScreen(adminState, adminVm)
        "coupons" -> AdminCouponsScreen(adminState, adminVm)
        "enquiries" -> AdminEnquiriesReviewsScreen(adminState, allPerms, adminVm)
        "reports" -> AdminReportsScreen(adminState)
        "ai" -> AdminAiAdvisorScreen(adminState, adminVm)
        "settings" -> AdminBusinessSettingsScreen(adminState, adminVm, onRegisterNewBusiness)
    }
}

@Composable
fun AdminSuppliersAndPurchasesScreen(
    state: AdminUiState,
    permissions: Set<EmployeePermission>,
    performedByUid: String,
    adminVm: AdminViewModel
) {
    var tab by remember { mutableIntStateOf(0) }
    var showAddSupplier by remember { mutableStateOf(false) }
    var showAddPurchase by remember { mutableStateOf(false) }
    val canSuppliers = EmployeePermission.MANAGE_SUPPLIERS in permissions
    val canPurchases = EmployeePermission.ENTER_PURCHASES in permissions

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Suppliers (${state.suppliers.size})") })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Purchases (${state.purchases.size})") })
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canSuppliers) {
                    Button(onClick = { showAddSupplier = true }) { Icon(Icons.Default.Add, contentDescription = null); Text(" Supplier") }
                }
                if (canPurchases && state.suppliers.isNotEmpty() && state.products.isNotEmpty()) {
                    OutlinedButton(onClick = { showAddPurchase = true }) { Text("Record Purchase") }
                }
            }
        }
        if (tab == 0) {
            items(state.suppliers, key = { it.id }) { sup ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sup.name, style = MaterialTheme.typography.titleMedium)
                            Text("${sup.contactNumber} • ${sup.address}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Due: ${formatInr(sup.outstandingBalance)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
        } else {
            items(state.purchases, key = { it.id }) { pur ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pur.supplierName, style = MaterialTheme.typography.titleMedium)
                            Text("Total: ${formatInr(pur.totalAmount)} • Paid: ${formatInr(pur.paidAmount)}", style = MaterialTheme.typography.bodySmall)
                            StatusPill(label = pur.status)
                        }
                        if (pur.status != "Received" && canPurchases) {
                            Button(onClick = { adminVm.markPurchaseReceived(pur, performedByUid) }) { Text("Receive") }
                        }
                    }
                }
            }
        }
    }

    if (showAddSupplier) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var gst by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSupplier = false },
            title = { Text("Add Supplier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Supplier Name *") })
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Contact Number") })
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") })
                    OutlinedTextField(value = gst, onValueChange = { gst = it }, label = { Text("GSTIN (Optional)") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminVm.saveSupplier(Supplier(name = name, contactNumber = phone, address = address, gstin = gst))
                        showAddSupplier = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddSupplier = false }) { Text("Cancel") } }
        )
    }

    if (showAddPurchase) {
        var selectedSup by remember { mutableStateOf(state.suppliers.first()) }
        var selectedProd by remember { mutableStateOf(state.products.first()) }
        var qtyText by remember { mutableStateOf("10") }
        var costText by remember { mutableStateOf(selectedProd.purchasePrice.toString()) }
        var paidText by remember { mutableStateOf("0") }
        var receiveNow by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showAddPurchase = false },
            title = { Text("New Purchase Entry") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Supplier: ${selectedSup.name}", style = MaterialTheme.typography.labelLarge)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.suppliers.forEach { s ->
                            FilterChip(selected = s.id == selectedSup.id, onClick = { selectedSup = s }, label = { Text(s.name) })
                        }
                    }
                    Text("Product: ${selectedProd.name}", style = MaterialTheme.typography.labelLarge)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.products.take(12).forEach { p ->
                            FilterChip(selected = p.id == selectedProd.id, onClick = { selectedProd = p }, label = { Text(p.name) })
                        }
                    }
                    OutlinedTextField(value = qtyText, onValueChange = { qtyText = it }, label = { Text("Quantity") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = costText, onValueChange = { costText = it }, label = { Text("Unit Cost (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = paidText, onValueChange = { paidText = it }, label = { Text("Paid Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Receive Stock Now")
                        Switch(checked = receiveNow, onCheckedChange = { receiveNow = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminVm.recordPurchase(
                            selectedSup,
                            selectedProd,
                            qtyText.toLongOrNull() ?: 1L,
                            costText.toDoubleOrNull() ?: 0.0,
                            paidText.toDoubleOrNull() ?: 0.0,
                            receiveNow,
                            performedByUid
                        )
                        showAddPurchase = false
                    }
                ) { Text("Save Purchase") }
            },
            dismissButton = { TextButton(onClick = { showAddPurchase = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AdminExpensesScreen(state: AdminUiState, uid: String, adminVm: AdminViewModel) {
    var showAdd by remember { mutableStateOf(false) }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Total Expenses: ${formatInr(state.expenses.sumOf { it.amount })}", style = MaterialTheme.typography.titleMedium)
                Button(onClick = { showAdd = true }, modifier = Modifier.testTag("add_expense_button")) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(" Log")
                }
            }
        }
        items(state.expenses, key = { it.id }) { exp ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(exp.title, style = MaterialTheme.typography.titleSmall)
                        Text("${exp.category} • ${exp.paymentMethod} • ${formatTimestamp(exp.createdAt)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(formatInr(exp.amount), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.tertiary)
                }
            }
        }
    }

    if (showAdd) {
        var title by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf(ExpenseCategories.all.first()) }
        var amount by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("Cash") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") })
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExpenseCategories.all.forEach { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount (₹) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Cash", "UPI", "Bank").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminVm.addExpense(title, cat, amount.toDoubleOrNull() ?: 0.0, method, "", uid)
                        showAdd = false
                    },
                    enabled = title.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) > 0.0
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AdminCreditLedgerScreen(state: AdminUiState, permissions: Set<EmployeePermission>, adminVm: AdminViewModel) {
    var showAdd by remember { mutableStateOf(false) }
    val net = state.creditEntries.sumOf { if (it.entryType == "CreditSale") it.amount else -it.amount }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Net Udhaar Due: ${formatInr(net)}", style = MaterialTheme.typography.titleMedium)
                if (EmployeePermission.MANAGE_CREDIT in permissions) {
                    Button(onClick = { showAdd = true }) { Text("+ Entry") }
                }
            }
        }
        items(state.creditEntries, key = { it.id }) { c ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${c.customerName} (${c.customerMobile})", style = MaterialTheme.typography.titleSmall)
                        StatusPill(label = c.entryType)
                    }
                    Text("${formatInr(c.amount)} • ${c.note}", style = MaterialTheme.typography.bodySmall)
                    if (c.correctionRequested.isNotBlank()) {
                        Text("Customer correction note: ${c.correctionRequested}", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var mobile by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("CreditSale") }
        var amount by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Udhaar Ledger Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = type == "CreditSale", onClick = { type = "CreditSale" }, label = { Text("Credit Sale") })
                        FilterChip(selected = type == "Repayment", onClick = { type = "Repayment" }, label = { Text("Repayment") })
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") })
                    OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile") })
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount (₹) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminVm.addCreditEntry(name, mobile, type, amount.toDoubleOrNull() ?: 0.0, 5000.0, note)
                        showAdd = false
                    },
                    enabled = name.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) > 0.0
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AdminBranchesScreen(state: AdminUiState, adminVm: AdminViewModel) {
    var editingBranch by remember { mutableStateOf<Branch?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Button(onClick = { editingBranch = null; showEditor = true }, modifier = Modifier.testTag("add_branch_button")) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text(" Add Branch")
            }
        }
        items(state.branches, key = { it.id }) { br ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { editingBranch = br; showEditor = true },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(br.branchName, style = MaterialTheme.typography.titleMedium)
                        StatusPill(label = if (br.active) "Active" else "Inactive")
                    }
                    Text("${br.address}, ${br.city}", style = MaterialTheme.typography.bodySmall)
                    Text("Hours: ${br.openingHours} • Delivery Fee: ${formatInr(br.deliveryFee)}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    if (showEditor) {
        var name by remember(editingBranch) { mutableStateOf(editingBranch?.branchName.orEmpty()) }
        var address by remember(editingBranch) { mutableStateOf(editingBranch?.address.orEmpty()) }
        var city by remember(editingBranch) { mutableStateOf(editingBranch?.city ?: state.business?.city.orEmpty()) }
        var hours by remember(editingBranch) { mutableStateOf(editingBranch?.openingHours ?: "9:00 AM - 9:00 PM") }
        var fee by remember(editingBranch) { mutableStateOf((editingBranch?.deliveryFee ?: 25.0).toString()) }
        var lat by remember(editingBranch) { mutableStateOf(editingBranch?.latitude ?: 0.0) }
        var lng by remember(editingBranch) { mutableStateOf(editingBranch?.longitude ?: 0.0) }
        var active by remember(editingBranch) { mutableStateOf(editingBranch?.active ?: true) }
        var showMap by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editingBranch == null) "Add Branch" else "Edit Branch") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Branch Name *") })
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address *") })
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") })
                    OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("Opening Hours") })
                    OutlinedTextField(value = fee, onValueChange = { fee = it }, label = { Text("Delivery Fee (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedButton(onClick = { showMap = true }) {
                        Icon(Icons.Default.LocationOn, contentDescription = null)
                        Text(if (lat != 0.0) " Pin: %.4f, %.4f".format(lat, lng) else " Pick Map Location")
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Branch Active")
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminVm.saveBranch(
                            (editingBranch ?: Branch()).copy(
                                branchName = name,
                                address = address,
                                city = city,
                                openingHours = hours,
                                deliveryFee = fee.toDoubleOrNull() ?: 25.0,
                                latitude = lat,
                                longitude = lng,
                                active = active
                            )
                        )
                        showEditor = false
                    },
                    enabled = name.isNotBlank() && address.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancel") } }
        )

        if (showMap) {
            MapLocationPickerDialog(
                initialLat = lat,
                initialLng = lng,
                initialQuery = "$address $city",
                onLocationConfirmed = { pLat, pLng, fmt ->
                    lat = pLat; lng = pLng; if (address.isBlank()) address = fmt
                    showMap = false
                },
                onDismiss = { showMap = false }
            )
        }
    }
}

@Composable
fun AdminEmployeesScreen(state: AdminUiState, adminVm: AdminViewModel) {
    var editingEmp by remember { mutableStateOf<Employee?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Button(
                onClick = { editingEmp = null; showDialog = true },
                enabled = state.branches.isNotEmpty(),
                modifier = Modifier.testTag("invite_employee_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text(" Invite Partner / Staff")
            }
        }
        items(state.employees, key = { it.id }) { emp ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { editingEmp = emp; showDialog = true },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${emp.name} (${emp.designation})", style = MaterialTheme.typography.titleMedium)
                        StatusPill(label = emp.status)
                    }
                    Text("${emp.mobileNumber} • Branch: ${emp.branchName}", style = MaterialTheme.typography.bodySmall)
                    Text("${emp.permissions.size} permissions assigned", style = MaterialTheme.typography.labelSmall)
                    if (emp.status != "Revoked") {
                        TextButton(onClick = { adminVm.revokeEmployee(emp) }) {
                            Text("Revoke Access", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (showDialog && state.branches.isNotEmpty()) {
        var name by remember(editingEmp) { mutableStateOf(editingEmp?.name.orEmpty()) }
        var mobile by remember(editingEmp) { mutableStateOf(editingEmp?.mobileNumber.orEmpty()) }
        var designation by remember(editingEmp) { mutableStateOf(editingEmp?.designation ?: "Cashier") }
        var branch by remember(editingEmp) {
            mutableStateOf(state.branches.firstOrNull { it.id == editingEmp?.branchId } ?: state.branches.first())
        }
        var selectedPerms by remember(editingEmp) {
            mutableStateOf(
                editingEmp?.permissions?.mapNotNull { EmployeePermission.fromString(it) }?.toSet()
                    ?: EmployeePermission.defaultCashier().toSet()
            )
        }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (editingEmp == null) "Invite Staff by Mobile" else "Edit Staff Permissions") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Staff Name *") })
                    OutlinedTextField(
                        value = mobile,
                        onValueChange = { mobile = it },
                        label = { Text("Mobile Number *") },
                        enabled = editingEmp == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )
                    OutlinedTextField(value = designation, onValueChange = { designation = it }, label = { Text("Designation") })
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.branches.forEach { br ->
                            FilterChip(selected = br.id == branch.id, onClick = { branch = br }, label = { Text(br.branchName) })
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { selectedPerms = EmployeePermission.defaultCashier().toSet(); designation = "Cashier" }) { Text("Cashier") }
                        OutlinedButton(onClick = { selectedPerms = EmployeePermission.defaultInventoryClerk().toSet(); designation = "Inventory Clerk" }) { Text("Stock Clerk") }
                        OutlinedButton(onClick = { selectedPerms = EmployeePermission.defaultOrderDelivery().toSet(); designation = "Delivery" }) { Text("Delivery") }
                    }
                    EmployeePermission.entries.forEach { perm ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedPerms = if (perm in selectedPerms) selectedPerms - perm else selectedPerms + perm
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = perm in selectedPerms,
                                onCheckedChange = { checked ->
                                    selectedPerms = if (checked) selectedPerms + perm else selectedPerms - perm
                                }
                            )
                            Text(perm.label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminVm.inviteOrUpdateEmployee(
                            branch = branch,
                            existing = editingEmp,
                            name = name,
                            mobile = mobile,
                            designation = designation,
                            permissions = selectedPerms.map { it.name }
                        )
                        showDialog = false
                    },
                    enabled = name.isNotBlank() && mobile.filter { it.isDigit() }.length >= 10
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AdminCouponsScreen(state: AdminUiState, adminVm: AdminViewModel) {
    var showCreate by remember { mutableStateOf(false) }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Button(onClick = { showCreate = true }) { Text("+ Create Coupon") } }
        items(state.coupons, key = { it.id }) { cpn ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(cpn.code, style = MaterialTheme.typography.titleMedium)
                        Text("${cpn.discountValue} (${cpn.discountType}) • Min ${formatInr(cpn.minPurchase)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = cpn.active, onCheckedChange = { adminVm.toggleCoupon(cpn) })
                }
            }
        }
    }

    if (showCreate) {
        var code by remember { mutableStateOf("WELCOME10") }
        var type by remember { mutableStateOf("Percent") }
        var value by remember { mutableStateOf("10") }
        var minBuy by remember { mutableStateOf("100") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New Discount Coupon") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = type == "Percent", onClick = { type = "Percent" }, label = { Text("% Percent") })
                        FilterChip(selected = type == "Flat", onClick = { type = "Flat" }, label = { Text("Flat ₹") })
                    }
                    OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Discount Value") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = minBuy, onValueChange = { minBuy = it }, label = { Text("Minimum Purchase (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminVm.createCoupon(code, type, value.toDoubleOrNull() ?: 10.0, minBuy.toDoubleOrNull() ?: 0.0)
                        showCreate = false
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AdminEnquiriesReviewsScreen(state: AdminUiState, permissions: Set<EmployeePermission>, adminVm: AdminViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    var replyText by remember { mutableStateOf("") }
    var activeEnquiryId by remember { mutableStateOf<String?>(null) }
    var activeReviewId by remember { mutableStateOf<String?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Enquiries (${state.enquiries.size})") })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Reviews (${state.reviews.size})") })
            }
        }
        if (tab == 0) {
            items(state.enquiries, key = { it.id }) { enq ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${enq.subject} • ${enq.customerName}", style = MaterialTheme.typography.titleSmall)
                            StatusPill(label = enq.status)
                        }
                        Text(enq.message, style = MaterialTheme.typography.bodySmall)
                        if (enq.reply.isNotBlank()) Text("Reply: ${enq.reply}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                        if (EmployeePermission.MANAGE_ENQUIRIES in permissions) {
                            OutlinedButton(onClick = { replyText = enq.reply; activeEnquiryId = enq.id }) { Text("Reply") }
                        }
                    }
                }
            }
        } else {
            items(state.reviews, key = { it.id }) { rev ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${rev.customerName} (${rev.rating}★)", style = MaterialTheme.typography.titleSmall)
                            if (rev.reported) StatusPill(label = "Reported")
                        }
                        Text(rev.comment, style = MaterialTheme.typography.bodySmall)
                        if (rev.ownerReply.isNotBlank()) Text("Owner reply: ${rev.ownerReply}", style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { replyText = rev.ownerReply; activeReviewId = rev.id }) { Text("Reply") }
                            TextButton(onClick = { adminVm.replyOrReportReview(rev.id, rev.ownerReply, true) }) { Text("Report") }
                        }
                    }
                }
            }
        }
    }

    activeEnquiryId?.let { enqId ->
        AlertDialog(
            onDismissRequest = { activeEnquiryId = null },
            title = { Text("Reply to Enquiry") },
            text = { OutlinedTextField(value = replyText, onValueChange = { replyText = it }, label = { Text("Response") }) },
            confirmButton = {
                Button(onClick = { adminVm.replyEnquiry(enqId, replyText, "Responded"); activeEnquiryId = null }) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { activeEnquiryId = null }) { Text("Cancel") } }
        )
    }

    activeReviewId?.let { revId ->
        AlertDialog(
            onDismissRequest = { activeReviewId = null },
            title = { Text("Reply to Review") },
            text = { OutlinedTextField(value = replyText, onValueChange = { replyText = it }, label = { Text("Owner Reply") }) },
            confirmButton = {
                Button(onClick = { adminVm.replyOrReportReview(revId, replyText, false); activeReviewId = null }) { Text("Post") }
            },
            dismissButton = { TextButton(onClick = { activeReviewId = null }) { Text("Cancel") } }
        )
    }
}
