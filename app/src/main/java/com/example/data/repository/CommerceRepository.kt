package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.CartItem
import com.example.data.model.Coupon
import com.example.data.model.CreditEntry
import com.example.data.model.Enquiry
import com.example.data.model.InventoryItem
import com.example.data.model.OrderLineItem
import com.example.data.model.OrderRecord
import com.example.data.model.Product
import com.example.data.model.Review
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.math.abs

class PriceChangedException(val updatedItemsSummary: String) :
    IllegalStateException("One or more product prices changed before checkout: $updatedItemsSummary")

class CommerceRepository(private val context: Context) {
    private val db: FirebaseFirestore = FirestoreProvider.get(context)

    fun observeApprovedBusinesses(): Flow<List<Business>> = callbackFlow {
        val reg = db.collection("businesses")
            .whereEqualTo("status", "Approved")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "businesses")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Business::class.java, FirestoreProvider.estimateOption)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeApprovedBranches(): Flow<List<Branch>> = callbackFlow {
        val reg = db.collection("branches")
            .whereEqualTo("active", true)
            .whereEqualTo("businessApproved", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "branches")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Branch::class.java, FirestoreProvider.estimateOption)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllActiveProducts(): Flow<List<Product>> = callbackFlow {
        val reg = db.collection("products")
            .whereEqualTo("active", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "products")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Product::class.java, FirestoreProvider.estimateOption)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllActiveInventory(): Flow<List<InventoryItem>> = callbackFlow {
        val reg = db.collection("inventory")
            .whereEqualTo("active", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "inventory")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(InventoryItem::class.java, FirestoreProvider.estimateOption)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeCustomerOrders(customerUid: String): Flow<List<OrderRecord>> = callbackFlow {
        val reg = db.collection("orders")
            .whereEqualTo("customerUid", customerUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "orders")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(OrderRecord::class.java, FirestoreProvider.estimateOption)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeBusinessOrders(
        businessId: String,
        viewerUid: String,
        isOwner: Boolean
    ): Flow<List<OrderRecord>> = callbackFlow {
        val query = if (isOwner) {
            db.collection("orders").whereEqualTo("ownerUid", viewerUid)
        } else {
            db.collection("orders").whereArrayContains("staffUids", viewerUid)
        }
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.LIST, "orders")
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(OrderRecord::class.java, FirestoreProvider.estimateOption)
            }?.filter { it.businessId == businessId }
                ?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun placeOrderTransaction(
        business: Business,
        branch: Branch,
        customerUid: String,
        customerName: String,
        customerMobile: String,
        fulfillmentType: String,
        deliveryAddress: String,
        cartItems: List<CartItem>,
        discountAmount: Double,
        couponCode: String,
        deliveryFee: Double,
        paymentMethod: String,
        paymentStatus: String,
        customerNotes: String
    ): Result<OrderRecord> {
        if (cartItems.isEmpty()) return Result.failure(IllegalArgumentException("Cart is empty"))
        return try {
            val orderId = FirestoreProvider.newId("ord")
            val invoiceNumber = "INV-${System.currentTimeMillis().toString().takeLast(6)}"

            val createdOrder = db.runTransaction { tx ->
                // 1. Read all products & inventory docs BEFORE any writes
                val invDocs = cartItems.map { item ->
                    val invId = "${branch.id}_${item.product.id}"
                    val invRef = db.collection("inventory").document(invId)
                    val prodRef = db.collection("products").document(item.product.id)
                    Triple(item, invRef to tx.get(invRef), tx.get(prodRef))
                }

                val changedNames = mutableListOf<String>()
                val lineItems = mutableListOf<OrderLineItem>()
                var subtotal = 0.0
                var totalTax = 0.0

                val stockUpdates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Long>>()

                for ((cartItem, invPair, prodSnap) in invDocs) {
                    val (invRef, invSnap) = invPair
                    if (!invSnap.exists()) {
                        throw IllegalStateException("${cartItem.product.name} is not stocked in ${branch.branchName}")
                    }
                    val phys = invSnap.getLong("physicalStock") ?: 0L
                    val res = invSnap.getLong("reservedStock") ?: 0L
                    val available = phys - res
                    if (available < cartItem.quantity) {
                        throw IllegalStateException("Only $available left for ${cartItem.product.name}")
                    }

                    val liveSelling = prodSnap.getDouble("sellingPrice") ?: cartItem.product.sellingPrice
                    val liveDiscount = prodSnap.getDouble("discountPrice") ?: cartItem.product.discountPrice
                    val liveTax = prodSnap.getDouble("taxPercent") ?: cartItem.product.taxPercent
                    val livePrice = if (liveDiscount > 0.0 && liveDiscount < liveSelling) liveDiscount else liveSelling

                    if (abs(livePrice - cartItem.product.effectivePrice) > 0.01) {
                        changedNames += "${cartItem.product.name} (now ₹$livePrice)"
                    }

                    val lineSub = livePrice * cartItem.quantity
                    val lineTax = lineSub * (liveTax / 100.0)
                    subtotal += lineSub
                    totalTax += lineTax

                    lineItems += OrderLineItem(
                        productId = cartItem.product.id,
                        productName = cartItem.product.name,
                        variant = cartItem.selectedVariant,
                        quantity = cartItem.quantity.toLong(),
                        unitPrice = livePrice,
                        taxPercent = liveTax,
                        lineTotal = lineSub
                    )
                    stockUpdates += invRef to (res + cartItem.quantity.toLong())
                }

                if (changedNames.isNotEmpty()) {
                    throw PriceChangedException(changedNames.joinToString(", "))
                }

                val grandTotal = (subtotal - discountAmount + totalTax + deliveryFee).coerceAtLeast(0.0)
                val initialHistory = listOf("Placed • ${java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())}")

                // 2. Apply all writes
                for ((invRef, nextReserved) in stockUpdates) {
                    tx.update(
                        invRef,
                        mapOf("reservedStock" to nextReserved, "updatedAt" to serverTs())
                    )
                }

                val orderPayload = mapOf(
                    "businessId" to business.id,
                    "businessName" to business.businessName,
                    "branchId" to branch.id,
                    "branchName" to branch.branchName,
                    "ownerUid" to business.ownerUid,
                    "staffUids" to business.staffUids,
                    "customerUid" to customerUid,
                    "customerName" to customerName,
                    "customerMobile" to customerMobile,
                    "fulfillmentType" to fulfillmentType,
                    "deliveryAddress" to deliveryAddress,
                    "items" to lineItems.map {
                        mapOf(
                            "productId" to it.productId,
                            "productName" to it.productName,
                            "variant" to it.variant,
                            "quantity" to it.quantity,
                            "unitPrice" to it.unitPrice,
                            "taxPercent" to it.taxPercent,
                            "lineTotal" to it.lineTotal
                        )
                    },
                    "subtotal" to subtotal,
                    "discountAmount" to discountAmount,
                    "taxAmount" to totalTax,
                    "deliveryFee" to deliveryFee,
                    "totalAmount" to grandTotal,
                    "couponCode" to couponCode,
                    "paymentMethod" to paymentMethod,
                    "paymentStatus" to paymentStatus,
                    "orderStatus" to "Placed",
                    "invoiceNumber" to invoiceNumber,
                    "assignedDeliveryUid" to "",
                    "assignedDeliveryName" to "",
                    "customerNotes" to customerNotes,
                    "statusHistory" to initialHistory,
                    "returnStatus" to "",
                    "returnReason" to "",
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
                tx.set(db.collection("orders").document(orderId), orderPayload)

                OrderRecord(
                    id = orderId,
                    businessId = business.id,
                    businessName = business.businessName,
                    branchId = branch.id,
                    branchName = branch.branchName,
                    ownerUid = business.ownerUid,
                    staffUids = business.staffUids,
                    customerUid = customerUid,
                    customerName = customerName,
                    customerMobile = customerMobile,
                    fulfillmentType = fulfillmentType,
                    deliveryAddress = deliveryAddress,
                    items = lineItems,
                    subtotal = subtotal,
                    discountAmount = discountAmount,
                    taxAmount = totalTax,
                    deliveryFee = deliveryFee,
                    totalAmount = grandTotal,
                    couponCode = couponCode,
                    paymentMethod = paymentMethod,
                    paymentStatus = paymentStatus,
                    orderStatus = "Placed",
                    invoiceNumber = invoiceNumber,
                    customerNotes = customerNotes,
                    statusHistory = initialHistory
                )
            }.await()

            // Post-commit audit stock movement & notifications (best-effort)
            for (line in createdOrder.items) {
                try {
                    val movId = FirestoreProvider.newId("mov")
                    db.collection("businesses").document(business.id)
                        .collection("stockMovements").document(movId)
                        .set(
                            mapOf(
                                "businessId" to business.id,
                                "branchId" to branch.id,
                                "productId" to line.productId,
                                "productName" to line.productName,
                                "ownerUid" to business.ownerUid,
                                "staffUids" to business.staffUids,
                                "delta" to -line.quantity,
                                "reason" to "Online order reserved",
                                "performedByUid" to customerUid,
                                "referenceId" to orderId,
                                "createdAt" to serverTs()
                            )
                        ).await()
                } catch (_: Exception) {
                }
            }

            try {
                val ownerNotifId = FirestoreProvider.newId("notif")
                db.collection("notifications").document(ownerNotifId).set(
                    mapOf(
                        "recipientUid" to business.ownerUid,
                        "title" to "New Order $invoiceNumber",
                        "body" to "$customerName placed a ₹${"%.0f".format(createdOrder.totalAmount)} $fulfillmentType order.",
                        "category" to "Order",
                        "targetRoute" to "orders",
                        "read" to false,
                        "createdAt" to serverTs()
                    )
                ).await()
            } catch (_: Exception) {
            }

            Result.success(createdOrder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "orders")
            Result.failure(e)
        }
    }

    suspend fun advanceOrderStatusByMerchant(
        order: OrderRecord,
        nextStatus: String,
        nextPaymentStatus: String = order.paymentStatus,
        deliveryUid: String = order.assignedDeliveryUid,
        deliveryName: String = order.assignedDeliveryName,
        performedByUid: String
    ): Result<Unit> {
        return try {
            val timestampLabel = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault())
                .format(java.util.Date())
            val nextHistory = order.statusHistory + "$nextStatus • $timestampLabel"

            db.runTransaction { tx ->
                val ordRef = db.collection("orders").document(order.id)
                val invDocs = order.items.map { item ->
                    val invRef = db.collection("inventory").document("${order.branchId}_${item.productId}")
                    item to (invRef to tx.get(invRef))
                }

                if (nextStatus == "Completed" && order.orderStatus != "Completed") {
                    for ((line, invPair) in invDocs) {
                        val (invRef, snap) = invPair
                        if (snap.exists()) {
                            val phys = snap.getLong("physicalStock") ?: 0L
                            val res = snap.getLong("reservedStock") ?: 0L
                            tx.update(
                                invRef,
                                mapOf(
                                    "physicalStock" to (phys - line.quantity).coerceAtLeast(0L),
                                    "reservedStock" to (res - line.quantity).coerceAtLeast(0L),
                                    "updatedAt" to serverTs()
                                )
                            )
                        }
                    }
                } else if (nextStatus in listOf("Cancelled", "Refunded") &&
                    order.orderStatus !in listOf("Completed", "Cancelled", "Refunded")
                ) {
                    for ((line, invPair) in invDocs) {
                        val (invRef, snap) = invPair
                        if (snap.exists()) {
                            val res = snap.getLong("reservedStock") ?: 0L
                            tx.update(
                                invRef,
                                mapOf(
                                    "reservedStock" to (res - line.quantity).coerceAtLeast(0L),
                                    "updatedAt" to serverTs()
                                )
                            )
                        }
                    }
                }

                tx.update(
                    ordRef,
                    mapOf(
                        "orderStatus" to nextStatus,
                        "paymentStatus" to nextPaymentStatus,
                        "assignedDeliveryUid" to deliveryUid,
                        "assignedDeliveryName" to deliveryName,
                        "statusHistory" to nextHistory,
                        "updatedAt" to serverTs()
                    )
                )
            }.await()

            // Notify customer
            try {
                val notifId = FirestoreProvider.newId("notif")
                db.collection("notifications").document(notifId).set(
                    mapOf(
                        "recipientUid" to order.customerUid,
                        "title" to "Order ${order.invoiceNumber}: $nextStatus",
                        "body" to "${order.businessName} updated your order status to $nextStatus.",
                        "category" to "Order",
                        "targetRoute" to "customer_orders",
                        "read" to false,
                        "createdAt" to serverTs()
                    )
                ).await()
            } catch (_: Exception) {
            }

            if (nextStatus == "Completed" && order.paymentMethod == "Credit / Udhaar") {
                try {
                    val creditId = FirestoreProvider.newId("crd")
                    db.collection("businesses").document(order.businessId)
                        .collection("creditEntries").document(creditId)
                        .set(
                            mapOf(
                                "businessId" to order.businessId,
                                "businessName" to order.businessName,
                                "ownerUid" to order.ownerUid,
                                "staffUids" to order.staffUids,
                                "customerUid" to order.customerUid,
                                "customerName" to order.customerName,
                                "customerMobile" to order.customerMobile,
                                "entryType" to "CreditSale",
                                "amount" to order.totalAmount,
                                "creditLimit" to 5000.0,
                                "note" to "Online Order ${order.invoiceNumber}",
                                "correctionRequested" to "",
                                "createdAt" to serverTs()
                            )
                        ).await()
                } catch (_: Exception) {
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "orders/${order.id}")
            Result.failure(e)
        }
    }

    suspend fun cancelOrderByCustomer(order: OrderRecord): Result<Unit> {
        if (order.orderStatus !in listOf("Placed", "Accepted")) {
            return Result.failure(IllegalStateException("Order can no longer be cancelled once processing starts"))
        }
        return try {
            val timestampLabel = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault())
                .format(java.util.Date())
            val nextHistory = order.statusHistory + "Cancelled by customer • $timestampLabel"

            db.runTransaction { tx ->
                val ordRef = db.collection("orders").document(order.id)
                val invDocs = order.items.map { item ->
                    val invRef = db.collection("inventory").document("${order.branchId}_${item.productId}")
                    item to (invRef to tx.get(invRef))
                }
                for ((line, invPair) in invDocs) {
                    val (invRef, snap) = invPair
                    if (snap.exists()) {
                        val res = snap.getLong("reservedStock") ?: 0L
                        tx.update(
                            invRef,
                            mapOf(
                                "reservedStock" to (res - line.quantity).coerceAtLeast(0L),
                                "updatedAt" to serverTs()
                            )
                        )
                    }
                }
                tx.update(
                    ordRef,
                    mapOf(
                        "orderStatus" to "Cancelled",
                        "paymentStatus" to if (order.paymentStatus == "Successful") "Refunded" else "Failed",
                        "statusHistory" to nextHistory,
                        "updatedAt" to serverTs()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "orders/${order.id}")
            Result.failure(e)
        }
    }

    suspend fun requestOrderReturnByCustomer(order: OrderRecord, reason: String): Result<Unit> {
        return try {
            db.collection("orders").document(order.id).update(
                mapOf(
                    "returnStatus" to "Requested",
                    "returnReason" to reason.trim().take(400),
                    "updatedAt" to serverTs()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "orders/${order.id}")
            Result.failure(e)
        }
    }

    suspend fun processReturnByMerchant(order: OrderRecord, approve: Boolean): Result<Unit> {
        return try {
            val nextReturn = if (approve) "Approved & Restocked" else "Declined"
            if (approve) {
                db.runTransaction { tx ->
                    val invDocs = order.items.map { item ->
                        val invRef = db.collection("inventory").document("${order.branchId}_${item.productId}")
                        item to (invRef to tx.get(invRef))
                    }
                    for ((line, invPair) in invDocs) {
                        val (invRef, snap) = invPair
                        if (snap.exists()) {
                            val phys = snap.getLong("physicalStock") ?: 0L
                            tx.update(
                                invRef,
                                mapOf("physicalStock" to (phys + line.quantity), "updatedAt" to serverTs())
                            )
                        }
                    }
                    tx.update(
                        db.collection("orders").document(order.id),
                        mapOf(
                            "returnStatus" to nextReturn,
                            "orderStatus" to "Refunded",
                            "paymentStatus" to "Refunded",
                            "updatedAt" to serverTs()
                        )
                    )
                }.await()
            } else {
                db.collection("orders").document(order.id).update(
                    mapOf("returnStatus" to nextReturn, "updatedAt" to serverTs())
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "orders/${order.id}")
            Result.failure(e)
        }
    }

    // --- COUPONS ---
    fun observeCoupons(businessId: String, viewerUid: String, isAdmin: Boolean): Flow<List<Coupon>> =
        callbackFlow {
            val base = db.collection("businesses").document(businessId).collection("coupons")
            val query = if (isAdmin) base.whereEqualTo("ownerUid", viewerUid) else base.whereEqualTo("active", true)
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/coupons")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Coupon::class.java, FirestoreProvider.estimateOption)
                } ?: emptyList()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    suspend fun createCoupon(
        business: Business,
        code: String,
        discountType: String,
        discountValue: Double,
        minPurchase: Double
    ): Result<Unit> {
        return try {
            val id = FirestoreProvider.newId("cpn")
            db.collection("businesses").document(business.id)
                .collection("coupons").document(id)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "staffUids" to business.staffUids,
                        "code" to code.trim().uppercase(),
                        "discountType" to discountType,
                        "discountValue" to discountValue,
                        "minPurchase" to minPurchase,
                        "pointsPerHundred" to 2L,
                        "active" to true,
                        "createdAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleCouponActive(businessId: String, coupon: Coupon): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId)
                .collection("coupons").document(coupon.id)
                .update("active", !coupon.active)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- ENQUIRIES ---
    fun observeCustomerEnquiries(businessId: String, customerUid: String): Flow<List<Enquiry>> =
        callbackFlow {
            val reg = db.collection("businesses").document(businessId)
                .collection("enquiries")
                .whereEqualTo("customerUid", customerUid)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/enquiries")
                        return@addSnapshotListener
                    }
                    val list = snap?.documents?.mapNotNull {
                        it.toObject(Enquiry::class.java, FirestoreProvider.estimateOption)
                    }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                    trySend(list)
                }
            awaitClose { reg.remove() }
        }

    fun observeBusinessEnquiries(businessId: String, viewerUid: String, isOwner: Boolean): Flow<List<Enquiry>> =
        callbackFlow {
            val base = db.collection("businesses").document(businessId).collection("enquiries")
            val query = if (isOwner) base.whereEqualTo("ownerUid", viewerUid) else base.whereArrayContains("staffUids", viewerUid)
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/enquiries")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Enquiry::class.java, FirestoreProvider.estimateOption)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    suspend fun createEnquiry(
        business: Business,
        customerUid: String,
        customerName: String,
        subject: String,
        message: String
    ): Result<Unit> {
        return try {
            val id = FirestoreProvider.newId("enq")
            db.collection("businesses").document(business.id)
                .collection("enquiries").document(id)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "businessName" to business.businessName,
                        "ownerUid" to business.ownerUid,
                        "staffUids" to business.staffUids,
                        "customerUid" to customerUid,
                        "customerName" to customerName,
                        "subject" to subject.trim(),
                        "message" to message.trim(),
                        "reply" to "",
                        "status" to "Open",
                        "createdAt" to serverTs(),
                        "updatedAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "enquiries")
            Result.failure(e)
        }
    }

    suspend fun replyEnquiry(businessId: String, enquiryId: String, reply: String, status: String): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId)
                .collection("enquiries").document(enquiryId)
                .update(
                    mapOf(
                        "reply" to reply.trim(),
                        "status" to status,
                        "updatedAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- REVIEWS ---
    fun observeBusinessReviews(
        businessId: String,
        ownerUid: String? = null
    ): Flow<List<Review>> =
        callbackFlow {
            val base = db.collection("businesses").document(businessId).collection("reviews")
            val query = if (!ownerUid.isNullOrBlank()) {
                base.whereEqualTo("ownerUid", ownerUid)
            } else {
                base.whereEqualTo("moderatedHidden", false)
            }
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("CommerceRepository", "Review listener: ${err.message}")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Review::class.java, FirestoreProvider.estimateOption)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    suspend fun submitReview(
        business: Business,
        customerUid: String,
        customerName: String,
        rating: Long,
        comment: String
    ): Result<Unit> {
        return try {
            val id = FirestoreProvider.newId("rev")
            db.collection("businesses").document(business.id)
                .collection("reviews").document(id)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "customerUid" to customerUid,
                        "customerName" to customerName,
                        "rating" to rating.coerceIn(1L, 5L),
                        "comment" to comment.trim(),
                        "ownerReply" to "",
                        "reported" to false,
                        "moderatedHidden" to false,
                        "createdAt" to serverTs(),
                        "updatedAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reviews")
            Result.failure(e)
        }
    }

    suspend fun replyOrReportReview(
        businessId: String,
        reviewId: String,
        ownerReply: String,
        reported: Boolean
    ): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId)
                .collection("reviews").document(reviewId)
                .update(
                    mapOf(
                        "ownerReply" to ownerReply.trim(),
                        "reported" to reported,
                        "updatedAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- CUSTOMER UDHAAR / CREDIT LEDGER ---
    fun observeCustomerCreditInBusiness(businessId: String, customerUid: String): Flow<List<CreditEntry>> =
        callbackFlow {
            val reg = db.collection("businesses").document(businessId)
                .collection("creditEntries")
                .whereEqualTo("customerUid", customerUid)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        handleFirestoreError(err, OperationType.LIST, "creditEntries")
                        return@addSnapshotListener
                    }
                    val list = snap?.documents?.mapNotNull {
                        it.toObject(CreditEntry::class.java, FirestoreProvider.estimateOption)
                    }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                    trySend(list)
                }
            awaitClose { reg.remove() }
        }

    suspend fun requestCreditCorrection(businessId: String, entryId: String, note: String): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId)
                .collection("creditEntries").document(entryId)
                .update("correctionRequested", note.trim())
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
