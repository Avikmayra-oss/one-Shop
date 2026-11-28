package com.example.ui.screens.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.BarcodeScannerDialog
import com.example.data.model.EmployeePermission
import com.example.data.model.InventoryItem
import com.example.data.model.Product
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatInr
import com.example.viewmodel.AdminUiState
import com.example.viewmodel.AdminViewModel

@Composable
fun AdminProductsScreen(
    state: AdminUiState,
    permissions: Set<EmployeePermission>,
    performedByUid: String,
    adminVm: AdminViewModel,
    onOpenInventory: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showCsvDialog by remember { mutableStateOf(false) }

    val canAdd = EmployeePermission.ADD_PRODUCTS in permissions
    val canEdit = EmployeePermission.EDIT_PRODUCTS in permissions
    val canArchive = EmployeePermission.ARCHIVE_PRODUCTS in permissions

    val filtered = remember(state.products, state.selectedBranchId, search) {
        state.products.filter { p ->
            (state.selectedBranchId == "ALL" || p.branchId == state.selectedBranchId) &&
                (search.isBlank() || p.name.contains(search, true) || p.sku.contains(search, true) || p.barcode.contains(search, true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search name, SKU, or barcode") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_product_search")
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (canAdd) {
                    Button(
                        onClick = { editingProduct = null; showAddDialog = true },
                        modifier = Modifier.testTag("add_product_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text(" Add Product")
                    }
                    OutlinedButton(onClick = { showCsvDialog = true }, modifier = Modifier.testTag("csv_import_button")) {
                        Icon(Icons.Default.UploadFile, contentDescription = null)
                        Text(" CSV Import")
                    }
                }
                OutlinedButton(onClick = { showCategoryDialog = true }) {
                    Icon(Icons.Default.Category, contentDescription = null)
                    Text(" Categories (${state.categories.size})")
                }
                OutlinedButton(onClick = onOpenInventory) {
                    Icon(Icons.Default.Inventory, contentDescription = null)
                    Text(" Stock & Transfers")
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No products yet",
                    subtitle = "Tap Add Product or CSV Import to publish inventory to your POS and online storefront.",
                    actionLabel = if (canAdd) "Add First Product" else null,
                    onAction = if (canAdd) { { editingProduct = null; showAddDialog = true } } else null,
                    showIllustration = false
                )
            }
        } else {
            items(filtered, key = { it.id }) { prod ->
                val inv = state.inventory.firstOrNull { it.branchId == prod.branchId && it.productId == prod.id }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = canEdit) { editingProduct = prod; showAddDialog = true },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(prod.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "SKU: ${prod.sku} • ${prod.categoryName} • ${formatInr(prod.effectivePrice)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Available: ${inv?.availableStock ?: 0} ${prod.unit} (Reserved: ${inv?.reservedStock ?: 0})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (canArchive) {
                            Switch(
                                checked = prod.active,
                                onCheckedChange = { adminVm.toggleProductActive(prod) }
                            )
                        } else {
                            StatusPill(label = if (prod.active) "Active" else "Inactive")
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val existingInv = editingProduct?.let { ep ->
            state.inventory.firstOrNull { it.branchId == ep.branchId && it.productId == ep.id }
        }
        ProductEditorDialog(
            state = state,
            existing = editingProduct,
            existingInv = existingInv,
            onSave = { prod, initStock, minLevel, expiry ->
                adminVm.saveProduct(prod, initStock, minLevel, expiry, performedByUid) {
                    showAddDialog = false
                }
            },
            onDismiss = { showAddDialog = false }
        )
    }

    if (showCategoryDialog) {
        var newCat by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("Manage Categories") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newCat,
                            onValueChange = { newCat = it },
                            label = { Text("New Category") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (newCat.isNotBlank()) {
                                    adminVm.saveCategory(newCat)
                                    newCat = ""
                                }
                            }
                        ) { Text("Add") }
                    }
                    state.categories.forEach { cat ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(cat.name)
                            Switch(
                                checked = cat.active,
                                onCheckedChange = { adminVm.saveCategory(cat.name, cat.id, !cat.active) }
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCategoryDialog = false }) { Text("Done") } }
        )
    }

    if (showCsvDialog) {
        var csvText by remember {
            mutableStateOf("Name,SKU,SellingPrice,Stock,Category,PurchasePrice,TaxPercent,Barcode\nOrganic Toor Dal 1kg,DAL101,165,40,Grains & Staples,130,5,8901001")
        }
        AlertDialog(
            onDismissRequest = { showCsvDialog = false },
            title = { Text("Bulk CSV Product Import") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Format: Name,SKU,SellingPrice,Stock,Category,PurchasePrice,TaxPercent,Barcode",
                        style = MaterialTheme.typography.labelSmall
                    )
                    OutlinedTextField(
                        value = csvText,
                        onValueChange = { csvText = it },
                        modifier = Modifier.fillMaxWidth().height(150.dp)
                    )
                    state.csvImportResult?.let { res ->
                        Text("Imported: ${res.importedCount} • Skipped/Errors: ${res.errors.size}", style = MaterialTheme.typography.labelMedium)
                        res.errors.take(4).forEach { err ->
                            Text("• $err", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { adminVm.importProductsCsv(csvText) }) { Text("Import Rows") }
            },
            dismissButton = {
                TextButton(onClick = { showCsvDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ProductEditorDialog(
    state: AdminUiState,
    existing: Product?,
    existingInv: InventoryItem?,
    onSave: (Product, Long, Long, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var category by remember {
        mutableStateOf(existing?.categoryName ?: state.categories.firstOrNull()?.name ?: "General")
    }
    var sku by remember { mutableStateOf(existing?.sku.orEmpty()) }
    var barcode by remember { mutableStateOf(existing?.barcode.orEmpty()) }
    var purchasePrice by remember { mutableStateOf(existing?.purchasePrice?.toString() ?: "0") }
    var sellingPrice by remember { mutableStateOf(existing?.sellingPrice?.toString() ?: "") }
    var discountPrice by remember { mutableStateOf(existing?.discountPrice?.toString() ?: "0") }
    var taxPercent by remember { mutableStateOf(existing?.taxPercent?.toString() ?: "5") }
    var unit by remember { mutableStateOf(existing?.unit ?: "pcs") }
    var variantsText by remember { mutableStateOf(existing?.variants?.joinToString(", ").orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var imageUrl by remember { mutableStateOf(existing?.imageUrl.orEmpty()) }
    var initialStock by remember { mutableStateOf((existingInv?.physicalStock ?: 10L).toString()) }
    var minLevel by remember { mutableStateOf((existingInv?.minStockLevel ?: 5L).toString()) }
    var expiry by remember { mutableStateOf(existingInv?.expiryDate.orEmpty()) }
    var branchId by remember { mutableStateOf(existing?.branchId ?: state.activeBranch?.id.orEmpty()) }
    var showScanner by remember { mutableStateOf(false) }
    var showCatMenu by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? -> if (uri != null) imageUrl = uri.toString() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Product" else "Edit Product") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name *") }, modifier = Modifier.fillMaxWidth().testTag("prod_name_input"))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Category: $category", style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { showCatMenu = true }) { Text("Change") }
                    DropdownMenu(expanded = showCatMenu, onDismissRequest = { showCatMenu = false }) {
                        state.categories.forEach { cat ->
                            DropdownMenuItem(text = { Text(cat.name) }, onClick = { category = cat.name; showCatMenu = false })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode") },
                        trailingIcon = {
                            IconButton(onClick = { showScanner = true }) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan barcode")
                            }
                        },
                        modifier = Modifier.weight(1.2f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sellingPrice,
                        onValueChange = { sellingPrice = it },
                        label = { Text("Selling ₹ *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("prod_selling_price")
                    )
                    OutlinedTextField(
                        value = purchasePrice,
                        onValueChange = { purchasePrice = it },
                        label = { Text("Cost ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discountPrice,
                        onValueChange = { discountPrice = it },
                        label = { Text("Offer ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = taxPercent,
                        onValueChange = { taxPercent = it },
                        label = { Text("Tax %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (existing == null) {
                        OutlinedTextField(
                            value = initialStock,
                            onValueChange = { initialStock = it },
                            label = { Text("Opening Stock") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = minLevel,
                        onValueChange = { minLevel = it },
                        label = { Text("Min Alert Level") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit (pcs/kg)") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = expiry, onValueChange = { expiry = it }, label = { Text("Expiry (YYYY-MM-DD)") }, modifier = Modifier.weight(1.3f))
                }
                OutlinedTextField(value = variantsText, onValueChange = { variantsText = it }, label = { Text("Variants (comma-separated)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (imageUrl.isBlank()) "Pick Product Image" else "Product Image Attached ✓")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sell = sellingPrice.toDoubleOrNull() ?: 0.0
                    val prod = Product(
                        id = existing?.id.orEmpty(),
                        branchId = branchId,
                        name = name,
                        categoryName = category,
                        description = description,
                        sku = sku,
                        barcode = barcode,
                        purchasePrice = purchasePrice.toDoubleOrNull() ?: 0.0,
                        sellingPrice = sell,
                        discountPrice = discountPrice.toDoubleOrNull() ?: 0.0,
                        taxPercent = taxPercent.toDoubleOrNull() ?: 5.0,
                        unit = unit.ifBlank { "pcs" },
                        variants = variantsText.split(",").map { it.trim() }.filter { it.isNotBlank() },
                        imageUrl = imageUrl,
                        active = existing?.active ?: true
                    )
                    onSave(
                        prod,
                        initialStock.toLongOrNull() ?: 0L,
                        minLevel.toLongOrNull() ?: 5L,
                        expiry
                    )
                },
                enabled = name.isNotBlank() && (sellingPrice.toDoubleOrNull() ?: -1.0) >= 0.0 && branchId.isNotBlank(),
                modifier = Modifier.testTag("save_product_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showScanner) {
        BarcodeScannerDialog(
            onCodeScanned = { code -> barcode = code },
            onDismiss = { showScanner = false }
        )
    }
}

@Composable
fun AdminInventoryScreen(
    state: AdminUiState,
    permissions: Set<EmployeePermission>,
    performedByUid: String,
    adminVm: AdminViewModel
) {
    var tab by remember { mutableIntStateOf(0) } // 0: Stock, 1: Movements, 2: Transfers
    var adjustingItem by remember { mutableStateOf<InventoryItem?>(null) }
    var transferSource by remember { mutableStateOf<InventoryItem?>(null) }
    val canAdjust = EmployeePermission.ADJUST_STOCK in permissions
    val canTransfer = EmployeePermission.STOCK_TRANSFER in permissions

    val filteredInv = remember(state.inventory, state.selectedBranchId) {
        state.inventory.filter { state.selectedBranchId == "ALL" || it.branchId == state.selectedBranchId }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Stock (${filteredInv.size})") })
            FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Movements (${state.stockMovements.size})") })
            FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("Transfers (${state.stockTransfers.size})") })
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                0 -> {
                    items(filteredInv, key = { it.id }) { item ->
                        val brName = state.branches.firstOrNull { it.id == item.branchId }?.branchName.orEmpty()
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(item.productName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    StatusPill(
                                        label = when {
                                            item.outOfStockFlag -> "Out of Stock"
                                            item.lowStockFlag -> "Low Stock"
                                            else -> "Healthy"
                                        },
                                        containerColor = if (item.outOfStockFlag || item.lowStockFlag) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
                                    )
                                }
                                Text(
                                    "$brName • Physical: ${item.physicalStock} | Reserved: ${item.reservedStock} | Available: ${item.availableStock} | Damaged: ${item.damagedStock}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (canAdjust) {
                                        OutlinedButton(onClick = { adjustingItem = item }) { Text("Adjust Stock") }
                                    }
                                    if (canTransfer && state.branches.size > 1) {
                                        OutlinedButton(onClick = { transferSource = item }) {
                                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(" Transfer")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    items(state.stockMovements, key = { it.id }) { mov ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mov.productName, style = MaterialTheme.typography.titleSmall)
                                    Text(mov.reason, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    text = if (mov.delta >= 0) "+${mov.delta}" else "${mov.delta}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (mov.delta >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                }
                2 -> {
                    items(state.stockTransfers, key = { it.id }) { trf ->
                        val src = state.branches.firstOrNull { it.id == trf.sourceBranchId }?.branchName ?: trf.sourceBranchId
                        val dst = state.branches.firstOrNull { it.id == trf.destinationBranchId }?.branchName ?: trf.destinationBranchId
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${trf.productName} × ${trf.quantity}", style = MaterialTheme.typography.titleSmall)
                                    Text("$src → $dst", style = MaterialTheme.typography.bodySmall)
                                    StatusPill(label = trf.status)
                                }
                                if (trf.status == "Dispatched" && canTransfer) {
                                    Button(onClick = { adminVm.completeTransfer(trf, performedByUid) }) {
                                        Text("Receive")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    adjustingItem?.let { item ->
        var deltaText by remember { mutableStateOf("0") }
        var damagedText by remember { mutableStateOf("0") }
        var minText by remember { mutableStateOf(item.minStockLevel.toString()) }
        var expiry by remember { mutableStateOf(item.expiryDate) }
        var reason by remember { mutableStateOf("Stock count adjustment") }
        AlertDialog(
            onDismissRequest = { adjustingItem = null },
            title = { Text("Adjust ${item.productName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = deltaText, onValueChange = { deltaText = it }, label = { Text("Stock Delta (+10 or -3)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = damagedText, onValueChange = { damagedText = it }, label = { Text("Damaged Qty Added") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = minText, onValueChange = { minText = it }, label = { Text("Min Stock Alert") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = expiry, onValueChange = { expiry = it }, label = { Text("Expiry Date") })
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Audit Reason") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminVm.adjustStock(
                            item,
                            deltaText.toLongOrNull() ?: 0L,
                            damagedText.toLongOrNull() ?: 0L,
                            minText.toLongOrNull() ?: item.minStockLevel,
                            expiry,
                            reason,
                            performedByUid
                        )
                        adjustingItem = null
                    }
                ) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { adjustingItem = null }) { Text("Cancel") } }
        )
    }

    transferSource?.let { src ->
        val otherBranches = state.branches.filter { it.id != src.branchId }
        var destId by remember { mutableStateOf(otherBranches.firstOrNull()?.id.orEmpty()) }
        var qtyText by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { transferSource = null },
            title = { Text("Transfer ${src.productName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Available in source branch: ${src.availableStock}")
                    otherBranches.forEach { br ->
                        FilterChip(
                            selected = destId == br.id,
                            onClick = { destId = br.id },
                            label = { Text("To: ${br.branchName}") }
                        )
                    }
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Quantity") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminVm.dispatchTransfer(src, destId, qtyText.toLongOrNull() ?: 1L, performedByUid)
                        transferSource = null
                    },
                    enabled = destId.isNotBlank()
                ) { Text("Dispatch") }
            },
            dismissButton = { TextButton(onClick = { transferSource = null }) { Text("Cancel") } }
        )
    }
}
