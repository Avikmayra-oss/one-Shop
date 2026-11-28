package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.LatLngPoint
import com.example.core.LocationHelper
import com.example.core.extractFirestoreMessage
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.CartItem
import com.example.data.model.Coupon
import com.example.data.model.CreditEntry
import com.example.data.model.Enquiry
import com.example.data.model.InventoryItem
import com.example.data.model.OrderRecord
import com.example.data.model.Product
import com.example.data.model.Review
import com.example.data.repository.CommerceRepository
import com.example.data.repository.PriceChangedException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CustomerUiState(
    val businesses: List<Business> = emptyList(),
    val branches: List<Branch> = emptyList(),
    val products: List<Product> = emptyList(),
    val inventory: List<InventoryItem> = emptyList(),
    val orders: List<OrderRecord> = emptyList(),
    val customerLocation: LatLngPoint? = null,
    val selectedCategory: String = "All",
    val searchQuery: String = "",
    val selectedBranchId: String? = null,
    val selectedProductId: String? = null,
    val cartByBranch: Map<String, List<CartItem>> = emptyMap(),
    val storeCoupons: List<Coupon> = emptyList(),
    val storeReviews: List<Review> = emptyList(),
    val storeEnquiries: List<Enquiry> = emptyList(),
    val storeCreditEntries: List<CreditEntry> = emptyList(),
    val appliedCoupon: Coupon? = null,
    val lastPlacedOrder: OrderRecord? = null,
    val priceChangedMessage: String? = null,
    val isBusy: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null
) {
    val activeBranch: Branch?
        get() = branches.firstOrNull { it.id == selectedBranchId }

    val activeBusiness: Business?
        get() = activeBranch?.let { br -> businesses.firstOrNull { it.id == br.businessId } }

    val activeProduct: Product?
        get() = products.firstOrNull { it.id == selectedProductId }

    val totalCartItems: Int
        get() = cartByBranch.values.flatten().sumOf { it.quantity }
}

class CustomerViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CommerceRepository(app)

    private val _state = MutableStateFlow(CustomerUiState())
    val state: StateFlow<CustomerUiState> = _state.asStateFlow()

    private var globalJobs: Job? = null
    private var customerOrdersJob: Job? = null
    private var storefrontJob: Job? = null

    fun startListening(customerUid: String?) {
        if (globalJobs == null) {
            globalJobs = viewModelScope.launch {
                launch {
                    repo.observeApprovedBusinesses().collect { list ->
                        _state.update { it.copy(businesses = list) }
                    }
                }
                launch {
                    repo.observeApprovedBranches().collect { list ->
                        _state.update { it.copy(branches = list) }
                    }
                }
                launch {
                    repo.observeAllActiveProducts().collect { list ->
                        _state.update { it.copy(products = list) }
                    }
                }
                launch {
                    repo.observeAllActiveInventory().collect { list ->
                        _state.update { it.copy(inventory = list) }
                    }
                }
            }
        }

        customerOrdersJob?.cancel()
        if (!customerUid.isNullOrBlank()) {
            customerOrdersJob = viewModelScope.launch {
                repo.observeCustomerOrders(customerUid).collect { orders ->
                    _state.update { it.copy(orders = orders) }
                }
            }
        }
    }

    fun refreshLocation() {
        viewModelScope.launch {
            val point = LocationHelper.getCurrentLocation(getApplication())
            if (point != null) {
                _state.update { it.copy(customerLocation = point) }
            }
        }
    }

    fun setCategoryFilter(category: String) {
        _state.update { it.copy(selectedCategory = category) }
    }

    fun setSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun openStorefront(branch: Branch, customerUid: String?) {
        _state.update {
            it.copy(
                selectedBranchId = branch.id,
                appliedCoupon = null,
                storeCoupons = emptyList(),
                storeReviews = emptyList(),
                storeEnquiries = emptyList(),
                storeCreditEntries = emptyList()
            )
        }
        storefrontJob?.cancel()
        storefrontJob = viewModelScope.launch {
            launch {
                repo.observeCoupons(branch.businessId, viewerUid = "", isAdmin = false).collect { list ->
                    _state.update { it.copy(storeCoupons = list) }
                }
            }
            launch {
                repo.observeBusinessReviews(branch.businessId, ownerUid = null).collect { list ->
                    _state.update { it.copy(storeReviews = list) }
                }
            }
            if (!customerUid.isNullOrBlank()) {
                launch {
                    repo.observeCustomerEnquiries(branch.businessId, customerUid).collect { list ->
                        _state.update { it.copy(storeEnquiries = list) }
                    }
                }
                launch {
                    repo.observeCustomerCreditInBusiness(branch.businessId, customerUid).collect { list ->
                        _state.update { it.copy(storeCreditEntries = list) }
                    }
                }
            }
        }
    }

    fun exitStorefront() {
        storefrontJob?.cancel()
        _state.update {
            it.copy(
                selectedBranchId = null,
                appliedCoupon = null,
                storeCoupons = emptyList(),
                storeReviews = emptyList(),
                storeEnquiries = emptyList(),
                storeCreditEntries = emptyList()
            )
        }
    }

    fun selectProduct(productId: String) {
        _state.update { it.copy(selectedProductId = productId) }
    }

    fun addToCart(product: Product, variant: String = product.variants.firstOrNull().orEmpty(), delta: Int = 1) {
        val inv = _state.value.inventory.firstOrNull {
            it.branchId == product.branchId && it.productId == product.id
        }
        val avail = inv?.availableStock ?: 0L
        if (avail <= 0L) {
            _state.update { it.copy(errorMessage = "${product.name} is currently out of stock") }
            return
        }

        _state.update { cur ->
            val currentList = cur.cartByBranch[product.branchId].orEmpty().toMutableList()
            val idx = currentList.indexOfFirst {
                it.product.id == product.id && it.selectedVariant == variant
            }
            if (idx >= 0) {
                val item = currentList[idx]
                val nextQty = (item.quantity + delta).coerceAtMost(avail.toInt())
                if (nextQty <= 0) {
                    currentList.removeAt(idx)
                } else {
                    currentList[idx] = item.copy(quantity = nextQty, availableStock = avail)
                }
            } else if (delta > 0) {
                currentList += CartItem(product, variant, 1, avail)
            }
            val nextMap = cur.cartByBranch.toMutableMap()
            if (currentList.isEmpty()) nextMap.remove(product.branchId) else nextMap[product.branchId] = currentList
            cur.copy(
                cartByBranch = nextMap,
                bannerMessage = if (delta > 0) "Added ${product.name} to cart" else null
            )
        }
    }

    fun removeFromCart(branchId: String, productId: String, variant: String) {
        _state.update { cur ->
            val nextList = cur.cartByBranch[branchId].orEmpty().filterNot {
                it.product.id == productId && it.selectedVariant == variant
            }
            val nextMap = cur.cartByBranch.toMutableMap()
            if (nextList.isEmpty()) nextMap.remove(branchId) else nextMap[branchId] = nextList
            cur.copy(cartByBranch = nextMap)
        }
    }

    fun applyCoupon(code: String) {
        val match = _state.value.storeCoupons.firstOrNull {
            it.active && it.code.equals(code.trim(), ignoreCase = true)
        }
        if (match == null) {
            _state.update { it.copy(errorMessage = "Invalid or inactive coupon code") }
        } else {
            _state.update { it.copy(appliedCoupon = match, bannerMessage = "Coupon ${match.code} applied") }
        }
    }

    fun clearCoupon() {
        _state.update { it.copy(appliedCoupon = null) }
    }

    fun placeOrder(
        branch: Branch,
        business: Business,
        customerUid: String,
        customerName: String,
        customerMobile: String,
        fulfillmentType: String,
        deliveryAddress: String,
        paymentMethod: String,
        paymentStatus: String,
        customerNotes: String,
        onOrderSuccess: (OrderRecord) -> Unit
    ) {
        val items = _state.value.cartByBranch[branch.id].orEmpty()
        if (items.isEmpty()) return

        val subtotal = items.sumOf { it.product.effectivePrice * it.quantity }
        val coupon = _state.value.appliedCoupon
        val discount = if (coupon != null && subtotal >= coupon.minPurchase) {
            if (coupon.discountType == "Percent") {
                (subtotal * (coupon.discountValue / 100.0)).coerceAtMost(subtotal)
            } else {
                coupon.discountValue.coerceAtMost(subtotal)
            }
        } else {
            0.0
        }
        val deliveryFee = if (fulfillmentType == "Delivery") branch.deliveryFee else 0.0

        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null, priceChangedMessage = null) }
            val res = repo.placeOrderTransaction(
                business = business,
                branch = branch,
                customerUid = customerUid,
                customerName = customerName,
                customerMobile = customerMobile,
                fulfillmentType = fulfillmentType,
                deliveryAddress = deliveryAddress,
                cartItems = items,
                discountAmount = discount,
                couponCode = coupon?.code.orEmpty(),
                deliveryFee = deliveryFee,
                paymentMethod = paymentMethod,
                paymentStatus = paymentStatus,
                customerNotes = customerNotes
            )
            _state.update { it.copy(isBusy = false) }
            res.onSuccess { order ->
                _state.update { cur ->
                    val nextMap = cur.cartByBranch.toMutableMap().apply { remove(branch.id) }
                    cur.copy(
                        cartByBranch = nextMap,
                        appliedCoupon = null,
                        lastPlacedOrder = order,
                        bannerMessage = "Order ${order.invoiceNumber} placed!"
                    )
                }
                onOrderSuccess(order)
            }.onFailure { err ->
                if (err is PriceChangedException) {
                    _state.update {
                        it.copy(priceChangedMessage = err.message)
                    }
                } else {
                    _state.update {
                        it.copy(errorMessage = extractFirestoreMessage(err, "Order could not be placed"))
                    }
                }
            }
        }
    }

    fun cancelOrder(order: OrderRecord) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true) }
            val res = repo.cancelOrderByCustomer(order)
            _state.update { it.copy(isBusy = false) }
            res.onSuccess {
                _state.update { it.copy(bannerMessage = "Order ${order.invoiceNumber} cancelled") }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Cannot cancel order")) }
            }
        }
    }

    fun requestReturn(order: OrderRecord, reason: String) {
        viewModelScope.launch {
            repo.requestOrderReturnByCustomer(order, reason).onSuccess {
                _state.update { it.copy(bannerMessage = "Return request sent to ${order.businessName}") }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Failed to request return")) }
            }
        }
    }

    fun submitReview(business: Business, customerUid: String, customerName: String, rating: Long, comment: String) {
        viewModelScope.launch {
            repo.submitReview(business, customerUid, customerName, rating, comment).onSuccess {
                _state.update { it.copy(bannerMessage = "Review posted") }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Failed to post review")) }
            }
        }
    }

    fun sendEnquiry(business: Business, customerUid: String, customerName: String, subject: String, message: String) {
        viewModelScope.launch {
            repo.createEnquiry(business, customerUid, customerName, subject, message).onSuccess {
                _state.update { it.copy(bannerMessage = "Enquiry sent to ${business.businessName}") }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Failed to send enquiry")) }
            }
        }
    }

    fun requestCreditCorrection(businessId: String, entryId: String, note: String) {
        viewModelScope.launch {
            repo.requestCreditCorrection(businessId, entryId, note).onSuccess {
                _state.update { it.copy(bannerMessage = "Correction request sent to shop") }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Failed to send correction")) }
            }
        }
    }

    fun clearMessages() {
        _state.update { it.copy(bannerMessage = null, errorMessage = null, priceChangedMessage = null) }
    }
}
