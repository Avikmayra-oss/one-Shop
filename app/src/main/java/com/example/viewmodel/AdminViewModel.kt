package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.extractFirestoreMessage
import com.example.data.local.OfflinePosSaleEntity
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.BusinessCategory
import com.example.data.model.CartItem
import com.example.data.model.CashShift
import com.example.data.model.Coupon
import com.example.data.model.CreditEntry
import com.example.data.model.Employee
import com.example.data.model.Enquiry
import com.example.data.model.Expense
import com.example.data.model.InventoryItem
import com.example.data.model.OrderRecord
import com.example.data.model.PosTransaction
import com.example.data.model.Product
import com.example.data.model.Purchase
import com.example.data.model.Review
import com.example.data.model.StockMovement
import com.example.data.model.StockTransfer
import com.example.data.model.Supplier
import com.example.data.repository.AnalyticsAiRepository
import com.example.data.repository.BusinessRepository
import com.example.data.repository.CommerceRepository
import com.example.data.repository.CsvImportResult
import com.example.data.repository.OperationsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminUiState(
    val business: Business? = null,
    val branches: List<Branch> = emptyList(),
    val selectedBranchId: String = "ALL",
    val categories: List<BusinessCategory> = emptyList(),
    val products: List<Product> = emptyList(),
    val inventory: List<InventoryItem> = emptyList(),
    val orders: List<OrderRecord> = emptyList(),
    val stockMovements: List<StockMovement> = emptyList(),
    val stockTransfers: List<StockTransfer> = emptyList(),
    val employees: List<Employee> = emptyList(),
    val posTransactions: List<PosTransaction> = emptyList(),
    val cashShifts: List<CashShift> = emptyList(),
    val pendingOfflineSales: List<OfflinePosSaleEntity> = emptyList(),
    val suppliers: List<Supplier> = emptyList(),
    val purchases: List<Purchase> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val creditEntries: List<CreditEntry> = emptyList(),
    val coupons: List<Coupon> = emptyList(),
    val enquiries: List<Enquiry> = emptyList(),
    val reviews: List<Review> = emptyList(),
    val posCart: List<CartItem> = emptyList(),
    val lastPosTransaction: PosTransaction? = null,
    val csvImportResult: CsvImportResult? = null,
    val isOnline: Boolean = true,
    val aiResponse: String = "",
    val aiLoading: Boolean = false,
    val aiError: String? = null,
    val isBusy: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null
) {
    val activeBranch: Branch?
        get() = branches.firstOrNull { it.id == selectedBranchId } ?: branches.firstOrNull()

    val openCashShift: CashShift?
        get() = cashShifts.firstOrNull {
            it.status == "Open" && (selectedBranchId == "ALL" || it.branchId == selectedBranchId)
        }
}

class AdminViewModel(app: Application) : AndroidViewModel(app) {
    private val businessRepo = BusinessRepository(app)
    private val commerceRepo = CommerceRepository(app)
    private val opsRepo = OperationsRepository(app)
    private val aiRepo = AnalyticsAiRepository()

    private val _state = MutableStateFlow(AdminUiState(isOnline = opsRepo.isNetworkOnline()))
    val state: StateFlow<AdminUiState> = _state.asStateFlow()

    private var boundKey: String? = null
    private var listenersJob: Job? = null
    private var aiJob: Job? = null

    fun bindBusiness(business: Business?, viewerUid: String?, isOwner: Boolean) {
        if (business == null || viewerUid.isNullOrBlank()) {
            boundKey = null
            listenersJob?.cancel()
            _state.value = AdminUiState(isOnline = opsRepo.isNetworkOnline())
            return
        }
        val key = "${business.id}_${viewerUid}_$isOwner"
        _state.update { it.copy(business = business, isOnline = opsRepo.isNetworkOnline()) }
        if (boundKey == key) return
        boundKey = key

        listenersJob?.cancel()
        listenersJob = viewModelScope.launch {
            launch {
                businessRepo.observeBranchesForBusiness(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { cur ->
                        val nextSelected = if (cur.selectedBranchId != "ALL" && list.none { it.id == cur.selectedBranchId }) {
                            list.firstOrNull()?.id ?: "ALL"
                        } else {
                            cur.selectedBranchId
                        }
                        cur.copy(branches = list, selectedBranchId = nextSelected)
                    }
                    if (isOwner) {
                        val staleIds = list.filter { it.staffUids != business.staffUids }.map { it.id }
                        if (staleIds.isNotEmpty()) {
                            launch { businessRepo.syncStaffUidsForDocs("branches", staleIds, business.staffUids) }
                        }
                    }
                }
            }
            launch {
                businessRepo.observeCategories(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(categories = list) }
                }
            }
            launch {
                businessRepo.observeProductsForBusiness(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(products = list) }
                    cacheAllBranchesForOffline(business.id, list, _state.value.inventory)
                    if (isOwner) {
                        val staleIds = list.filter { it.staffUids != business.staffUids }.map { it.id }
                        if (staleIds.isNotEmpty()) {
                            launch { businessRepo.syncStaffUidsForDocs("products", staleIds, business.staffUids) }
                        }
                    }
                }
            }
            launch {
                businessRepo.observeInventoryForBusiness(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(inventory = list) }
                    cacheAllBranchesForOffline(business.id, _state.value.products, list)
                    if (isOwner) {
                        val staleIds = list.filter { it.staffUids != business.staffUids }.map { it.id }
                        if (staleIds.isNotEmpty()) {
                            launch { businessRepo.syncStaffUidsForDocs("inventory", staleIds, business.staffUids) }
                        }
                    }
                }
            }
            launch {
                commerceRepo.observeBusinessOrders(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(orders = list) }
                }
            }
            launch {
                businessRepo.observeStockMovements(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(stockMovements = list) }
                }
            }
            launch {
                businessRepo.observeStockTransfers(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(stockTransfers = list) }
                }
            }
            if (isOwner) {
                launch {
                    businessRepo.observeEmployees(business.id, viewerUid).collect { list ->
                        _state.update { it.copy(employees = list) }
                    }
                }
            }
            launch {
                opsRepo.observePosTransactions(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(posTransactions = list) }
                }
            }
            launch {
                opsRepo.observeCashShifts(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(cashShifts = list) }
                }
            }
            launch {
                opsRepo.observePendingOfflineSales(business.id).collect { list ->
                    _state.update { it.copy(pendingOfflineSales = list) }
                }
            }
            launch {
                opsRepo.observeSuppliers(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(suppliers = list) }
                }
            }
            launch {
                opsRepo.observePurchases(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(purchases = list) }
                }
            }
            launch {
                opsRepo.observeExpenses(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(expenses = list) }
                }
            }
            launch {
                opsRepo.observeCreditEntries(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(creditEntries = list) }
                }
            }
            launch {
                commerceRepo.observeCoupons(business.id, viewerUid, isAdmin = isOwner).collect { list ->
                    _state.update { it.copy(coupons = list) }
                }
            }
            launch {
                commerceRepo.observeBusinessEnquiries(business.id, viewerUid, isOwner).collect { list ->
                    _state.update { it.copy(enquiries = list) }
                }
            }
            launch {
                commerceRepo.observeBusinessReviews(
                    businessId = business.id,
                    ownerUid = if (isOwner) viewerUid else null
                ).collect { list ->
                    _state.update { it.copy(reviews = list) }
                }
            }
        }
    }

    private suspend fun cacheAllBranchesForOffline(
        businessId: String,
        products: List<Product>,
        inventory: List<InventoryItem>
    ) {
        if (products.isEmpty()) return
        products.map { it.branchId }.distinct().forEach { brId ->
            opsRepo.cacheBranchProductsForOffline(businessId, brId, products, inventory)
        }
    }

    fun selectBranchFilter(branchId: String) {
        _state.update { it.copy(selectedBranchId = branchId) }
    }

    fun refreshConnectivity() {
        _state.update { it.copy(isOnline = opsRepo.isNetworkOnline()) }
    }

    // --- REGISTRATION & SETUP ---
    fun registerBusiness(business: Business, initialBranch: Branch, isDraft: Boolean, onSuccess: (String) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null) }
            val res = businessRepo.registerBusiness(business, initialBranch, isDraft)
            _state.update { it.copy(isBusy = false) }
            res.onSuccess { id ->
                _state.update {
                    it.copy(bannerMessage = if (isDraft) "Draft saved" else "Application submitted for Super Admin review")
                }
                onSuccess(id)
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Registration failed")) }
            }
        }
    }

    fun resubmitBusiness(business: Business) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null) }
            businessRepo.resubmitBusiness(business).onSuccess {
                _state.update { it.copy(isBusy = false, bannerMessage = "Resubmitted for review") }
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, errorMessage = extractFirestoreMessage(err, "Resubmit failed")) }
            }
        }
    }

    fun updateBusinessSettings(
        businessName: String,
        description: String,
        operatingHours: String,
        deliveryEnabled: Boolean,
        pickupEnabled: Boolean,
        creditEnabled: Boolean
    ) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            businessRepo.updateBusinessSettings(
                biz.id, businessName, description, operatingHours, deliveryEnabled, pickupEnabled, creditEnabled
            ).onSuccess {
                _state.update { it.copy(bannerMessage = "Business settings updated") }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Update failed")) }
            }
        }
    }

    fun completeFirstTimeSetup() {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            businessRepo.markSetupCompleted(biz.id).onSuccess {
                _state.update { it.copy(bannerMessage = "Store setup marked complete!") }
            }
        }
    }

    // --- BRANCHES & CATEGORIES ---
    fun saveBranch(branch: Branch) {
        val biz = _state.value.business ?: return
        val approved = biz.status == "Approved"
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true) }
            businessRepo.saveBranch(branch.copy(businessId = biz.id, businessName = biz.businessName, ownerUid = biz.ownerUid, staffUids = biz.staffUids), approved)
                .onSuccess {
                    _state.update { it.copy(isBusy = false, bannerMessage = "Branch saved") }
                }
                .onFailure { err ->
                    _state.update { it.copy(isBusy = false, errorMessage = extractFirestoreMessage(err, "Failed to save branch")) }
                }
        }
    }

    fun saveCategory(name: String, existingId: String = "", active: Boolean = true) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            businessRepo.saveCategory(biz.id, biz.ownerUid, biz.staffUids, name, existingId, active).onSuccess {
                _state.update { it.copy(bannerMessage = "Category saved") }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Failed to save category")) }
            }
        }
    }

    // --- PRODUCTS & CSV & INVENTORY ---
    fun saveProduct(
        product: Product,
        initialStock: Long,
        minStockLevel: Long,
        expiryDate: String,
        performedByUid: String,
        onSaved: () -> Unit = {}
    ) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null) }
            val prepared = product.copy(
                businessId = biz.id,
                ownerUid = biz.ownerUid,
                staffUids = biz.staffUids
            )
            businessRepo.saveProductWithInventory(prepared, initialStock, minStockLevel, expiryDate, performedByUid)
                .onSuccess {
                    _state.update { it.copy(isBusy = false, bannerMessage = "Product saved") }
                    onSaved()
                }
                .onFailure { err ->
                    _state.update { it.copy(isBusy = false, errorMessage = extractFirestoreMessage(err, "Product save failed")) }
                }
        }
    }

    fun toggleProductActive(product: Product) {
        viewModelScope.launch {
            businessRepo.toggleProductActive(product)
        }
    }

    fun importProductsCsv(csvText: String) {
        val biz = _state.value.business ?: return
        val brId = _state.value.activeBranch?.id ?: return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, csvImportResult = null) }
            val existingSkus = _state.value.products.map { it.sku }.toSet()
            val result = businessRepo.importProductsCsv(biz.id, brId, biz.ownerUid, biz.staffUids, existingSkus, csvText)
            _state.update {
                it.copy(
                    isBusy = false,
                    csvImportResult = result,
                    bannerMessage = "Imported ${result.importedCount} products"
                )
            }
        }
    }

    fun adjustStock(
        item: InventoryItem,
        delta: Long,
        damagedDelta: Long,
        minStockLevel: Long,
        expiryDate: String,
        reason: String,
        performedByUid: String
    ) {
        viewModelScope.launch {
            businessRepo.adjustInventoryStock(item, delta, damagedDelta, minStockLevel, expiryDate, reason, performedByUid)
                .onSuccess { _state.update { it.copy(bannerMessage = "Inventory updated") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Stock update failed")) } }
        }
    }

    fun dispatchTransfer(sourceItem: InventoryItem, destBranchId: String, quantity: Long, performedByUid: String) {
        viewModelScope.launch {
            businessRepo.dispatchStockTransfer(sourceItem, destBranchId, quantity, performedByUid)
                .onSuccess { _state.update { it.copy(bannerMessage = "Stock transfer dispatched") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Transfer failed")) } }
        }
    }

    fun completeTransfer(transfer: StockTransfer, performedByUid: String) {
        viewModelScope.launch {
            businessRepo.completeStockTransfer(transfer, performedByUid)
                .onSuccess { _state.update { it.copy(bannerMessage = "Stock transfer completed") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Completion failed")) } }
        }
    }

    // --- POS BILLING & CASH SHIFTS ---
    fun addProductToPosCart(product: Product, variant: String = product.variants.firstOrNull().orEmpty(), delta: Int = 1) {
        val inv = _state.value.inventory.firstOrNull { it.branchId == product.branchId && it.productId == product.id }
        val avail = inv?.availableStock ?: 0L
        _state.update { cur ->
            val list = cur.posCart.toMutableList()
            val idx = list.indexOfFirst { it.product.id == product.id && it.selectedVariant == variant }
            if (idx >= 0) {
                val existing = list[idx]
                val nextQty = (existing.quantity + delta).coerceAtMost(avail.toInt().coerceAtLeast(1))
                if (nextQty <= 0) list.removeAt(idx) else list[idx] = existing.copy(quantity = nextQty, availableStock = avail)
            } else if (delta > 0 && avail > 0L) {
                list += CartItem(product, variant, 1, avail)
            }
            cur.copy(posCart = list)
        }
    }

    fun addScannedCodeToPosCart(code: String) {
        val clean = code.trim()
        val brId = _state.value.activeBranch?.id
        val match = _state.value.products.firstOrNull {
            (brId == null || it.branchId == brId) &&
                (it.barcode.equals(clean, true) || it.sku.equals(clean, true))
        }
        if (match == null) {
            _state.update { it.copy(errorMessage = "No product found for code: $clean") }
        } else {
            addProductToPosCart(match)
            _state.update { it.copy(bannerMessage = "Added ${match.name}") }
        }
    }

    fun clearPosCart() {
        _state.update { it.copy(posCart = emptyList()) }
    }

    fun checkoutPosSale(
        cashierUid: String,
        customerName: String,
        customerMobile: String,
        discountAmount: Double,
        paymentMethod: String,
        onComplete: (PosTransaction) -> Unit
    ) {
        val biz = _state.value.business ?: return
        val branch = _state.value.activeBranch ?: return
        val items = _state.value.posCart
        if (items.isEmpty()) return

        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null, isOnline = opsRepo.isNetworkOnline()) }
            val res = opsRepo.createPosSale(
                business = biz,
                branch = branch,
                cashierUid = cashierUid,
                customerName = customerName,
                customerMobile = customerMobile,
                cartItems = items,
                discountAmount = discountAmount,
                paymentMethod = paymentMethod,
                openShift = _state.value.openCashShift
            )
            _state.update { it.copy(isBusy = false) }
            res.onSuccess { tx ->
                _state.update {
                    it.copy(
                        posCart = emptyList(),
                        lastPosTransaction = tx,
                        bannerMessage = if (tx.status == "QueuedOffline") "Saved offline (${tx.invoiceNumber})" else "Bill ${tx.invoiceNumber} completed"
                    )
                }
                onComplete(tx)
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "POS billing failed")) }
            }
        }
    }

    fun syncOfflineSales() {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, isOnline = opsRepo.isNetworkOnline()) }
            val count = opsRepo.syncPendingOfflineSales(biz)
            _state.update {
                it.copy(
                    isBusy = false,
                    bannerMessage = if (count > 0) "Synced $count offline POS bills" else "No offline bills synced"
                )
            }
        }
    }

    fun openCashShift(employeeUid: String, employeeName: String, openingCash: Double) {
        val biz = _state.value.business ?: return
        val branchId = _state.value.activeBranch?.id ?: return
        viewModelScope.launch {
            opsRepo.openCashShift(biz, branchId, employeeUid, employeeName, openingCash)
                .onSuccess { _state.update { it.copy(bannerMessage = "Cash register shift opened") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Failed to open shift")) } }
        }
    }

    fun closeCashShift(shift: CashShift, actualCash: Double) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            opsRepo.closeCashShift(biz.id, shift, actualCash)
                .onSuccess { _state.update { it.copy(bannerMessage = "Cash shift closed & reconciled") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Failed to close shift")) } }
        }
    }

    // --- ORDERS, RETURNS, ENQUIRIES, REVIEWS, COUPONS ---
    fun advanceOrderStatus(
        order: OrderRecord,
        nextStatus: String,
        nextPaymentStatus: String = order.paymentStatus,
        deliveryUid: String = order.assignedDeliveryUid,
        deliveryName: String = order.assignedDeliveryName,
        performedByUid: String
    ) {
        viewModelScope.launch {
            commerceRepo.advanceOrderStatusByMerchant(order, nextStatus, nextPaymentStatus, deliveryUid, deliveryName, performedByUid)
                .onSuccess { _state.update { it.copy(bannerMessage = "Order ${order.invoiceNumber} -> $nextStatus") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Order update failed")) } }
        }
    }

    fun processReturn(order: OrderRecord, approve: Boolean) {
        viewModelScope.launch {
            commerceRepo.processReturnByMerchant(order, approve)
                .onSuccess { _state.update { it.copy(bannerMessage = if (approve) "Return approved & stock restored" else "Return declined") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Return update failed")) } }
        }
    }

    fun replyEnquiry(enquiryId: String, reply: String, status: String) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            commerceRepo.replyEnquiry(biz.id, enquiryId, reply, status)
                .onSuccess { _state.update { it.copy(bannerMessage = "Reply sent") } }
        }
    }

    fun replyOrReportReview(reviewId: String, reply: String, report: Boolean) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            commerceRepo.replyOrReportReview(biz.id, reviewId, reply, report)
                .onSuccess { _state.update { it.copy(bannerMessage = if (report) "Review reported to Super Admin" else "Reply posted") } }
        }
    }

    fun createCoupon(code: String, discountType: String, discountValue: Double, minPurchase: Double) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            commerceRepo.createCoupon(biz, code, discountType, discountValue, minPurchase)
                .onSuccess { _state.update { it.copy(bannerMessage = "Coupon created") } }
        }
    }

    fun toggleCoupon(coupon: Coupon) {
        val biz = _state.value.business ?: return
        viewModelScope.launch { commerceRepo.toggleCouponActive(biz.id, coupon) }
    }

    // --- EMPLOYEES ---
    fun inviteOrUpdateEmployee(
        branch: Branch,
        existing: Employee?,
        name: String,
        mobile: String,
        designation: String,
        permissions: List<String>
    ) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            businessRepo.inviteOrUpdateEmployee(biz, branch, existing, name, mobile, designation, permissions)
                .onSuccess { _state.update { it.copy(bannerMessage = "Employee saved & mobile invite active") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Employee update failed")) } }
        }
    }

    fun revokeEmployee(employee: Employee) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            businessRepo.revokeEmployee(biz.id, employee)
                .onSuccess { _state.update { it.copy(bannerMessage = "${employee.name} access revoked") } }
        }
    }

    // --- SUPPLIERS, PURCHASES, EXPENSES, CREDIT ---
    fun saveSupplier(supplier: Supplier) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            opsRepo.saveSupplier(supplier.copy(businessId = biz.id, ownerUid = biz.ownerUid, staffUids = biz.staffUids))
                .onSuccess { _state.update { it.copy(bannerMessage = "Supplier saved") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Supplier save failed")) } }
        }
    }

    fun recordPurchase(
        supplier: Supplier,
        product: Product,
        quantity: Long,
        unitCost: Double,
        paidAmount: Double,
        receiveImmediately: Boolean,
        performedByUid: String
    ) {
        val biz = _state.value.business ?: return
        val branchId = _state.value.activeBranch?.id ?: return
        viewModelScope.launch {
            opsRepo.recordPurchase(biz, branchId, supplier, product, quantity, unitCost, paidAmount, receiveImmediately, performedByUid)
                .onSuccess { _state.update { it.copy(bannerMessage = "Purchase recorded") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Purchase failed")) } }
        }
    }

    fun markPurchaseReceived(purchase: Purchase, performedByUid: String) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            opsRepo.markPurchaseReceived(biz, purchase, performedByUid)
                .onSuccess { _state.update { it.copy(bannerMessage = "Purchase received & stock updated") } }
        }
    }

    fun addExpense(title: String, category: String, amount: Double, paymentMethod: String, notes: String, uid: String) {
        val biz = _state.value.business ?: return
        val branchId = _state.value.activeBranch?.id ?: ""
        viewModelScope.launch {
            opsRepo.addExpense(biz, branchId, title, category, amount, paymentMethod, notes, uid)
                .onSuccess { _state.update { it.copy(bannerMessage = "Expense logged") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Expense failed")) } }
        }
    }

    fun addCreditEntry(customerName: String, customerMobile: String, entryType: String, amount: Double, limit: Double, note: String) {
        val biz = _state.value.business ?: return
        viewModelScope.launch {
            opsRepo.addCreditEntry(biz, "", customerName, customerMobile, entryType, amount, limit, note)
                .onSuccess { _state.update { it.copy(bannerMessage = "Credit ledger updated") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Credit update failed")) } }
        }
    }

    // --- AI BUSINESS ASSISTANT ---
    fun askAiAssistant(question: String) {
        val biz = _state.value.business ?: return
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _state.update { it.copy(aiLoading = true, aiError = null, aiResponse = "") }
            try {
                aiRepo.streamBusinessInsights(
                    business = biz,
                    products = _state.value.products,
                    inventory = _state.value.inventory,
                    orders = _state.value.orders,
                    posSales = _state.value.posTransactions,
                    expenses = _state.value.expenses,
                    suppliers = _state.value.suppliers,
                    question = question
                ).collect { streamed ->
                    _state.update { it.copy(aiResponse = streamed) }
                }
                _state.update { it.copy(aiLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        aiLoading = false,
                        aiError = e.localizedMessage ?: "AI insights unavailable right now."
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _state.update { it.copy(bannerMessage = null, errorMessage = null, csvImportResult = null) }
    }
}
